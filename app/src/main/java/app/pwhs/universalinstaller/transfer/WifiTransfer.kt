package app.pwhs.universalinstaller.transfer

import android.content.Context
import android.net.Uri
import android.os.Environment
import app.pwhs.universalinstaller.presentation.product.TransferFile
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ArrayBlockingQueue
import android.os.SystemClock
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class TvPeer(val label: String, val address: InetAddress, val pin: String)
enum class TransferPhase { Starting, Ready, Connecting, Pending, Moving, Complete, Declined, Failed, NoSpace }
data class TransferState(
    val phase: TransferPhase = TransferPhase.Starting,
    val peers: List<TvPeer> = emptyList(),
    val selectedPeer: TvPeer? = null,
    val discoveryFailed: Boolean = false,
    val address: String = "",
    val sender: String = "",
    val name: String = "",
    val bytes: Long = 0,
    val percent: Int = 0,
    val received: Uri? = null,
) {
    val peer: TvPeer? get() = selectedPeer ?: peers.singleOrNull()

    internal fun withAvailablePeers(available: List<TvPeer>) = if (phase == TransferPhase.Ready) {
        copy(peers = available, selectedPeer = selectedPeer?.takeIf { it in available })
    } else this
}

/** The screen owns the session. Never listen from a service or open a package on arrival. */
internal class WifiTransfer(private val context: Context, private val scope: CoroutineScope) {
    private val mutable = MutableStateFlow(TransferState())
    val state = mutable.asStateFlow()
    private var session: Session? = null
    private var receiver = false

    private inner class Session : Closeable {
        val discovery = LocalDiscovery(context)
        val decisions = ArrayBlockingQueue<Boolean>(1)
        val job = SupervisorJob(scope.coroutineContext[Job])
        val work = CoroutineScope(job + Dispatchers.IO)
        private var closed = false
        private val resources = mutableListOf<Closeable>()
        @Synchronized fun <T : Closeable> track(resource: T): T {
            if (closed) {
                resource.close()
                throw CancellationException()
            }
            resources.add(resource)
            return resource
        }
        @Synchronized fun untrack(resource: Closeable) { resources.remove(resource) }
        @Volatile var lastActivity = 0L
        fun watch(socket: Socket) = work.launch {
            while (isActive) {
                delay(5000)
                val last = lastActivity
                if (last > 0 && SystemClock.elapsedRealtime() - last > 90_000) {
                    runCatching { socket.close() }
                    synchronized(this@Session) {
                        resources.filterIsInstance<java.io.InputStream>().forEach { runCatching { it.close() } }
                    }
                    break
                }
            }
        }
        @Synchronized fun change(transform: (TransferState) -> TransferState) {
            if (!closed) mutable.update(transform)
        }
        @Synchronized override fun close() {
            if (closed) return
            closed = true
            decisions.offer(false)
            job.cancel()
            discovery.close()
            resources.forEach { runCatching { it.close() } }
        }
        fun progress(percent: Int) {
            lastActivity = SystemClock.elapsedRealtime()
            if (percent != state.value.percent || state.value.phase != TransferPhase.Moving) {
                change { it.copy(phase = TransferPhase.Moving, percent = percent) }
            }
        }
    }

    fun start(tv: Boolean) {
        stop()
        receiver = tv
        mutable.value = TransferState()
        val next = Session()
        session = next
        if (tv) next.work.launch { next.receive() } else next.findTvs()
    }

    fun stop() {
        session?.close()
        session = null
    }

    fun restart() = start(receiver)

    private fun Session.findTvs() {
        val found = linkedMapOf<String, TvPeer>()
        change { it.copy(phase = TransferPhase.Ready) }
        discovery.discover({ key, peer ->
            if (peer == null) found.remove(key) else found[key] = peer
            val available = found.values.distinctBy { it.pin }
            change { it.withAvailablePeers(available) }
        }, { change { it.copy(discoveryFailed = true) } })
    }

    fun select(peer: TvPeer) {
        if (receiver) return
        mutable.update { current ->
            if (current.phase == TransferPhase.Ready && peer in current.peers) current.copy(selectedPeer = peer)
            else current
        }
    }

    fun answer(accept: Boolean) {
        if (receiver && state.value.phase == TransferPhase.Pending) session?.decisions?.offer(accept)
    }

    fun send(uri: Uri, file: TransferFile) {
        val active = session ?: return
        val current = state.value
        val peer = current.peer ?: return
        val bytes = file.sizeBytes ?: return
        if (receiver || current.phase != TransferPhase.Ready || !validOffer(file.name, bytes)) return
        if (!mutable.compareAndSet(current, current.copy(
                phase = TransferPhase.Connecting, selectedPeer = peer, name = file.name, bytes = bytes,
            ))) return
        active.work.launch {
            with(active) {
                try {
                    track(senderTls(peer.pin).socketFactory.createSocket() as SSLSocket).use { socket ->
                        socket.bind(InetSocketAddress(checkNotNull(lanAddress(peer.address)), 0))
                        socket.soTimeout = 12_000
                        socket.connect(InetSocketAddress(peer.address, TV_PORT), 8_000)
                        socket.startHandshake()
                        socket.soTimeout = 75_000
                        change { it.copy(phase = TransferPhase.Pending) }
                        val watchdog = watch(socket)
                        val accepted = try { sendOffer(DataInputStream(socket.inputStream), DataOutputStream(socket.outputStream),
                            deviceLabel, file.name, bytes, { track(checkNotNull(context.contentResolver.openInputStream(uri))) }, ::progress) }
                        finally { watchdog.cancel() }
                        change { it.copy(phase = if (accepted) TransferPhase.Complete else TransferPhase.Declined) }
                    }
                } catch (_: SocketTimeoutException) {
                    change { it.copy(phase = if (it.phase == TransferPhase.Pending) TransferPhase.Declined else TransferPhase.Failed) }
                } catch (_: Exception) {
                    change { it.copy(phase = TransferPhase.Failed) }
                }
            }
        }
    }

    private fun Session.receive() {
        var awaitingApproval = false
        try {
            val (tls, pin) = receiverTls(context)
            track(tls.serverSocketFactory.createServerSocket() as ServerSocket).use { server ->
                server.reuseAddress = true
                server.bind(InetSocketAddress(TV_PORT), 1)
                val address = lanAddress()?.hostAddress.orEmpty()
                change { it.copy(phase = TransferPhase.Ready, address = address) }
                discovery.advertise(pin) { registered -> change { it.copy(discoveryFailed = !registered) } }
                while (job.isActive) {
                    val socket = track(server.accept() as SSLSocket)
                    try { socket.use {
                        if (!socket.inetAddress.isLoopbackAddress && lanAddress(socket.inetAddress) == null) return@use
                        socket.soTimeout = 8_000
                        val input = DataInputStream(socket.inputStream)
                        val offer = try { readOffer(input) } catch (_: Exception) { return@use }
                        val output = DataOutputStream(socket.outputStream)
                        server.close()
                        discovery.close()
                        val space = if (android.os.Build.VERSION.SDK_INT >= 29) Environment.getExternalStorageDirectory()
                            else context.filesDir
                        if (space.usableSpace < offer.size + 32L * 1024 * 1024) {
                            change { it.copy(phase = TransferPhase.NoSpace) }
                            return
                        }
                        awaitingApproval = true
                        change { it.copy(phase = TransferPhase.Pending, name = offer.name, bytes = offer.size, sender = offer.sender) }
                        val expires = SystemClock.elapsedRealtime() + 60_000
                        socket.soTimeout = 300
                        var accepted = false
                        while (job.isActive && SystemClock.elapsedRealtime() < expires) {
                            val answer = decisions.poll()
                            if (answer != null) {
                                accepted = answer
                                break
                            }
                            try {
                                // EOF means the phone canceled. Early payloads are never accepted.
                                input.read()
                                return
                            } catch (_: SocketTimeoutException) { /* still awaiting the user */ }
                        }
                        if (!accepted || !job.isActive) {
                            output.writeByte(0)
                            output.flush()
                            return
                        }
                        awaitingApproval = false
                        socket.soTimeout = 25_000
                        progress(0)
                        val saved = saveReceived(context, offer) { sink ->
                            output.writeByte(1)
                            output.flush()
                            receiveBytes(input, sink, offer.size, ::progress)
                            job.ensureActive()
                        }
                        change { it.copy(phase = TransferPhase.Complete, received = saved) }
                        runCatching { output.writeByte(2); output.flush() }
                        return
                    } } finally { untrack(socket) }
                }
            }
        } catch (_: Exception) {
            if (!awaitingApproval) change { it.copy(phase = TransferPhase.Failed) }
        } finally {
            discovery.close()
            // Declined, expired, or canceled requests should leave the TV ready for another file.
            // Restart only after the old listener and socket have closed, and only if still on Receive.
            if (awaitingApproval && job.isActive) {
                scope.launch {
                    if (session === this@receive && receiver) start(true)
                }
            }
        }
    }
}

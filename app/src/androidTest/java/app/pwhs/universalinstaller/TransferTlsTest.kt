package app.pwhs.universalinstaller

import app.pwhs.universalinstaller.transfer.receiverTls
import app.pwhs.universalinstaller.transfer.senderTls
import app.pwhs.universalinstaller.transfer.WifiTransfer
import app.pwhs.universalinstaller.transfer.TransferPhase
import app.pwhs.universalinstaller.transfer.TV_PORT
import app.pwhs.universalinstaller.transfer.sendOffer
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.Assert.assertTrue
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.transfer.LocalDiscovery
import java.util.concurrent.CountDownLatch

class TransferTlsTest {
    @Test fun sameNetworkServiceAdvertisesAndResolvesTheTvFingerprint() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ack = CountDownLatch(1)
        val found = CountDownLatch(1)
        val pin = receiverTls(context).second
        LocalDiscovery(context).use { tv ->
            LocalDiscovery(context).use { phone ->
                phone.discover({ _, peer -> if (peer?.pin == pin) found.countDown() }, {})
                tv.advertise(pin) { if (it) ack.countDown() }
                assertTrue("TV registration", ack.await(10, TimeUnit.SECONDS))
                assertTrue("Resolve advertised Android service", found.await(12, TimeUnit.SECONDS))
            }
        }
    }

    @Test fun decliningAnOfferReturnsTvToWaitingForAnotherFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val receiver = WifiTransfer(context, scope)
        try {
            withContext(Dispatchers.Main) { receiver.start(true) }
            repeat(2) {
                withTimeout(10_000) { receiver.state.first { it.phase == TransferPhase.Ready } }
                val certificate = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                    .getCertificate("pureapps-receive-session")
                val pin = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
                    .joinToString("") { "%02x".format(it) }
                val sender = async(Dispatchers.IO) {
                    (senderTls(pin).socketFactory.createSocket(InetAddress.getLoopbackAddress(), TV_PORT) as SSLSocket).use { socket ->
                        socket.soTimeout = 6_000
                        sendOffer(DataInputStream(socket.inputStream), DataOutputStream(socket.outputStream),
                            "Test phone", "Notes.apk", 12, { error("Declined offer must not open the file") }) {}
                    }
                }
                withTimeout(10_000) { receiver.state.first { it.phase == TransferPhase.Pending } }
                withContext(Dispatchers.Main) { receiver.answer(false) }
                assertEquals(false, sender.await())
                withTimeout(10_000) { receiver.state.first { it.phase == TransferPhase.Ready } }
                assertEquals("", receiver.state.value.name)
            }
        } finally {
            withContext(Dispatchers.Main) { receiver.stop() }
            scope.cancel()
        }
    }

    @Test fun acceptedTransferPublishesTheVerifiedBytesAfterConsent() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val id = java.util.UUID.randomUUID().toString()
        val folder = java.io.File(app.filesDir, "received/$id").apply { mkdirs() }
        val context = object : android.content.ContextWrapper(app) {
            override fun getFilesDir() = folder
            override fun getSharedPreferences(name: String, mode: Int) = app.getSharedPreferences("qa-$id", 0)
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val receiver = WifiTransfer(context, scope)
        // Supply -e transferMiB 280 for a large receipt on a small heap. The sender
        // streams one reusable block and a short tail, even for the stress profile.
        val blocks = InstrumentationRegistry.getArguments().getString("transferMiB")?.toInt() ?: 1
        require(blocks in 1..512)
        val block = ByteArray(1024 * 1024) { (it % 251).toByte() }
        val size = blocks * block.size + 17
        val opened = java.util.concurrent.atomic.AtomicBoolean()
        fun source(): java.io.InputStream {
            opened.set(true)
            val streams = List(blocks) { block.inputStream() } + block.inputStream(0, 17)
            return java.io.SequenceInputStream(java.util.Collections.enumeration(streams))
        }
        try {
            withContext(Dispatchers.Main) { receiver.start(true) }
            withTimeout(15_000) { receiver.state.first { it.phase == TransferPhase.Ready } }
            val cert = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                .getCertificate("pureapps-receive-session")
            val pin = MessageDigest.getInstance("SHA-256").digest(cert.encoded).toHexString()
            val sender = async(Dispatchers.IO) {
                (senderTls(pin).socketFactory.createSocket(InetAddress.getLoopbackAddress(), TV_PORT) as SSLSocket).use { socket ->
                    socket.soTimeout = 15_000
                    sendOffer(DataInputStream(socket.inputStream), DataOutputStream(socket.outputStream),
                        "QA phone", "audit-$id.apk", size.toLong(), ::source) {}
                }
            }
            withTimeout(15_000) { receiver.state.first { it.phase == TransferPhase.Pending } }
            assertEquals(false, opened.get())
            val start = android.os.SystemClock.elapsedRealtime()
            withContext(Dispatchers.Main) { receiver.answer(true) }
            assertTrue(sender.await())
            val done = withTimeout(15_000) { receiver.state.first { it.phase == TransferPhase.Complete } }
            android.util.Log.i("ReceiptTiming", "bytes=$size ms=${android.os.SystemClock.elapsedRealtime() - start}")
            assertEquals(100, done.percent)
            val uri = requireNotNull(done.received)
            app.contentResolver.openInputStream(uri)!!.use { stream ->
                val chunk = ByteArray(8192)
                var offset = 0
                while (true) {
                    val count = stream.read(chunk)
                    if (count < 0) break
                    for (i in 0 until count) if (block[offset++ % block.size] != chunk[i]) error("Unexpected byte at $offset")
                }
                assertEquals(size, offset)
            }
        } finally {
            withContext(Dispatchers.Main) { receiver.stop() }
            scope.cancel()
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                receiver.state.value.received?.let { app.contentResolver.delete(it, null, null) }
            }
            folder.deleteRecursively()
            context.getSharedPreferences("tv-downloads", 0).edit().clear().commit()
        }
        Unit
    }

    @Test fun shortenedVerificationCodesAreNoLongerAccepted() {
        assertThrows(IllegalArgumentException::class.java) { senderTls("a".repeat(12)) }
    }

    @Test fun androidKeystoreCanCompletePinnedHandshake() {
        val (context, pin) = receiverTls(InstrumentationRegistry.getInstrumentation().targetContext)
        val address = InetAddress.getLoopbackAddress()
        val worker = Executors.newSingleThreadExecutor()
        try {
            context.serverSocketFactory.createServerSocket(0, 1, address).use { server ->
                server.soTimeout = 6000
                val task = worker.submit<Int> {
                    server.accept().use { socket ->
                        socket.soTimeout = 6000
                        socket.inputStream.read()
                    }
                }
                (senderTls(pin).socketFactory.createSocket(address, server.localPort) as SSLSocket).use { socket ->
                    socket.soTimeout = 6000
                    socket.startHandshake()
                    socket.outputStream.write(42)
                    socket.outputStream.flush()
                    assertEquals(42, task.get(7, TimeUnit.SECONDS))
                }
            }
        } finally {
            worker.shutdownNow()
        }
    }
}

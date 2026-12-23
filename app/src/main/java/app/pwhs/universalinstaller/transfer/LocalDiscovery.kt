@file:Suppress("DEPRECATION")

package app.pwhs.universalinstaller.transfer

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import app.pwhs.core.install.safeDisplayFileName
import java.io.Closeable
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.ArrayDeque
import kotlin.io.encoding.Base64

private const val SERVICE = "_pureapps-tv._tcp."
// API 22 drops TXT records on resolve. Preserve the complete SHA-256 pin in the
// 63-byte DNS label too. Newer devices still use TXT for the full TV name.
private const val PIN_SEPARATOR = "~pa~"
private val pinEncoding = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
private val pinPattern = Regex("[a-f0-9]{64}")

internal fun discoveryLabel(name: String, pin: String): String {
    require(pinPattern.matches(pin))
    var prefix = name.take(16).dropLastWhile(Char::isHighSurrogate)
    while (prefix.toByteArray().size > 16) prefix = prefix.dropLast(1).dropLastWhile(Char::isHighSurrogate)
    return prefix + PIN_SEPARATOR + pinEncoding.encode(pin.hexToByteArray())
}

internal fun discoveryPin(name: String, txt: String?): String? {
    if (txt != null && !pinPattern.matches(txt)) return null
    if (PIN_SEPARATOR !in name) return txt
    val encoded = name.substringAfterLast(PIN_SEPARATOR)
    if (encoded.length != 43) return null
    val bytes = try {
        pinEncoding.decode(encoded)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (bytes.size != 32 || pinEncoding.encode(bytes) != encoded) return null
    return bytes.toHexString().takeIf { txt == null || it == txt }
}

internal val deviceLabel get() = safeDisplayFileName(Build.MODEL)?.take(42) ?: "Android"
// Only addresses on the same connected Wi-Fi or Ethernet link qualify. Do not use a VPN
// or cellular private address just because its address is in the RFC 1918 range.
internal fun lanAddress(peer: InetAddress? = null): InetAddress? {
    val addresses = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && (it.name.startsWith("wlan") || it.name.startsWith("eth")) }
        .sortedBy { !it.name.startsWith("wlan") }
        .flatMap { it.interfaceAddresses }
    if (peer == null) return addresses.firstOrNull { it.address.address.size == 4 && it.address.isSiteLocalAddress }?.address
    return addresses.firstOrNull { local ->
        val prefix = local.networkPrefixLength.toInt()
        val bytes = local.address.address
        val target = peer.address
        prefix > 0 && bytes.size == target.size && prefix <= bytes.size * 8 &&
            (0 until prefix).all { bit ->
                val mask = 128 shr (bit % 8)
                (bytes[bit / 8].toInt() xor target[bit / 8].toInt()) and mask == 0
            }
    }?.address
}

/** Resolve one service at a time for Android versions with a single outstanding resolve slot. */
internal class LocalDiscovery(context: Context) : Closeable {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val pending = ArrayDeque<NsdServiceInfo>()
    private val present = mutableMapOf<String, NsdServiceInfo>()
    private var resolving = false
    @Volatile private var closed = false
    private var stop: () -> Unit = {}

    fun advertise(pin: String, status: (Boolean) -> Unit) {
        val info = NsdServiceInfo().apply {
            serviceType = SERVICE
            serviceName = discoveryLabel(deviceLabel, pin)
            setAttribute("label", deviceLabel)
            port = TV_PORT
            setAttribute("pin", pin)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                if (closed) runCatching { nsd.unregisterService(this) } else status(true)
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) = status(false)
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        }
        stop = { nsd.unregisterService(listener) }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { status(false) }
    }

    fun discover(update: (String, TvPeer?) -> Unit, failed: () -> Unit) {
        fun resolveNext() {
            if (closed || resolving) return
            val next = pending.poll() ?: return
            resolving = true
            val listener = object : NsdManager.ResolveListener {
                override fun onServiceResolved(info: NsdServiceInfo) {
                    val pin = discoveryPin(info.serviceName, info.attributes["pin"]?.decodeToString())
                    val host = info.host
                    if (!closed && present[next.serviceName] === next && info.port == TV_PORT &&
                        host != null && (host.isSiteLocalAddress || host.isLinkLocalAddress ||
                            (host.address.size == 16 && host.address[0].toInt() and 254 == 252)) &&
                        pin != null) {
                        val label = info.attributes["label"]?.decodeToString() ?: info.serviceName.substringBeforeLast(PIN_SEPARATOR)
                        update(next.serviceName, TvPeer(safeDisplayFileName(label)?.take(42) ?: "TV", host, pin))
                    }
                    resolving = false
                    resolveNext()
                }
                override fun onResolveFailed(info: NsdServiceInfo, code: Int) {
                    resolving = false
                    resolveNext()
                }
            }
            runCatching { nsd.resolveService(next, listener) }.onFailure { listener.onResolveFailed(next, -1) }
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                if (closed || info.serviceType.trim('.') != SERVICE.trim('.') || present.size >= 32 || pending.size >= 32) return
                present[info.serviceName] = info
                pending.add(info)
                resolveNext()
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                present.remove(info.serviceName)
                update(info.serviceName, null)
            }
            override fun onDiscoveryStarted(type: String) {
                if (closed) runCatching { nsd.stopServiceDiscovery(this) }
            }
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, code: Int) = failed()
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
        }
        stop = { nsd.stopServiceDiscovery(listener) }
        runCatching { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { failed() }
    }

    override fun close() {
        closed = true
        runCatching { stop() }
    }
}

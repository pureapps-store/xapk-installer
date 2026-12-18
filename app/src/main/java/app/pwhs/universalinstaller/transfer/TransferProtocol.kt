package app.pwhs.universalinstaller.transfer

import app.pwhs.core.install.packageFileFormat
import app.pwhs.core.install.safeDisplayFileName
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.security.MessageDigest

internal const val TV_PORT = 42836
private const val MAGIC = 0x50415401 // PureApps Transfer, version 1
internal data class Offer(val sender: String, val name: String, val size: Long)

internal fun validOffer(name: String, size: Long): Boolean =
    size in 1..(8L shl 30) && name.toByteArray().size <= 240 && name == safeDisplayFileName(name) &&
        name.none { it in "/\\:*?\"<>|" } && !name.startsWith('.') && packageFileFormat(name) != null

internal fun localAddress(text: String): InetAddress? {
    val parts = text.split('.')
    if (parts.size != 4 || parts.any { it.length !in 1..3 || it.any { c -> c !in '0'..'9' } || it.toInt() > 255 }) return null
    return InetAddress.getByAddress(parts.map { it.toInt().toByte() }.toByteArray()).takeIf { it.isSiteLocalAddress }
}

internal fun readOffer(input: DataInputStream): Offer {
    if (input.readInt() != MAGIC) throw IOException("Unsupported transfer")
    val offer = Offer(input.readUTF(), input.readUTF(), input.readLong())
    if (offer.sender.length !in 1..64 || safeDisplayFileName(offer.sender) != offer.sender ||
        !validOffer(offer.name, offer.size)) throw IOException("Invalid offer")
    return offer
}

internal fun sendOffer(input: DataInputStream, output: DataOutputStream, sender: String, name: String,
                       size: Long, open: () -> InputStream, progress: (Int) -> Unit): Boolean {
    require(validOffer(name, size))
    output.writeInt(MAGIC)
    output.writeUTF(sender)
    output.writeUTF(name)
    output.writeLong(size)
    output.flush()
    when (input.readUnsignedByte()) {
        0 -> return false
        1 -> Unit
        else -> throw IOException("Unexpected response")
    }
    progress(0)
    open().use { sendBytes(it, output, size, progress) }
    if (input.readUnsignedByte() != 2) throw IOException("Missing receipt")
    return true
}

private fun copyPayload(input: InputStream, output: OutputStream, size: Long, progress: (Int) -> Unit): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var copied = 0L
    while (copied < size) {
        val count = input.read(buffer, 0, minOf(size - copied, buffer.size.toLong()).toInt())
        if (count <= 0) throw EOFException()
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
        copied += count
        val percent = (100 * copied / size).toInt()
        progress(percent)
    }
    return digest.digest()
}

internal fun sendBytes(input: InputStream, output: OutputStream, size: Long, progress: (Int) -> Unit) {
    val digest = copyPayload(input, output, size, progress)
    if (input.read() != -1) throw IOException("File changed")
    output.write(digest)
    output.flush()
}

internal fun receiveBytes(input: InputStream, output: OutputStream, size: Long, progress: (Int) -> Unit) {
    val digest = copyPayload(input, output, size, progress)
    val expected = ByteArray(32)
    DataInputStream(input).readFully(expected)
    if (!MessageDigest.isEqual(digest, expected)) throw IOException("File damaged")
    output.flush()
}

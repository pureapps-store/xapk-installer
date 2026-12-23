package app.pwhs.core.install

import com.android.apksig.util.DataSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import ru.solrudev.ackpine.compress.archivers.zip.ZipArchiveEntry
import ru.solrudev.ackpine.compress.archivers.zip.ZipFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile as PlatformZipFile

internal const val MIB = 1024L * 1024
internal const val MAX_DIRECTORY_BYTES = 16 * MIB
internal const val MAX_SIGNATURE_BYTES = 8 * MIB
private const val MAX_COMPRESSION_RATIO = 500
private const val ARCHIVE_TRANSFER_BUFFER = 256 * 1024
private const val CENTRAL_FILE_HEADER_BYTES = 46
private const val CENTRAL_FILE_HEADER_SIGNATURE = 0x02014b50
private const val LOCAL_FILE_HEADER_BYTES = 30
private const val LOCAL_FILE_HEADER_SIGNATURE = 0x04034b50
private const val END_RECORD_BYTES = 22
private const val END_RECORD_SIGNATURE = 0x06054b50
private const val APK_SIGNATURE_FOOTER_BYTES = 24
private val APK_SIGNATURE_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)

/** Opens a package with bounds applied before either ZIP or Android metadata parsing. */
internal class PackageArchive private constructor(
    private val archive: ZipFile,
    private val channel: FileChannel,
    val entries: List<ZipArchiveEntry>,
) : Closeable {

    /** Reads a stored APK's manifest before extraction. The extracted APK is still verified. */
    fun storedApkPreview(entry: ZipArchiveEntry, checkActive: () -> Unit): DevicePackagePreview? {
        val offset = entry.dataOffset
        if (entry.method != ZipEntry.STORED || offset < 0 || entry.size > channel.size() - offset) return null
        return readSeekableApkPreview(DataSources.asDataSource(channel, offset, entry.size), checkActive)
    }

    fun read(entry: ZipArchiveEntry, maxBytes: Int, checkActive: () -> Unit = {}): ByteArray {
        if (entry.size > maxBytes) reject(PackageProblem.TOO_LARGE)
        val output = ByteArrayOutputStream(entry.size.toInt())
        stream(entry, output, checkActive = checkActive)
        return output.toByteArray()
    }

    private fun openEntry(entry: ZipArchiveEntry): InputStream {
        if (entry.method != ZipEntry.DEFLATED) return archive.getInputStream(entry) ?: reject(PackageProblem.INVALID)
        val raw = archive.getRawInputStream(entry) ?: reject(PackageProblem.INVALID)
        // The default inflater reads compressed input in 512-byte chunks. Match the transfer buffer
        // so large, mostly incompressible APK payloads don't turn into thousands of tiny writes.
        val padded = SequenceInputStream(raw, ByteArrayInputStream(byteArrayOf(0)))
        return object : InflaterInputStream(padded, Inflater(true), ARCHIVE_TRANSFER_BUFFER) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    inf.end()
                }
            }
        }
    }

    /** The entry CRC is always checked. The SHA-256 of the extracted bytes is returned only when [hash] is set. */
    suspend fun extract(entry: ZipArchiveEntry, destination: File, hash: Boolean = true, checkActive: () -> Unit): ByteArray? {
        val digest = if (hash) MessageDigest.getInstance("SHA-256") else null
        destination.outputStream().use { output ->
            if (entry.size < 2 * MIB) {
                stream(entry, output, digest, checkActive)
            } else {
                extractLarge(entry, output, digest, checkActive)
            }
        }
        return digest?.digest()
    }

    // Keep a single ordered checksum worker alive for the entire APK. The reader and
    // writer share a block with it until both have finished, then recycle that block.
    private suspend fun extractLarge(
        entry: ZipArchiveEntry,
        output: OutputStream,
        digest: MessageDigest?,
        checkActive: () -> Unit,
    ) = coroutineScope {
        val crc = CRC32()
        val blockSize = if (entry.size >= 16 * MIB) 512 * 1024 else ARCHIVE_TRANSFER_BUFFER
        val available = Channel<ByteArray>(2)
        val pending = Channel<Pair<ByteArray, Int>>(2)
        repeat(2) { available.send(ByteArray(blockSize)) }
        val checksum = launch(Dispatchers.Default) {
            for ((buffer, count) in pending) {
                crc.update(buffer, 0, count)
                digest?.update(buffer, 0, count)
                available.send(buffer)
            }
        }
        var size = 0L
        openEntry(entry).use { input ->
            while (size < entry.size) {
                checkActive()
                val buffer = available.receive()
                val limit = minOf(buffer.size.toLong(), entry.size - size).toInt()
                var count = 0
                // Inflaters may return short reads. Batch them before scheduling or writing.
                while (count < limit) {
                    val read = input.read(buffer, count, limit - count)
                    if (read <= 0) reject(PackageProblem.INVALID)
                    count += read
                }
                pending.send(buffer to count)
                output.write(buffer, 0, count)
                size += count
            }
            if (input.read() != -1) reject(PackageProblem.INVALID)
        }
        pending.close()
        checksum.join()
        if (crc.value != entry.crc) reject(PackageProblem.INVALID)
    }

    fun copy(entry: ZipArchiveEntry, destination: File, checkActive: () -> Unit) {
        destination.outputStream().use { output -> stream(entry, output, checkActive = checkActive) }
    }

    private fun stream(
        entry: ZipArchiveEntry,
        output: OutputStream,
        digest: MessageDigest? = null,
        checkActive: () -> Unit = {},
    ) {
        val crc = CRC32()
        var size = 0L
        openEntry(entry).use { input ->
            val buffer = ByteArray(ARCHIVE_TRANSFER_BUFFER)
            while (true) {
                checkActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0 || count > entry.size - size) reject(PackageProblem.INVALID)
                size += count
                crc.update(buffer, 0, count)
                digest?.update(buffer, 0, count)
                output.write(buffer, 0, count)
            }
        }
        if (size != entry.size || crc.value != entry.crc) reject(PackageProblem.INVALID)
    }

    override fun close() = archive.close()

    companion object {
        /** List previews need only the APK manifest. Selected packages still go through [open]. */
        fun readApkPreviewManifest(file: File, maxEntries: Int, checkActive: () -> Unit): ByteArray? {
            val count = FileInputStream(file).use {
                readDirectoryCount(it.channel, maxEntries, checkActive, checkLocalHeaders = false)
            }
            checkActive()
            return PlatformZipFile(file).use { archive ->
                if (archive.size() != count) reject(PackageProblem.INVALID)
                var manifest: ZipEntry? = null
                for (entry in archive.entries()) {
                    checkActive()
                    if (entry.name.removeSuffix("/").equals(APK_MANIFEST, ignoreCase = true)) {
                        if (manifest != null || entry.name != APK_MANIFEST) reject(PackageProblem.INVALID)
                        manifest = entry
                    }
                }
                val entry = manifest ?: return null
                if (entry.size > MANIFEST_BYTES) reject(PackageProblem.TOO_LARGE)
                if (entry.size <= 0) reject(PackageProblem.INVALID)
                val bytes = ByteArray(entry.size.toInt())
                DataInputStream(archive.getInputStream(entry)).use { input ->
                    input.readFully(bytes)
                    if (input.read() != -1) reject(PackageProblem.INVALID)
                }
                checkActive()
                val checksum = CRC32().apply { update(bytes) }
                if (checksum.value != entry.crc) reject(PackageProblem.INVALID)
                bytes
            }
        }

        fun open(file: File, maxEntries: Int, checkActive: () -> Unit = {}): PackageArchive =
            inspectAt(InvalidPackageStage.ARCHIVE) { open(FileInputStream(file).channel, maxEntries, checkActive) }

        /** Takes ownership of the channel, including when archive validation fails. */
        fun open(input: FileChannel, maxEntries: Int, checkActive: () -> Unit): PackageArchive = inspectAt(InvalidPackageStage.ARCHIVE) {
            val count: Int
            val length: Long
            val archive = try {
                count = readDirectoryCount(input, maxEntries, checkActive)
                length = input.size()
                input.position(0)
                ZipFile.builder().setFileChannel(input).get()
            } catch (error: Exception) {
                input.close()
                throw error
            }
            try {
                val entries = ArrayList<ZipArchiveEntry>(count)
                val names = HashMap<String, String>(count)
                val caseVariants = HashSet<String>()
                val apkPayload = archive.getEntry(APK_MANIFEST)?.isDirectory == false
                val members = archive.entries
                while (members.hasMoreElements()) {
                    checkActive()
                    val entry = members.nextElement()
                    if (entries.size >= count || !isArchiveNameSafe(entry.name)) {
                        reject(PackageProblem.INVALID)
                    }
                    val key = Normalizer.normalize(entry.name.removeSuffix("/"), Normalizer.Form.NFC)
                        .lowercase(Locale.ROOT)
                    val firstName = names[key]
                    if (firstName == null) names[key] = entry.name
                    if (entry.isUnixSymlink || (firstName != null &&
                        (!apkPayload || !isDistinctPayloadCase(firstName, entry.name) || !caseVariants.add(entry.name)))
                    ) reject(PackageProblem.INVALID)
                    if (entry.rawFlag and ENCRYPTION_FLAGS != 0 ||
                        (entry.method != ZipEntry.STORED && entry.method != ZipEntry.DEFLATED)
                    ) reject(PackageProblem.UNSUPPORTED)
                    if (entry.size < 0 || entry.compressedSize < 0 || entry.crc < 0 ||
                        entry.compressedSize > length || (entry.isDirectory && entry.size != 0L) ||
                        (entry.method == ZipEntry.STORED && entry.size != entry.compressedSize)
                    ) reject(PackageProblem.INVALID)
                    // APK assets pass through intact. Apply the expansion guard only to APK
                    // members that PureApps can extract from an outer bundle.
                    if (!apkPayload && entry.name.endsWith(".apk", ignoreCase = true) &&
                        entry.size > 8 * MIB && entry.size > entry.compressedSize * MAX_COMPRESSION_RATIO
                    ) reject(PackageProblem.TOO_LARGE)
                    entries.add(entry)
                }
                if (entries.size != count) reject(PackageProblem.INVALID)
                PackageArchive(archive, input, entries)
            } catch (error: Exception) {
                archive.close()
                throw error
            }
        }

        // Length and entry count are screened in the fixed-size ZIP end record before the library
        // allocates a directory. Multidisk and ZIP64 are outside the supported, bounded format.
        private fun readDirectoryCount(
            input: FileChannel,
            maxEntries: Int,
            checkActive: () -> Unit,
            checkLocalHeaders: Boolean = true,
        ): Int {
            val length = input.size()
            if (length < END_RECORD_BYTES) reject(PackageProblem.INVALID)
            val tail = ByteArray(minOf(length, END_RECORD_BYTES + 65_535L).toInt())
            input.readFullyAt(ByteBuffer.wrap(tail), length - tail.size)
            val bytes = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
            val position = (tail.size - END_RECORD_BYTES downTo 0).firstOrNull { offset ->
                bytes.getInt(offset) == END_RECORD_SIGNATURE &&
                    offset + END_RECORD_BYTES + bytes.unsignedShort(offset + 20) == tail.size
            } ?: reject(PackageProblem.INVALID)
            val count = bytes.unsignedShort(position + 10)
            val directorySize = bytes.unsignedInt(position + 12)
            val directoryOffset = bytes.unsignedInt(position + 16)
            if (bytes.unsignedShort(position + 4) != 0 ||
                bytes.unsignedShort(position + 6) != 0 || count != bytes.unsignedShort(position + 8) ||
                count == 65_535 || directorySize == 0xFFFF_FFFFL || directoryOffset == 0xFFFF_FFFFL
            ) reject(PackageProblem.UNSUPPORTED)
            if (count > maxEntries || directorySize > MAX_DIRECTORY_BYTES) reject(PackageProblem.TOO_LARGE)
            val absoluteEnd = length - tail.size + position
            if (count == 0 || directorySize < count.toLong() * CENTRAL_FILE_HEADER_BYTES ||
                directoryOffset + directorySize != absoluteEnd
            ) {
                reject(PackageProblem.INVALID)
            }
            if (checkLocalHeaders) checkDirectoryRecords(input, directoryOffset, absoluteEnd, count, checkActive)
            checkSigningBlock(input, directoryOffset)
            return count
        }

        private fun checkDirectoryRecords(
            input: FileChannel,
            start: Long,
            end: Long,
            count: Int,
            checkActive: () -> Unit,
        ) {
            // Directory records are contiguous even when their local headers are far apart.
            val window = ByteBuffer.allocate(minOf(end - start, 64 * 1024L).toInt()).order(ByteOrder.LITTLE_ENDIAN)
            var windowStart = start
            window.limit(0)
            val localHeader = ByteArray(LOCAL_FILE_HEADER_BYTES)
            val localBytes = ByteBuffer.wrap(localHeader).order(ByteOrder.LITTLE_ENDIAN)
            val entryOffsets = HashSet<Long>(count)
            var localMetadata = 0L
            var position = start
            repeat(count) {
                checkActive()
                if (position > end - CENTRAL_FILE_HEADER_BYTES) reject(PackageProblem.INVALID)
                if (position + CENTRAL_FILE_HEADER_BYTES > windowStart + window.limit()) {
                    windowStart = position
                    window.clear()
                    window.limit(minOf(end - position, window.capacity().toLong()).toInt())
                    input.readFullyAt(window.slice(), position)
                }
                val offset = (position - windowStart).toInt()
                if (window.getInt(offset) != CENTRAL_FILE_HEADER_SIGNATURE) reject(PackageProblem.INVALID)
                val localOffset = window.unsignedInt(offset + 42)
                if (localOffset > start - localHeader.size || !entryOffsets.add(localOffset)) {
                    reject(PackageProblem.INVALID)
                }
                input.readFullyAt(localBytes, localOffset)
                if (localBytes.getInt(0) != LOCAL_FILE_HEADER_SIGNATURE) reject(PackageProblem.INVALID)
                val metadataSize = localBytes.unsignedShort(26) + localBytes.unsignedShort(28)
                localMetadata += metadataSize
                if (localMetadata > MAX_DIRECTORY_BYTES) reject(PackageProblem.TOO_LARGE)
                if (localOffset + localHeader.size + metadataSize + window.unsignedInt(offset + 20) > start) {
                    reject(PackageProblem.INVALID)
                }
                position += CENTRAL_FILE_HEADER_BYTES + window.unsignedShort(offset + 28) +
                    window.unsignedShort(offset + 30) + window.unsignedShort(offset + 32)
            }
            if (position != end) reject(PackageProblem.INVALID)
        }

        private fun checkSigningBlock(input: FileChannel, directoryOffset: Long) {
            if (directoryOffset < APK_SIGNATURE_FOOTER_BYTES) return
            val footer = ByteArray(APK_SIGNATURE_FOOTER_BYTES)
            input.readFullyAt(ByteBuffer.wrap(footer), directoryOffset - footer.size)
            if (!footer.copyOfRange(8, footer.size).contentEquals(APK_SIGNATURE_MAGIC)) return
            val size = ByteBuffer.wrap(footer).order(ByteOrder.LITTLE_ENDIAN).long
            if (size < footer.size || size > directoryOffset - 8) reject(PackageProblem.INVALID)
            if (size > MAX_SIGNATURE_BYTES) reject(PackageProblem.TOO_LARGE)
        }

        private fun FileChannel.readFullyAt(buffer: ByteBuffer, offset: Long) {
            buffer.clear()
            while (buffer.hasRemaining()) {
                if (read(buffer, offset + buffer.position()) <= 0) throw EOFException()
            }
        }

        private const val ENCRYPTION_FLAGS = 0x2041
    }
}

// These APK members are passed to Android intact. Resource references and AssetManager resolve
// their exact names. Outer archive members and APK control files keep strict alias checks.
private fun isDistinctPayloadCase(first: String, next: String): Boolean {
    if (first == next || first.endsWith('/') || next.endsWith('/')) return false
    val prefix = when {
        first.startsWith("res/") -> "res/"
        first.startsWith("assets/") -> "assets/"
        else -> return false
    }
    return next.startsWith(prefix) && first.all { it.code < 128 } && next.all { it.code < 128 }
}

internal fun isArchiveNameSafe(name: String): Boolean {
    if (name.isEmpty() || name.length > 1024 ||
        name.any { it.isISOControl() || it == '\uFFFD' || it == '\\' || it == ':' }
    ) return false
    return name.removeSuffix("/").split('/').all { it.isNotBlank() && it != "." && it != ".." }
}

private fun ByteBuffer.unsignedShort(offset: Int): Int = getShort(offset).toInt() and 0xFFFF

private fun ByteBuffer.unsignedInt(offset: Int): Long = getInt(offset).toLong() and 0xFFFF_FFFFL

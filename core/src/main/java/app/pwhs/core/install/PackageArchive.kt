package app.pwhs.core.install

import ru.solrudev.ackpine.compress.archivers.zip.ZipArchiveEntry
import ru.solrudev.ackpine.compress.archivers.zip.ZipFile
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry

internal const val MIB = 1024L * 1024
internal const val MAX_SOURCE_BYTES = 4 * 1024 * MIB - 1
internal const val MAX_EXPANDED_BYTES = 8 * 1024 * MIB
private const val MAX_DIRECTORY_BYTES = 16 * MIB
private const val MAX_SIGNATURE_BYTES = 8 * MIB
private const val MAX_COMPRESSION_RATIO = 500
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
    val entries: List<ZipArchiveEntry>,
) : Closeable {

    fun read(entry: ZipArchiveEntry, maxBytes: Int): ByteArray {
        if (entry.size > maxBytes) reject(PackageProblem.TOO_LARGE)
        val output = ByteArrayOutputStream(entry.size.toInt())
        stream(entry, output)
        return output.toByteArray()
    }

    fun openEntry(entry: ZipArchiveEntry): InputStream = archive.getInputStream(entry) ?: reject(PackageProblem.INVALID)

    fun extract(entry: ZipArchiveEntry, destination: File, checkActive: () -> Unit): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        destination.outputStream().use { output -> stream(entry, output, digest, checkActive) }
        return digest.digest()
    }

    private fun stream(
        entry: ZipArchiveEntry,
        output: OutputStream,
        digest: MessageDigest? = null,
        checkActive: () -> Unit = {},
    ) {
        val crc = CRC32()
        var size = 0L
        val stream = archive.getInputStream(entry) ?: reject(PackageProblem.INVALID)
        stream.use { input ->
            val buffer = ByteArray(64 * 1024)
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
        fun open(file: File, maxEntries: Int, checkActive: () -> Unit = {}): PackageArchive = inspectAt(InvalidPackageStage.ARCHIVE) {
            val count = readDirectoryCount(file, maxEntries, checkActive)
            val stream = file.inputStream()
            val archive = try {
                ZipFile.builder().setFileChannel(stream.channel).get()
            } catch (error: Exception) {
                stream.close()
                throw error
            }
            try {
                val entries = ArrayList<ZipArchiveEntry>(count)
                val names = HashMap<String, String>(count)
                val caseVariants = HashSet<String>()
                val apkPayload = archive.getEntry(APK_MANIFEST)?.isDirectory == false
                val length = file.length()
                var expanded = 0L
                val members = archive.entries
                while (members.hasMoreElements()) {
                    checkActive()
                    val entry = members.nextElement()
                    if (entries.size >= count || !isArchiveNameSafe(entry.name)) {
                        reject(PackageProblem.INVALID)
                    }
                    val key = Normalizer.normalize(entry.name.removeSuffix("/"), Normalizer.Form.NFC)
                        .lowercase(Locale.ROOT)
                    val firstName = names.putIfAbsent(key, entry.name)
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
                    if (entry.size > MAX_EXPANDED_BYTES - expanded ||
                        (entry.size > 8 * MIB && entry.size > entry.compressedSize * MAX_COMPRESSION_RATIO)
                    ) reject(PackageProblem.TOO_LARGE)
                    expanded += entry.size
                    entries.add(entry)
                }
                if (entries.size != count) reject(PackageProblem.INVALID)
                PackageArchive(archive, entries)
            } catch (error: Exception) {
                archive.close()
                throw error
            }
        }

        // Length and entry count are screened in the fixed-size ZIP end record before the library
        // allocates a directory. Multidisk and ZIP64 are outside the supported, bounded format.
        private fun readDirectoryCount(
            file: File,
            maxEntries: Int,
            checkActive: () -> Unit,
        ): Int = RandomAccessFile(file, "r").use { input ->
            val length = input.length()
            if (length < END_RECORD_BYTES) reject(PackageProblem.INVALID)
            if (length > MAX_SOURCE_BYTES) reject(PackageProblem.TOO_LARGE)
            val tail = ByteArray(minOf(length, END_RECORD_BYTES + 65_535L).toInt())
            input.seek(length - tail.size)
            input.readFully(tail)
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
            checkDirectoryRecords(input, directoryOffset, absoluteEnd, count, checkActive)
            checkSigningBlock(input, directoryOffset)
            count
        }

        private fun checkDirectoryRecords(
            input: RandomAccessFile,
            start: Long,
            end: Long,
            count: Int,
            checkActive: () -> Unit,
        ) {
            val header = ByteArray(CENTRAL_FILE_HEADER_BYTES)
            val bytes = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val localHeader = ByteArray(LOCAL_FILE_HEADER_BYTES)
            val localBytes = ByteBuffer.wrap(localHeader).order(ByteOrder.LITTLE_ENDIAN)
            val entryOffsets = HashSet<Long>(count)
            var localMetadata = 0L
            var position = start
            repeat(count) {
                checkActive()
                if (position > end - header.size) reject(PackageProblem.INVALID)
                input.seek(position)
                input.readFully(header)
                if (bytes.getInt(0) != CENTRAL_FILE_HEADER_SIGNATURE) reject(PackageProblem.INVALID)
                val localOffset = bytes.unsignedInt(42)
                if (localOffset > start - localHeader.size || !entryOffsets.add(localOffset)) {
                    reject(PackageProblem.INVALID)
                }
                input.seek(localOffset)
                input.readFully(localHeader)
                if (localBytes.getInt(0) != LOCAL_FILE_HEADER_SIGNATURE) reject(PackageProblem.INVALID)
                val metadataSize = localBytes.unsignedShort(26) + localBytes.unsignedShort(28)
                localMetadata += metadataSize
                if (localMetadata > MAX_DIRECTORY_BYTES) reject(PackageProblem.TOO_LARGE)
                if (localOffset + localHeader.size + metadataSize + bytes.unsignedInt(20) > start) {
                    reject(PackageProblem.INVALID)
                }
                position += header.size + bytes.unsignedShort(28) + bytes.unsignedShort(30) + bytes.unsignedShort(32)
            }
            if (position != end) reject(PackageProblem.INVALID)
        }

        private fun checkSigningBlock(input: RandomAccessFile, directoryOffset: Long) {
            if (directoryOffset < APK_SIGNATURE_FOOTER_BYTES) return
            val footer = ByteArray(APK_SIGNATURE_FOOTER_BYTES)
            input.seek(directoryOffset - footer.size)
            input.readFully(footer)
            if (!footer.copyOfRange(8, footer.size).contentEquals(APK_SIGNATURE_MAGIC)) return
            val size = ByteBuffer.wrap(footer).order(ByteOrder.LITTLE_ENDIAN).long
            if (size < footer.size || size > directoryOffset - 8) reject(PackageProblem.INVALID)
            if (size > MAX_SIGNATURE_BYTES) reject(PackageProblem.TOO_LARGE)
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

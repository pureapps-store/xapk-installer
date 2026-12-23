package app.pwhs.core.install

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.random.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackageArchiveTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun acceptsAndReadsBoundedEntries() {
        val archive = zip("base.apk" to byteArrayOf(1), "manifest.json" to byteArrayOf(2))
        PackageArchive.open(archive, maxEntries = 2).use {
            assertEquals(listOf("base.apk", "manifest.json"), it.entries.map { entry -> entry.name })
            assertArrayEquals(byteArrayOf(2), it.read(it.entries.last(), maxBytes = 1))
        }
    }

    @Test fun enforcesEntryAndMetadataLimits() {
        val archive = zip("base.apk" to byteArrayOf(1), "manifest.json" to byteArrayOf(2, 3))
        val entries = assertThrows(PackageInspectionException::class.java) {
            PackageArchive.open(archive, maxEntries = 1).close()
        }
        assertEquals(PackageProblem.TOO_LARGE, entries.problem)
        PackageArchive.open(archive, maxEntries = 2).use {
            val metadata = assertThrows(PackageInspectionException::class.java) {
                it.read(it.entries.last(), maxBytes = 1)
            }
            assertEquals(PackageProblem.TOO_LARGE, metadata.problem)
        }
    }

    @Test fun acceptsAnArchiveBeyondTheFormerFourGibibyteLimit() {
        val archive = zip(APK_MANIFEST to byteArrayOf(5))
        val original = archive.readBytes()
        val directoryOffset = ByteBuffer.wrap(original).order(ByteOrder.LITTLE_ENDIAN)
        val footerOffset = original.size - 6
        val oldStart = directoryOffset.getInt(footerOffset)
        val newStart = 0xFFFF_FFF0L
        directoryOffset.putInt(footerOffset, newStart.toInt())
        // Relocate the directory with a sparse gap while keeping all ZIP offsets valid.
        RandomAccessFile(archive, "rw").use {
            it.seek(newStart)
            it.write(original, oldStart, original.size - oldStart)
        }
        assertTrue(archive.length() >= 4L * 1024 * MIB)
        PackageArchive.open(archive, maxEntries = 1).use {
            assertArrayEquals(byteArrayOf(5), it.read(it.entries.single(), maxBytes = 1))
        }
    }

    @Test fun acceptsHighlyCompressedApkAssetsAndKeepsBundleExtractionBounded() {
        val compressed = ByteArray(9 * 1024 * 1024)
        val apk = zip(APK_MANIFEST to byteArrayOf(5), "assets/padding" to compressed)
        PackageArchive.open(apk, maxEntries = 2).use {
            assertEquals(compressed.size.toLong(), it.entries.last().size)
        }

        val bundle = zip("base.apk" to compressed)
        val failure = assertThrows(PackageInspectionException::class.java) {
            PackageArchive.open(bundle, maxEntries = 1).close()
        }
        assertEquals(PackageProblem.TOO_LARGE, failure.problem)
    }

    @Test fun readsDirectoryAcrossMultipleBufferBoundaries() {
        val archive = temp.newFile()
        ZipOutputStream(archive.outputStream()).use { output ->
            repeat(4200) { index ->
                output.putNextEntry(ZipEntry("assets/folder/file-$index"))
                output.closeEntry()
            }
        }
        PackageArchive.open(archive, maxEntries = 4200).use {
            assertEquals(4200, it.entries.size)
            assertEquals("assets/folder/file-4199", it.entries.last().name)
        }
    }

    @Test fun extractsDeflatedPayloadsAndStillRejectsAnIncorrectCrc() {
        val payload = Random(1).nextBytes(3 * 1024 * 1024 + 317)
        val archive = zip("base.apk" to payload)
        val destination = temp.newFile()
        PackageArchive.open(archive, maxEntries = 1).use {
            val digest = runBlocking { it.extract(it.entries.single(), destination) {} }
            assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(payload), digest)
            assertArrayEquals(payload, destination.readBytes())
            // Android 8.1 and later identify the staged copy by its stamp and skip this digest.
            val unhashed = temp.newFile()
            assertNull(runBlocking { it.extract(it.entries.single(), unhashed, hash = false) {} })
            assertArrayEquals(payload, unhashed.readBytes())
        }

        val bytes = archive.readBytes()
        val zipFields = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val crcOffset = zipFields.getInt(bytes.size - 6) + 16
        zipFields.putInt(crcOffset, zipFields.getInt(crcOffset) xor 1)
        val invalid = temp.newFile().apply { writeBytes(bytes) }
        PackageArchive.open(invalid, maxEntries = 1).use {
            for (hash in listOf(true, false)) {
                val failure = assertThrows(PackageInspectionException::class.java) {
                    runBlocking { it.extract(it.entries.single(), destination, hash) {} }
                }
                assertEquals(PackageProblem.INVALID, failure.problem)
            }
        }
    }

    @Test fun largeExtractionRejectsBothShortAndExcessOutput() {
        val payload = Random(42).nextBytes(3 * 1024 * 1024)
        val source = zip("base.apk" to payload).readBytes()
        val fields = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
        val sizeOffset = fields.getInt(source.size - 6) + 24
        for (delta in listOf(-1, 1)) {
            fields.putInt(sizeOffset, payload.size + delta)
            PackageArchive.open(temp.newFile().apply { writeBytes(source) }, 1).use { archive ->
                val target = temp.newFile()
                val error = assertThrows(PackageInspectionException::class.java) {
                    runBlocking { archive.extract(archive.entries.single(), target) {} }
                }
                assertEquals(PackageProblem.INVALID, error.problem)
                assertTrue(target.length() <= payload.size + delta)
            }
        }
    }

    @Test fun rejectsAmbiguousCaseAndTruncatedArchives() {
        val ambiguous = zip("base.apk" to byteArrayOf(1), "Base.apk" to byteArrayOf(2))
        val duplicate = assertThrows(PackageInspectionException::class.java) {
            PackageArchive.open(ambiguous, maxEntries = 2).close()
        }
        assertEquals(PackageProblem.INVALID, duplicate.problem)

        val original = zip("base.apk" to byteArrayOf(1))
        val truncated = temp.newFile().apply { writeBytes(original.readBytes().dropLast(5).toByteArray()) }
        val missingFooter = assertThrows(PackageInspectionException::class.java) {
            PackageArchive.open(truncated, maxEntries = 2).close()
        }
        assertEquals(PackageProblem.INVALID, missingFooter.problem)
    }

    @Test fun acceptsCaseSensitivePathsInOpaqueApkResourcesAndAssets() {
        val archive = zip(
            "res/aB.xml" to byteArrayOf(1), "res/Ab.xml" to byteArrayOf(2),
            "assets/Game/logo" to byteArrayOf(3), "assets/game/logo" to byteArrayOf(4),
            APK_MANIFEST to byteArrayOf(5),
        )
        PackageArchive.open(archive, maxEntries = 5).use { apk ->
            apk.entries.forEachIndexed { index, entry ->
                assertArrayEquals(byteArrayOf((index + 1).toByte()), apk.read(entry, maxBytes = 1))
            }
        }
    }

    @Test fun retainsCaseAndNormalizationChecksAtContainerAndMetadataBoundaries() {
        val rejected = listOf(
            listOf("assets/A", "assets/a", "base.apk"),
            listOf("res/A.xml", "res/a.xml", "androidmanifest.xml"),
            listOf(APK_MANIFEST, "androidmanifest.xml"),
            listOf(APK_MANIFEST, "META-INF/CERT.RSA", "META-INF/cert.rsa"),
            listOf(APK_MANIFEST, "res/a.xml", "RES/A.xml"),
            listOf(APK_MANIFEST, "assets/café", "assets/cafe\u0301"),
            listOf(APK_MANIFEST, "assets/a", "assets/A/"),
        )
        for (names in rejected) {
            val archive = zip(*names.map { it to byteArrayOf() }.toTypedArray())
            val invalid = assertThrows(PackageInspectionException::class.java) {
                PackageArchive.open(archive, maxEntries = names.size).close()
            }
            assertEquals(names.joinToString(), PackageProblem.INVALID, invalid.problem)
        }
    }

    @Test fun acceptsOnlyUnambiguousRelativeNames() {
        assertTrue(isArchiveNameSafe("Android/obb/com.example.fixture/main.1.com.example.fixture.obb"))
        assertTrue(isArchiveNameSafe("splits/"))
        for (name in listOf("", "/base.apk", "./base.apk", "../base.apk", "a//b", "a\\b", "C:base.apk")) {
            assertFalse(name, isArchiveNameSafe(name))
        }
    }

    @Test fun rejectsDamagedLocalHeader() {
        val original = zip("base.apk" to byteArrayOf(1)).readBytes()
        val damaged = temp.newFile().apply { writeBytes(original.also { it[0] = 0 }) }
        val invalid = assertThrows(PackageInspectionException::class.java) {
            PackageArchive.open(damaged, maxEntries = 2).close()
        }
        assertEquals(PackageProblem.INVALID, invalid.problem)
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): File {
        val file = temp.newFile()
        ZipOutputStream(file.outputStream()).use { output ->
            for ((name, bytes) in entries) {
                output.putNextEntry(ZipEntry(name))
                output.write(bytes)
                output.closeEntry()
            }
        }
        return file
    }
}

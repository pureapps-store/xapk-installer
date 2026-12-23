package app.pwhs.universalinstaller.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DevicePackageFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun modifiedTimesMatchAcrossSecondAndMillisecondSources() {
        // Android 16 lists a file as 1798026294000 through NIO and reports 1798026294388 through File.
        assertTrue(sameModifiedTime(1_798_026_294_000, 1_798_026_294_388))
        assertTrue(sameModifiedTime(null, null))
        assertFalse(sameModifiedTime(1_798_026_294_000, 1_798_026_295_000))
        assertFalse(sameModifiedTime(1_798_026_294_000, null))
    }

    @Test
    fun mediaRelativeDirectoryRequiresExplicitValidMetadata() {
        val root = folder.newFolder("primary").canonicalFile
        assertEquals(File(root, "Download/Browser/Example.xapk"),
            sharedPackageFileFromMetadata(root, "Download/Browser/", "Example.xapk"))
        assertNull(sharedPackageFileFromMetadata(root, null, "Example.apk"))
        assertNull(sharedPackageFileFromMetadata(root, "../Download", "Example.apk"))
        assertNull(sharedPackageFileFromMetadata(root, "/Download", "Example.apk"))
        assertNull(sharedPackageFileFromMetadata(root, "Download", "../Example.apk"))
    }

    @Test
    fun mediaLocationUsesExactSharedPathNotANameMatch() {
        val root = folder.newFolder("primary").canonicalFile
        val expected = File(root, "Download/Browser/Example.apk")
        val duplicate = File(root, "WhatsApp/Example.apk")
        listOf(expected, duplicate).forEach { it.parentFile!!.mkdirs(); it.writeText("apk") }

        assertEquals(expected, sharedPackageFile(expected.path, listOf(root)))
        assertEquals(duplicate, sharedPackageFile(duplicate.path, listOf(root)))
        assertNull(sharedPackageFile(File(root, "Download/../WhatsApp/Example.apk").path, listOf(root)))
        assertNull(sharedPackageFile(File(root, "Android/data/private/Example.apk").path, listOf(root)))
        assertNull(sharedPackageFile("Example.apk", listOf(root)))
        assertNull(sharedPackageFile(File(root, "Download/other.txt").path, listOf(root)))
    }

    @Test
    fun findsSupportedPackagesAcrossVolumesAndSubdirectories() {
        val primary = folder.newFolder("primary")
        val secondary = folder.newFolder("secondary")
        val apk = File(primary, "Download/nested/Example.APK").apply { parentFile!!.mkdirs(); writeText("apk") }
        val xapk = File(secondary, "Example.XaPk").apply { writeText("xapk") }
        val apkm = File(primary, "Example.ApKm").apply { writeText("apkm") }
        val apkPlus = File(primary, "Download/nested/Example.APK+").apply { writeText("apk+") }
        val apks = File(secondary, "Example.ApKs").apply { writeText("apks") }
        File(primary, "ignore.apk.zip").writeText("zip")
        File(primary, "ignore.apk+.zip").writeText("zip")
        File(primary, "directory.xapk").mkdir()
        File(primary, "Android/data/private.apk").apply { parentFile!!.mkdirs(); writeText("private") }
        File(primary, "Android/obb/private.xapk").apply { parentFile!!.mkdirs(); writeText("private") }

        assertEquals(setOf(apk, xapk, apkm, apkPlus, apks).map(File::getCanonicalFile).toSet(),
            scanDevicePackages(listOf(primary, secondary)).toSet())
    }

    @Test
    fun visitsDownloadsBeforeOtherTopLevelDirectories() {
        val root = folder.newFolder("primary")
        val download = File(root, "Download/First.apk").apply { parentFile!!.mkdirs(); writeText("apk") }
        val archive = File(root, "Archives/Later.xapk").apply { parentFile!!.mkdirs(); writeText("xapk") }

        assertEquals(listOf(download.canonicalFile, archive.canonicalFile), scanDevicePackages(listOf(root)).toList())
    }

    @Test
    fun readsFileSizeAndModifiedDateWithTheLegacyFileApi() {
        val file = folder.newFile("Example.apk").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            check(setLastModified(1_700_000_000_000L))
        }

        val metadata = DevicePackageFiles.readFileMetadata(file)
        assertEquals(3L, metadata.sizeBytes)
        assertEquals(file.lastModified(), metadata.modifiedAtMillis)
        assertNull(metadata.createdAtMillis)
    }

    @Test
    fun firstScanBatchDoesNotWaitForTheRestOfStorage() {
        val first = File("First.apk")
        val remaining = List(33) { File("Package-$it.xapk") }
        var continued = false
        val packages = sequence {
            yield(first)
            continued = true
            yieldAll(remaining)
        }
        val batches = firstDeviceScanBatches(packages).iterator()

        assertEquals(listOf(first), batches.next())
        assertFalse(continued)
        assertEquals(listOf(remaining.take(32), remaining.drop(32)), batches.asSequence().toList())
    }
}

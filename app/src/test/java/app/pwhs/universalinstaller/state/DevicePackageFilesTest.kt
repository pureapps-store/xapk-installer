package app.pwhs.universalinstaller.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DevicePackageFilesTest {
    @get:Rule val folder = TemporaryFolder()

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

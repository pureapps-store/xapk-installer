package app.pwhs.universalinstaller.state

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DevicePackageFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun findsOnlyApksAndXapksAcrossVolumesAndSubdirectories() {
        val primary = folder.newFolder("primary")
        val secondary = folder.newFolder("secondary")
        val apk = File(primary, "Download/nested/Example.APK").apply { parentFile!!.mkdirs(); writeText("apk") }
        val xapk = File(secondary, "Example.XaPk").apply { writeText("xapk") }
        File(primary, "ignore.apk.zip").writeText("zip")
        File(primary, "directory.xapk").mkdir()
        File(primary, "Android/data/private.apk").apply { parentFile!!.mkdirs(); writeText("private") }
        File(primary, "Android/obb/private.xapk").apply { parentFile!!.mkdirs(); writeText("private") }

        assertEquals(setOf(apk.canonicalFile, xapk.canonicalFile), scanDevicePackages(listOf(primary, secondary)).toSet())
    }
}

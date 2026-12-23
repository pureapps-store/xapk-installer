package app.pwhs.core.install

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class BundleExtractionTest {
    @Test fun largeMemberRoundTrip() {
        val mib = InstrumentationRegistry.getArguments().getString("bundleMiB")?.toInt() ?: 4
        val dir = InstrumentationRegistry.getInstrumentation().context.cacheDir
        val source = File.createTempFile("sample", ".apkm", dir)
        val staged = File.createTempFile("part", ".apk", dir)
        try {
            val block = Random(42).nextBytes(1024 * 1024)
            val crc = CRC32()
            val digest = MessageDigest.getInstance("SHA-256")
            repeat(mib) { crc.update(block); digest.update(block) }
            val expected = digest.digest()
            for (method in listOf(ZipEntry.STORED, ZipEntry.DEFLATED)) {
                ZipOutputStream(source.outputStream().buffered(256 * 1024)).use { zip ->
                    zip.setLevel(1)
                    val entry = ZipEntry("base.apk")
                    entry.method = method
                    entry.size = mib * MIB
                    entry.crc = crc.value
                    zip.putNextEntry(entry)
                    repeat(mib) { zip.write(block) }
                }
                // Android 8.1 and later stage without the digest. Time both so the difference stays visible.
                for (hash in listOf(true, false)) PackageArchive.open(source, 1).use { zip ->
                    val start = SystemClock.elapsedRealtime()
                    val actual = runBlocking { zip.extract(zip.entries.single(), staged, hash) {} }
                    Log.i("BundleTiming", "method=$method hash=$hash MiB=$mib elapsedMs=${SystemClock.elapsedRealtime() - start}")
                    assertEquals(mib * MIB, staged.length())
                    if (hash) assertArrayEquals(expected, actual) else assertNull(actual)
                }
            }
        } finally {
            source.delete()
            staged.delete()
        }
    }
}

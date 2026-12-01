package app.pwhs.core.install

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LegacySessionRecoveryTest {
    @Test
    fun historicalFailureIsReadableWithoutDecodingItsIncompatibleSerializedPayload() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().context
        val directory = File(context.cacheDir, "ackpine-legacy-" + System.nanoTime())
        directory.mkdir()
        val file = File(directory, "ackpine.sessiondb")
        try {
            // Android packages .gz assets under their decompressed filename.
            context.assets.open("ackpine-0.25.4-failed.sqlite").use { input ->
                file.outputStream().use(input::copyTo)
            }
            // Sanitized API 24 fixture contains a real failed session from an earlier minified QA build.
            assertTrue(onlyTerminalAckpineSessions(file))
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.enableWriteAheadLogging()
                for (state in listOf("PENDING", "ACTIVE", "AWAITING", "COMMITTED", "UNRECOGNIZED")) {
                    db.execSQL("UPDATE sessions SET state = ?", arrayOf(state))
                    assertFalse("An unresolved or new state must block recovery: $state", onlyTerminalAckpineSessions(file))
                }
                db.execSQL("DELETE FROM sessions")
                assertFalse(onlyTerminalAckpineSessions(file))
                db.execSQL("DROP TABLE sessions")
                assertFalse(onlyTerminalAckpineSessions(file))
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}

package app.pwhs.core.install

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.random.Random

class CompatibleBase64Test {
    @Test fun agreesWithJavaBasicBase64() {
        for (size in listOf(0, 1, 2, 3, 16, 20, 32, 64, 128)) {
            val bytes = Random(size).nextBytes(size)
            val encoded = java.util.Base64.getEncoder().encodeToString(bytes)
            assertEquals(encoded, CompatibleBase64.getEncoder().encodeToString(bytes))
            assertArrayEquals(bytes, CompatibleBase64.getDecoder().decode(encoded))
            assertArrayEquals(bytes, CompatibleBase64.getDecoder().decode(encoded.trimEnd('=')))
        }
    }

    @Test fun rejectsMalformedDigestEncoding() {
        for (value in listOf("!", "A", "AA=", "AA==A", "AA== ", "AA\n==")) {
            assertThrows(IllegalArgumentException::class.java) { CompatibleBase64.getDecoder().decode(value) }
        }
    }
}

package app.pwhs.universalinstaller.transfer

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class TransferProtocolTest {
    @Test fun rejectsUnsafeOrUnsupportedOffers() {
        for (name in listOf("../a.apk", "a\\b.apk", ".apk", "foo.exe", "a\u202eb.apk", "a\n.apk", "a".repeat(256)+".apk")) {
            assertFalse(name, validOffer(name, 99))
        }
        assertFalse(validOffer("a.apk", 0))
        assertFalse(validOffer("a.apk", Long.MAX_VALUE))
        assertTrue(validOffer("Photo notes.XAPK", 512))
        assertTrue(validOffer("Note.apk+", 521))
    }

    @Test fun streamsExactlyTheDeclaredBytesAndDetectsDamage() {
        val content = ByteArray(385141) { it.toByte() }
        val wire = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        sendBytes(content.inputStream(), wire, content.size.toLong(), progress::add)
        assertEquals(100, progress.last())
        val output = ByteArrayOutputStream()
        receiveBytes(wire.toByteArray().inputStream(), output, content.size.toLong()) {}
        assertArrayEquals(content, output.toByteArray())
        for (bad in listOf(wire.toByteArray().apply { this[5] = 27 }, content)) {
            assertThrows(IOException::class.java) {
                receiveBytes(bad.inputStream(), ByteArrayOutputStream(), content.size.toLong()) {}
            }
        }
        assertThrows(IOException::class.java) { sendBytes(content.inputStream(), wire, 4) {} }
    }

    @Test fun declinedOfferDoesNotReadSource() {
        val output = ByteArrayOutputStream()
        val accepted = sendOffer(DataInputStream(byteArrayOf(0).inputStream()), DataOutputStream(output),
            "Phone", "Notes.apk", 12, { error("opened source before acceptance") }) {}
        assertFalse(accepted)
        assertEquals("Notes.apk", readOffer(DataInputStream(output.toByteArray().inputStream())).name)
    }

    @Test fun manualAddressOnlyAllowsLocalNumericAddresses() {
        assertNull(localAddress("example.org"))
        assertNull(localAddress("8.8.8.8"))
        assertNull(localAddress("192.168.1.300"))
        assertEquals("192.168.1.5", localAddress("192.168.1.5")?.hostAddress)
    }
}

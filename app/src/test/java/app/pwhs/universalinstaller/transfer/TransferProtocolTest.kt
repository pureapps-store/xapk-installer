package app.pwhs.universalinstaller.transfer

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class TransferProtocolTest {
    @Test fun legacyDiscoveryRetainsTheFullPinAndRejectsConflicts() {
        val pin = "0123456789abcdef".repeat(4)
        for (name in listOf("Sony TV", "Android SDK built for arm64", "📺".repeat(22))) {
            val label = discoveryLabel(name, pin)
            assertTrue(label.toByteArray().size <= 63)
            assertEquals(pin, discoveryPin(label, null))
            assertEquals(pin, discoveryPin(label, pin))
            assertNull(discoveryPin(label, "b".repeat(64)))
            assertNull(discoveryPin(label.dropLast(1), null))
        }
        assertEquals(pin, discoveryPin("Older TV", pin))
        assertNull(discoveryPin("Older TV", null))
        assertNull(discoveryPin("Device~pa~invalid", null))
    }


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

    @Test fun discoverySelectsSingleTvAndRequiresExplicitChoiceForMultipleTvs() {
        val first = TvPeer("Living room", java.net.InetAddress.getByName("192.168.1.20"), "a".repeat(64))
        val second = TvPeer("Bedroom", java.net.InetAddress.getByName("192.168.1.21"), "b".repeat(64))
        val empty = TransferState(TransferPhase.Ready)
        assertNull(empty.peer)
        val single = empty.withAvailablePeers(listOf(first))
        assertEquals(first, single.peer)
        val multiple = single.withAvailablePeers(listOf(first, second))
        assertNull(multiple.peer)
        val chosen = multiple.copy(selectedPeer = second)
        assertEquals(second, chosen.withAvailablePeers(listOf(second, first)).peer)
        assertEquals(first, chosen.withAvailablePeers(listOf(first)).peer)
        assertNull(chosen.withAvailablePeers(emptyList()).peer)
        val connecting = single.copy(phase = TransferPhase.Connecting, selectedPeer = first)
        assertEquals(first, connecting.withAvailablePeers(listOf(second)).peer)
    }

    @Test fun manualAddressOnlyAllowsLocalNumericAddresses() {
        assertNull(localAddress("example.org"))
        assertNull(localAddress("8.8.8.8"))
        assertNull(localAddress("192.168.1.300"))
        assertEquals("192.168.1.5", localAddress("192.168.1.5")?.hostAddress)
    }
}

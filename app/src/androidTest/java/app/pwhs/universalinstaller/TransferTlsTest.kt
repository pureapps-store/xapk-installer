package app.pwhs.universalinstaller

import app.pwhs.universalinstaller.transfer.receiverTls
import app.pwhs.universalinstaller.transfer.senderTls
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Assert.assertTrue
import androidx.test.platform.app.InstrumentationRegistry
import app.pwhs.universalinstaller.transfer.LocalDiscovery
import java.util.concurrent.CountDownLatch

class TransferTlsTest {
    @Test fun sameNetworkServiceAdvertisesAndResolvesTheTvFingerprint() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ack = CountDownLatch(1)
        val found = CountDownLatch(1)
        val pin = receiverTls().second
        LocalDiscovery(context).use { tv ->
            LocalDiscovery(context).use { phone ->
                phone.discover({ _, peer -> if (peer?.pin == pin) found.countDown() }, {})
                tv.advertise(pin) { if (it) ack.countDown() }
                assertTrue("TV registration", ack.await(10, TimeUnit.SECONDS))
                assertTrue("Resolve advertised Android service", found.await(12, TimeUnit.SECONDS))
            }
        }
    }

    @Test fun androidKeystoreCanCompletePinnedHandshake() {
        val (context, pin) = receiverTls()
        val address = InetAddress.getLoopbackAddress()
        val worker = Executors.newSingleThreadExecutor()
        try {
            context.serverSocketFactory.createServerSocket(0, 1, address).use { server ->
                server.soTimeout = 6000
                val task = worker.submit<Int> {
                    server.accept().use { socket ->
                        socket.soTimeout = 6000
                        socket.inputStream.read()
                    }
                }
                (senderTls(pin).socketFactory.createSocket(address, server.localPort) as SSLSocket).use { socket ->
                    socket.soTimeout = 6000
                    socket.startHandshake()
                    socket.outputStream.write(42)
                    socket.outputStream.flush()
                    assertEquals(42, task.get(7, TimeUnit.SECONDS))
                }
            }
        } finally {
            worker.shutdownNow()
        }
    }
}

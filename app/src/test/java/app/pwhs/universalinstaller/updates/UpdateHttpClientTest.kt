package app.pwhs.universalinstaller.updates

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue

class UpdateHttpClientTest {
    @Test fun uncheckedNetworkFailureIsReportedAsUnavailableInsteadOfEscaping() = runBlocking {
        var disconnected = false
        val blocked = object : HttpURLConnection(URL("https://updates.invalid/latest.json")) {
            override fun connect() = Unit
            override fun usingProxy() = false
            override fun disconnect() { disconnected = true }
            override fun getResponseCode(): Int = throw SecurityException("Permission denied (missing INTERNET permission?)")
        }
        val failure = runCatching { UpdateHttpClient { blocked }.fetch(null) }.exceptionOrNull()
        assertTrue("Expected an IOException, was $failure", failure is IOException)
        assertTrue(disconnected)
    }

    @Test fun conditionalGetSendsNoDeviceOrInstalledVersionAndRefusesRedirects() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = LinkedBlockingQueue<List<String?>>()
        server.createContext("/latest.json") { request ->
            request.use {
                val etag = it.requestHeaders.getFirst("If-None-Match")
                requests += listOf(it.requestMethod, it.requestURI.toString(), it.requestHeaders.getFirst("Accept"), etag)
                when (etag) {
                    null -> {
                        val response = "{}".toByteArray()
                        it.responseHeaders.set("ETag", "W/\"v1\"")
                        it.sendResponseHeaders(200, response.size.toLong())
                        it.responseBody.write(response)
                    }
                    "W/\"v1\"" -> {
                        it.responseHeaders.set("ETag", "\"v1\"")
                        it.sendResponseHeaders(304, -1)
                    }
                    "\"wrong\"" -> {
                        it.responseHeaders.set("ETag", "\"v1\"")
                        it.sendResponseHeaders(304, -1)
                    }
                    else -> {
                        it.responseHeaders.set("Location", "/other")
                        it.sendResponseHeaders(302, -1)
                    }
                }
            }
        }
        server.createContext("/other") {
            requests += listOf("redirected")
            it.close()
        }
        server.start()
        try {
            val client = UpdateHttpClient {
                URL("http://127.0.0.1:${server.address.port}/latest.json").openConnection(Proxy.NO_PROXY) as HttpURLConnection
            }
            assertEquals(FeedResponse.Manifest("{}", "W/\"v1\""), client.fetch(null))
            assertEquals(FeedResponse.NotModified, client.fetch("W/\"v1\""))
            assertEquals(FeedResponse.Invalid, client.fetch("\"wrong\""))
            assertEquals(FeedResponse.Invalid, client.fetch("\"redirect\""))
            for (tag in listOf(null, "W/\"v1\"", "\"wrong\"", "\"redirect\"")) {
                assertEquals(listOf("GET", "/latest.json", "application/json", tag), requests.poll())
            }
            assertNull(requests.poll())
        } finally {
            server.stop(0)
        }
    }
}

package app.pwhs.universalinstaller.analytics

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class ProductAnalyticsTest {
    private val fakeUrl = URL("https://analytics.invalid/api/event")
    private val agent = "Mozilla/5.0 (Linux; Android 16; Mobile) PureAppsInstaller/1.0"

    private class Preferences(enabled: Boolean = false, opened: Boolean = false) {
        var state = AnalyticsParticipation("test:installer-test".takeIf { enabled }, opened = opened)
    }

    private fun sender(
        site: String = "installer-test",
        prefs: Preferences = Preferences(),
        open: () -> HttpURLConnection,
    ) = ProductAnalytics(
        site, "1.2.3-qa", agent, "test:$site", prefs.state,
        persist = { prefs.state = it },
        openConnection = open,
    )

    private open inner class Capture(private val bodies: LinkedBlockingQueue<JsonObject>) : HttpURLConnection(fakeUrl) {
        private val buffer = ByteArrayOutputStream()
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getOutputStream(): OutputStream = buffer
        override fun getResponseCode(): Int {
            assertFalse(instanceFollowRedirects)
            bodies.add(Json.parseToJsonElement(buffer.toString("UTF-8")).jsonObject)
            return 202
        }
    }

    private fun LinkedBlockingQueue<JsonObject>.next(): JsonObject =
        checkNotNull(poll(5, TimeUnit.SECONDS)) { "Event not delivered" }

    private fun JsonObject.prop(key: String) = getValue("props").jsonObject.getValue(key).jsonPrimitive.content

    @Test fun decliningTheLaunchPromptKeepsAnalyticsOffAcrossRestarts() {
        val prefs = Preferences()
        val app = sender(prefs = prefs) { error("Declining must not send analytics") }
        assertTrue(app.shouldPromptOnLaunch.value)
        assertFalse(app.enabled.value)
        app.setEnabled(false)
        assertFalse(app.shouldPromptOnLaunch.value)
        val restored = sender(prefs = prefs) { error("Declining must not send analytics") }
        assertFalse(restored.shouldPromptOnLaunch.value)
        assertFalse(restored.enabled.value)
    }

    @Test fun acceptingLaunchConsentStartsReportingAndRemembersTheChoice() {
        val prefs = Preferences()
        val received = LinkedBlockingQueue<JsonObject>()
        val app = sender(prefs = prefs) { Capture(received) }
        app.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.LAUNCHER)
        assertTrue(received.isEmpty())
        app.setEnabled(true)
        assertFalse(app.shouldPromptOnLaunch.value)
        assertTrue(app.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.OPT_IN))
        assertEquals("opt_in", received.next().prop("source"))
        val restored = sender(prefs = prefs) { Capture(received) }
        assertFalse(restored.shouldPromptOnLaunch.value)
        assertTrue(restored.enabled.value)
    }

    @Test fun everyEventAndScreenViewCarriesTheSharedDashboardMarker() {
        val received = LinkedBlockingQueue<JsonObject>()
        val analytics = sender(prefs = Preferences(true)) { Capture(received) }
        fun assertTagged(event: AnalyticsEvent, screen: AnalyticsScreen) {
            analytics.track(event, screen)
            val body = received.next()
            assertEquals(event.wireName, body.getValue("name").jsonPrimitive.content)
            assertEquals("https://installer-test/android/installer${screen.path}", body.getValue("url").jsonPrimitive.content)
            assertEquals(JsonPrimitive("true"), body.getValue("props").jsonObject["xapk-installer-app"])
        }
        AnalyticsEvent.entries.filter { it != AnalyticsEvent.SCREEN }.forEach { assertTagged(it, AnalyticsScreen.HOME) }
        AnalyticsScreen.entries.forEach { assertTagged(AnalyticsEvent.SCREEN, it) }
    }

    @Test fun disabledAndUnconfiguredSendersIgnoreOpens() {
        val prefs = Preferences()
        val bodies = LinkedBlockingQueue<JsonObject>()
        val disabled = sender(prefs = prefs) { Capture(bodies) }
        disabled.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.LAUNCHER)
        disabled.track(AnalyticsEvent.SCREEN, AnalyticsScreen.REVIEW)
        assertFalse(disabled.enabled.value)
        assertFalse(prefs.state.opened)
        disabled.setEnabled(true)
        disabled.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.LAUNCHER)
        assertEquals("first_open", bodies.next().prop("outcome"))

        val empty = sender(site = "", prefs = Preferences(true, true)) { error("unconfigured sender attempted I/O") }
        empty.setEnabled(true)
        empty.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.LAUNCHER)
        assertFalse(empty.available)
        assertFalse(empty.enabled.value)
        assertTrue(bodies.isEmpty())
    }

    @Test fun openClassificationPersistsAcrossLaunchesAndResetsOnWithdrawal() {
        val prefs = Preferences()
        val received = LinkedBlockingQueue<JsonObject>()
        var app = sender(prefs = prefs) { Capture(received) }
        app.setEnabled(true)
        app.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.LAUNCHER)
        assertEquals("first_open", received.next().prop("outcome"))
        app = sender(prefs = prefs) { Capture(received) }
        app.trackOpen(AnalyticsScreen.REVIEW, AnalyticsSource.OPEN_WITH)
        val secondOpen = received.next()
        assertEquals("return_open", secondOpen.prop("outcome"))
        assertEquals("open_with", secondOpen.prop("source"))
        app.setEnabled(false)
        assertFalse(prefs.state.opened)
        app.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.FOREGROUND)
        app.setEnabled(true)
        app.trackOpen(AnalyticsScreen.SETTINGS, AnalyticsSource.FOREGROUND)
        assertEquals("first_open", received.next().prop("outcome"))
    }

    @Test fun siteChangeOrUnconfiguredBuildExpiresPreviousConsentAndEpoch() {
        for (other in listOf("another-site", "")) {
            val prefs = Preferences()
            val first = sender(prefs = prefs) { error("No event expected") }
            first.setEnabled(true)
            val before = checkNotNull(first.consentEpoch())
            assertTrue(first.enabled.value)
            assertNull(sender(site = other, prefs = prefs) { error("No event expected") }.consentEpoch())
            val restored = sender(prefs = prefs) { error("No event expected") }
            assertFalse(restored.enabled.value)
            restored.setEnabled(true)
            assertTrue(checkNotNull(restored.consentEpoch()) > before)
            assertFalse(prefs.state.opened)
            assertFalse(prefs.state.activated)
        }
    }

    @Test fun firstActivationRequiresParticipatingOpenAndIsEmittedOncePerConsent() {
        val prefs = Preferences()
        val received = LinkedBlockingQueue<JsonObject>()
        var app = sender(prefs = prefs) { Capture(received) }
        app.setEnabled(true)
        app.trackFirstActivation(AnalyticsFormat.APK, AnalyticsSource.DOCUMENT)
        assertTrue(app.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.LAUNCHER))
        assertFalse(app.trackOpen(AnalyticsScreen.HOME, AnalyticsSource.FOREGROUND))
        app.trackFirstActivation(AnalyticsFormat.APK, AnalyticsSource.DOCUMENT)
        app.trackFirstActivation(AnalyticsFormat.XAPK, AnalyticsSource.FOLDER)
        assertEquals("first_open", received.next().prop("outcome"))
        assertEquals("return_open", received.next().prop("outcome"))
        assertEquals("First Visit Activated", received.next().getValue("name").jsonPrimitive.content)
        app = sender(prefs = prefs) { Capture(received) }
        app.trackFirstActivation(AnalyticsFormat.APK, AnalyticsSource.DOCUMENT)
        app.track(AnalyticsEvent.SCREEN, AnalyticsScreen.HELP)
        assertEquals("pageview", received.next().getValue("name").jsonPrimitive.content)
        app.setEnabled(false)
        assertFalse(prefs.state.activated)
    }

    @Test fun optOutDisconnectsInFlightAndDropsAllEventsFromPreviousConsent() {
        val received = LinkedBlockingQueue<JsonObject>()
        val writing = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        val connections = AtomicInteger()
        val analytics = sender(prefs = Preferences(true)) {
            if (connections.incrementAndGet() == 1) object : Capture(received) {
                override fun getOutputStream(): OutputStream {
                    writing.countDown()
                    check(disconnected.await(5, TimeUnit.SECONDS))
                    return super.getOutputStream()
                }
                override fun disconnect() { disconnected.countDown() }
            } else Capture(received)
        }
        analytics.track(AnalyticsEvent.SCREEN, AnalyticsScreen.REVIEW)
        assertTrue(writing.await(5, TimeUnit.SECONDS))
        repeat(40) { analytics.track(AnalyticsEvent.SCREEN, AnalyticsScreen.FILES) }
        analytics.setEnabled(false)
        analytics.setEnabled(true)
        analytics.track(AnalyticsEvent.SCREEN, AnalyticsScreen.SETTINGS)
        assertEquals("https://installer-test/android/installer/settings", received.next().getValue("url").jsonPrimitive.content)
        assertEquals(2, connections.get())
    }

    @Test fun connectionFailureDropsEventAndFollowingEventsStillWork() {
        val received = LinkedBlockingQueue<JsonObject>()
        val attempts = AtomicInteger()
        val analytics = sender(prefs = Preferences(true)) {
            if (attempts.incrementAndGet() == 1) throw IOException("offline")
            Capture(received)
        }
        analytics.track(AnalyticsEvent.SCREEN, AnalyticsScreen.HOME)
        analytics.track(AnalyticsEvent.SCREEN, AnalyticsScreen.HELP)
        assertEquals("https://installer-test/android/installer/help", received.next().getValue("url").jsonPrimitive.content)
        assertEquals(2, attempts.get())
    }

    @Test fun realLoopbackRequestHasOnlyApprovedFieldsAndNoRedirectFollowup() {
        // Production opens an HttpsURLConnection. Use a loopback-only factory to inspect bytes in a host test.
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5000
            val endpoint = URL("http://127.0.0.1:${server.localPort}/api/event")
            val sender = sender(prefs = Preferences(true)) { endpoint.openConnection(Proxy.NO_PROXY) as HttpURLConnection }
            sender.track(
                AnalyticsEvent.INSTALL_FINISHED, AnalyticsScreen.RESULT, AnalyticsFormat.XAPK,
                AnalyticsOutcome.FAILED, AnalyticsReason.SIGNATURE, AnalyticsSource.DOCUMENT, AnalyticsDuration.UNDER_30S,
                AnalyticsSize.UNDER_100_MIB,
            )
            server.accept().use { socket ->
                socket.soTimeout = 5000
                val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                assertEquals("POST /api/event HTTP/1.1", reader.readLine())
                val headers = generateSequence { reader.readLine().takeIf(String::isNotEmpty) }
                    .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                assertEquals(agent, headers["user-agent"])
                assertTrue(headers.getValue("content-type").startsWith("application/json"))
                assertFalse("authorization" in headers)
                assertFalse("cookie" in headers)
                assertFalse("x-forwarded-for" in headers)
                val bytes = CharArray(headers.getValue("content-length").toInt()) { reader.read().toChar() }
                val json = Json.parseToJsonElement(String(bytes)).jsonObject
                assertEquals(setOf("name", "url", "domain", "props"), json.keys)
                assertEquals("Install Finished", json.getValue("name").jsonPrimitive.content)
                assertEquals("installer-test", json.getValue("domain").jsonPrimitive.content)
                assertEquals("https://installer-test/android/installer/result", json.getValue("url").jsonPrimitive.content)
                assertEquals(
                    mapOf("xapk-installer-app" to "true", "version" to "1.2.3-qa", "format" to "xapk", "outcome" to "failed",
                        "reason" to "signature", "source" to "document", "duration" to "under_30s", "size" to "under_100_mib"),
                    json.getValue("props").jsonObject.mapValues { it.value.jsonPrimitive.content },
                )
                socket.getOutputStream().write(
                    "HTTP/1.1 307 Temporary Redirect\r\nLocation: /private\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        .toByteArray(Charsets.US_ASCII),
                )
            }
            // The next event is a barrier on the sender's serial worker. A followed redirect arrives first.
            sender.track(AnalyticsEvent.SCREEN, AnalyticsScreen.SETTINGS)
            server.accept().use { socket ->
                socket.soTimeout = 5000
                assertEquals("POST /api/event HTTP/1.1", socket.getInputStream().bufferedReader().readLine())
                socket.getOutputStream().write("HTTP/1.1 202 Accepted\r\nContent-Length: 0\r\n\r\n".toByteArray())
            }
        }
    }
}

package app.pwhs.universalinstaller.updates

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UpdateFeedTest {
    @Test fun onlyProductionBuildsUseThePublishedFeed() {
        assertTrue(usesPublishedUpdateFeed("release"))
        assertTrue(usesPublishedUpdateFeed("direct"))
        assertFalse(usesPublishedUpdateFeed("debug"))
        assertFalse(usesPublishedUpdateFeed("qa"))
    }

    @Test fun nextReleaseRequiresThePreviousBuildOnlyWhenTheMinimumIsRaised() {
        val suggested = requireNotNull(parseUpdateManifest(manifest(build = 136), APP_ID))
        val required = requireNotNull(parseUpdateManifest(manifest(build = 136, floor = 136), APP_ID))
        assertEquals(UpdateDecision.Suggested, suggested.decision(135, 26))
        assertEquals(UpdateDecision.Required, required.decision(135, 26))
        assertEquals(UpdateDecision.Current, required.decision(136, 26))
    }

    @Test fun usesAndroidBuildAndCompatibilityBoundaries() {
        val release = requireNotNull(parseUpdateManifest(manifest(), APP_ID))
        assertEquals(UpdateDecision.Required, release.decision(119, 26))
        assertEquals(UpdateDecision.Suggested, release.decision(120, 26))
        assertEquals(UpdateDecision.Suggested, release.decision(134, 26))
        assertEquals(UpdateDecision.Current, release.decision(135, 25))
        assertEquals(UpdateDecision.Current, release.decision(136, 26))
        assertEquals(UpdateDecision.Unsupported, release.decision(119, 25))
        assertEquals(UpdateDecision.Incompatible, release.decision(120, 25))
    }

    @Test fun rejectsInvalidManifestsAndAllowsAdditiveFields() {
        val body = manifest()
        for (bad in listOf(
            body.replace(APP_ID, "com.other.installer"),
            body.replace("android", "desktop"),
            body.replace("135,", "\"135\","),
            body.replace("135,", "135.0,"),
            body.replace("135,", "1e2,"),
            body.replace("135,", "2100000001,"),
            body.replace("\"build\":135", "\"build\":140,\"b\\u0075ild\":135"),
            body.replace("120,", "136,"),
            body.replace("2026-12-15", "2026-02-29"),
            body.replace("downloads.pureapps.com", "downloads.pureapps.com.evil.invalid"),
            body.replace("downloads.pureapps.com", "name@downloads.pureapps.com"),
            body.replace("downloads.pureapps.com", "downloads.pureapps.com:8443"),
            body.replace("installer.apk", "installer.apk#fragment"),
            body.replace("installer.apk", "installer.apk?token=temporary"),
            body.replace("18432000", "0"),
            body.replace(DIGEST, "0".repeat(64)),
            body.replace(DIGEST, "0123456789abcdef".repeat(4)),
            body.replace("\"minSdk\":26", "\"minSdk\":26,\"minSdk\":24"),
            body.replace("\"version\":\"1.3.5\"", "\"version\":null"),
            body.replace("\"format\":\"apk\"", "\"format\":\"xapk\""),
            body + " ".repeat(64 * 1024),
        )) {
            assertNull(bad.take(420), parseUpdateManifest(bad, APP_ID))
        }
        assertNotNull(parseUpdateManifest(body.replaceFirst("{", "{\"extra\":{\"mode\":[true,null]},"), APP_ID))
    }

    @Test fun revalidatesTheCacheAndAllowsPolicyChangesForSameBuild() = runBlocking {
        var now = 100_000L
        var next: FeedResponse = FeedResponse.Manifest(manifest(), "\"v1\"")
        val requests = mutableListOf<String?>()
        val storage = MemoryStorage()
        fun create() = coordinator(storage, 134, { now }) { etag ->
            requests += etag
            next
        }
        val first = create()
        assertEquals(UpdateCheck.Available, first.check(manual = false))
        assertEquals(UpdateDecision.Suggested, first.state.value.notice?.decision)
        first.dismissSuggested()
        assertNull(first.state.value.notice)
        val restarted = create()
        restarted.restore()
        assertNull(restarted.state.value.notice)
        next = FeedResponse.Manifest(manifest(floor = 135), "\"v2\"")
        now += 10_000
        assertEquals(UpdateCheck.Available, restarted.check(manual = true))
        assertEquals(UpdateDecision.Required, restarted.state.value.notice?.decision)
        restarted.dismissSuggested()
        assertEquals(UpdateDecision.Required, restarted.state.value.notice?.decision)
        next = FeedResponse.NotModified
        now += 10_000
        assertEquals(UpdateCheck.Available, restarted.check(manual = true))
        assertEquals(now, storage.snapshot?.checkedAt)
        next = FeedResponse.Manifest(manifest(floor = 120), "\"v3\"")
        now += 10_000
        assertEquals(UpdateCheck.Available, restarted.check(manual = true))
        assertEquals(UpdateDecision.Suggested, restarted.state.value.notice?.decision)
        assertEquals(listOf(null, "\"v1\"", "\"v2\"", "\"v2\""), requests)
    }

    @Test fun manualVersionCheckWorksWithoutDownloadArtifactAndUsesOnlyVersion() = runBlocking {
        val storage = MemoryStorage()
        var body = manifest().replace(DIGEST, "0123456789abcdef".repeat(4))
        val coordinator = coordinator(storage, 135) { FeedResponse.Manifest(body, null) }
        assertEquals(UpdateCheck.Current, coordinator.checkVersion("1.3.5"))
        assertNull(coordinator.state.value.notice)
        assertNull(storage.snapshot)
        body = """{"schemaVersion":1,"platform":"android","appId":"$APP_ID","version":"1.3.6"}"""
        assertEquals(UpdateCheck.Available, coordinator.checkVersion("1.3.5"))
        assertEquals("1.3.6", coordinator.state.value.notice?.version)
        assertFalse(coordinator.blocksInstall())
        coordinator.dismissSuggested()
        assertNull(coordinator.state.value.notice)
        body = """{"schemaVersion":1,"platform":"android","appId":"wrong.app","version":"1.3.6"}"""
        assertEquals(UpdateCheck.InvalidRelease, coordinator.checkVersion("1.3.5"))
    }

    @Test fun manualVersionCheckCannotClearAValidatedRequiredUpdate() = runBlocking {
        val storage = MemoryStorage()
        var body = manifest()
        val coordinator = coordinator(storage, 119) { FeedResponse.Manifest(body, null) }
        assertEquals(UpdateCheck.Available, coordinator.check(manual = false))
        assertTrue(coordinator.blocksInstall())
        body = manifest().replace(DIGEST, "0123456789abcdef".repeat(4))
        coordinator.checkVersion("1.3.5")
        assertTrue(coordinator.blocksInstall())
    }

    @Test fun placeholderDigestReportsInvalidReleaseInsteadOfUnavailable() = runBlocking {
        val storage = MemoryStorage()
        val placeholder = manifest().replace(DIGEST, "0123456789abcdef".repeat(4))
        val invalid = coordinator(storage, 135) { FeedResponse.Manifest(placeholder, null) }
        assertEquals(UpdateCheck.InvalidRelease, invalid.check(manual = true))
        assertNull(storage.snapshot)
        val valid = coordinator(storage, 135) { FeedResponse.Manifest(manifest(), null) }
        assertEquals(UpdateCheck.Current, valid.check(manual = true))
        assertNotNull(storage.snapshot)
    }

    @Test fun invalidOfflineOrRollbackResponsesCannotClearARequiredUpdate() = runBlocking {
        val storage = MemoryStorage()
        val first = coordinator(storage, 119) { FeedResponse.Manifest(manifest(), "\"v1\"") }
        first.check(manual = false)
        val accepted = storage.snapshot
        val responses = listOf<suspend (String?) -> FeedResponse>(
            { throw IOException("offline") },
            { FeedResponse.Manifest(manifest(build = 134), "\"old\"") },
            { FeedResponse.Manifest(manifest().replace("1.3.5", "1.3.6"), "\"replaced\"") },
            { FeedResponse.Manifest("{\"build\":135}", "\"invalid\"") },
        )
        for ((index, fetch) in responses.withIndex()) {
            val restarted = coordinator(storage, 119, fetch = fetch)
            val expected = if (index == 0) UpdateCheck.Unavailable else UpdateCheck.InvalidRelease
            assertEquals(expected, restarted.check(manual = true))
            assertTrue(restarted.blocksInstall())
            assertEquals(accepted, storage.snapshot)
        }
        assertFalse(coordinator(storage, 135) { error("should use cache") }.blocksInstall())
        assertFalse(coordinator(MemoryStorage(), 119) { throw IOException() }.apply {
            check(manual = false)
        }.blocksInstall())
    }

    @Test fun coalescesChecksAndRetriesBare304WithoutAnEtag() = runBlocking {
        var attempts = 0
        val first = coordinator(MemoryStorage(), 135) {
            delay(25)
            if (++attempts == 1) FeedResponse.NotModified else FeedResponse.Manifest(manifest(), "\"v1\"")
        }
        coroutineScope {
            val automatic = async { first.check(manual = false) }
            val manual = async { first.check(manual = true) }
            assertEquals(UpdateCheck.Current, automatic.await())
            assertEquals(UpdateCheck.Current, manual.await())
        }
        assertEquals(2, attempts)
    }

    private fun coordinator(
        storage: MemoryStorage,
        build: Long,
        now: () -> Long = { 100_000L },
        fetch: suspend (String?) -> FeedResponse,
    ) = UpdateCoordinator(APP_ID, build, 26, storage, now, fetch)

    private class MemoryStorage : UpdateStorage {
        var snapshot: UpdateSnapshot? = null
        override suspend fun read() = snapshot
        override suspend fun write(value: UpdateSnapshot): Boolean {
            snapshot = value
            return true
        }
    }

    private fun manifest(build: Int = 135, floor: Int = 120) = """
        {"schemaVersion":1,"platform":"android","appId":"$APP_ID","build":$build,"version":"1.3.5",
          "minSupportedBuild":$floor,"publishedAt":"2026-12-15T06:00:00Z","notes":"Fixes a crash.",
          "artifacts":[{"arch":"universal","format":"apk","minSdk":26,
            "url":"https://downloads.pureapps.com/android/pureapps-xapk-installer/135/installer.apk",
            "sizeBytes":18432000,"sha256":"$DIGEST"}]}
    """.trimIndent()

    private companion object {
        const val APP_ID = "com.pureapps.installer"
        const val DIGEST = "4259ef663a5fbc9520b731dc6c4d35592421002cbdb0e9435e70ff649fd30b5c"
    }
}

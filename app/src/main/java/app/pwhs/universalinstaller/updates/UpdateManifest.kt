package app.pwhs.universalinstaller.updates

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.net.URISyntaxException
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal const val MAX_MANIFEST_BYTES = 64 * 1024
private const val MAX_BUILD = 2_100_000_000L
private const val MAX_ARTIFACT_BYTES = 9_007_199_254_740_991L

internal enum class UpdateDecision { Current, Suggested, Required, Incompatible, Unsupported }

internal data class UpdateArtifact(val minSdk: Int, val url: URI, val sizeBytes: Long, val sha256: String)

internal data class UpdateManifest(
    val build: Long,
    val version: String,
    val minSupportedBuild: Long,
    val publishedAt: String,
    val notes: String?,
    val requiredReason: String?,
    val artifact: UpdateArtifact,
) {
    fun decision(installed: Long, sdk: Int): UpdateDecision {
        if (installed >= build) return UpdateDecision.Current
        val required = installed < minSupportedBuild
        if (sdk < artifact.minSdk) return if (required) UpdateDecision.Unsupported else UpdateDecision.Incompatible
        return if (required) UpdateDecision.Required else UpdateDecision.Suggested
    }

    fun supersedes(previous: UpdateManifest): Boolean = build > previous.build ||
        (build == previous.build && version == previous.version &&
            publishedAt == previous.publishedAt && artifact == previous.artifact)
}

/** The Google Play action only needs the published version for this app. */
internal fun parsePublishedVersion(body: String, appId: String): String? =
    readUpdateRoot(body, appId)?.text("version", 80)

private fun readUpdateRoot(body: String, appId: String): JsonObject? {
    if (body.length > MAX_MANIFEST_BYTES || body.toByteArray(Charsets.UTF_8).size > MAX_MANIFEST_BYTES) return null
    return try {
        // Reject duplicate keys and nonstandard JSON before parsing a bounded response.
        if (!StrictJson(body).valid()) return null
        val root = Json.parseToJsonElement(body) as? JsonObject ?: return null
        root.takeIf { it.integer("schemaVersion") == 1L && it.text("platform", 7) == "android" && it.text("appId", 255) == appId }
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal fun parseUpdateManifest(body: String, appId: String): UpdateManifest? {
    val root = readUpdateRoot(body, appId) ?: return null
    return try {
        val build = root.integer("build")?.takeIf { it in 1..MAX_BUILD } ?: return null
        val minimum = root.integer("minSupportedBuild")?.takeIf { it in 1..build } ?: return null
        val version = root.text("version", 80) ?: return null
        val publishedAt = root.text("publishedAt", 20)?.takeIf(::validReleaseTime) ?: return null
        val notes = root.text("notes", 1500)
        val reason = root.text("requiredReason", 300)
        if (("notes" in root && notes == null) || ("requiredReason" in root && reason == null)) return null
        val artifact = (root["artifacts"] as? JsonArray)?.singleOrNull() as? JsonObject ?: return null
        if (artifact.text("arch", 9) != "universal" || artifact.text("format", 3) != "apk" ||
            "minOsVersion" in artifact
        ) return null
        val minSdk = artifact.integer("minSdk")?.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt() ?: return null
        val size = artifact.integer("sizeBytes")?.takeIf { it in 1..MAX_ARTIFACT_BYTES } ?: return null
        val sha256 = artifact.text("sha256", 64)?.takeIf(::validReleaseDigest) ?: return null
        val url = artifact.text("url", 2048)?.let(::approvedArtifactUrl) ?: return null
        UpdateManifest(build, version, minimum, publishedAt, notes, reason, UpdateArtifact(minSdk, url, size, sha256))
    } catch (_: IllegalArgumentException) {
        null
    }
}

private fun JsonObject.text(key: String, limit: Int): String? =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.length <= limit && it.isNotBlank() }

private fun JsonObject.integer(key: String): Long? =
    (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.content?.takeIf(integerLiteral::matches)?.toLongOrNull()

private val integerLiteral = Regex("[1-9][0-9]*")
private val releaseTimePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")
private val digestPattern = Regex("[0-9a-f]{64}")

private fun validReleaseTime(value: String): Boolean {
    if (!releaseTimePattern.matches(value)) return false
    val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val position = ParsePosition(0)
    return formatter.parse(value, position) != null && position.index == value.length
}

private fun validReleaseDigest(value: String): Boolean = digestPattern.matches(value) &&
    value != "0".repeat(64) && value != "0123456789abcdef".repeat(4)

private fun approvedArtifactUrl(value: String): URI? {
    val url = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return null
    }
    return url.takeIf {
        it.scheme == "https" && it.host.equals("downloads.pureapps.com", ignoreCase = true) &&
            it.rawUserInfo == null && it.port in setOf(-1, 443) && it.rawFragment == null &&
            it.rawQuery == null && it.rawPath.orEmpty().length > 1
    }
}

// Validate nonstandard syntax and duplicate keys, including escaped equivalents and unknown nested keys.
private class StrictJson(private val source: String) {
    private var offset = 0

    fun valid(): Boolean {
        if (!value(0)) return false
        skipWhitespace()
        return offset == source.length
    }

    private fun value(depth: Int): Boolean {
        if (depth > 32) return false
        skipWhitespace()
        return when (source.getOrNull(offset)) {
            '{' -> container(depth, objectKeys = mutableSetOf())
            '[' -> container(depth, objectKeys = null)
            '"' -> read(stringToken) != null
            else -> read(literalToken) != null
        }
    }

    private fun container(depth: Int, objectKeys: MutableSet<String>?): Boolean {
        offset++
        val end = if (objectKeys == null) ']' else '}'
        if (take(end)) return true
        do {
            if (objectKeys != null) {
                skipWhitespace()
                val key = read(stringToken) ?: return false
                if (!objectKeys.add(Json.decodeFromString<String>(key)) || !take(':')) return false
            }
            if (!value(depth + 1)) return false
        } while (take(','))
        return take(end)
    }

    private fun read(pattern: Regex): String? {
        val token = pattern.matchAt(source, offset) ?: return null
        offset += token.value.length
        return token.value
    }

    private fun take(char: Char): Boolean {
        skipWhitespace()
        if (source.getOrNull(offset) != char) return false
        offset++
        return true
    }

    private fun skipWhitespace() {
        while (offset < source.length && source[offset] in " \t\r\n") offset++
    }

    private companion object {
        val stringToken = Regex(""""(?:[^"\\\x00-\x1f]|\\(?:["\\/bfnrt]|u[0-9A-Fa-f]{4}))*+"""")
        val literalToken = Regex("""true|false|null|-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?""")
    }
}

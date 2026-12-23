package app.pwhs.universalinstaller.updates

import android.content.Context
import android.os.Build
import app.pwhs.universalinstaller.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

private const val UPDATE_ENDPOINT = "https://updates.pureapps.com/android/pureapps-xapk-installer/latest.json"
private const val REQUEST_TIMEOUT_MS = 4_000

internal fun usesPublishedUpdateFeed(buildType: String): Boolean = buildType == "direct" || buildType == "release"

internal fun createPublishedUpdateCoordinator(context: Context): UpdateCoordinator? {
    if (!usesPublishedUpdateFeed(BuildConfig.BUILD_TYPE)) return null
    val app = context.applicationContext
    val feed = UpdateHttpClient { URL(UPDATE_ENDPOINT).openConnection() as HttpsURLConnection }
    return UpdateCoordinator(
        app.packageName,
        BuildConfig.VERSION_CODE.toLong(),
        Build.VERSION.SDK_INT,
        PrivateUpdateStorage(app),
        System::currentTimeMillis,
        feed::fetch,
    )
}

private class PrivateUpdateStorage(context: Context) : UpdateStorage {
    private val prefs by lazy { context.getSharedPreferences("direct_update_feed", Context.MODE_PRIVATE) }

    override suspend fun read(): UpdateSnapshot? = withContext(Dispatchers.IO) {
        try {
            val saved = prefs.getString("snapshot", null) ?: return@withContext null
            Json.decodeFromString<UpdateSnapshot>(saved)
        } catch (_: SerializationException) {
            null
        } catch (_: ClassCastException) {
            null
        }
    }

    override suspend fun write(value: UpdateSnapshot): Boolean = withContext(Dispatchers.IO) {
        prefs.edit().putString("snapshot", Json.encodeToString(value)).commit()
    }
}

internal class UpdateHttpClient(private val openConnection: () -> HttpURLConnection) {
    suspend fun fetch(etag: String?): FeedResponse = withContext(Dispatchers.IO) {
        val conditional = validUpdateEtag(etag)
        val request = openConnection()
        try {
            request.requestMethod = "GET"
            request.instanceFollowRedirects = false
            request.connectTimeout = REQUEST_TIMEOUT_MS
            request.readTimeout = REQUEST_TIMEOUT_MS
            request.useCaches = false
            request.setRequestProperty("Accept", "application/json")
            conditional?.let { request.setRequestProperty("If-None-Match", it) }
            when (val code = request.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val length = request.getHeaderField("Content-Length")?.toLongOrNull()
                    if (length != null && length > MAX_MANIFEST_BYTES) return@withContext FeedResponse.Invalid
                    val body = request.inputStream.use(::readBoundedManifest)
                    if (body == null) FeedResponse.Invalid
                    else FeedResponse.Manifest(body, validUpdateEtag(request.getHeaderField("ETag")))
                }
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    val responseTag = request.getHeaderField("ETag")
                    if (conditional == null || responseTag == null ||
                        validUpdateEtag(responseTag)?.removePrefix("W/") == conditional.removePrefix("W/")
                    ) FeedResponse.NotModified else FeedResponse.Invalid
                }
                408, 429, in 500..599 -> throw IOException("Update feed is temporarily unavailable (HTTP $code)")
                else -> FeedResponse.Invalid
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: RuntimeException) {
            // Platform policy and vendor network stacks can reject a request with an unchecked exception.
            throw IOException("Update feed request was rejected", failure)
        } finally {
            request.disconnect()
        }
    }
}

private fun readBoundedManifest(input: InputStream): String? {
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(6)
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (true) {
        if (System.nanoTime() > deadline) throw IOException("Update feed response timed out")
        val read = input.read(buffer)
        if (read < 0) break
        if (bytes.size() + read > MAX_MANIFEST_BYTES) return null
        bytes.write(buffer, 0, read)
    }
    return try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
    } catch (_: CharacterCodingException) {
        null
    }
}

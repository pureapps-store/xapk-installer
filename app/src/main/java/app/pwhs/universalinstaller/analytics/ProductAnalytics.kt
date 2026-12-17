package app.pwhs.universalinstaller.analytics

import android.content.Context
import android.os.Build
import app.pwhs.universalinstaller.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal data class AnalyticsParticipation(
    val destination: String? = null,
    val epoch: Long = 0,
    val opened: Boolean = false,
    val activated: Boolean = false,
    val promptAnswered: Boolean = false,
)

/** Best-effort delivery with no disk queue. Participation markers always stay on the device. */
internal class ProductAnalytics internal constructor(
    private val site: String,
    private val version: String,
    private val userAgent: String,
    private val destination: String,
    initial: AnalyticsParticipation,
    private val persist: (AnalyticsParticipation) -> Unit,
    private val openConnection: () -> HttpURLConnection,
) {
    val available: Boolean = site.isNotBlank()
    private var participation = initial
    private val consent = MutableStateFlow(available && initial.destination == destination)
    val enabled: StateFlow<Boolean> = consent.asStateFlow()
    private val prompt = MutableStateFlow(
        available && !initial.promptAnswered && initial.destination == null && initial.epoch == 0L,
    )
    val shouldPromptOnLaunch: StateFlow<Boolean> = prompt.asStateFlow()

    private val worker = ThreadPoolExecutor(
        0, 1, 15, TimeUnit.SECONDS, ArrayBlockingQueue(32),
        { work -> Thread(work, "plausible-events").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardPolicy(),
    )
    private var active: HttpURLConnection? = null

    init {
        if (initial.destination != null && !consent.value) {
            save(AnalyticsParticipation(epoch = initial.epoch + 1, promptAnswered = true))
        }
    }

    private fun save(state: AnalyticsParticipation) {
        persist(state)
        participation = state
        if (state.promptAnswered) prompt.value = false
    }

    /** Never sent to Plausible. Rejects operations that predate the current participation choice. */
    @Synchronized
    fun consentEpoch(): Long? = participation.epoch.takeIf { consent.value }

    fun setEnabled(value: Boolean) {
        val cancel = synchronized(this) {
            if (!available) return
            if (consent.value == value) {
                if (!participation.promptAnswered) save(participation.copy(promptAnswered = true))
                return
            }
            save(AnalyticsParticipation(destination.takeIf { value }, participation.epoch + 1, promptAnswered = true))
            consent.value = value
            worker.queue.clear()
            active.also { active = null }
        }
        if (cancel != null) Dispatchers.IO.asExecutor().execute { disconnect(cancel) }
    }

    @Synchronized
    fun trackOpen(screen: AnalyticsScreen, source: AnalyticsSource): Boolean {
        if (!consent.value) return false
        val first = !participation.opened
        if (first) save(participation.copy(opened = true))
        val outcome = if (first) AnalyticsOutcome.FIRST_OPEN else AnalyticsOutcome.RETURN_OPEN
        track(AnalyticsEvent.APP_OPEN, screen, outcome = outcome, source = source)
        return first
    }

    @Synchronized
    fun trackFirstActivation(format: AnalyticsFormat?, source: AnalyticsSource?) {
        if (!consent.value || !participation.opened || participation.activated) return
        save(participation.copy(activated = true))
        track(AnalyticsEvent.FIRST_VISIT_ACTIVATED, AnalyticsScreen.RESULT, format = format, source = source)
    }

    @Synchronized
    fun track(
        event: AnalyticsEvent,
        screen: AnalyticsScreen,
        format: AnalyticsFormat? = null,
        outcome: AnalyticsOutcome? = null,
        reason: AnalyticsReason? = null,
        source: AnalyticsSource? = null,
        duration: AnalyticsDuration? = null,
        size: AnalyticsSize? = null,
    ) {
        if (!consent.value) return
        val atConsent = participation.epoch
        worker.execute {
            if (!isCurrent(atConsent)) return@execute
            val payload = buildJsonObject {
                put("domain", site)
                put("name", event.wireName)
                put("url", "https://$site/android/installer${screen.path}")
                putJsonObject("props") {
                    put("xapk-installer-app", "true")
                    put("version", version)
                    format?.let { put("format", it.name.lowercase(Locale.ROOT)) }
                    outcome?.let { put("outcome", it.name.lowercase(Locale.ROOT)) }
                    reason?.let { put("reason", it.name.lowercase(Locale.ROOT)) }
                    source?.let { put("source", it.name.lowercase(Locale.ROOT)) }
                    duration?.let { put("duration", it.name.lowercase(Locale.ROOT)) }
                    size?.let { put("size", it.name.lowercase(Locale.ROOT)) }
                }
            }.toString().toByteArray(Charsets.UTF_8)
            deliver(atConsent, payload)
        }
    }

    @Synchronized
    private fun isCurrent(atConsent: Long) = consent.value && participation.epoch == atConsent

    private fun deliver(atConsent: Long, payload: ByteArray) {
        var connection: HttpURLConnection? = null
        try {
            val request = openConnection()
            connection = request
            request.requestMethod = "POST"
            request.instanceFollowRedirects = false
            request.useCaches = false
            request.connectTimeout = 3000
            request.readTimeout = 3000
            request.doOutput = true
            request.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            request.setRequestProperty("User-Agent", userAgent)
            request.setFixedLengthStreamingMode(payload.size)
            synchronized(this) {
                if (!isCurrent(atConsent)) return
                active = request
            }
            request.outputStream.use { output ->
                if (!isCurrent(atConsent)) return
                output.write(payload)
            }
            request.responseCode
        } catch (_: IOException) {
            // Disconnected, offline and timeout failures are discarded. Never retry an event.
        } catch (_: RuntimeException) {
            // Platform policy and vendor network implementations can also reject or cancel I/O.
        } finally {
            synchronized(this) { if (active === connection) active = null }
            connection?.let(::disconnect)
        }
    }

    private fun disconnect(connection: HttpURLConnection) {
        try {
            connection.disconnect()
        } catch (_: RuntimeException) {
            // Abandon an already-closed connection, including concurrent cancellation.
        }
    }

    companion object {
        private var instance: ProductAnalytics? = null

        @Synchronized
        fun get(context: Context): ProductAnalytics = instance ?: run {
            val app = context.applicationContext
            val site = BuildConfig.PLAUSIBLE_SITE
            val endpoint = BuildConfig.PLAUSIBLE_ENDPOINT
            val destination = "$endpoint|$site"
            val preferences = app.getSharedPreferences("usage_analytics", Context.MODE_PRIVATE)
            val major = Build.VERSION.RELEASE.takeWhile { it in '0'..'9' }.toIntOrNull()
            val platform = major?.let { "Android $it" } ?: "Android"
            ProductAnalytics(
                site,
                BuildConfig.VERSION_NAME,
                "Mozilla/5.0 (Linux; $platform; Mobile) PureAppsInstaller/1.0",
                destination,
                initial = AnalyticsParticipation(
                    preferences.getString("consent_destination", null),
                    preferences.getLong("epoch", 0),
                    preferences.getBoolean("opened", false),
                    preferences.getBoolean("activated", false),
                    preferences.getBoolean("prompt_answered", false),
                ),
                persist = { state ->
                    preferences.edit()
                        .putString("consent_destination", state.destination)
                        .putLong("epoch", state.epoch)
                        .putBoolean("opened", state.opened)
                        .putBoolean("activated", state.activated)
                        .putBoolean("prompt_answered", state.promptAnswered)
                        .apply()
                },
                openConnection = { URL(endpoint).openConnection() as HttpsURLConnection },
            ).also { instance = it }
        }
    }
}

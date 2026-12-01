package app.pwhs.core.install

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.OpenableColumns
import androidx.core.app.LocaleManagerCompat
import com.android.apksig.ApkVerifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.solrudev.ackpine.splits.Apk
import ru.solrudev.ackpine.splits.ApkSplits.validate
import ru.solrudev.ackpine.splits.SplitPackage.Companion.toSplitPackage
import ru.solrudev.ackpine.splits.get
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val STORAGE_RESERVE = 64 * MIB

/** Inspects a stable private snapshot of a user-selected package or a single coherent APK set. */
class PackageInspector(context: Context) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver
    private val packageManager = this.context.packageManager
    private val root = File(this.context.noBackupFilesDir, "installer-staging")

    /** Reports a sanitized display name from the same metadata query used for staging. Runs on IO. */
    suspend fun inspect(source: Uri, onSourceName: (String) -> Unit = {}): PackagePlan =
        inspect(listOf(source), onSourceName)

    suspend fun inspect(sources: List<Uri>, onSourceName: (String) -> Unit = {}): PackagePlan {
        val requested = sources.toList()
        if (requested.isEmpty()) reject(PackageProblem.UNREADABLE)
        if (requested.size > MAX_SELECTED_APKS) reject(PackageProblem.TOO_LARGE)
        if (requested.toSet().size != requested.size) reject(PackageProblem.INVALID)
        val operationId = UUID.randomUUID()
        val directory = stagingDir(operationId)
        try {
            return withContext(Dispatchers.IO) {
                if (!directory.mkdirs()) reject(PackageProblem.STORAGE)
                inspectStaged(operationId, requested, directory, onSourceName)
            }
        } catch (error: Exception) {
            withContext(NonCancellable + Dispatchers.IO) { directory.deleteRecursively() }
            when (error) {
                is CancellationException, is PackageInspectionException -> throw error
                is SecurityException -> reject(PackageProblem.UNREADABLE)
                else -> reject(PackageProblem.INVALID)
            }
        }
    }

    fun stagingDir(operationId: UUID): File = File(root, operationId.toString())

    suspend fun discard(operationId: UUID) {
        withContext(Dispatchers.IO) { stagingDir(operationId).deleteRecursively() }
    }

    suspend fun prune(keep: Set<UUID>) {
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
            for (directory in root.listFiles().orEmpty()) {
                val operation = runCatching { UUID.fromString(directory.name) }.getOrNull() ?: continue
                if (operation !in keep && directory.lastModified() in 1 until cutoff) directory.deleteRecursively()
            }
        }
    }

    suspend fun verify(plan: PackagePlan) = withContext(Dispatchers.IO) {
        val directory = stagingDir(plan.operationId).canonicalFile
        try {
            for (file in plan.apkFiles) {
                val digest = plan.fileDigests[file.name] ?: reject(PackageProblem.CHANGED)
                if (!file.isFile || file.length() > MAX_SOURCE_BYTES || file.canonicalFile.parentFile != directory ||
                    !MessageDigest.isEqual(fileDigest(file), digest)
                ) reject(PackageProblem.CHANGED)
            }
        } catch (_: IOException) {
            reject(PackageProblem.CHANGED)
        }
        ensureSpace(directory, plan.apkFiles.sumOf(File::length))
    }

    private suspend fun inspectStaged(
        operationId: UUID, sources: List<Uri>, directory: File, onSourceName: (String) -> Unit,
    ): PackagePlan {
        val staged = ArrayList<StagedSource>(sources.size)
        var sourceBytes = 0L
        for ((index, source) in sources.withIndex()) {
            val file = File(directory, "input-$index.apk")
            val input = copyFromProvider(source, file, MAX_SOURCE_BYTES - sourceBytes, onSourceName)
            sourceBytes += input.file.length()
            staged.add(input)
        }
        val scope = currentCoroutineContext()
        val apkParts = ArrayList<Part>()
        var bundle: BundleMetadata? = null
        for (input in staged) {
            PackageArchive.open(input.file, MAX_APK_ENTRIES, scope::ensureActive).use { zip ->
                if (zip.entries.any { it.name == APK_MANIFEST && !it.isDirectory }) {
                    apkParts.add(readPart(input.file, input.digest, zip))
                } else {
                    if (staged.size != 1) reject(PackageProblem.UNSUPPORTED)
                    bundle = extractBundle(zip, input.name, directory, apkParts)
                }
            }
            if (bundle != null) input.file.delete()
        }

        val apks = inspectAt(InvalidPackageStage.SPLIT_SET) { apkParts.map(Part::apk).validate() }
        val base = apks.filterIsInstance<Apk.Base>().singleOrNull() ?: reject(PackageProblem.MISSING_SPLITS)
        val preferred = apks.toSplitPackage().filterCompatible(context).get().toList().map { it.apk }
        // Ackpine keeps the highest-ranked language per module. Retain resources for the
        // user's other configured languages too, without changing ABI or density selection.
        val systemLocales = LocaleManagerCompat.getSystemLocales(context)
        val languages = (0 until systemLocales.size()).mapNotNullTo(hashSetOf()) { systemLocales[it]?.language }
        if (languages.isEmpty()) {
            val locales = Resources.getSystem().configuration.locales
            for (index in 0 until locales.size()) languages.add(locales[index].language)
        }
        val features = preferred.filterIsInstance<Apk.Feature>().mapTo(hashSetOf(), Apk.Feature::name)
        val localizations = apks.filterIsInstance<Apk.Localization>().filter {
            isApplicableLanguage(it.locale.language, it.configForSplit, languages, features)
        }
        val selected = preferred.filterNot { it is Apk.Localization } + localizations
        val byUri = apkParts.associateBy { it.apk.uri }
        val files = selected.map { byUri.getValue(it.uri) }
        val basePart = byUri.getValue(base.uri)
        validateDevice(basePart, apks, files)
        val obbCount = inspectAt(InvalidPackageStage.BUNDLE_METADATA) { bundle?.assetCount(base.packageName) ?: 0 }
        ensureSpace(directory, files.sumOf { it.file.length() })

        val baseSigning = readSigning(basePart.file)
        for (part in files) {
            scope.ensureActive()
            if (part != basePart && readSigning(part.file).current != baseSigning.current) {
                reject(PackageProblem.SIGNATURE_CONFLICT)
            }
        }
        val retained = files.toSet()
        for (part in apkParts) if (part !in retained) part.file.delete()
        val info = if (basePart.metadata.safeLabelResources) archiveInfo(basePart.file) else null
        val label = readLabel(info, basePart.file) ?: base.packageName.cleanText() ?: "Android app"
        val version = info?.versionName.cleanText() ?: base.versionName.cleanText()
        val relation = installedRelation(base.packageName, base.versionCode, baseSigning)

        return PackagePlan(
            operationId = operationId,
            sources = sources,
            filename = staged.first().name ?: if (sources.size == 1) "$label.apk" else label,
            format = bundle?.format ?: if (sources.size > 1) PackageFormat.APK_SET else PackageFormat.APK,
            sourceBytes = sourceBytes,
            label = label,
            packageName = base.packageName,
            versionName = version,
            versionCode = base.versionCode,
            minSdk = basePart.metadata.minSdk,
            targetSdk = basePart.metadata.targetSdk,
            apkFiles = files.map(Part::file),
            signerFingerprints = baseSigning.current.sorted(),
            installedRelation = relation,
            obbCount = obbCount,
            fileDigests = files.associate { it.file.name to it.digest },
            launchActivity = files.firstNotNullOfOrNull { part ->
                part.metadata.launcherName?.let { launcherClassName(base.packageName, it) }
            },
        )
    }

    private fun readPart(file: File, digest: ByteArray, zip: PackageArchive): Part = inspectAt(InvalidPackageStage.APK_MANIFEST) {
        val metadata = readApkMetadata(zip)
        val apk = Apk.fromUri(Uri.fromFile(file), context) ?: reject(PackageProblem.INVALID)
        Part(file, digest, apk, metadata)
    }

    private suspend fun extractBundle(
        zip: PackageArchive,
        filename: String?,
        directory: File,
        output: MutableList<Part>,
    ): BundleMetadata {
        val scope = currentCoroutineContext()
        if (zip.entries.size > MAX_BUNDLE_ENTRIES) reject(PackageProblem.TOO_LARGE)
        val files = zip.entries.filterNot { it.isDirectory }
        val apkEntries = files.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkEntries.isEmpty()) reject(PackageProblem.UNSUPPORTED)
        if (apkEntries.size > MAX_SELECTED_APKS || apkEntries.any { it.size > MAX_SOURCE_BYTES }) {
            reject(PackageProblem.TOO_LARGE)
        }
        ensureSpace(directory, apkEntries.sumOf { it.size })
        val manifestEntry = files.firstOrNull { it.name == "manifest.json" }
        val manifest = manifestEntry?.let {
            inspectAt(InvalidPackageStage.BUNDLE_METADATA) { JSONObject(zip.read(it, MAX_JSON_BYTES).decodeToString()) }
        }
        for ((index, entry) in apkEntries.withIndex()) {
            val staged = File(directory, "part-$index.apk")
            val digest = try {
                zip.extract(entry, staged, scope::ensureActive)
            } catch (error: IOException) {
                if (error !is PackageInspectionException && !hasStagingSpace(directory)) {
                    reject(PackageProblem.STORAGE)
                }
                if (error is PackageInspectionException && error.problem != PackageProblem.INVALID) throw error
                throw PackageInspectionException(InvalidPackageStage.ARCHIVE)
            }
            PackageArchive.open(staged, MAX_APK_ENTRIES, scope::ensureActive).use { apk ->
                output.add(readPart(staged, digest, apk))
            }
        }
        val assetPaths = files.filter { it.name.endsWith(".obb", ignoreCase = true) }.map { it.name }
        val format = when {
            manifest != null || assetPaths.isNotEmpty() || filename.hasExtension("xapk") -> PackageFormat.XAPK
            filename.hasExtension("apkm") || files.any { it.name == "info.json" } -> PackageFormat.APKM
            else -> PackageFormat.APKS
        }
        return BundleMetadata(format, manifest, assetPaths)
    }

    private fun validateDevice(base: Part, candidates: List<Apk>, selected: List<Part>) {
        val metadata = selected.map(Part::metadata)
        val featureNames = selected.mapNotNull { (it.apk as? Apk.Feature)?.name }.toSet()
        val configurationTargets = selected.mapNotNull { (it.apk as? Apk.ConfigSplit)?.configForSplit }
            .filter(String::isNotEmpty).toSet()
        validateSplitRequirements(base.metadata, metadata, featureNames, configurationTargets)

        val api = Build.VERSION.SDK_INT
        val minimumTarget = when {
            api >= 35 -> 24
            api == 34 -> 23
            else -> 1
        }
        if (metadata.any { (it.minSdk ?: 1) > api } ||
            (base.metadata.targetSdk ?: minimumTarget) < minimumTarget
        ) reject(PackageProblem.INCOMPATIBLE_SDK)

        val abiSplits = candidates.filterIsInstance<Apk.Libs>().groupBy { it.configForSplit }
        if (abiSplits.values.any { group -> group.none { it.isCompatible(context) } } ||
            !supportsNativePayloads(metadata, Build.SUPPORTED_ABIS.toSet())
        ) reject(PackageProblem.INCOMPATIBLE_ABI)
    }

    private suspend fun copyFromProvider(
        source: Uri, file: File, maxBytes: Long, onSourceName: (String) -> Unit,
    ): StagedSource {
        if (source.scheme != ContentResolver.SCHEME_CONTENT || source.authority.isNullOrBlank()) {
            reject(PackageProblem.UNREADABLE)
        }
        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { runCatching { signal.cancel() } }
            try {
                val (name, size) = readSourceDetails(source, signal)
                name?.let(onSourceName)
                if (size != null && size > maxBytes) reject(PackageProblem.TOO_LARGE)
                ensureSpace(file.parentFile!!, size ?: 0)
                val digest = MessageDigest.getInstance("SHA-256")
                val descriptor = try {
                    resolver.openAssetFileDescriptor(source, "r", signal) ?: reject(PackageProblem.TEMPORARY_READ)
                } catch (_: FileNotFoundException) {
                    // Cloud providers can use FileNotFoundException for temporary network failures.
                    reject(if (source.authority in LOCAL_DOCUMENT_PROVIDERS) PackageProblem.UNREADABLE else PackageProblem.TEMPORARY_READ)
                }
                descriptor.use { handle ->
                    handle.createInputStream().use { input ->
                        file.outputStream().use { output ->
                            var total = 0L
                            var nextSpaceCheck = 0L
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                continuation.context.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (count == 0) reject(PackageProblem.TEMPORARY_READ)
                                if (count > maxBytes - total) reject(PackageProblem.TOO_LARGE)
                                total += count
                                if (total >= nextSpaceCheck) {
                                    ensureSpace(file.parentFile!!, count.toLong())
                                    nextSpaceCheck = total + 8 * MIB
                                }
                                output.write(buffer, 0, count)
                                digest.update(buffer, 0, count)
                            }
                        }
                    }
                }
                continuation.resume(StagedSource(file, name, digest.digest()))
            } catch (error: Exception) {
                val failure = when (error) {
                    is CancellationException, is PackageInspectionException -> error
                    is SecurityException -> PackageInspectionException(PackageProblem.UNREADABLE)
                    else -> PackageInspectionException(
                        if (!hasStagingSpace(file.parentFile)) PackageProblem.STORAGE
                        else PackageProblem.TEMPORARY_READ,
                    )
                }
                continuation.resumeWithException(failure)
            }
        }
    }

    private fun readSourceDetails(source: Uri, signal: CancellationSignal): Pair<String?, Long?> {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return try {
            resolver.query(source, columns, null, null, null, signal)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(cursor::getString)
                val size = cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getLong)?.takeIf { it >= 0 }
                safeDisplayFileName(name) to size
            } ?: (null to null)
        } catch (_: Exception) {
            signal.throwIfCanceled()
            null to null
        }
    }

    private fun archiveInfo(file: File): PackageInfo? = runCatching {
        @Suppress("DEPRECATION")
        packageManager.getPackageArchiveInfo(file.absolutePath, 0)
    }.getOrNull()

    private fun readLabel(info: PackageInfo?, file: File): String? = runCatching {
        val app = info?.applicationInfo ?: return null
        app.sourceDir = file.absolutePath
        app.publicSourceDir = file.absolutePath
        app.loadLabel(packageManager).toString().cleanText()
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun installedRelation(packageName: String, version: Long, signing: Signing): InstalledRelation {
        val installed = try {
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
                else PackageManager.GET_SIGNATURES
            packageManager.getPackageInfo(packageName, flags)
        } catch (_: PackageManager.NameNotFoundException) {
            return InstalledRelation.UNKNOWN
        } catch (_: SecurityException) {
            return InstalledRelation.UNKNOWN
        }
        val signatures = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.apkContentsSigners
            else installed.signatures
        val current = signatures.orEmpty().map { sha256(it.toByteArray()).hex() }.toSet()
        if (current.isNotEmpty() && signing.current != current) {
            val history = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.signingCertificateHistory
                else null
            val installedHistory = history.orEmpty().map { sha256(it.toByteArray()).hex() }.toSet()
            val canBeRelated = Build.VERSION.SDK_INT >= 28 && current.size == 1 && signing.current.size == 1 &&
                (current.any(signing.history::contains) || signing.current.any(installedHistory::contains))
            if (!canBeRelated) return InstalledRelation.SIGNATURE_CONFLICT
        }
        val installedVersion = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode
            else installed.versionCode.toLong()
        return when {
            version > installedVersion -> InstalledRelation.UPDATE
            version == installedVersion -> InstalledRelation.REINSTALL
            else -> InstalledRelation.DOWNGRADE
        }
    }

    private fun readSigning(file: File): Signing = inspectAt(InvalidPackageStage.APK_SIGNATURE) {
        val api = Build.VERSION.SDK_INT
        val result = ApkVerifier.Builder(file).setMinCheckedPlatformVersion(api)
            .setMaxCheckedPlatformVersion(api).build().verify()
        if (!result.isVerified || result.signerCertificates.isEmpty()) reject(PackageProblem.INVALID)
        Signing(
            result.signerCertificates.map { sha256(it.encoded).hex() }.toSet(),
            result.signingCertificateLineage?.certificatesInLineage.orEmpty().map { sha256(it.encoded).hex() }.toSet(),
        )
    }

    private data class StagedSource(val file: File, val name: String?, val digest: ByteArray)

    private data class Part(val file: File, val digest: ByteArray, val apk: Apk, val metadata: ApkMetadata)

    private data class Signing(val current: Set<String>, val history: Set<String>)

    private data class BundleMetadata(val format: PackageFormat, val manifest: JSONObject?, val assets: List<String>) {
        fun assetCount(packageName: String): Int {
            validateAssetPaths(packageName, assets)
            val declaredPackage = manifest?.optString("package_name").orEmpty()
            if (declaredPackage.isNotEmpty() && declaredPackage != packageName) reject(PackageProblem.INVALID)
            val expansions = manifest?.optJSONArray("expansions")
            if (manifest?.has("expansions") == true && expansions == null) reject(PackageProblem.INVALID)
            if (expansions != null) {
                val seen = mutableSetOf<String>()
                for (index in 0 until expansions.length()) {
                    val expansion = expansions.optJSONObject(index) ?: reject(PackageProblem.INVALID)
                    val file = expansion.optString("file")
                    val target = "Android/obb/$packageName/${file.substringAfterLast('/')}"
                    val location = expansion.optString("install_location")
                    if (file !in assets || !seen.add(file) || expansion.optString("install_path") != target ||
                        (location.isNotEmpty() && location != "EXTERNAL_STORAGE")
                    ) reject(PackageProblem.INVALID)
                }
            }
            return assets.size
        }
    }

    private companion object {
        val LOCAL_DOCUMENT_PROVIDERS = setOf(
            "com.android.externalstorage.documents", "com.android.providers.downloads.documents",
            "com.android.providers.media.documents",
        )
        const val MAX_APK_ENTRIES = 32_768
        const val MAX_BUNDLE_ENTRIES = 512
        const val MAX_JSON_BYTES = 256 * 1024
    }
}

// Stage only in space already free. Inspecting a file must not evict other apps' caches.
@SuppressLint("UsableSpace")
private fun hasStagingSpace(directory: File?, bytes: Long = 0): Boolean =
    directory != null && bytes <= directory.usableSpace - STORAGE_RESERVE

private fun ensureSpace(directory: File, bytes: Long) {
    if (!hasStagingSpace(directory, bytes)) reject(PackageProblem.STORAGE)
}

private suspend fun fileDigest(file: File): ByteArray {
    val scope = currentCoroutineContext()
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            scope.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest()
}

private fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }

/** Keep the extension and distinguishable suffix even when a document provider supplies an oversized name. */
fun safeDisplayFileName(name: String?): String? {
    if (name == null) return null
    val bounded = if (name.length <= 255) name else {
        name.take(127).dropLastWhile(Char::isHighSurrogate) + "…" + name.takeLast(127).dropWhile(Char::isLowSurrogate)
    }
    return bounded.stripControls()
}

private fun String?.cleanText(): String? = this?.take(160)?.stripControls()

private fun String.stripControls(): String? = filterNot {
    it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt()
}.trim().takeIf(String::isNotBlank)

private fun String?.hasExtension(extension: String): Boolean =
    this?.substringAfterLast('.', "")?.equals(extension, ignoreCase = true) == true

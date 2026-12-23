package app.pwhs.core.install

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.AssetFileDescriptor
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.Process
import android.os.CancellationSignal
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.core.app.LocaleManagerCompat
import com.android.apksig.ApkVerifier
import com.android.apksig.util.DataSources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.solrudev.ackpine.splits.Apk
import ru.solrudev.ackpine.splits.ApkSplits.validate
import ru.solrudev.ackpine.splits.SplitPackage.Companion.toSplitPackage
import ru.solrudev.ackpine.splits.get
import java.io.Closeable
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

/** File hints and manifest details available while an installation plan is being verified. */
data class PackageInspectionPreview(
    val filename: String?,
    val sizeBytes: Long?,
    val format: PackageFormat? = null,
    val version: String? = null,
    val minSdk: Int? = null,
    val packageName: String? = null,
)

/** Inspects a stable private snapshot of a user-selected package or a single coherent APK set. */
class PackageInspector(context: Context) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver
    private val packageManager = this.context.packageManager
    private val root = File(this.context.noBackupFilesDir, "installer-staging")
    private val bundleWorkers = Dispatchers.IO.limitedParallelism(2)

    /** Reports source and manifest details on IO before the package is ready to install. */
    suspend fun inspect(
        sources: List<Uri>,
        onBundleUnpacking: suspend (Boolean) -> Unit = {},
        onPreview: (PackageInspectionPreview) -> Unit = {},
    ): PackagePlan = inspect(sources, localBundle = null, onBundleUnpacking, onPreview)

    /** Snapshots the APKs from a resolved local bundle without copying unrelated payloads. */
    suspend fun inspectLocalBundle(
        source: Uri,
        bundle: File,
        onBundleUnpacking: suspend (Boolean) -> Unit = {},
        onPreview: (PackageInspectionPreview) -> Unit = {},
    ): PackagePlan = inspect(listOf(source), bundle, onBundleUnpacking, onPreview)

    /** Verifies the selected archive against the installed app. A null result means the package IDs differ. */
    suspend fun uninstallRelation(source: Uri, packageName: String, localFile: File?): InstalledRelation? =
        withContext(Dispatchers.IO) {
            if (localFile != null && localFile.extension.equals("apk", ignoreCase = true) &&
                matchesInstalledApk(localFile, packageName)
            ) return@withContext InstalledRelation.REINSTALL

            val bundle = localFile?.takeIf { packageFileFormat(it.name) in packageBundleFormats }
            val inspected = inspect(listOf(source), bundle) {}
            try {
                if (inspected.packageName == packageName) installedRelation(inspected) else null
            } finally {
                withContext(NonCancellable) { runCatching { discard(inspected.operationId) } }
            }
        }

    private suspend fun inspect(
        sources: List<Uri>, localBundle: File?, onBundleUnpacking: suspend (Boolean) -> Unit = {}, onPreview: (PackageInspectionPreview) -> Unit,
    ): PackagePlan {
        val requested = sources.toList()
        if (requested.isEmpty()) reject(PackageProblem.UNREADABLE)
        if (requested.size > MAX_SELECTED_APKS) reject(PackageProblem.TOO_LARGE)
        if (requested.toSet().size != requested.size) reject(PackageProblem.INVALID)
        val operationId = UUID.randomUUID()
        val directory = stagingDir(operationId)
        try {
            return withContext(Dispatchers.IO) {
                if (!directory.mkdirs()) reject(PackageProblem.STORAGE)
                inspectStaged(operationId, requested, directory, onPreview, localBundle, onBundleUnpacking)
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

    /** Rechecks the installed package against the signing identity verified during inspection. */
    fun installedRelation(plan: PackagePlan): InstalledRelation = installedRelation(
        plan.packageName, plan.versionCode, Signing(plan.signerFingerprints.toSet(), plan.signerHistory),
    )

    fun installedRelation(
        packageName: String, versionCode: Long, signerFingerprints: List<String>, signerHistory: Set<String>,
    ): InstalledRelation = installedRelation(packageName, versionCode, Signing(signerFingerprints.toSet(), signerHistory))

    /** Checks a granted source without reading its archive payload. */
    suspend fun sourceRevision(source: Uri, localBundle: File?): String? = withContext(Dispatchers.IO) {
        try {
            val stamp = if (localBundle != null) packageSourceStamp(localBundle)
                else resolver.openAssetFileDescriptor(source, "r")?.use(::packageSourceStamp)
            stamp?.revision
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    suspend fun discard(operationId: UUID) {
        withContext(Dispatchers.IO) { stagingDir(operationId).deleteRecursively() }
    }

    /**
     * Review plans live in memory, so a snapshot left by an earlier process can never be used again.
     * A snapshot made by this process may belong to an inspection that is still running.
     */
    suspend fun prune(keep: Set<UUID>) {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val cutoff = if (Build.VERSION.SDK_INT >= 24) {
                // Older releases report folder times in whole seconds. Leave that much margin.
                now - (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) - 2_000
            } else now - TimeUnit.DAYS.toMillis(1)
            for (directory in root.listFiles().orEmpty()) {
                val operation = runCatching { UUID.fromString(directory.name) }.getOrNull() ?: continue
                if (operation !in keep && directory.lastModified() in 1 until cutoff) directory.deleteRecursively()
            }
        }
    }

    /** Reuse a verified snapshot only when the same readable regular file is still selected. */
    suspend fun canReuse(plan: PackagePlan): Boolean = withContext(Dispatchers.IO) {
        val stamp = plan.sourceStamp ?: return@withContext false
        val source = plan.sources.singleOrNull() ?: return@withContext false
        try {
            val current = resolver.openAssetFileDescriptor(source, "r")?.use(::packageSourceStamp)
            if (current != stamp) return@withContext false
            verify(plan)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    fun hasReusableSource(plan: PackagePlan): Boolean = plan.sourceStamp != null

    suspend fun verify(plan: PackagePlan) = withContext(Dispatchers.IO) {
        val directory = stagingDir(plan.operationId).canonicalFile
        try {
            for (file in plan.apkFiles) {
                if (!file.isFile || file.canonicalFile.parentFile != directory) {
                    reject(PackageProblem.CHANGED)
                }
                val stamp = plan.stagedApkStamps[file.name]
                // An unchanged read-only private snapshot was already signature-checked during inspection.
                if (stamp != null && stamp == readOnlyStagedApkStamp(file)) continue
                // A snapshot has a digest only when it could not be stamped. Without one, any change is final.
                val digest = plan.fileDigests[file.name] ?: reject(PackageProblem.CHANGED)
                if (!MessageDigest.isEqual(fileDigest(file), digest)) reject(PackageProblem.CHANGED)
            }
        } catch (_: IOException) {
            reject(PackageProblem.CHANGED)
        }
        ensureSpace(directory, plan.apkFiles.sumOf(File::length))
    }

    private suspend fun inspectStaged(
        operationId: UUID, sources: List<Uri>, directory: File, onPreview: (PackageInspectionPreview) -> Unit,
        localBundle: File?,
        onBundleUnpacking: suspend (Boolean) -> Unit,
    ): PackagePlan {
        val scope = currentCoroutineContext()
        val apkParts = ArrayList<Part>()
        var bundle: BundleMetadata? = null
        var sourceBytes = 0L
        var sourceName: String? = null
        var sourceStamp: PackageSourceStamp? = null
        if (localBundle != null) {
            // Only the extracted APKs need a private snapshot. Leave the outer archive and its assets in place.
            val before = packageSourceStamp(localBundle)
            PackageArchive.open(localBundle, MAX_APK_ENTRIES, scope::ensureActive).use { zip ->
                if (zip.entries.none { it.name == APK_MANIFEST && !it.isDirectory }) {
                    sourceBytes = localBundle.length()
                    sourceName = safeDisplayFileName(localBundle.name)
                    onPreview(PackageInspectionPreview(sourceName, sourceBytes))
                    bundle = extractBundle(zip, sourceName, sourceBytes, directory, apkParts, onBundleUnpacking, onPreview)
                    sourceStamp = before?.takeIf { it == packageSourceStamp(localBundle) }
                }
            }
        }
        var singleSourceDetails: Pair<String?, Long?>? = null
        if (bundle == null && sources.size == 1) {
            openSeekableBundle(sources.single()) { singleSourceDetails = it }?.use { source ->
                val before = packageSourceStamp(source.descriptor)
                source.descriptor.createInputStream().use { input ->
                    PackageArchive.open(input.channel, MAX_APK_ENTRIES, scope::ensureActive).use { zip ->
                        if (zip.entries.none { it.name == APK_MANIFEST && !it.isDirectory }) {
                            sourceBytes = source.sizeBytes
                            sourceName = source.filename
                            bundle = extractBundle(zip, sourceName, sourceBytes, directory, apkParts, onBundleUnpacking, onPreview)
                            sourceStamp = before?.takeIf { it == packageSourceStamp(source.descriptor) }
                        }
                    }
                }
            }
        }
        if (bundle == null) {
            val staged = ArrayList<StagedSource>(sources.size)
            for ((index, source) in sources.withIndex()) {
                val file = File(directory, "input-$index.apk")
                val input = copyFromProvider(source, file, singleSourceDetails, previewStandalone = sources.size == 1, onPreview)
                sourceBytes += input.file.length()
                staged.add(input)
            }
            sourceName = staged.first().name
            sourceStamp = staged.singleOrNull()?.sourceStamp
            for (input in staged) {
                PackageArchive.open(input.file, MAX_APK_ENTRIES, scope::ensureActive).use { zip ->
                    if (zip.entries.any { it.name == APK_MANIFEST && !it.isDirectory }) {
                        apkParts.add(readPart(input.file, input.digest, zip))
                    } else {
                        if (staged.size != 1) reject(PackageProblem.UNSUPPORTED)
                        bundle = extractBundle(zip, input.name, sourceBytes, directory, apkParts, onBundleUnpacking, onPreview)
                    }
                }
                if (bundle != null) input.file.delete()
            }
        }

        val apks = inspectAt(InvalidPackageStage.SPLIT_SET) { apkParts.map(Part::apk).validate() }
        val base = apks.filterIsInstance<Apk.Base>().singleOrNull() ?: reject(PackageProblem.MISSING_SPLITS)
        val preferred = apks.toSplitPackage().filterCompatible(context).get().toList().map { it.apk }
        // Ackpine keeps the highest-ranked language per module. Retain resources for the
        // user's other configured languages too, without changing ABI or density selection.
        val systemLocales = LocaleManagerCompat.getSystemLocales(context)
        val languages = (0 until systemLocales.size()).mapNotNullTo(hashSetOf()) { systemLocales[it]?.language }
        if (languages.isEmpty()) {
            val locales = androidx.core.os.ConfigurationCompat.getLocales(Resources.getSystem().configuration)
            for (index in 0 until locales.size()) locales[index]?.language?.let(languages::add)
        }
        val features = preferred.filterIsInstance<Apk.Feature>().mapTo(hashSetOf(), Apk.Feature::name)
        // TV downloads can be tailored to another device's locale. Available localization splits
        // remain valid resources and may be required by the base APK even if the TV uses another language.
        val tv = context.isTelevisionDevice()
        val localizations = apks.filterIsInstance<Apk.Localization>().filter {
            isApplicableLanguage(it.locale.language, it.configForSplit, languages, features, includeAllLanguages = tv)
        }
        val selected = preferred.filterNot { it is Apk.Localization } + localizations
        val byUri = apkParts.associateBy { it.apk.uri }
        val files = selected.map { byUri.getValue(it.uri) }
        val basePart = byUri.getValue(base.uri)
        val format = bundle?.format ?: if (sources.size > 1) PackageFormat.APK_SET else PackageFormat.APK
        onPreview(PackageInspectionPreview(
            sourceName, sourceBytes, format, base.versionName.cleanText() ?: base.versionCode.toString(),
            basePart.metadata.minSdk, base.packageName.takeUnless { bundle?.assets?.isNotEmpty() == true },
        ))
        validateDevice(basePart, apks, files)
        val obbCount = inspectAt(InvalidPackageStage.BUNDLE_METADATA) { bundle?.assetCount(base.packageName) ?: 0 }
        ensureSpace(directory, files.sumOf { it.file.length() })

        val baseSigning = if (bundle != null && files.size > 1) {
            val signatures = coroutineScope {
                files.map { part -> async(bundleWorkers) { part to readSigning(part.file) } }.awaitAll().toMap()
            }
            signatures.getValue(basePart).also { baseIdentity ->
                if (signatures.values.any { it.current != baseIdentity.current }) {
                    reject(PackageProblem.SIGNATURE_CONFLICT)
                }
            }
        } else {
            readSigning(basePart.file).also { baseIdentity ->
                for (part in files) {
                    scope.ensureActive()
                    if (part != basePart && readSigning(part.file).current != baseIdentity.current) {
                        reject(PackageProblem.SIGNATURE_CONFLICT)
                    }
                }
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
            filename = sourceName ?: if (sources.size == 1) "$label.${format.name.lowercase(Locale.ROOT)}" else label,
            format = format,
            sourceBytes = sourceBytes,
            label = label,
            packageName = base.packageName,
            versionName = version,
            versionCode = base.versionCode,
            minSdk = basePart.metadata.minSdk,
            targetSdk = basePart.metadata.targetSdk,
            apkFiles = files.map(Part::file),
            signerFingerprints = baseSigning.current.sorted(),
            signerHistory = baseSigning.history,
            installedRelation = relation,
            obbCount = obbCount,
            fileDigests = files.mapNotNull { part -> part.digest?.let { part.file.name to it } }.toMap(),
            stagedApkStamps = files.mapNotNull { part -> part.stamp?.let { part.file.name to it } }.toMap(),
            sourceStamp = sourceStamp,
            nativeAbis = reportedAbiNames(files.flatMap { it.metadata.nativeAbis }),
            launchActivity = files.firstNotNullOfOrNull { part ->
                part.metadata.launcherName?.let { launcherClassName(base.packageName, it) }
            },
        )
    }

    private suspend fun readPart(file: File, digest: ByteArray?, zip: PackageArchive): Part = inspectAt(InvalidPackageStage.APK_MANIFEST) {
        val metadata = readApkMetadata(zip)
        val apk = Apk.fromUri(Uri.fromFile(file), context) ?: reject(PackageProblem.INVALID)
        val stamp = if (STAMPS_STAGED_APKS && file.setReadOnly()) readOnlyStagedApkStamp(file) else null
        // The stamp is what the install step checks. Hash the snapshot only when it could not be stamped.
        Part(file, digest ?: if (stamp == null) fileDigest(file) else null, apk, metadata, stamp)
    }

    private suspend fun extractBundle(
        zip: PackageArchive,
        filename: String?,
        sourceBytes: Long,
        directory: File,
        output: MutableList<Part>,
        onBundleUnpacking: suspend (Boolean) -> Unit,
        onPreview: (PackageInspectionPreview) -> Unit,
    ): BundleMetadata {
        if (zip.entries.size > MAX_BUNDLE_ENTRIES) reject(PackageProblem.TOO_LARGE)
        val files = zip.entries.filterNot { it.isDirectory }
        val apkEntries = files.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkEntries.isEmpty()) reject(PackageProblem.UNSUPPORTED)
        if (apkEntries.size > MAX_SELECTED_APKS) reject(PackageProblem.TOO_LARGE)
        // Skip CPU splits Android would discard on this device. They are often the largest members.
        val redundant = redundantAbiMembers(apkEntries.map { it.name }, Build.SUPPORTED_ABIS.toList())
        ensureSpace(directory, apkEntries.indices.filterNot(redundant::containsKey).sumOf { apkEntries[it].size })
        val manifestEntry = files.firstOrNull { it.name == "manifest.json" }
        val manifest = manifestEntry?.let {
            inspectAt(InvalidPackageStage.BUNDLE_METADATA) { JSONObject(zip.read(it, MAX_JSON_BYTES).decodeToString()) }
        }
        val assetPaths = files.filter { it.name.endsWith(".obb", ignoreCase = true) }.map { it.name }
        val format = when {
            manifest != null || assetPaths.isNotEmpty() || filename.hasExtension("xapk") -> PackageFormat.XAPK
            filename.hasExtension("apkm") || files.any { it.name == "info.json" } -> PackageFormat.APKM
            else -> PackageFormat.APKS
        }
        suspend fun stage(index: Int): Part {
            val checkActive = currentCoroutineContext()::ensureActive
            val entry = apkEntries[index]
            val staged = File(directory, "part-$index.apk")
            val digest = try {
                zip.extract(entry, staged, hash = !STAMPS_STAGED_APKS, checkActive)
            } catch (error: IOException) {
                if (error !is PackageInspectionException && !hasStagingSpace(directory)) {
                    reject(PackageProblem.STORAGE)
                }
                if (error is PackageInspectionException && error.problem != PackageProblem.INVALID) throw error
                throw PackageInspectionException(InvalidPackageStage.ARCHIVE)
            }
            return PackageArchive.open(staged, MAX_APK_ENTRIES, checkActive).use { apk ->
                readPart(staged, digest, apk).also { part ->
                    val base = part.apk as? Apk.Base
                    if (base != null) onPreview(PackageInspectionPreview(
                        filename, sourceBytes, format, base.versionName.cleanText() ?: base.versionCode.toString(),
                        part.metadata.minSdk, base.packageName.takeIf { assetPaths.isEmpty() },
                    ))
                }
            }
        }
        onBundleUnpacking(true)
        val packageHint = manifest?.optString("package_name")?.takeIf {
            assetPaths.isEmpty() && it.length in 1..255 && ANDROID_PACKAGE_NAME.matches(it)
        }
        val baseEntry = apkEntries.firstOrNull { it.name.substringAfterLast('/').equals("base.apk", ignoreCase = true) }
            ?: apkEntries.singleOrNull()
        val earlyDetails = baseEntry?.let { candidate ->
            try {
                zip.storedApkPreview(candidate, currentCoroutineContext()::ensureActive)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The verified extraction remains authoritative if the preview cannot be read.
                null
            }
        }
        onPreview(PackageInspectionPreview(
            filename, sourceBytes, format, earlyDetails?.version, earlyDetails?.minSdk,
            (earlyDetails?.packageName ?: packageHint).takeIf { assetPaths.isEmpty() },
        ))
        // Each member has a positional archive stream and its own private target file.
        suspend fun stageAll(indices: List<Int>): Map<Int, Part> =
            if (indices.size == 1) mapOf(indices.single() to stage(indices.single())) else coroutineScope {
                // Start large payloads early.
                indices.sortedByDescending { apkEntries[it].size }
                    .associateWith { index -> async(bundleWorkers) { stage(index) } }
                    .mapValues { it.value.await() }
            }
        val staged = HashMap(stageAll(apkEntries.indices.filterNot(redundant::containsKey)))
        val namesHold = redundant.values.toSet().all { kept ->
            (staged[kept]?.apk as? Apk.Libs)?.abi?.name.equals(namedSplitAbi(apkEntries[kept].name), ignoreCase = true)
        }
        if (!namesHold) {
            ensureSpace(directory, redundant.keys.sumOf { apkEntries[it].size })
            staged += stageAll(redundant.keys.toList())
        }
        // Preserve archive order for split validation.
        output += apkEntries.indices.mapNotNull(staged::get)
        onBundleUnpacking(false)
        return BundleMetadata(format, manifest, assetPaths)
    }

    private fun validateDevice(base: Part, candidates: List<Apk>, selected: List<Part>) {
        val metadata = selected.map(Part::metadata)
        val featureNames = selected.mapNotNull { (it.apk as? Apk.Feature)?.name }.toSet()
        val configurationTargets = selected.mapNotNull { (it.apk as? Apk.ConfigSplit)?.configForSplit }
            .filter(String::isNotEmpty).toSet()
        val api = Build.VERSION.SDK_INT
        val minimumTarget = when {
            api >= 35 -> 24
            api == 34 -> 23
            else -> 1
        }
        val requiredSdk = metadata.maxOf { it.minSdk ?: 1 }
        if (requiredSdk > api) throw PackageInspectionException(SdkCompatibilityIssue.MinimumVersion(api, requiredSdk))
        val targetSdk = base.metadata.targetSdk ?: minimumTarget
        if (targetSdk < minimumTarget) throw PackageInspectionException(SdkCompatibilityIssue.OutdatedTarget(api, targetSdk, minimumTarget))

        val abiSplits = candidates.filterIsInstance<Apk.Libs>().groupBy { it.configForSplit }
        val incompatibleSplitAbis = abiSplits.values
            .filter { group -> group.none { it.isCompatible(context) } }
            .flatten().map { split ->
                when (val name = split.abi.name.lowercase(Locale.ROOT)) {
                    "arm64_v8a", "armeabi_v7a" -> name.replace('_', '-')
                    else -> name
                }
            }
        validateNativeCompatibility(metadata, incompatibleSplitAbis, Build.SUPPORTED_ABIS.toList())

        // A filtered ABI or SDK-incompatible split can also appear missing. Report the device
        // compatibility error first, while still enforcing all required split types and dependencies.
        validateSplitRequirements(base.metadata, metadata, featureNames, configurationTargets)
    }

    private suspend fun openSeekableBundle(
        source: Uri, onSourceDetails: (Pair<String?, Long?>) -> Unit,
    ): ProviderBundle? = suspendCancellableCoroutine { continuation ->
        if (source.scheme != ContentResolver.SCHEME_CONTENT || source.authority.isNullOrBlank()) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { runCatching { signal.cancel() } }
        val details = readSourceDetails(source, signal)
        onSourceDetails(details)
        val name = details.first
        val descriptor = if (name != null && packageFileFormat(name) in packageBundleFormats) {
            try {
                resolver.openAssetFileDescriptor(source, "r", signal)
            } catch (_: Exception) {
                null
            }
        } else null
        val size = descriptor?.let {
            // Only hand the ZIP reader full regular files. Pipes and file slices use the bounded copy path.
            runCatching {
                val stat = Os.fstat(it.fileDescriptor)
                stat.st_size.takeIf { bytes ->
                    OsConstants.S_ISREG(stat.st_mode) && bytes > 0 && it.startOffset == 0L && it.length == bytes
                }
            }.getOrNull()
        }
        if (descriptor != null && size != null && name != null) {
            continuation.resume(ProviderBundle(descriptor, name, size)) { _, bundle, _ -> bundle.close() }
        } else {
            descriptor?.close()
            continuation.resume(null)
        }
    }

    private suspend fun copyFromProvider(
        source: Uri, file: File, sourceDetails: Pair<String?, Long?>?, previewStandalone: Boolean,
        onPreview: (PackageInspectionPreview) -> Unit,
    ): StagedSource {
        if (source.scheme != ContentResolver.SCHEME_CONTENT || source.authority.isNullOrBlank()) {
            reject(PackageProblem.UNREADABLE)
        }
        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { runCatching { signal.cancel() } }
            try {
                val (name, size) = sourceDetails ?: readSourceDetails(source, signal)
                onPreview(PackageInspectionPreview(name, size))
                val directory = checkNotNull(file.parentFile)
                val digest = if (STAMPS_STAGED_APKS) null else MessageDigest.getInstance("SHA-256")
                val descriptor = try {
                    resolver.openAssetFileDescriptor(source, "r", signal) ?: reject(PackageProblem.TEMPORARY_READ)
                } catch (_: FileNotFoundException) {
                    // Cloud providers can use FileNotFoundException for temporary network failures.
                    reject(if (source.authority in LOCAL_DOCUMENT_PROVIDERS) PackageProblem.UNREADABLE else PackageProblem.TEMPORARY_READ)
                }
                var sourceStamp: PackageSourceStamp? = null
                descriptor.use { handle ->
                    val before = packageSourceStamp(handle)
                    val length = handle.length
                    ensureSpace(directory, length.coerceAtLeast(0))
                    handle.createInputStream().use { input ->
                        val format = name?.let(::packageFileFormat)
                        if (previewStandalone && (format == null || format == "APK") && length > 0 &&
                            OsConstants.S_ISREG(Os.fstat(handle.fileDescriptor).st_mode)
                        ) {
                            val channel = input.channel
                            val position = channel.position()
                            try {
                                val apk = DataSources.asDataSource(channel, handle.startOffset, length)
                                val preview = readSeekableApkPreview(apk, continuation.context::ensureActive)
                                if (preview != null) onPreview(PackageInspectionPreview(
                                    name, length, PackageFormat.APK, preview.version, preview.minSdk,
                                    preview.packageName.takeUnless { preview.requiresAdditionalApks },
                                ))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                // Some providers expose an unreadable directory or non-APK content. Stream normally.
                            } finally {
                                // Apksig uses the same channel's file position for its reads.
                                channel.position(position)
                            }
                        }
                        file.outputStream().use { output ->
                            var total = 0L
                            var nextSpaceCheck = 0L
                            val buffer = ByteArray(256 * 1024)
                            while (true) {
                                continuation.context.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (count == 0) reject(PackageProblem.TEMPORARY_READ)
                                total += count
                                if (total >= nextSpaceCheck) {
                                    ensureSpace(directory, count.toLong() + 8 * MIB)
                                    nextSpaceCheck = total + 8 * MIB
                                }
                                output.write(buffer, 0, count)
                                digest?.update(buffer, 0, count)
                            }
                        }
                        sourceStamp = before?.takeIf { it == packageSourceStamp(handle) }
                    }
                }
                continuation.resume(StagedSource(file, name, digest?.digest(), sourceStamp))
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

    private suspend fun matchesInstalledApk(selected: File, packageName: String): Boolean {
        val installed = installedBaseApk(packageName) ?: return false
        val bytes = selected.length()
        if (bytes <= 0 || bytes != installed.length()) return false
        return try {
            // Android already verified the installed APK. Equality also proves the selected package's identity.
            MessageDigest.isEqual(fileDigest(selected, bytes), fileDigest(installed, bytes)) &&
                installedBaseApk(packageName) == installed
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun installedBaseApk(packageName: String): File? = try {
        val installed = packageManager.getApplicationInfo(packageName, 0)
        installed.sourceDir?.takeIf { installed.splitSourceDirs.isNullOrEmpty() }?.let(::File)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }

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
        val current = installed.apkSignerFingerprints().toSet()
        if (current.isEmpty()) return InstalledRelation.UNKNOWN
        if (signing.current != current) {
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

    private data class ProviderBundle(
        val descriptor: AssetFileDescriptor, val filename: String, val sizeBytes: Long,
    ) : Closeable {
        override fun close() = descriptor.close()
    }

    private data class StagedSource(
        val file: File, val name: String?, val digest: ByteArray?, val sourceStamp: PackageSourceStamp?,
    )

    private data class Part(
        val file: File, val digest: ByteArray?, val apk: Apk, val metadata: ApkMetadata, val stamp: StagedApkStamp?,
    )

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

private fun packageSourceStamp(descriptor: AssetFileDescriptor): PackageSourceStamp? {
    if (descriptor.startOffset != 0L) return null
    return packageSourceStamp { Os.fstat(descriptor.fileDescriptor) }?.takeIf { it.size == descriptor.length }
}

private fun packageSourceStamp(file: File): PackageSourceStamp? = packageSourceStamp { Os.stat(file.path) }

private inline fun packageSourceStamp(statFile: () -> android.system.StructStat): PackageSourceStamp? {
    if (Build.VERSION.SDK_INT < 27) return null
    val stat = try {
        statFile()
    } catch (_: ErrnoException) {
        return null
    }
    if (!OsConstants.S_ISREG(stat.st_mode) || stat.st_size <= 0L || stat.st_ino == 0L) return null
    return PackageSourceStamp(
        stat.st_dev, stat.st_ino, stat.st_size, stat.st_ctim.tv_sec, stat.st_ctim.tv_nsec,
        stat.st_mtim.tv_sec, stat.st_mtim.tv_nsec,
    )
}

private fun readOnlyStagedApkStamp(file: File): StagedApkStamp? {
    if (Build.VERSION.SDK_INT < 27) return null
    val stat = try {
        Os.lstat(file.path)
    } catch (_: ErrnoException) {
        return null
    }
    val writePermissions = OsConstants.S_IWUSR or OsConstants.S_IWGRP or OsConstants.S_IWOTH
    if (!OsConstants.S_ISREG(stat.st_mode) || stat.st_mode and writePermissions != 0 || stat.st_nlink != 1L) return null
    return StagedApkStamp(stat.st_dev, stat.st_ino, stat.st_size, stat.st_ctim.tv_sec, stat.st_ctim.tv_nsec)
}

// Stage only in space already free. Inspecting a file must not evict other apps' caches.
@SuppressLint("UsableSpace")
private fun hasStagingSpace(directory: File?, bytes: Long = 0): Boolean =
    directory != null && bytes <= directory.usableSpace - STORAGE_RESERVE

/**
 * From Android 8.1 a read-only private snapshot is identified by its inode stamp, which changes with
 * any later write. Hashing every staged byte a second time is then only needed on older releases.
 */
private val STAMPS_STAGED_APKS = Build.VERSION.SDK_INT >= 27

private fun ensureSpace(directory: File, bytes: Long) {
    if (!hasStagingSpace(directory, bytes)) reject(PackageProblem.STORAGE)
}

private suspend fun fileDigest(file: File, expectedBytes: Long = file.length()): ByteArray {
    val scope = currentCoroutineContext()
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        var remaining = expectedBytes
        while (true) {
            scope.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            remaining -= count
            if (remaining < 0) throw IOException("File size changed while reading")
            digest.update(buffer, 0, count)
        }
        if (remaining != 0L) throw IOException("File size changed while reading")
    }
    return digest.digest()
}

internal fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)

@Suppress("DEPRECATION")
fun PackageInfo.apkSignerFingerprints(): List<String> {
    val signatures = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else this.signatures
    return signatures.orEmpty().map { sha256(it.toByteArray()).hex() }.distinct().sorted()
}

internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }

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

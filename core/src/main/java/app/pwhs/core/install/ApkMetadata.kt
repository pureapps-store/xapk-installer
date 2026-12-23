package app.pwhs.core.install

import com.android.apksig.internal.apk.AndroidBinXmlParser
import java.nio.ByteBuffer
import java.util.Locale

internal const val APK_MANIFEST = "AndroidManifest.xml"
internal const val MANIFEST_BYTES = 2 * 1024 * 1024
private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
internal val ANDROID_PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*")

internal data class ApkManifestPreview(
    val identity: DevicePackagePreview,
    val splitName: String?,
    val featureSplit: Boolean,
    val configForSplit: String?,
    val splitRequired: Boolean,
    val requiredSplitTypes: Set<String>,
    val splitTypes: Set<String>,
    val dependencies: Set<String>,
)

internal fun readApkManifestPreview(manifest: ByteArray, checkActive: () -> Unit): ApkManifestPreview? {
    val parser = AndroidBinXmlParser(ByteBuffer.wrap(manifest))
    while (parser.next() != AndroidBinXmlParser.EVENT_END_DOCUMENT) {
        checkActive()
        if (parser.eventType != AndroidBinXmlParser.EVENT_START_ELEMENT) continue
        if (parser.depth != 1 || parser.name != "manifest" || parser.namespace.isNotEmpty()) return null
        val packageName = parser.attribute("package", "")
            ?.takeIf { it.length <= 255 && ANDROID_PACKAGE_NAME.matches(it) } ?: return null
        val splitName = parser.attribute("split", "")?.takeUnless(String::isEmpty)
        val featureSplit = parser.attribute("isFeatureSplit") == "true"
        val configForSplit = parser.attribute("configForSplit", "")?.takeUnless(String::isEmpty)
        val requiredTypes = parser.splitTypes("requiredSplitTypes")
        val providedTypes = parser.splitTypes("splitTypes")
        var splitRequired = parser.attribute("isSplitRequired") == "true"
        val versionName = parser.attribute("versionName")
        val versionCode = parser.attribute("versionCode")?.toLongOrNull()?.let { code ->
            val major = parser.attribute("versionCodeMajor")?.toLongOrNull() ?: 0L
            (major shl 32) or (code and 0xffffffffL)
        }
        val version = if (versionName == null) versionCode?.toString()
            else safeDisplayFileName(versionName.take(160)).takeUnless { it?.startsWith('@') == true }
        val dependencies = mutableSetOf<String>()
        var inApplication = false
        var minSdk: Int? = 1
        while (parser.next() != AndroidBinXmlParser.EVENT_END_DOCUMENT) {
            checkActive()
            if (parser.eventType == AndroidBinXmlParser.EVENT_END_ELEMENT && parser.depth == 1) {
                val identity = DevicePackagePreview(packageName, version, minSdk, versionCode = versionCode)
                return ApkManifestPreview(identity, splitName, featureSplit, configForSplit, splitRequired,
                    requiredTypes, providedTypes, dependencies)
            }
            if (parser.eventType != AndroidBinXmlParser.EVENT_START_ELEMENT || parser.namespace.isNotEmpty()) continue
            when (parser.depth) {
                2 -> {
                    inApplication = parser.name == "application"
                    if (parser.name == "uses-split") {
                        parser.attribute("name")?.takeIf(String::isNotBlank)?.let(dependencies::add)
                    }
                    if (parser.name == "uses-sdk") {
                        val minimum = parser.attribute("minSdkVersion")
                        minSdk = if (minimum == null) 1 else minimum.toIntOrNull()
                    }
                }
                3 -> if (inApplication && parser.name == "meta-data" &&
                    parser.attribute("name") == "com.android.vending.splits.required" &&
                    parser.attribute("value") == "true"
                ) splitRequired = true
            }
        }
    }
    return null
}

internal data class ApkMetadata(
    val minSdk: Int?,
    val targetSdk: Int?,
    val splitRequired: Boolean,
    val requiredSplitTypes: Set<String>,
    val splitTypes: Set<String>,
    val dependencies: Set<String>,
    val nativeAbis: Set<String>,
    val safeLabelResources: Boolean,
    val launcherName: String? = null,
)

internal fun readApkMetadata(archive: PackageArchive): ApkMetadata {
    val manifest = archive.entries.firstOrNull { it.name == APK_MANIFEST && !it.isDirectory }
        ?: reject(PackageProblem.INVALID)
    val parser = AndroidBinXmlParser(ByteBuffer.wrap(archive.read(manifest, MANIFEST_BYTES)))
    var foundManifest = false
    var inApplication = false
    var applicationEnabled = true
    var componentName: String? = null
    var readingFilter = false
    var mainAction = false
    var frontDoorCategory = false
    var launcherName: String? = null
    var minSdk: Int? = 1
    var targetSdk: Int? = 1
    var splitRequired = false
    var requiredTypes = emptySet<String>()
    var providedTypes = emptySet<String>()
    val features = mutableSetOf<String>()
    while (parser.next() != AndroidBinXmlParser.EVENT_END_DOCUMENT) {
        if (parser.eventType == AndroidBinXmlParser.EVENT_END_ELEMENT) {
            when (parser.depth) {
                2 -> inApplication = false
                3 -> componentName = null
                4 -> if (readingFilter) {
                    if (launcherName == null && mainAction && frontDoorCategory) launcherName = componentName
                    readingFilter = false
                }
            }
        }
        if (parser.eventType != AndroidBinXmlParser.EVENT_START_ELEMENT || parser.namespace.isNotEmpty()) continue
        when {
            parser.depth == 1 && parser.name == "manifest" -> {
                foundManifest = true
                requiredTypes = parser.splitTypes("requiredSplitTypes")
                providedTypes = parser.splitTypes("splitTypes")
                splitRequired = parser.attribute("isSplitRequired") == "true"
            }
            parser.depth == 2 && parser.name == "application" -> {
                inApplication = true
                applicationEnabled = parser.attribute("enabled") != "false"
            }
            parser.depth == 2 && parser.name == "uses-sdk" -> {
                // Preview codenames cannot be compared as integer API levels.
                val minimum = parser.attribute("minSdkVersion")
                val target = parser.attribute("targetSdkVersion")
                minSdk = if (minimum == null) 1 else minimum.toIntOrNull()
                targetSdk = if (target == null) minSdk else target.toIntOrNull()
            }
            parser.depth == 2 && parser.name == "uses-split" -> {
                features.add(parser.attribute("name")?.takeIf(String::isNotBlank) ?: reject(PackageProblem.INVALID))
            }
            inApplication && parser.depth == 3 && parser.name == "meta-data" -> {
                if (parser.attribute("name") == "com.android.vending.splits.required" &&
                    parser.attribute("value") == "true"
                ) splitRequired = true
            }
            inApplication && parser.depth == 3 && parser.name in LAUNCH_COMPONENTS -> {
                if (applicationEnabled && parser.attribute("enabled") != "false" &&
                    parser.attribute("exported") != "false"
                ) componentName = parser.attribute("name")
            }
            componentName != null && parser.depth == 4 && parser.name == "intent-filter" -> {
                readingFilter = true
                mainAction = false
                frontDoorCategory = false
            }
            readingFilter && parser.depth == 5 && parser.name == "action" -> {
                if (parser.attribute("name") == "android.intent.action.MAIN") mainAction = true
            }
            readingFilter && parser.depth == 5 && parser.name == "category" -> {
                if (parser.attribute("name") in LAUNCH_CATEGORIES) frontDoorCategory = true
            }
        }
    }
    if (!foundManifest) reject(PackageProblem.INVALID)
    val nativeAbis = archive.entries.asSequence().filter { it.name.startsWith("lib/") && it.name.endsWith(".so") }
        .mapNotNull { entry -> entry.name.split('/').takeIf { it.size == 3 }?.get(1) }.toSet()
    return ApkMetadata(
        minSdk, targetSdk, splitRequired, requiredTypes, providedTypes, features, nativeAbis,
        archive.entries.none { it.name == "resources.arsc" && it.size > 32 * MIB },
        launcherName,
    )
}

private val LAUNCH_COMPONENTS = setOf("activity", "activity-alias")
private val LAUNCH_CATEGORIES = setOf("android.intent.category.LAUNCHER", "android.intent.category.INFO")

internal fun launcherClassName(packageName: String, declaredName: String): String? {
    val fullName = when {
        declaredName.startsWith('.') -> packageName + declaredName
        '.' !in declaredName -> "$packageName.$declaredName"
        else -> declaredName
    }
    return fullName.takeIf { name ->
        name.length <= 512 && name.split('.').all { segment ->
            segment.isNotEmpty() && Character.isJavaIdentifierStart(segment[0]) &&
                segment.drop(1).all(Character::isJavaIdentifierPart)
        }
    }
}

private fun AndroidBinXmlParser.attribute(name: String, namespace: String = ANDROID_NS): String? {
    for (index in 0 until attributeCount) {
        if (getAttributeName(index) == name && getAttributeNamespace(index) == namespace) {
            return getAttributeStringValue(index)
        }
    }
    return null
}

private fun AndroidBinXmlParser.splitTypes(name: String): Set<String> =
    attribute(name)?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)?.toSet().orEmpty()

internal fun isApplicableLanguage(
    language: String,
    configForSplit: String,
    deviceLanguages: Set<String>,
    features: Set<String>,
    includeAllLanguages: Boolean = false,
): Boolean = (includeAllLanguages || language in deviceLanguages) &&
    (configForSplit.isEmpty() || configForSplit in features)

// Android's NativeLibraryHelper.findSupportedAbi examines all selected APK handles together.
// Explicit ABI configuration splits are selected separately for each module.
internal fun supportsNativePayloads(selected: List<ApkMetadata>, deviceAbis: Set<String>): Boolean =
    deviceAbis.isEmpty() || selected.all { it.nativeAbis.isEmpty() } ||
        selected.any { it.nativeAbis.any(deviceAbis::contains) }

// Show only recognized architecture identifiers from an untrusted archive.
internal fun reportedAbiNames(abis: Iterable<String>): List<String> =
    abis.filter { it in setOf("armeabi", "armeabi-v7a", "arm64-v8a", "x86", "x86_64", "mips", "mips64", "riscv64") }
        .distinct().sorted()

private val abiSplitNames = setOf("armeabi", "armeabi_v7a", "arm64_v8a", "x86", "x86_64", "mips", "mips64", "riscv64")

/** The CPU type an `…config.<abi>.apk` bundle member is named for, in Android's split spelling. */
internal fun namedSplitAbi(member: String): String? {
    val name = member.substringAfterLast('/').lowercase(Locale.ROOT).removeSuffix(".apk")
    return name.substringAfterLast('.').takeIf { it in abiSplitNames && name.substringBeforeLast('.').endsWith("config") }
}

/**
 * Maps each bundle member Android would not use on this device to the sibling it would use instead.
 * Only one CPU split per module is installed, so the others need not be extracted. Names are a
 * hint: the caller confirms that the retained sibling is the split its name claims.
 */
internal fun redundantAbiMembers(members: List<String>, deviceAbis: List<String>): Map<Int, Int> {
    val preference = deviceAbis.map { it.lowercase(Locale.ROOT).replace('-', '_') }
    val redundant = HashMap<Int, Int>()
    members.indices.filter { namedSplitAbi(members[it]) != null }
        .groupBy { members[it].substringAfterLast('/').lowercase(Locale.ROOT).removeSuffix(".apk").substringBeforeLast('.') }
        .values.forEach { siblings ->
            val best = siblings.filter { namedSplitAbi(members[it]) in preference }
                .minByOrNull { preference.indexOf(namedSplitAbi(members[it])) } ?: return@forEach
            // Two members claiming the preferred CPU type are ambiguous. Leave the whole module alone.
            if (siblings.count { namedSplitAbi(members[it]) == namedSplitAbi(members[best]) } != 1) return@forEach
            for (index in siblings) if (index != best) redundant[index] = best
        }
    return redundant
}

internal fun validateNativeCompatibility(
    selected: List<ApkMetadata>, incompatibleSplitAbis: List<String>, deviceAbis: List<String>,
) {
    if (incompatibleSplitAbis.isNotEmpty() || !supportsNativePayloads(selected, deviceAbis.toSet())) {
        val required = incompatibleSplitAbis.ifEmpty { selected.flatMap { it.nativeAbis } }
        throw PackageInspectionException(AbiCompatibilityIssue(reportedAbiNames(required), deviceAbis.distinct()))
    }
}

internal fun validateSplitRequirements(
    base: ApkMetadata,
    selected: List<ApkMetadata>,
    features: Set<String>,
    configurationTargets: Set<String>,
) {
    val provided = selected.flatMap { it.splitTypes }.toSet()
    if ((base.splitRequired && selected.size <= 1) || !features.containsAll(configurationTargets) ||
        selected.any { !features.containsAll(it.dependencies) || !provided.containsAll(it.requiredSplitTypes) }
    ) reject(PackageProblem.MISSING_SPLITS)
}

internal fun validateAssetPaths(packageName: String, assets: List<String>) {
    val obbName = Regex("(?:main|patch)\\.[0-9]+\\.${Regex.escape(packageName)}\\.obb")
    val names = mutableSetOf<String>()
    for (path in assets) {
        val name = path.substringAfterLast('/')
        if (!obbName.matches(name) || (path != name && path != "Android/obb/$packageName/$name") ||
            !names.add(name)
        ) reject(PackageProblem.INVALID)
    }
}

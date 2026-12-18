package app.pwhs.core.install

import ru.solrudev.ackpine.exceptions.NoBaseApkException
import java.io.IOException
import java.util.concurrent.CancellationException

enum class PackageProblem {
    UNREADABLE,
    TEMPORARY_READ,
    INVALID,
    UNSUPPORTED,
    TOO_LARGE,
    STORAGE,
    MISSING_SPLITS,
    MISMATCHED_SPLITS,
    INCOMPATIBLE_ABI,
    INCOMPATIBLE_SDK,
    SIGNATURE_CONFLICT,
    DOWNGRADE,
    CHANGED,
}

internal enum class InvalidPackageStage(val code: String) {
    ARCHIVE("inspect_archive_structure"),
    APK_MANIFEST("inspect_apk_manifest"),
    BUNDLE_METADATA("inspect_bundle_metadata"),
    SPLIT_SET("inspect_split_identity"),
    APK_SIGNATURE("inspect_apk_signature"),
}

sealed interface SdkCompatibilityIssue {
    val deviceSdk: Int

    data class MinimumVersion(override val deviceSdk: Int, val requiredSdk: Int) : SdkCompatibilityIssue
    data class OutdatedTarget(override val deviceSdk: Int, val targetSdk: Int, val minimumTargetSdk: Int) : SdkCompatibilityIssue
}

data class AbiCompatibilityIssue(val requiredAbis: List<String>, val deviceAbis: List<String>)

class PackageInspectionException private constructor(
    val problem: PackageProblem,
    val diagnostic: String,
    val sdkIssue: SdkCompatibilityIssue? = null,
    val abiIssue: AbiCompatibilityIssue? = null,
) : IOException(problem.name) {
    constructor(problem: PackageProblem) : this(problem, "inspect_${problem.name.lowercase()}")
    internal constructor(issue: SdkCompatibilityIssue) : this(
        PackageProblem.INCOMPATIBLE_SDK, "inspect_incompatible_sdk", issue,
    )
    internal constructor(issue: AbiCompatibilityIssue) : this(
        PackageProblem.INCOMPATIBLE_ABI, "inspect_incompatible_abi", abiIssue = issue,
    )
    internal constructor(stage: InvalidPackageStage) : this(
        if (stage == InvalidPackageStage.SPLIT_SET) PackageProblem.MISMATCHED_SPLITS else PackageProblem.INVALID,
        stage.code,
    )
}

internal fun reject(problem: PackageProblem): Nothing = throw PackageInspectionException(problem)

/** Record only our fixed stage identifier. Parser exception text can contain untrusted filenames. */
internal inline fun <T> inspectAt(stage: InvalidPackageStage, read: () -> T): T {
    try {
        return read()
    } catch (error: Exception) {
        when (error) {
            is CancellationException -> throw error
            is NoBaseApkException -> reject(PackageProblem.MISSING_SPLITS)
            is PackageInspectionException -> if (error.problem != PackageProblem.INVALID) throw error
        }
        throw PackageInspectionException(stage)
    }
}

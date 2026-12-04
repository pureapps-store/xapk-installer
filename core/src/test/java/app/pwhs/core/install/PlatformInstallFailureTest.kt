package app.pwhs.core.install

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.solrudev.ackpine.installer.InstallFailure

class PlatformInstallFailureTest {
    @Test
    fun incompatibleStatusesRetainTheSpecificAndroidReason() {
        val reasons = mapOf(
            "INSTALL_FAILED_MISSING_SPLIT" to InstallProblem.MissingSplits,
            "INSTALL_FAILED_DEPRECATED_SDK_VERSION" to InstallProblem.AndroidVersion,
            "INSTALL_FAILED_NO_MATCHING_ABIS" to InstallProblem.AbiMismatch,
            "INSTALL_FAILED_MISSING_SHARED_LIBRARY" to InstallProblem.MissingSystemLibrary,
            "INSTALL_FAILED_USER_RESTRICTED" to InstallProblem.Blocked,
        )
        for ((code, problem) in reasons) {
            assertEquals(InstallUpdate(InstallStatus.Failed, problem, code),
                InstallFailure.Incompatible("$code: device-specific detail").asInstallUpdate())
        }
    }

    @Test
    fun diagnosticsExcludePackageNamesFilePathsAndUnknownCodes() {
        val invalid = InstallFailure.Invalid("INSTALL_FAILED_INVALID_APK: /private/storage/example.apk")
        assertEquals(InstallUpdate(InstallStatus.Failed, InstallProblem.Invalid, "INSTALL_FAILED_INVALID_APK"),
            invalid.asInstallUpdate())
        assertEquals(InstallUpdate(InstallStatus.Failed, InstallProblem.TestOnly, "INSTALL_FAILED_TEST_ONLY"),
            InstallFailure.Invalid("INSTALL_FAILED_TEST_ONLY").asInstallUpdate())
        for (message in listOf(null, "OEM: INSTALL_FAILED_VERSION_DOWNGRADE", "INSTALL_FAILED_PRIVATE_IDENTIFIER")) {
            assertEquals(InstallUpdate(InstallStatus.Failed, InstallProblem.Invalid),
                InstallFailure.Invalid(message).asInstallUpdate())
        }
    }

    @Test
    fun knownVerifierFailuresAreSeparateFromNativeCancellation() {
        val failed = InstallFailure.Aborted("INSTALL_FAILED_VERIFICATION_FAILURE: verification rejected")
        assertEquals(InstallUpdate(InstallStatus.Failed, InstallProblem.Invalid, "INSTALL_FAILED_VERIFICATION_FAILURE"),
            failed.asInstallUpdate())
        val timeout = InstallFailure.Aborted("INSTALL_FAILED_VERIFICATION_TIMEOUT")
        assertEquals(InstallUpdate(InstallStatus.Failed, InstallProblem.Timeout, "INSTALL_FAILED_VERIFICATION_TIMEOUT"),
            timeout.asInstallUpdate())
        assertEquals(InstallUpdate(InstallStatus.Canceled),
            InstallFailure.Aborted("INSTALL_FAILED_ABORTED: User rejected permissions").asInstallUpdate())
    }

    @Test
    fun stalledConfirmationFallbackReturnsAsCanceled() {
        assertEquals(InstallUpdate(InstallStatus.Canceled),
            InstallFailure.Generic("Session 123456 is dead.").asInstallUpdate())
        assertEquals(InstallUpdate(InstallStatus.Failed, InstallProblem.Other),
            InstallFailure.Generic("Package installer failed").asInstallUpdate())
    }
}

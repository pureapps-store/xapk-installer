package app.pwhs.core.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

class PackageRequirementsTest {
    private val base = ApkMetadata(
        minSdk = 24,
        targetSdk = 34,
        splitRequired = true,
        requiredSplitTypes = setOf("base__abi"),
        splitTypes = emptySet(),
        dependencies = emptySet(),
        nativeAbis = emptySet(),
        safeLabelResources = true,
    )
    private val abi = base.copy(splitRequired = false, requiredSplitTypes = emptySet(), splitTypes = setOf("base__abi"))
    private val example = "com.example.fixture"
    private val asset = "main.1.$example.obb"

    @Test fun skipsOnlyCpuSplitsThatAnotherMemberReplaces() {
        val members = listOf(
            "base.apk", "split_config.arm64_v8a.apk", "split_config.armeabi_v7a.apk", "split_config.x86_64.apk",
            "split_config.xhdpi.apk", "split_config.en.apk", "split_feature.config.x86.apk", "x86.apk",
        )
        assertEquals(mapOf(1 to 2, 3 to 2), redundantAbiMembers(members, listOf("armeabi-v7a", "armeabi")))
        assertEquals(mapOf(2 to 1, 3 to 1), redundantAbiMembers(members, listOf("arm64-v8a", "armeabi-v7a", "armeabi")))
        // Without a usable sibling every member is extracted so the CPU mismatch is still reported.
        assertEquals(emptyMap<Int, Int>(), redundantAbiMembers(members, listOf("riscv64")))
        assertEquals(
            emptyMap<Int, Int>(),
            redundantAbiMembers(listOf("config.x86.apk", "a/config.x86.apk", "config.arm64_v8a.apk"), listOf("x86")),
        )
        assertEquals("arm64_v8a", namedSplitAbi("splits/Config.ARM64_V8A.APK"))
        assertNull(namedSplitAbi("arm64_v8a.apk"))
    }

    @Test fun preservesFileSuffixAndStripsDirectionalControlsFromDisplayedNames() {
        val normal = "a".repeat(180) + "-for-tablet.xapk"
        assertEquals(normal, safeDisplayFileName(normal))
        assertEquals("notes.apk", safeDisplayFileName("notes\u202E.apk"))
        val oversized = "a".repeat(500) + "-for-tablet.xapk"
        assertEquals(oversized.take(127) + "…" + oversized.takeLast(127), safeDisplayFileName(oversized))
    }

    @Test fun acceptsBaseWithRequiredSplit() {
        validateSplitRequirements(base, listOf(base, abi), emptySet(), emptySet())
    }

    @Test fun includesSecondaryDeviceLanguageForBaseAndPresentFeatures() {
        val languages = linkedSetOf("ar", "en")
        assertTrue(isApplicableLanguage("ar", "", languages, setOf("maps")))
        assertTrue(isApplicableLanguage("en", "", languages, setOf("maps")))
        assertTrue(isApplicableLanguage("en", "maps", languages, setOf("maps")))
        assertFalse(isApplicableLanguage("en", "missing", languages, setOf("maps")))
        assertFalse(isApplicableLanguage("ja", "", languages, setOf("maps")))
    }

    @Test fun includesAvailableTvLanguagesForBaseAndPresentFeatures() {
        val languages = setOf("en")
        assertTrue(isApplicableLanguage("ar", "", languages, emptySet(), includeAllLanguages = true))
        assertTrue(isApplicableLanguage("ar", "maps", languages, setOf("maps"), includeAllLanguages = true))
        assertFalse(isApplicableLanguage("ar", "missing", languages, setOf("maps"), includeAllLanguages = true))
        assertFalse(isApplicableLanguage("ar", "", languages, emptySet()))
    }

    @Test fun matchesNativePayloadAcrossTheWholeSelectedPackage() {
        val arm = base.copy(nativeAbis = setOf("arm64-v8a"))
        val x86 = base.copy(nativeAbis = setOf("x86"))
        val device = setOf("arm64-v8a")
        assertTrue(supportsNativePayloads(listOf(base), device))
        assertTrue(supportsNativePayloads(listOf(x86, arm), device))
        assertTrue(supportsNativePayloads(listOf(arm, x86), device))
        assertFalse(supportsNativePayloads(listOf(base, x86), device))
        assertTrue(supportsNativePayloads(listOf(x86), emptySet()))
    }

    @Test fun reportsRequiredAndSupportedAbisForIncompatibleNativePayload() {
        val device = listOf("armeabi-v7a", "armeabi")
        val arm64 = base.copy(nativeAbis = setOf("arm64-v8a"))
        val failure = assertThrows(PackageInspectionException::class.java) {
            validateNativeCompatibility(listOf(arm64), emptyList(), device)
        }
        assertEquals(PackageProblem.INCOMPATIBLE_ABI, failure.problem)
        assertEquals(AbiCompatibilityIssue(listOf("arm64-v8a"), device), failure.abiIssue)
    }

    @Test fun reportsAnIncompatibleConfigurationSplitEvenWhenItWasNotSelected() {
        val device = listOf("armeabi-v7a")
        val failure = assertThrows(PackageInspectionException::class.java) {
            validateNativeCompatibility(listOf(base), listOf("arm64-v8a"), device)
        }
        assertEquals(AbiCompatibilityIssue(listOf("arm64-v8a"), device), failure.abiIssue)
        validateNativeCompatibility(listOf(base.copy(nativeAbis = device.toSet())), emptyList(), device)
    }

    @Test fun invalidDetailsIdentifyTheFailedStageAndPreserveOtherProblems() {
        for (stage in InvalidPackageStage.entries) {
            val invalid = assertThrows(PackageInspectionException::class.java) {
                inspectAt(stage) { throw IllegalArgumentException("private filename") }
            }
            val expected = if (stage == InvalidPackageStage.SPLIT_SET) PackageProblem.MISMATCHED_SPLITS else PackageProblem.INVALID
            assertEquals(expected, invalid.problem)
            assertEquals(stage.code, invalid.diagnostic)
        }
        val limit = assertThrows(PackageInspectionException::class.java) {
            inspectAt(InvalidPackageStage.ARCHIVE) { reject(PackageProblem.TOO_LARGE) }
        }
        assertEquals(PackageProblem.TOO_LARGE, limit.problem)
        assertThrows(CancellationException::class.java) {
            inspectAt(InvalidPackageStage.APK_SIGNATURE) { throw CancellationException() }
        }
    }

    @Test fun resolvesLauncherNamesWithinAnExplicitPackageIntent() {
        assertEquals("$example.MainActivity", launcherClassName(example, ".MainActivity"))
        assertEquals("$example.MainActivity", launcherClassName(example, "MainActivity"))
        assertEquals("org.app.MainActivity", launcherClassName(example, "org.app.MainActivity"))
        assertNull(launcherClassName(example, ""))
        assertNull(launcherClassName(example, "bad/name"))
        assertNull(launcherClassName(example, "bad..MainActivity"))
    }

    @Test fun rejectsAbsentBaseConfiguration() {
        val missing = assertThrows(PackageInspectionException::class.java) {
            validateSplitRequirements(base, listOf(base, abi.copy(splitTypes = emptySet())), emptySet(), emptySet())
        }
        assertEquals(PackageProblem.MISSING_SPLITS, missing.problem)
    }

    @Test fun rejectsAbsentFeatureDependency() {
        val nested = abi.copy(dependencies = setOf("maps"))
        val missing = assertThrows(PackageInspectionException::class.java) {
            validateSplitRequirements(base, listOf(base, nested), setOf("game"), emptySet())
        }
        assertEquals(PackageProblem.MISSING_SPLITS, missing.problem)
        validateSplitRequirements(base, listOf(base, nested), setOf("maps"), setOf("maps"))
    }

    @Test fun rejectsConfigurationTargetingMissingFeature() {
        val missing = assertThrows(PackageInspectionException::class.java) {
            validateSplitRequirements(base, listOf(base, abi), emptySet(), setOf("maps"))
        }
        assertEquals(PackageProblem.MISSING_SPLITS, missing.problem)
    }

    @Test fun acceptsOnlyAssociatedAndUnambiguousExpansionAssets() {
        validateAssetPaths(example, listOf("Android/obb/$example/$asset", "patch.2.$example.obb"))
        for (files in listOf(
            listOf("main.1.com.example.other.obb"),
            listOf("Android/obb/com.example.other/$asset"),
            listOf(asset, "Android/obb/$example/$asset"),
        )) {
            val invalid = assertThrows(PackageInspectionException::class.java) { validateAssetPaths(example, files) }
            assertEquals(PackageProblem.INVALID, invalid.problem)
        }
    }
}

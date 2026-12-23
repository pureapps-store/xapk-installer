package app.pwhs.universalinstaller.state

import app.pwhs.universalinstaller.presentation.product.InstalledPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class InstalledAppDetailsTest {
    @Test
    fun archiveSignerMustMatchInstalledCertificateOrItsSigningHistory() {
        val details = InstalledAppDetails("1.0", 24, null, emptyList(),
            signerFingerprints = listOf("current"), signerHistory = listOf("previous", "current"))
        assertTrue(details.matchesArchiveSigners(listOf("current")))
        assertTrue(details.matchesArchiveSigners(listOf("previous")))
        assertFalse(details.matchesArchiveSigners(listOf("different")))
        assertFalse(details.matchesArchiveSigners(emptyList()))
        assertFalse(details.matchesArchiveSigners(listOf("previous", "current")))
        assertFalse(details.copy(signerFingerprints = emptyList()).matchesArchiveSigners(listOf("previous")))
    }

    private val known = InstalledAppPreview(
        label = "Notes", canOpenApp = true,
        details = InstalledAppDetails("1.0", 24, 1_700_000_000_000L, emptyList()),
    )

    @Test
    fun incompleteReinstallReadKeepsPreviouslyKnownFacts() {
        val refreshed = known.copy(details = known.details?.copy(minSdk = null, firstInstalledAtMillis = null))
        assertEquals(known.details, refreshed.withKnownDetails(known).details)
        assertEquals(known.details, refreshed.copy(details = null).withKnownDetails(known).details)
    }

    @Test
    fun refreshedSdkAndGrantedPermissionsReplaceTheCachedValues() {
        val current = InstalledAppDetails(
            "2.0", 27, 1_700_000_000_000L, listOf(InstalledPermission("android.permission.CAMERA", "Camera", true)),
        )
        assertEquals(current, known.copy(details = current).withKnownDetails(known).details)
        val old = known.copy(details = known.details?.copy(permissions = current.permissions))
        assertEquals(emptyList<InstalledPermission>(), known.withKnownDetails(old).details?.permissions)
    }
}

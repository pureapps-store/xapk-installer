package app.pwhs.universalinstaller.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvInstallCheckTest {
    private val check = TvInstallCheck(12L, listOf("signer"), 100L)

    @Test fun requiresFreshInstallEvenForSameVersion() {
        assertFalse(check.matches(100L, 100L, 12L, listOf("signer")))
        assertFalse(check.matches(120L, 110L, 12L, listOf("signer")))
        assertTrue(check.matches(120L, 125L, 12L, listOf("signer")))
        assertTrue(check.copy(previousUpdate = null).matches(120L, 125L, 12L, listOf("signer")))
    }

    @Test fun rejectsWrongVersionOrSigner() {
        assertFalse(check.matches(120L, 125L, 13L, listOf("signer")))
        assertFalse(check.matches(120L, 125L, 12L, listOf("other")))
        assertFalse(check.copy(signers = emptyList()).matches(120L, 125L, 12L, emptyList()))
    }
}

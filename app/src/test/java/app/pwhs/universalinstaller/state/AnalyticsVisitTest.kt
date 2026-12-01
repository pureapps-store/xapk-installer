package app.pwhs.universalinstaller.state

import app.pwhs.universalinstaller.analytics.AnalyticsDuration
import app.pwhs.universalinstaller.analytics.AnalyticsReason
import app.pwhs.universalinstaller.presentation.product.ProductProblem
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.AnalyticsSize
import app.pwhs.universalinstaller.analytics.AnalyticsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsVisitTest {
    private val visit = AnalyticsVisit()
    private val opens = mutableListOf<AnalyticsSource>()
    private val views = mutableListOf<AnalyticsScreen>()
    private fun show(screen: AnalyticsScreen, enabled: Boolean = true) {
        visit.visible(screen, enabled, { _, source -> opens += source; opens.size == 1 }, views::add)
    }

    @Test fun launchAndRealReturnsEachCountOnceAcrossScreenChangesAndRotation() {
        visit.entry(AnalyticsSource.SHARE)
        show(AnalyticsScreen.REVIEW)
        show(AnalyticsScreen.REVIEW)
        show(AnalyticsScreen.INSTALL)
        show(AnalyticsScreen.INSTALL)
        show(AnalyticsScreen.RESULT)
        visit.leave()
        show(AnalyticsScreen.RESULT)
        assertEquals(listOf(AnalyticsSource.SHARE, AnalyticsSource.FOREGROUND), opens)
        assertEquals(listOf(AnalyticsScreen.REVIEW, AnalyticsScreen.INSTALL, AnalyticsScreen.RESULT, AnalyticsScreen.RESULT), views)
    }

    @Test fun optingInStartsAtCurrentScreenAndDiscardsEarlierEntry() {
        visit.entry(AnalyticsSource.OPEN_WITH)
        show(AnalyticsScreen.WELCOME, enabled = false)
        show(AnalyticsScreen.HOME, enabled = false)
        show(AnalyticsScreen.SETTINGS)
        show(AnalyticsScreen.SETTINGS)
        assertEquals(listOf(AnalyticsSource.OPT_IN), opens)
        assertEquals(listOf(AnalyticsScreen.SETTINGS), views)
    }

    @Test fun systemExcursionRestorationContinuesCurrentVisitWithoutDuplicateOpen() {
        visit.restoreSystemExcursion(AnalyticsScreen.REVIEW, first = true)
        show(AnalyticsScreen.REVIEW)
        show(AnalyticsScreen.RESULT)
        assertEquals(emptyList<AnalyticsSource>(), opens)
        assertEquals(listOf(AnalyticsScreen.RESULT), views)
    }

    @Test fun firstVisitEndsWhenUserLeavesAndSurvivesTheSystemPrompt() {
        show(AnalyticsScreen.HOME)
        assertTrue(visit.firstVisit)
        show(AnalyticsScreen.REVIEW)
        visit.restoreSystemExcursion(AnalyticsScreen.INSTALL, first = true)
        show(AnalyticsScreen.RESULT)
        assertTrue(visit.firstVisit)
        visit.leave()
        assertFalse(visit.firstVisit)
        show(AnalyticsScreen.HOME)
        assertFalse(visit.firstVisit)
    }

    @Test fun installPreparationReportsOnlyClosedFailureCategories() {
        assertEquals(AnalyticsReason.FILE_CHANGED, ProductProblem.Changed.analyticsReason())
        assertEquals(AnalyticsReason.STORAGE, ProductProblem.Storage.analyticsReason())
        assertEquals(AnalyticsReason.POLICY, ProductProblem.Permission.analyticsReason())
        assertEquals(AnalyticsReason.OTHER, ProductProblem.Unknown.analyticsReason())
    }

    @Test fun bucketsDiscardExactValuesAndSkipInvalidClockOrSize() {
        assertNull(AnalyticsDuration.fromMillis(-1))
        assertEquals(AnalyticsDuration.UNDER_5S, AnalyticsDuration.fromMillis(4999))
        assertEquals(AnalyticsDuration.UNDER_30S, AnalyticsDuration.fromMillis(5000))
        assertEquals(AnalyticsDuration.UNDER_2M, AnalyticsDuration.fromMillis(30000))
        assertEquals(AnalyticsDuration.TWO_MINUTES_OR_MORE, AnalyticsDuration.fromMillis(120000))
        assertNull(AnalyticsSize.fromBytes(-1))
        assertEquals(AnalyticsSize.UNDER_10_MIB, AnalyticsSize.fromBytes(1024))
        assertEquals(AnalyticsSize.UNDER_100_MIB, AnalyticsSize.fromBytes(10L * 1024 * 1024))
        assertEquals(AnalyticsSize.UNDER_1_GIB, AnalyticsSize.fromBytes(100L * 1024 * 1024))
        assertEquals(AnalyticsSize.ONE_GIB_OR_MORE, AnalyticsSize.fromBytes(1024L * 1024 * 1024))
    }
}

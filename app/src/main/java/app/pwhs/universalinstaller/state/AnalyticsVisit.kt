package app.pwhs.universalinstaller.state

import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.AnalyticsSource
import app.pwhs.universalinstaller.presentation.product.ProductPage

/** Retained by the ViewModel. An excursion into an Android-owned UI is part of the current visit. */
internal class AnalyticsVisit {
    var firstVisit = false
        private set
    var screen: AnalyticsScreen? = null
        private set
    private var pendingOpen: AnalyticsSource? = AnalyticsSource.LAUNCHER

    fun entry(source: AnalyticsSource) {
        if (pendingOpen != null && pendingOpen != AnalyticsSource.OPT_IN) pendingOpen = source
    }

    fun restoreSystemExcursion(destination: AnalyticsScreen, first: Boolean) {
        firstVisit = first
        screen = destination
        pendingOpen = null
    }

    fun leave() {
        firstVisit = false
        pendingOpen = AnalyticsSource.FOREGROUND
        screen = null
    }

    fun visible(
        destination: AnalyticsScreen,
        enabled: Boolean,
        open: (AnalyticsScreen, AnalyticsSource) -> Boolean,
        view: (AnalyticsScreen) -> Unit,
    ) {
        if (!enabled) {
            firstVisit = false
            pendingOpen = AnalyticsSource.OPT_IN
            screen = null
            return
        }
        if (screen == null) firstVisit = open(destination, pendingOpen ?: AnalyticsSource.FOREGROUND)
        pendingOpen = null
        if (destination != screen) {
            screen = destination
            view(destination)
        }
    }
}

internal fun ProductPage.analyticsScreen(welcome: Boolean = false): AnalyticsScreen = when (this) {
    is ProductPage.Home -> if (welcome) AnalyticsScreen.WELCOME else AnalyticsScreen.HOME
    is ProductPage.Files -> AnalyticsScreen.FILES
    is ProductPage.History -> AnalyticsScreen.HISTORY
    is ProductPage.Settings -> AnalyticsScreen.SETTINGS
    ProductPage.Help -> AnalyticsScreen.HELP
    ProductPage.Licenses -> AnalyticsScreen.LICENSES
    is ProductPage.Picker -> AnalyticsScreen.FOLDER
    is ProductPage.Reading -> AnalyticsScreen.INSPECTION
    is ProductPage.Review -> AnalyticsScreen.REVIEW
    is ProductPage.Progress -> AnalyticsScreen.INSTALL
    is ProductPage.Result -> AnalyticsScreen.RESULT
}

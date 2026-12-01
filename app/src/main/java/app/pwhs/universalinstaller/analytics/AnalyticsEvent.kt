package app.pwhs.universalinstaller.analytics

/** All traffic uses this closed vocabulary. Package metadata and user input are never event fields. */
internal enum class AnalyticsEvent(val wireName: String) {
    SCREEN("pageview"), APP_OPEN("App Open"), SEARCH_USED("Search Used"), SORT_CHANGED("Sort Changed"),
    PICKER_OPENED("Picker Opened"), PICKER_CANCELED("Picker Canceled"),
    FIRST_VISIT_ACTIVATED("First Visit Activated"),
    SELECTION_REJECTED("Selection Rejected"), INSTALL_REQUESTED("Install Requested"),
    INSPECTION_STARTED("Inspection Started"), INSPECTION_FINISHED("Inspection Finished"),
    REVIEW_LEFT("Review Left"), PERMISSION_OPENED("Install Permission Opened"),
    PERMISSION_RETURNED("Install Permission Returned"), INSTALL_STARTED("Install Started"),
    INSTALL_PREPARATION_FAILED("Install Preparation Failed"),
    CONFIRMATION_REQUESTED("Android Confirmation Requested"), INSTALL_FINISHED("Install Finished"),
    RETRY("Retry Selected"), RECOVERY("Recovery Selected"), FILE_SHARED("Share Requested"),
    FILE_EXPORTED("File Exported"), FILE_REMOVED("File Removed"), HISTORY_CLEARED("History Cleared"),
    HELP_ANSWER("Help Answer Opened"), APP_LAUNCH_REQUESTED("Installed App Open Requested"),
}

internal enum class AnalyticsScreen(val path: String) {
    WELCOME("/welcome"), HOME("/home"), FILES("/files"), HISTORY("/history"), SETTINGS("/settings"),
    HELP("/help"), LICENSES("/licenses"), FOLDER("/folder"), INSPECTION("/inspection"),
    REVIEW("/review"), INSTALL("/install"), RESULT("/result"),
}

internal enum class AnalyticsFormat { APK, XAPK, APKS, APKM, APK_SET }
internal enum class AnalyticsOutcome {
    FIRST_OPEN, RETURN_OPEN, READY, BLOCKED, GRANTED, DENIED, INSTALLED, PARTIAL, FAILED, CANCELED, UNKNOWN,
}
internal enum class AnalyticsReason {
    ACCESS, FILE_CHANGED, SESSION_BUSY, FORMAT, SPLITS, SIGNATURE, DOWNGRADE, DEVICE, STORAGE, SIZE, POLICY, EXTRA_DATA, OTHER,
}
internal enum class AnalyticsSource {
    OPT_IN, LAUNCHER, OPEN_WITH, SHARE, FOREGROUND, DOCUMENT, FOLDER, LIBRARY, RETRY,
    HELP_PACKAGES, HELP_INSTALLATION, HELP_HISTORY,
}
internal enum class AnalyticsDuration {
    UNDER_5S, UNDER_30S, UNDER_2M, TWO_MINUTES_OR_MORE;

    companion object {
        fun fromMillis(value: Long): AnalyticsDuration? = when {
            value < 0 -> null
            value < 5_000 -> UNDER_5S
            value < 30_000 -> UNDER_30S
            value < 120_000 -> UNDER_2M
            else -> TWO_MINUTES_OR_MORE
        }
    }
}

internal enum class AnalyticsSize {
    UNDER_10_MIB, UNDER_100_MIB, UNDER_1_GIB, ONE_GIB_OR_MORE;

    companion object {
        fun fromBytes(value: Long): AnalyticsSize? = when {
            value < 0 -> null
            value < 10L * 1024 * 1024 -> UNDER_10_MIB
            value < 100L * 1024 * 1024 -> UNDER_100_MIB
            value < 1024L * 1024 * 1024 -> UNDER_1_GIB
            else -> ONE_GIB_OR_MORE
        }
    }
}

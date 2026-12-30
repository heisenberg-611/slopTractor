package com.sloptractor.aifeed.logic

/** The newest published app version. */
data class AppRelease(val versionCode: Int, val versionName: String)

/** Everything detection looks for that can be updated without a new app version. */
class DetectionData(
    val version: Int,
    val contentLabels: List<String>,
    val profileLabels: List<String>,
    val keywords: List<String>,
    val screenIds: Map<TargetApp, List<String>>,
    val classifier: CaptionClassifier? = null,
    val latestApp: AppRelease? = null,
) {
    /** The app version to offer, or null if [installedVersionCode] is current. */
    fun newerApp(installedVersionCode: Int): AppRelease? =
        latestApp?.takeIf { it.versionCode > installedVersionCode }

    companion object {
        /** Used until a database is downloaded. */
        val BUILT_IN = DetectionData(
            version = 0,
            contentLabels = AiLabelMatcher.OFFICIAL_CONTENT_LABELS,
            profileLabels = AiLabelMatcher.OFFICIAL_PROFILE_LABELS,
            keywords = AiLabelMatcher.DEFAULT_KEYWORDS,
            screenIds = TargetApp.entries.associateWith { FeedScreenDetector.builtInScreenIds(it) },
        )
    }
}

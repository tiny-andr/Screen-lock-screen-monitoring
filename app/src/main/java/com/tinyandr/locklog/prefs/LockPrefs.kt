package com.tinyandr.locklog.prefs

import android.content.Context

/**
 * User preferences for the timeline view.
 * Everything is local to the app; nothing is written outside the app's own storage.
 */
class LockPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("locklog", Context.MODE_PRIVATE)

    /** Quick filter from the toolbar. */
    var filterEnabled: Boolean
        get() = prefs.getBoolean(KEY_FILTER_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_FILTER_ENABLED, value).apply()

    /** Selected threshold when [filterEnabled] is on. */
    var filterMs: Long
        get() = prefs.getLong(KEY_FILTER_MS, DEFAULT_FILTER_MS)
        set(value) = prefs.edit().putLong(KEY_FILTER_MS, value).apply()

    /** Setting: hide lock periods shorter than [HIDE_SHORT_MS]. On by default. */
    var hideShort: Boolean
        get() = prefs.getBoolean(KEY_HIDE_SHORT, true)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_SHORT, value).apply()

    /** Setting: hide the tag column at the bottom-right of every timeline record. Off by default. */
    var hideTags: Boolean
        get() = prefs.getBoolean(KEY_HIDE_TAGS, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_TAGS, value).apply()

    /** Setting: check the static update feed when the app starts. On by default. */
    var autoUpdateCheck: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_UPDATE_CHECK, value).apply()

    /** Version the user chose to skip; only this version is suppressed. */
    var skippedVersion: String
        get() = prefs.getString(KEY_SKIPPED_VERSION, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SKIPPED_VERSION, value).apply()

    /** Effective "show only periods at least this long" threshold, 0 = show everything. */
    fun thresholdMs(): Long = maxOf(
        if (hideShort) HIDE_SHORT_MS else 0L,
        if (filterEnabled) filterMs else 0L
    )

    companion object {
        const val HIDE_SHORT_MS = 30L * 60L * 1000L
        const val DEFAULT_FILTER_MS = 30L * 60L * 1000L

        /** Threshold choices offered in the filter sheet. */
        val FILTER_CHOICES = longArrayOf(
            5L * 60L * 1000L,
            10L * 60L * 1000L,
            30L * 60L * 1000L,
            60L * 60L * 1000L,
            2L * 60L * 60L * 1000L,
            4L * 60L * 60L * 1000L,
            8L * 60L * 60L * 1000L
        )

        private const val KEY_FILTER_ENABLED = "filter_enabled"
        private const val KEY_FILTER_MS = "filter_ms"
        private const val KEY_HIDE_SHORT = "hide_short"
        private const val KEY_HIDE_TAGS = "hide_tags"
        private const val KEY_AUTO_UPDATE_CHECK = "auto_update_check"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
    }
}

package com.tinyandr.locklog

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.tinyandr.locklog.data.RangeLog
import com.tinyandr.locklog.data.UsageLockLog
import com.tinyandr.locklog.databinding.ActivityMainBinding
import com.tinyandr.locklog.databinding.DialogFilterBinding
import com.tinyandr.locklog.databinding.DialogSettingsBinding
import com.tinyandr.locklog.prefs.LockPrefs
import com.tinyandr.locklog.ui.TimelineAdapter
import com.tinyandr.locklog.util.Times
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { LockPrefs(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val timelineAdapter = TimelineAdapter()

    private var loadToken = 0

    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        binding.timelineList.layoutManager = LinearLayoutManager(this)
        binding.timelineList.adapter = timelineAdapter
        binding.timelineList.itemAnimator = null

        binding.swipe.setOnRefreshListener { loadTimeline() }
        binding.btnGrant.setOnClickListener { openUsageSettings() }

        applyInsets()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val icon = if (prefs.filterEnabled) R.drawable.ic_filter_active else R.drawable.ic_filter
        menu.findItem(R.id.action_filter)?.icon = ContextCompat.getDrawable(this, icon)
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_filter -> {
            showFilterDialog()
            true
        }

        R.id.action_refresh -> {
            refresh()
            true
        }

        R.id.action_settings -> {
            showSettingsDialog()
            true
        }

        R.id.action_about -> {
            showAbout()
            true
        }

        else -> super.onOptionsItemSelected(item)
    }

    private fun refresh() {
        if (!UsageLockLog.hasUsageAccess(this)) {
            binding.swipe.isRefreshing = false
            renderPermissionNeeded()
            return
        }
        loadTimeline()
    }

    private fun loadTimeline() {
        val token = ++loadToken
        val now = System.currentTimeMillis()
        val today = Times.startOfDay(now)
        val from = Times.daysBack(today, RANGE_DAYS - 1)
        binding.swipe.isRefreshing = true
        worker.execute {
            val log = runCatching { UsageLockLog.readRangeCached(this, from, now) }.getOrNull()
            ui.post {
                if (token != loadToken || isFinishing || isDestroyed) return@post
                binding.swipe.isRefreshing = false
                if (log == null) {
                    Snackbar.make(binding.root, R.string.toast_read_failed, Snackbar.LENGTH_LONG).show()
                } else {
                    renderTimeline(log, from, now)
                }
            }
        }
    }

    private fun renderTimeline(log: RangeLog, from: Long, now: Long) {
        if (!log.hasAccess) {
            renderPermissionNeeded()
            return
        }
        binding.cardPermission.isVisible = false
        binding.timelineContainer.isVisible = true

        val today = Times.startOfDay(now)
        binding.tvTimelineTitle.text = getString(R.string.timeline_title)
        binding.tvTimelineRange.text = getString(
            R.string.timeline_range,
            Times.monthDay(from),
            Times.monthDay(today)
        )

        val threshold = prefs.thresholdMs()
        val ordered = log.sessions.sortedByDescending { it.lockedAt }
        val shown = if (threshold > 0L) {
            ordered.filter { (it.durationMs(now) ?: 0L) >= threshold }
        } else {
            ordered
        }
        val thresholdText = thresholdLabel(threshold)
        val shownTotal = shown.sumOf { it.durationMs(now) ?: 0L }
        val shownLong = shown.count { (it.durationMs(now) ?: 0L) >= RangeLog.LONG_LOCK_MS }

        binding.tvTimelineSummary.text = if (threshold > 0L) {
            getString(
                R.string.timeline_summary_filtered,
                shown.size,
                ordered.size,
                thresholdText,
                Times.durationCompact(shownTotal),
                shownLong
            )
        } else {
            getString(
                R.string.timeline_summary,
                ordered.size,
                Times.durationCompact(shownTotal),
                shownLong
            )
        }

        timelineAdapter.submit(shown, now, prefs.hideTags)
        val empty = shown.isEmpty()
        binding.timelineList.isVisible = !empty
        binding.tvTimelineEmpty.isVisible = empty
        binding.tvTimelineEmpty.text = if (threshold > 0L) {
            getString(R.string.timeline_empty_filtered, thresholdLabel(threshold))
        } else {
            getString(R.string.timeline_empty)
        }
        binding.tvFootnote.isVisible = true
        binding.tvFootnote.text = buildString {
            append(getString(R.string.timeline_summary_legend))
            append('\n')
            append(getString(if (log.inferred) R.string.footnote_inferred else R.string.footnote))
        }
    }

    private fun renderPermissionNeeded() {
        binding.cardPermission.isVisible = true
        binding.timelineContainer.isVisible = false
        binding.timelineList.isVisible = false
        binding.tvTimelineEmpty.isVisible = false
        binding.tvFootnote.isVisible = false
        binding.swipe.isRefreshing = false
    }

    private fun showFilterDialog() {
        val view = DialogFilterBinding.inflate(layoutInflater)
        view.swFilter.isChecked = prefs.filterEnabled
        buildFilterChips(view.chipFilter, prefs.filterMs)

        fun refreshHint() {
            val choice = selectedChipMs(view.chipFilter) ?: prefs.filterMs
            val threshold = effectiveThreshold(view.swFilter.isChecked, choice)
            view.tvFilterEffect.text = if (threshold <= 0L) {
                getString(R.string.filter_hint_none)
            } else {
                getString(R.string.filter_hint_effective, thresholdLabel(threshold))
            }
        }
        view.swFilter.setOnCheckedChangeListener { _, _ -> refreshHint() }
        view.chipFilter.setOnCheckedStateChangeListener { _, _ -> refreshHint() }
        refreshHint()

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.filter_title)
            .setView(view.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val choice = selectedChipMs(view.chipFilter) ?: prefs.filterMs
                prefs.filterEnabled = view.swFilter.isChecked
                prefs.filterMs = choice
                invalidateOptionsMenu()
                loadTimeline()
            }
            .show()
    }

    private fun showSettingsDialog() {
        val view = DialogSettingsBinding.inflate(layoutInflater)
        view.cbHideShort.isChecked = prefs.hideShort
        view.cbHideTags.isChecked = prefs.hideTags
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_title)
            .setView(view.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                prefs.hideShort = view.cbHideShort.isChecked
                prefs.hideTags = view.cbHideTags.isChecked
                invalidateOptionsMenu()
                loadTimeline()
            }
            .show()
    }

    private fun effectiveThreshold(filterEnabled: Boolean, choiceMs: Long): Long = maxOf(
        if (prefs.hideShort) LockPrefs.HIDE_SHORT_MS else 0L,
        if (filterEnabled) choiceMs else 0L
    )

    private fun buildFilterChips(group: com.google.android.material.chip.ChipGroup, selectedMs: Long) {
        group.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val fallback = if (selectedMs in LockPrefs.FILTER_CHOICES) selectedMs else LockPrefs.DEFAULT_FILTER_MS
        for (ms in LockPrefs.FILTER_CHOICES) {
            val chip = inflater.inflate(R.layout.chip_day, group, false) as Chip
            chip.id = View.generateViewId()
            chip.text = thresholdLabel(ms)
            chip.tag = ms
            group.addView(chip)
            chip.isChecked = ms == fallback
        }
    }

    private fun selectedChipMs(group: com.google.android.material.chip.ChipGroup): Long? {
        val checked = group.checkedChipId
        if (checked == View.NO_ID) return null
        return group.findViewById<Chip>(checked)?.tag as? Long
    }

    private fun thresholdLabel(ms: Long): String {
        val minutes = ms / 60_000L
        return if (minutes >= 60L && minutes % 60L == 0L) {
            getString(R.string.threshold_hours, (minutes / 60L).toInt())
        } else {
            getString(R.string.threshold_minutes, minutes.toInt())
        }
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.about_title)
            .setMessage(R.string.about_body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun openUsageSettings() {
        val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).setData(
            Uri.parse("package:$packageName")
        )
        runCatching { settingsLauncher.launch(direct) }
            .onFailure {
                runCatching {
                    settingsLauncher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
            }
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    private companion object {
        const val RANGE_DAYS = 7
    }
}

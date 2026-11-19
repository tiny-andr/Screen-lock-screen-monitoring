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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.tinyandr.locklog.data.DayLog
import com.tinyandr.locklog.data.RangeLog
import com.tinyandr.locklog.data.UsageLockLog
import com.tinyandr.locklog.databinding.ActivityMainBinding
import com.tinyandr.locklog.ui.SessionAdapter
import com.tinyandr.locklog.ui.TimelineAdapter
import com.tinyandr.locklog.util.Times
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val worker = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val dayAdapter = SessionAdapter()
    private val timelineAdapter = TimelineAdapter()

    private var selectedDay = Times.startOfDay(System.currentTimeMillis())
    private var mode = MODE_DAY
    private var chipsToday = 0L
    private var loadToken = 0

    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        savedInstanceState?.let {
            it.getLong(KEY_DAY, 0L).takeIf { day -> day > 0L }?.let { day -> selectedDay = day }
            mode = it.getInt(KEY_MODE, MODE_DAY)
        }

        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = dayAdapter
        binding.list.itemAnimator = null
        binding.timelineList.layoutManager = LinearLayoutManager(this)
        binding.timelineList.adapter = timelineAdapter
        binding.timelineList.itemAnimator = null

        binding.swipe.setOnRefreshListener { loadCurrent() }
        binding.btnGrant.setOnClickListener { openUsageSettings() }
        binding.viewSwitch.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val wanted = if (checkedId == R.id.btnModeTimeline) MODE_TIMELINE else MODE_DAY
            if (wanted != mode) {
                mode = wanted
                applyMode()
                loadCurrent()
            }
        }

        applyMode()
        applyInsets()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_DAY, selectedDay)
        outState.putInt(KEY_MODE, mode)
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_refresh -> {
            refresh()
            true
        }

        R.id.action_date -> {
            showDatePicker()
            true
        }

        R.id.action_about -> {
            showAbout()
            true
        }

        else -> super.onOptionsItemSelected(item)
    }

    private fun applyMode() {
        binding.dayContainer.isVisible = mode == MODE_DAY
        binding.timelineContainer.isVisible = mode == MODE_TIMELINE
        val id = if (mode == MODE_DAY) R.id.btnModeDay else R.id.btnModeTimeline
        if (binding.viewSwitch.checkedButtonId != id) binding.viewSwitch.check(id)
    }

    private fun refresh() {
        if (!UsageLockLog.hasUsageAccess(this)) {
            binding.swipe.isRefreshing = false
            renderPermissionNeeded()
            return
        }
        if (mode == MODE_DAY && chipsToday != Times.startOfDay(System.currentTimeMillis())) {
            buildChips()
        }
        loadCurrent()
    }

    private fun loadCurrent() {
        if (mode == MODE_DAY) loadDay() else loadTimeline()
    }

    private fun loadDay() {
        val token = ++loadToken
        val day = selectedDay
        val now = System.currentTimeMillis()
        binding.swipe.isRefreshing = true
        worker.execute {
            val log = runCatching { UsageLockLog.readDay(this, day, now) }.getOrNull()
            ui.post {
                if (token != loadToken || isFinishing || isDestroyed) return@post
                binding.swipe.isRefreshing = false
                if (log == null) {
                    Snackbar.make(binding.root, R.string.toast_read_failed, Snackbar.LENGTH_LONG).show()
                } else {
                    renderDay(log, now)
                }
            }
        }
    }

    private fun loadTimeline() {
        val token = ++loadToken
        val now = System.currentTimeMillis()
        val today = Times.startOfDay(now)
        val from = Times.daysBack(today, RANGE_DAYS - 1)
        binding.swipe.isRefreshing = true
        worker.execute {
            val log = runCatching { UsageLockLog.readRange(this, from, now) }.getOrNull()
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

    private fun renderDay(log: DayLog, now: Long) {
        if (!log.hasAccess) {
            renderPermissionNeeded()
            return
        }
        binding.cardPermission.isVisible = false
        binding.chipsScroll.isVisible = true
        binding.cardSummary.isVisible = true

        val today = Times.startOfDay(now)
        val title = buildString {
            append(Times.dateTitle(selectedDay))
            when (selectedDay) {
                today -> append(" · 今天")
                Times.daysBack(today, 1) -> append(" · 昨天")
            }
        }
        binding.tvDayTitle.text = title

        val firstLock = log.sessions.firstOrNull()?.lockedAt
        val lastUnlock = log.sessions.lastOrNull { it.unlockedAt != null || it.ongoing }
            ?.let { it.unlockedAt ?: now }
        binding.tvDaySub.text = if (firstLock == null) {
            getString(R.string.day_sub_empty)
        } else {
            getString(
                R.string.day_sub,
                Times.clock(firstLock),
                lastUnlock?.let { Times.clock(it) } ?: getString(R.string.duration_unknown)
            )
        }

        binding.tvLockCount.text = log.sessions.size.toString()
        binding.tvLockTotal.text = Times.durationCompact(log.totalLockedMs(now))
        binding.tvLockLongest.text = Times.durationCompact(log.longestMs(now))

        dayAdapter.submit(log.sessions, now)
        val empty = log.sessions.isEmpty()
        binding.list.isVisible = !empty
        binding.tvEmpty.isVisible = empty
        binding.tvEmptyHint.isVisible = empty
        binding.tvFootnote.isVisible = true
        binding.tvFootnote.text =
            getString(if (log.inferred) R.string.footnote_inferred else R.string.footnote)
    }

    private fun renderTimeline(log: RangeLog, from: Long, now: Long) {
        if (!log.hasAccess) {
            renderPermissionNeeded()
            return
        }
        binding.cardPermission.isVisible = false

        val today = Times.startOfDay(now)
        binding.tvTimelineTitle.text = getString(R.string.timeline_title)
        binding.tvTimelineRange.text = getString(
            R.string.timeline_range,
            Times.monthDay(from),
            Times.monthDay(today)
        )
        binding.tvTimelineSummary.text = getString(
            R.string.timeline_summary,
            log.sessions.size,
            Times.durationCompact(log.totalLockedMs(now)),
            log.longSessions(now)
        )

        // Newest first.
        val ordered = log.sessions.sortedByDescending { it.lockedAt }
        timelineAdapter.submit(ordered, now)
        val empty = ordered.isEmpty()
        binding.timelineList.isVisible = !empty
        binding.tvTimelineEmpty.isVisible = empty
        binding.tvFootnote.isVisible = true
        binding.tvFootnote.text = buildString {
            append(getString(R.string.timeline_summary_legend))
            append('\n')
            append(getString(if (log.inferred) R.string.footnote_inferred else R.string.footnote))
        }
    }

    private fun renderPermissionNeeded() {
        binding.cardPermission.isVisible = true
        binding.cardSummary.isVisible = false
        binding.chipsScroll.isVisible = false
        binding.list.isVisible = false
        binding.tvEmpty.isVisible = false
        binding.tvEmptyHint.isVisible = false
        binding.timelineList.isVisible = false
        binding.tvTimelineEmpty.isVisible = false
        binding.tvFootnote.isVisible = false
        binding.swipe.isRefreshing = false
    }

    private fun buildChips() {
        val today = Times.startOfDay(System.currentTimeMillis())
        chipsToday = today
        val days = ArrayList<Long>(8)
        for (offset in 0..6) days.add(Times.daysBack(today, offset))
        if (selectedDay !in days) days.add(0, selectedDay)

        binding.chipGroup.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (day in days) {
            val chip = inflater.inflate(R.layout.chip_day, binding.chipGroup, false) as Chip
            chip.id = View.generateViewId()
            chip.text = Times.chipLabel(day, today)
            chip.tag = day
            chip.setOnClickListener { view ->
                val picked = view.tag as Long
                if (picked != selectedDay) {
                    selectedDay = picked
                    loadDay()
                }
            }
            binding.chipGroup.addView(chip)
            chip.isChecked = day == selectedDay
        }
    }

    private fun showDatePicker() {
        val constraints = CalendarConstraints.Builder()
            .setEnd(utcMidnight(System.currentTimeMillis()))
            .build()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(getString(R.string.action_date))
            .setSelection(utcMidnight(selectedDay))
            .setCalendarConstraints(constraints)
            .build()
        picker.addOnPositiveButtonClickListener { selection ->
            selectedDay = Times.startOfDay(localFromUtcMidnight(selection))
            mode = MODE_DAY
            applyMode()
            buildChips()
            loadDay()
        }
        picker.show(supportFragmentManager, "date")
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

    private fun utcMidnight(localDayMs: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = localDayMs }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                local.get(Calendar.YEAR),
                local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH)
            )
        }.timeInMillis
    }

    private fun localFromUtcMidnight(utcMs: Long): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
        return Calendar.getInstance().apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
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
        const val KEY_DAY = "selected_day"
        const val KEY_MODE = "view_mode"
        const val MODE_DAY = 0
        const val MODE_TIMELINE = 1
        const val RANGE_DAYS = 7
    }
}

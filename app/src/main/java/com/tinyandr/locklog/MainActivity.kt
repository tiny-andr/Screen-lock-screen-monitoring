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
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.tinyandr.locklog.data.DayLog
import com.tinyandr.locklog.data.UsageLockLog
import com.tinyandr.locklog.databinding.ActivityMainBinding
import com.tinyandr.locklog.ui.SessionAdapter
import com.tinyandr.locklog.util.Times
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val worker = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val adapter = SessionAdapter()

    private var selectedDay = Times.startOfDay(System.currentTimeMillis())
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

        savedInstanceState?.getLong(KEY_DAY, 0L)?.takeIf { it > 0L }?.let { selectedDay = it }

        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        binding.list.itemAnimator = null
        binding.swipe.setOnRefreshListener { load() }
        binding.btnGrant.setOnClickListener { openUsageSettings() }

        applyInsets()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_DAY, selectedDay)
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

    private fun refresh() {
        if (!UsageLockLog.hasUsageAccess(this)) {
            binding.swipe.isRefreshing = false
            renderPermissionNeeded()
            return
        }
        if (chipsToday != Times.startOfDay(System.currentTimeMillis())) buildChips()
        load()
    }

    private fun load() {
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
                    render(log, now)
                }
            }
        }
    }

    private fun render(log: DayLog, now: Long) {
        if (!log.hasAccess) {
            renderPermissionNeeded()
            return
        }
        binding.cardPermission.visibility = View.GONE
        binding.cardSummary.visibility = View.VISIBLE
        binding.chipsScroll.visibility = View.VISIBLE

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

        adapter.submit(log.sessions, now)
        val empty = log.sessions.isEmpty()
        binding.list.visibility = if (empty) View.GONE else View.VISIBLE
        binding.tvEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        binding.tvEmptyHint.visibility = if (empty) View.VISIBLE else View.GONE
        binding.tvFootnote.visibility = View.VISIBLE
        binding.tvFootnote.text =
            getString(if (log.inferred) R.string.footnote_inferred else R.string.footnote)
    }

    private fun renderPermissionNeeded() {
        binding.cardPermission.visibility = View.VISIBLE
        binding.cardSummary.visibility = View.GONE
        binding.chipsScroll.visibility = View.GONE
        binding.list.visibility = View.GONE
        binding.tvEmpty.visibility = View.GONE
        binding.tvEmptyHint.visibility = View.GONE
        binding.tvFootnote.visibility = View.GONE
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
                    load()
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
            buildChips()
            load()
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
    }
}

package com.tinyandr.locklog.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tinyandr.locklog.R
import com.tinyandr.locklog.data.LockSession
import com.tinyandr.locklog.data.RangeLog
import com.tinyandr.locklog.databinding.ItemTimelineBinding
import com.tinyandr.locklog.util.Times

/** Continuous multi-day lock/unlock flow, newest first. Long lock periods are highlighted. */
class TimelineAdapter : ListAdapter<LockSession, TimelineAdapter.Holder>(DIFF) {

    private var now: Long = System.currentTimeMillis()
    private var todayStart: Long = Times.startOfDay(now)
    private var hideCrossDay = false

    fun submit(sessions: List<LockSession>, now: Long, hideCrossDay: Boolean) {
        val changed = this.hideCrossDay != hideCrossDay
        this.now = now
        this.todayStart = Times.startOfDay(now)
        this.hideCrossDay = hideCrossDay
        if (changed) submitList(null) { submitList(sessions) } else submitList(sessions)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemTimelineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), now, todayStart, hideCrossDay)
    }

    class Holder(private val binding: ItemTimelineBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(session: LockSession, now: Long, todayStart: Long, hideCrossDay: Boolean) {
            val context = binding.root.context
            val duration = session.durationMs(now)
            val long = (duration ?: 0L) >= RangeLog.LONG_LOCK_MS

            binding.tvUnlockTime.text = session.unlockedAt?.let { Times.dayClock(it, todayStart) }
                ?: context.getString(R.string.timeline_ongoing)
            binding.tvUnlockTime.alpha = if (session.unlockedAt == null) 0.55f else 1f
            binding.tvLockTime.text = Times.dayClock(session.lockedAt, todayStart)
            binding.tvDuration.text = duration?.let { Times.duration(it) }
                ?: context.getString(R.string.duration_unknown)

            binding.alertFill.isVisible = long

            val tags = ArrayList<String>(3)
            if (long) tags += context.getString(R.string.tag_long)
            if (session.crossesDay && !hideCrossDay) tags += context.getString(R.string.tag_cross_day)
            if (session.inferred) tags += context.getString(R.string.tag_inferred)
            if (session.ongoing) tags += context.getString(R.string.tag_ongoing)
            binding.tvTag.text = tags.joinToString(" · ")
            binding.tvTag.visibility = if (tags.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<LockSession>() {
            override fun areItemsTheSame(oldItem: LockSession, newItem: LockSession): Boolean =
                oldItem.lockedAt == newItem.lockedAt

            override fun areContentsTheSame(oldItem: LockSession, newItem: LockSession): Boolean =
                oldItem == newItem
        }
    }
}

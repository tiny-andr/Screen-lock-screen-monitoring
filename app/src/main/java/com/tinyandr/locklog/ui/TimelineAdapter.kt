package com.tinyandr.locklog.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.ceil
import com.tinyandr.locklog.R
import com.tinyandr.locklog.data.LockSession
import com.tinyandr.locklog.data.RangeLog
import com.tinyandr.locklog.databinding.ItemTimelineBinding
import com.tinyandr.locklog.util.Times

/** Continuous multi-day lock/unlock flow, newest first. Long lock periods are highlighted. */
class TimelineAdapter : ListAdapter<LockSession, TimelineAdapter.Holder>(DIFF) {

    private var now: Long = System.currentTimeMillis()
    private var todayStart: Long = Times.startOfDay(now)
    private var hideTags: Boolean = false

    fun submit(sessions: List<LockSession>, now: Long, hideTags: Boolean) {
        this.now = now
        this.todayStart = Times.startOfDay(now)
        this.hideTags = hideTags
        submitList(sessions) {
            notifyItemRangeChanged(0, itemCount)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemTimelineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), now, todayStart, hideTags)
    }

    class Holder(private val binding: ItemTimelineBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(session: LockSession, now: Long, todayStart: Long, hideTags: Boolean) {
            val context = binding.root.context
            val duration = session.durationMs(now)
            val long = (duration ?: 0L) >= RangeLog.LONG_LOCK_MS

            val labelWidth = ceil(
                maxOf(
                    binding.tvUnlockLabel.paint.measureText(binding.tvUnlockLabel.text.toString()),
                    binding.tvLockLabel.paint.measureText(binding.tvLockLabel.text.toString())
                ).toDouble()
            ).toInt() + 1
            binding.tvUnlockLabel.width = labelWidth
            binding.tvLockLabel.width = labelWidth

            binding.tvUnlockTime.text = session.unlockedAt?.let { Times.dayClock(context, it, todayStart) }
                ?: context.getString(R.string.timeline_ongoing)
            binding.tvUnlockTime.alpha = if (session.unlockedAt == null) 0.55f else 1f
            binding.tvLockTime.text = Times.dayClock(context, session.lockedAt, todayStart)
            binding.tvDuration.text = duration?.let { Times.duration(context, it) }
                ?: context.getString(R.string.duration_unknown)

            binding.alertFill.isVisible = long

            val tags = ArrayList<String>(3)
            if (long) tags += context.getString(R.string.tag_long)
            if (session.crossesDay) tags += context.getString(R.string.tag_cross_day)
            if (session.inferred) tags += context.getString(R.string.tag_inferred)
            if (session.ongoing) tags += context.getString(R.string.tag_ongoing)
            binding.tvTag.text = tags.joinToString(" · ")
            binding.tvTag.visibility =
                if (hideTags || tags.isEmpty()) View.GONE else View.VISIBLE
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

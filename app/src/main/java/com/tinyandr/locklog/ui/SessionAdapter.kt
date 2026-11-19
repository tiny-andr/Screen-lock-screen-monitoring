package com.tinyandr.locklog.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tinyandr.locklog.R
import com.tinyandr.locklog.data.LockSession
import com.tinyandr.locklog.databinding.ItemSessionBinding
import com.tinyandr.locklog.util.Times

class SessionAdapter : ListAdapter<LockSession, SessionAdapter.Holder>(DIFF) {

    private var now: Long = System.currentTimeMillis()

    fun submit(sessions: List<LockSession>, now: Long) {
        this.now = now
        submitList(sessions)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemSessionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), now)
    }

    class Holder(private val binding: ItemSessionBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(session: LockSession, now: Long) {
            val context = binding.root.context
            binding.tvLockTime.text = Times.clock(session.lockedAt)
            binding.tvUnlockTime.text = session.unlockedAt?.let { Times.clock(it) }
                ?: context.getString(R.string.duration_unknown)
            binding.tvUnlockTime.alpha = if (session.unlockedAt == null) 0.45f else 1f

            val duration = session.durationMs(now)
            binding.tvDuration.text = duration?.let { Times.duration(it) }
                ?: context.getString(R.string.duration_unknown)

            val tags = ArrayList<String>(2)
            if (session.ongoing) tags += context.getString(R.string.tag_ongoing)
            if (session.crossesDay) tags += context.getString(R.string.tag_cross_day)
            if (session.inferred) tags += context.getString(R.string.tag_inferred)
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

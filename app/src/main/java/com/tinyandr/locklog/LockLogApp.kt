package com.tinyandr.locklog

import android.app.Application
import com.google.android.material.color.DynamicColors
import com.tinyandr.locklog.data.StoreWorker

class LockLogApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
        // The system usage log only covers about a day; keep a local copy so older days survive.
        StoreWorker.schedule(this)
    }
}

package com.tinyandr.locklog

import android.app.Application
import com.google.android.material.color.DynamicColors

class LockLogApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}

package com.phoneguard

import android.app.Application
import com.phoneguard.data.BatteryWorker
import com.phoneguard.data.GuardDatabase
import com.phoneguard.data.Prefs

class GuardApp : Application() {
    val db: GuardDatabase by lazy { GuardDatabase.get(this) }
    val prefs: Prefs by lazy { Prefs(this) }

    override fun onCreate() {
        super.onCreate()
        // Make sure the low-battery check is running if it is turned on.
        runCatching { BatteryWorker.sync(this) }
    }
}

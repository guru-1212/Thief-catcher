package com.phoneguard.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.phoneguard.capture.LocationHelper
import java.util.concurrent.TimeUnit

/**
 * Checks the battery every 15 minutes (the shortest Android allows). When it drops to 10% or less and the phone
 * is not charging, it sends one alert with the last location. Ready again after the phone is charged.
 */
class BatteryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        val mode = prefs.lowBatteryMode
        if (mode == LOW_BATTERY_OFF) return Result.success()

        val status = applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return Result.success()
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return Result.success()
        val percent = level * 100 / scale
        val plug = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)

        if (plug != 0 || percent > RESET_PERCENT) {
            prefs.lowBatterySent = false
            return Result.success()
        }
        if (percent > LOW_PERCENT || prefs.lowBatterySent) return Result.success()

        val now = System.currentTimeMillis()
        if (mode == LOW_BATTERY_AFTER_ALERT && now - prefs.lastAlertAt > AFTER_ALERT_WINDOW_MS) {
            return Result.success()
        }
        if (!prefs.anyAlertReady()) return Result.success()

        val location = if (LocationHelper.hasBackground(applicationContext)) {
            LocationHelper.read(applicationContext, freshTimeoutMs = 20_000)
        } else {
            null
        }
        val dao = GuardDatabase.get(applicationContext).intrusions()
        val id = dao.insert(
            Intrusion(
                time = now,
                trigger = TRIGGER_LOW_BATTERY,
                failedAttempts = 0,
                photoPath = null,
                latitude = location?.latitude,
                longitude = location?.longitude,
                accuracyMeters = location?.takeIf { it.hasAccuracy() }?.accuracy,
                emailStatus = AlertWorker.startStatus(prefs.emailReady()),
                telegramStatus = AlertWorker.startStatus(prefs.telegramReady()),
                note = "Battery $percent%",
            ),
        )
        prefs.lowBatterySent = true
        AlertWorker.enqueue(applicationContext, id)
        return Result.success()
    }

    companion object {
        private const val LOW_PERCENT = 10
        private const val RESET_PERCENT = 20
        private const val AFTER_ALERT_WINDOW_MS = 24L * 60 * 60 * 1000
        private const val NAME = "low-battery-check"

        /** Start or stop the 15-minute check to match the setting. */
        fun sync(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (Prefs(context).lowBatteryMode == LOW_BATTERY_OFF) {
                wm.cancelUniqueWork(NAME)
            } else {
                val request = PeriodicWorkRequestBuilder<BatteryWorker>(15, TimeUnit.MINUTES).build()
                wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}

package com.phoneguard.capture

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.provider.Settings
import com.phoneguard.data.Prefs
import com.phoneguard.data.TRIGGER_WRONG_PASSWORD

/** Android calls this on every wrong PIN / pattern / password at the lock screen. */
class GuardAdminReceiver : DeviceAdminReceiver() {

    override fun onPasswordFailed(context: Context, intent: Intent, user: UserHandle) {
        val prefs = Prefs(context)
        if (!prefs.protectionOn) return

        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val attempts = runCatching { dpm.currentFailedPasswordAttempts }.getOrDefault(1)
        if (attempts < prefs.threshold) return

        // One photo per burst of attempts is enough; avoid starting the camera on every key press.
        val now = System.currentTimeMillis()
        if (now - prefs.lastCaptureAt < MIN_GAP_MS) return
        prefs.lastCaptureAt = now

        // Needs "Display over other apps" so Android allows opening the screen from the background.
        if (!Settings.canDrawOverlays(context)) return
        context.startActivity(CaptureActivity.intent(context, TRIGGER_WRONG_PASSWORD, attempts))
    }

    companion object {
        private const val MIN_GAP_MS = 20_000L

        fun component(context: Context) = ComponentName(context, GuardAdminReceiver::class.java)
    }
}

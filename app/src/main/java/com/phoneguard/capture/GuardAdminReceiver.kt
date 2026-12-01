package com.phoneguard.capture

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.provider.Settings
import com.phoneguard.data.Prefs
import com.phoneguard.data.TRIGGER_UNLOCK_AFTER_FAIL
import com.phoneguard.data.TRIGGER_WRONG_PASSWORD

/** Android calls this on every wrong, and every correct, PIN / pattern / password at the lock screen. */
class GuardAdminReceiver : DeviceAdminReceiver() {

    override fun onPasswordFailed(context: Context, intent: Intent, user: UserHandle) {
        val prefs = Prefs(context)
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val attempts = runCatching { dpm.currentFailedPasswordAttempts }.getOrDefault(prefs.failsBeforeUnlock + 1)

        // Remember the count: Android resets its own counter when the phone is unlocked.
        prefs.failsBeforeUnlock = attempts
        prefs.lastFailAt = System.currentTimeMillis()

        if (!prefs.protectionOn) return
        if (attempts < prefs.threshold) return

        // One photo per burst of attempts is enough; avoid starting the camera on every key press.
        val now = System.currentTimeMillis()
        if (now - prefs.lastCaptureAt < MIN_GAP_MS) return
        prefs.lastCaptureAt = now

        // Needs "Display over other apps" so Android allows opening the screen from the background.
        if (!Settings.canDrawOverlays(context)) return
        context.startActivity(CaptureActivity.intent(context, TRIGGER_WRONG_PASSWORD, attempts))
    }

    /**
     * Correct PIN / pattern / password entered. If there were wrong tries just before, someone may have
     * guessed the PIN: take a photo of who is now using the phone.
     * Note: Android does not call this for fingerprint or face unlock.
     */
    override fun onPasswordSucceeded(context: Context, intent: Intent, user: UserHandle) {
        val prefs = Prefs(context)
        val fails = prefs.failsBeforeUnlock
        val failAt = prefs.lastFailAt
        prefs.failsBeforeUnlock = 0

        if (!prefs.protectionOn || !prefs.unlockAlertOn) return
        if (fails < prefs.threshold) return
        if (System.currentTimeMillis() - failAt > UNLOCK_WINDOW_MS) return
        if (!Settings.canDrawOverlays(context)) return
        context.startActivity(CaptureActivity.intent(context, TRIGGER_UNLOCK_AFTER_FAIL, fails))
    }

    companion object {
        private const val MIN_GAP_MS = 20_000L
        private const val UNLOCK_WINDOW_MS = 30L * 60 * 1000

        fun component(context: Context) = ComponentName(context, GuardAdminReceiver::class.java)
    }
}

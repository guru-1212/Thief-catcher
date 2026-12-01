package com.phoneguard.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The words of an alert, shared by email and Telegram. Pure Kotlin so it can be unit-tested. */
object Alerts {

    fun text(item: Intrusion, batteryPercent: Int?): Pair<String, String> {
        val time = SimpleDateFormat("d MMM yyyy, h:mm:ss a", Locale.ENGLISH).format(Date(item.time))
        val n = item.failedAttempts
        val tries = "$n wrong ${if (n == 1) "try" else "tries"}"
        val subject = when (item.trigger) {
            TRIGGER_TEST -> "PhoneGuard test: it works"
            TRIGGER_UNLOCK_AFTER_FAIL -> "🔓 PhoneGuard: phone unlocked after $tries"
            TRIGGER_LOW_BATTERY -> "🔋 PhoneGuard: battery low, last location"
            else -> "⚠ PhoneGuard: wrong password on your phone"
        }
        val body = buildString {
            when (item.trigger) {
                TRIGGER_TEST ->
                    appendLine("This is a test from PhoneGuard. If you got this with a photo, everything is set up.")
                TRIGGER_UNLOCK_AFTER_FAIL -> {
                    appendLine("Someone entered the wrong password ($tries) and then UNLOCKED your phone.")
                    appendLine("If this was not you, someone may know your PIN. Change it.")
                }
                TRIGGER_LOW_BATTERY -> {
                    appendLine("Your phone's battery is low. If it switches off, this is its last known location.")
                }
                else -> {
                    appendLine("Someone entered a wrong password on your phone.")
                    appendLine("Wrong attempts in a row: $n")
                }
            }
            appendLine()
            appendLine("Time: $time")
            val link = item.mapsLink()
            if (link != null) {
                val acc = item.accuracyMeters?.let { " (about ${it.toInt()} m)" } ?: ""
                appendLine("Location$acc: $link")
            } else {
                appendLine("Location: not available (location off or no signal)")
            }
            if (batteryPercent != null) appendLine("Battery: $batteryPercent%")
            if (item.trigger != TRIGGER_LOW_BATTERY) {
                appendLine()
                appendLine(if (item.photoPath != null) "Photo attached." else "No photo (camera was not available).")
            }
        }.trimEnd()
        return subject to body
    }
}

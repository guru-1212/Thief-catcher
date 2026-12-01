package com.phoneguard

import com.phoneguard.data.Alerts
import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.Intrusion
import com.phoneguard.data.TRIGGER_LOW_BATTERY
import com.phoneguard.data.TRIGGER_TEST
import com.phoneguard.data.TRIGGER_UNLOCK_AFTER_FAIL
import com.phoneguard.data.TRIGGER_WRONG_PASSWORD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MailTextTest {

    private fun item(
        trigger: String = TRIGGER_WRONG_PASSWORD,
        lat: Double? = 17.385,
        lon: Double? = 78.4867,
        photo: String? = "/data/x.jpg",
        attempts: Int = 3,
    ) = Intrusion(
        time = 1_764_600_000_000L,
        trigger = trigger,
        failedAttempts = attempts,
        photoPath = photo,
        latitude = lat,
        longitude = lon,
        accuracyMeters = 12f,
        emailStatus = EMAIL_PENDING,
    )

    @Test
    fun mapsLink() {
        assertEquals("https://maps.google.com/?q=17.385,78.4867", item().mapsLink())
        assertNull(item(lat = null).mapsLink())
    }

    @Test
    fun wrongPasswordText() {
        val (subject, body) = Alerts.text(item(), 54)
        assertTrue(subject.contains("wrong password"))
        assertTrue(body.contains("Wrong attempts in a row: 3"))
        assertTrue(body.contains("https://maps.google.com/?q=17.385,78.4867"))
        assertTrue(body.contains("about 12 m"))
        assertTrue(body.contains("Battery: 54%"))
        assertTrue(body.contains("Photo attached."))
    }

    @Test
    fun unlockedAfterFailText() {
        val (subject, body) = Alerts.text(item(trigger = TRIGGER_UNLOCK_AFTER_FAIL, attempts = 2), null)
        assertTrue(subject.contains("unlocked after 2 wrong tries"))
        assertTrue(body.contains("UNLOCKED"))
        assertTrue(body.contains("Change it"))
    }

    @Test
    fun lowBatteryText() {
        val (subject, body) = Alerts.text(item(trigger = TRIGGER_LOW_BATTERY, photo = null, attempts = 0), 9)
        assertTrue(subject.contains("battery low"))
        assertTrue(body.contains("last known location"))
        assertTrue(body.contains("Battery: 9%"))
        assertFalse(body.contains("Photo"))
    }

    @Test
    fun testAndNoLocationText() {
        val (subject, body) = Alerts.text(item(trigger = TRIGGER_TEST, lat = null, lon = null), null)
        assertTrue(subject.contains("test"))
        assertTrue(body.contains("Location: not available"))
    }
}

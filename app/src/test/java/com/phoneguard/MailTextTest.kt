package com.phoneguard

import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.Intrusion
import com.phoneguard.data.Mailer
import com.phoneguard.data.TRIGGER_TEST
import com.phoneguard.data.TRIGGER_WRONG_PASSWORD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MailTextTest {

    private fun item(trigger: String = TRIGGER_WRONG_PASSWORD, lat: Double? = 17.385, lon: Double? = 78.4867) = Intrusion(
        time = 1_764_600_000_000L,
        trigger = trigger,
        failedAttempts = 3,
        photoPath = "/data/x.jpg",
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
    fun alertText() {
        val (subject, body) = Mailer.intrusionText(item(), 54)
        assertTrue(subject.contains("wrong password"))
        assertTrue(body.contains("Wrong attempts in a row: 3"))
        assertTrue(body.contains("https://maps.google.com/?q=17.385,78.4867"))
        assertTrue(body.contains("about 12 m"))
        assertTrue(body.contains("Battery: 54%"))
        assertTrue(body.contains("Photo attached."))
    }

    @Test
    fun testAndNoLocationText() {
        val (subject, body) = Mailer.intrusionText(item(trigger = TRIGGER_TEST, lat = null, lon = null), null)
        assertTrue(subject.contains("test"))
        assertTrue(body.contains("Location: not available"))
    }
}

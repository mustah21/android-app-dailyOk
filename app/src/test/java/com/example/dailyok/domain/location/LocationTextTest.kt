package com.example.dailyok.domain.location

import org.junit.Assert.assertEquals
import org.junit.Test

class LocationTextTest {

    private val now = 1_800_000_000_000L
    private fun minutesAgo(m: Long) = now - m * 60_000L

    @Test fun `maps link has the coordinates`() =
        assertEquals("https://maps.google.com/?q=60.169900,24.938400", LocationText.mapsLink(60.1699, 24.9384))

    @Test fun `maps link uses a dot even on Finnish phones`() {
        val old = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("fi-FI"))
        try {
            assertEquals("https://maps.google.com/?q=60.169900,24.938400", LocationText.mapsLink(60.1699, 24.9384))
        } finally {
            java.util.Locale.setDefault(old)
        }
    }

    @Test fun `negative coordinates keep their sign`() =
        assertEquals("https://maps.google.com/?q=-33.868800,151.209300", LocationText.mapsLink(-33.8688, 151.2093))

    @Test fun `age in words`() {
        assertEquals("just now", LocationText.age(minutesAgo(0), now))
        assertEquals("5 min ago", LocationText.age(minutesAgo(5), now))
        assertEquals("2 h ago", LocationText.age(minutesAgo(130), now))
        assertEquals("3 days ago", LocationText.age(minutesAgo(3 * 24 * 60 + 10), now))
    }

    @Test fun `fix time in the future counts as just now`() =
        assertEquals("just now", LocationText.age(now + 60_000L, now))

    @Test fun `sms text is link plus age`() =
        assertEquals(
            "https://maps.google.com/?q=60.169900,24.938400 (5 min ago)",
            LocationText.forSms(60.1699, 24.9384, minutesAgo(5), now),
        )
}

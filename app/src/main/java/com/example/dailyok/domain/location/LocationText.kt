package com.example.dailyok.domain.location

import java.util.Locale

/** How a location is written in an SMS. Pure Kotlin, so it can be unit tested. */
object LocationText {

    /** A Google Maps link that opens a pin at the spot, in any browser or the Maps app. */
    fun mapsLink(latitude: Double, longitude: Double): String =
        "https://maps.google.com/?q=%.6f,%.6f".format(Locale.US, latitude, longitude)

    /** "just now", "5 min ago", "2 h ago", "3 days ago": how old the location is. */
    fun age(fixTimeMs: Long, nowMs: Long): String {
        val minutes = ((nowMs - fixTimeMs).coerceAtLeast(0L)) / 60_000L
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h ago"
            else -> "${minutes / (24 * 60)} days ago"
        }
    }

    /** What goes after "Last known location: " in the SMS. */
    fun forSms(latitude: Double, longitude: Double, fixTimeMs: Long, nowMs: Long): String =
        "${mapsLink(latitude, longitude)} (${age(fixTimeMs, nowMs)})"
}

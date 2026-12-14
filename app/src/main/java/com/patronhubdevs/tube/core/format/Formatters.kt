package com.patronhubdevs.tube.core.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Display formatting only (parsing lives in rust/tube-core). */
object Formatters {

    fun duration(totalSeconds: Long?): String? {
        if (totalSeconds == null || totalSeconds < 0) return null
        if (totalSeconds == 0L) return null // live / upcoming report P0D
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%d:%02d", m, s)
    }

    /** Compact count, e.g. 1234 -> "1.2K". Values are YouTube API statistics shown verbatim-rounded. */
    fun compactCount(value: Long?): String? {
        if (value == null || value < 0) return null
        return when {
            value < 1_000 -> value.toString()
            value < 1_000_000 -> trim(value / 1_000.0) + "K"
            value < 1_000_000_000 -> trim(value / 1_000_000.0) + "M"
            else -> trim(value / 1_000_000_000.0) + "B"
        }
    }

    private fun trim(v: Double): String {
        val s = if (v >= 100) String.format(Locale.ROOT, "%.0f", Math.floor(v)) else String.format(Locale.ROOT, "%.1f", Math.floor(v * 10) / 10)
        return s.removeSuffix(".0")
    }

    /** RFC 3339 timestamp from the API -> localized date, or null. */
    fun publishedDate(rfc3339: String?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String? {
        if (rfc3339.isNullOrBlank()) return null
        return try {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
                .format(Instant.parse(rfc3339).atZone(zone))
        } catch (_: Exception) {
            null
        }
    }
}

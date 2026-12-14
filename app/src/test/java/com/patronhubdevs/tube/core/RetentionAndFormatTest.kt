package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.format.Formatters
import com.patronhubdevs.tube.core.retention.RetentionPolicy
import com.patronhubdevs.tube.testing.FakeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.util.Locale

class RetentionAndFormatTest {
    private val day = 24L * 3600 * 1000

    @Test
    fun metadataExpiresAfterThirtyDays() {
        val time = FakeTime(100 * day)
        val policy = RetentionPolicy(time)
        assertFalse(policy.isExpired(time.now - 29 * day))
        assertFalse(policy.isExpired(time.now - 30 * day))
        assertTrue(policy.isExpired(time.now - 30 * day - 1))
        assertTrue(policy.isExpired(null))
    }

    @Test
    fun refreshWindowPrecedesExpiry() {
        val time = FakeTime(100 * day)
        val policy = RetentionPolicy(time)
        assertFalse(policy.needsRefresh(time.now - 24 * day))
        assertTrue(policy.needsRefresh(time.now - 26 * day))
        assertFalse(policy.needsRefresh(null))
    }

    @Test
    fun formatsDurations() {
        assertEquals("4:13", Formatters.duration(253))
        assertEquals("1:02:03", Formatters.duration(3723))
        assertEquals("0:59", Formatters.duration(59))
        assertNull(Formatters.duration(0))
        assertNull(Formatters.duration(null))
        assertNull(Formatters.duration(-1))
    }

    @Test
    fun formatsCounts() {
        assertEquals("999", Formatters.compactCount(999))
        assertEquals("1.2K", Formatters.compactCount(1_234))
        assertEquals("1K", Formatters.compactCount(1_000))
        assertEquals("12.3M", Formatters.compactCount(12_345_678))
        assertEquals("150M", Formatters.compactCount(150_900_000))
        assertEquals("2B", Formatters.compactCount(2_000_000_000))
        assertNull(Formatters.compactCount(null))
    }

    @Test
    fun formatsPublishedDate() {
        assertEquals("Dec 13, 2026", Formatters.publishedDate("2026-12-13T05:00:00Z", ZoneOffset.UTC, Locale.US))
        assertNull(Formatters.publishedDate("garbage", ZoneOffset.UTC, Locale.US))
        assertNull(Formatters.publishedDate(null))
    }
}

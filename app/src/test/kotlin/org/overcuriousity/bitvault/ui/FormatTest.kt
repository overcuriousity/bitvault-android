package org.overcuriousity.bitvault.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    private val now = 1_800_000_000L
    private val h = 3600L
    private val d = 24 * h

    @Test
    fun words_are_shown_with_middle_dots() {
        assertEquals("apple · banana · cherry", displayWords("apple-banana-cherry"))
    }

    @Test
    fun no_expiry_never_expires() {
        assertEquals(ExpiresIn.Never, expiresIn(null, now))
    }

    @Test
    fun a_day_reads_as_24_hours_even_a_second_later() {
        assertEquals(ExpiresIn.In(24, TimeUnit.HOURS), expiresIn(now + d - 1, now))
    }

    @Test
    fun three_days_read_as_days() {
        assertEquals(ExpiresIn.In(3, TimeUnit.DAYS), expiresIn(now + 3 * d - 2, now))
    }

    @Test
    fun short_and_long_expiries_pick_their_unit() {
        assertEquals(ExpiresIn.In(10, TimeUnit.MINUTES), expiresIn(now + 600, now))
        assertEquals(ExpiresIn.In(60, TimeUnit.MINUTES), expiresIn(now + h, now))
        assertEquals(ExpiresIn.In(1, TimeUnit.MINUTES), expiresIn(now + 5, now))
        assertEquals(ExpiresIn.In(1, TimeUnit.MINUTES), expiresIn(now - 5, now))
        assertEquals(ExpiresIn.In(7, TimeUnit.DAYS), expiresIn(now + 7 * d, now))
        assertEquals(ExpiresIn.In(30, TimeUnit.DAYS), expiresIn(now + 30 * d, now))
        assertEquals(ExpiresIn.In(6, TimeUnit.MONTHS), expiresIn(now + 180 * d, now))
        assertEquals(ExpiresIn.In(1, TimeUnit.YEARS), expiresIn(now + 365 * d - 1, now))
        assertEquals(ExpiresIn.In(16, TimeUnit.YEARS), expiresIn(now + 16 * 365 * d, now))
    }

    @Test
    fun preview_keeps_three_lines() {
        assertEquals("a\nb\nc\n…", previewLines("a\nb\nc\nd"))
        assertEquals("a\nb", previewLines("a\nb"))
    }
}

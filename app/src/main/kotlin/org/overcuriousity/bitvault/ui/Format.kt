package org.overcuriousity.bitvault.ui

import kotlin.math.roundToLong

/** `apple-banana-cherry` as shown: `apple · banana · cherry`. */
fun displayWords(words: String): String = words.split('-').filter { it.isNotEmpty() }.joinToString(" · ")

enum class TimeUnit { MINUTES, HOURS, DAYS, MONTHS, YEARS }

/** How long until a paste expires, coarse: one unit, rounded to the nearest whole. */
sealed interface ExpiresIn {
    data object Never : ExpiresIn
    data class In(val count: Long, val unit: TimeUnit) : ExpiresIn
}

/**
 * `expiresAt` and `now` in unix seconds. Under 90 minutes in minutes, under 48 hours in hours,
 * under 60 days in days, under 360 days in months (of 30 days, as bitvault counts them), then years.
 * Never less than one minute, so a paste about to expire still reads "Expires in 1 minute".
 */
fun expiresIn(expiresAt: Long?, now: Long): ExpiresIn {
    if (expiresAt == null) return ExpiresIn.Never
    val s = (expiresAt - now).coerceAtLeast(0).toDouble()
    val minute = 60.0
    val hour = 60 * minute
    val day = 24 * hour
    return when {
        s < 90 * minute -> ExpiresIn.In((s / minute).roundToLong().coerceAtLeast(1), TimeUnit.MINUTES)
        s < 48 * hour -> ExpiresIn.In((s / hour).roundToLong(), TimeUnit.HOURS)
        s < 60 * day -> ExpiresIn.In((s / day).roundToLong(), TimeUnit.DAYS)
        s < 360 * day -> ExpiresIn.In((s / (30 * day)).roundToLong(), TimeUnit.MONTHS)
        else -> ExpiresIn.In((s / (365 * day)).roundToLong(), TimeUnit.YEARS)
    }
}

/** The first three lines of shared text, for the sheet's preview. */
fun previewLines(text: String, lines: Int = 3): String {
    val all = text.lines()
    val head = all.take(lines).joinToString("\n")
    return if (all.size > lines) "$head\n…" else head
}

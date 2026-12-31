package com.mediahub.pear.library

import kotlin.jvm.JvmInline

/** A date on the calendar, with no time or time zone: days since 1970-01-01. */
@JvmInline
value class CalendarDay(val epochDay: Int) : Comparable<CalendarDay> {
    val year: Int get() = civil().first
    val month: Int get() = civil().second
    val dayOfMonth: Int get() = civil().third

    /** ISO numbering, 1 = Monday to 7 = Sunday. */
    val weekday: Int get() = (epochDay + 3).mod(7) + 1

    val monthStart: CalendarDay get() = CalendarDay(epochDay - dayOfMonth + 1)
    val daysInMonth: Int get() = plusMonths(1).epochDay - monthStart.epochDay

    /** Negative when [other] is earlier. */
    fun daysUntil(other: CalendarDay): Int = other.epochDay - epochDay

    fun plusDays(days: Int): CalendarDay = CalendarDay(epochDay + days)

    /** The first day of the month that is [months] away from this one. */
    fun plusMonths(months: Int): CalendarDay {
        val (y, m, _) = civil()
        val total = y * 12 + (m - 1) + months
        return of(total.floorDiv(12), total.mod(12) + 1, 1)
    }

    override fun compareTo(other: CalendarDay): Int = epochDay.compareTo(other.epochDay)

    /** Year, month and day (Howard Hinnant's `civil_from_days`). */
    private fun civil(): Triple<Int, Int, Int> {
        val z = epochDay + 719468
        val era = z.floorDiv(146097)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400
        return Triple(if (m <= 2) y + 1 else y, m, d)
    }

    companion object {
        /** `days_from_civil`. A day past the end of its month runs into the next one. */
        fun of(year: Int, month: Int, day: Int): CalendarDay {
            val y = if (month <= 2) year - 1 else year
            val era = y.floorDiv(400)
            val yoe = y - era * 400
            val doy = (153 * ((month + 9) % 12) + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return CalendarDay(era * 146097 + doe - 719468)
        }

        /** `yyyy-MM-dd`. Null for anything that is not a real date. */
        fun parse(text: String?): CalendarDay? {
            val parts = text?.split("-") ?: return null
            if (parts.size != 3 || parts[0].length != 4) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            return of(y, m, d).takeIf { it.dayOfMonth == d }
        }
    }
}

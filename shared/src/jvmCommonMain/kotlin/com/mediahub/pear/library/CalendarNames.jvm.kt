package com.mediahub.pear.library

import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

actual fun localMonthName(month: Int): String =
    Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())

actual fun localShortMonthName(month: Int): String =
    Month.of(month).getDisplayName(TextStyle.SHORT, Locale.getDefault())

actual fun localWeekdayName(weekday: Int): String =
    DayOfWeek.of(weekday).getDisplayName(TextStyle.FULL, Locale.getDefault())

actual fun localWeekdayInitial(weekday: Int): String =
    DayOfWeek.of(weekday).getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault())

actual fun localFirstWeekday(): Int = WeekFields.of(Locale.getDefault()).firstDayOfWeek.value

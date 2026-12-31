package com.mediahub.pear.library

/* Names and week layout from the device's locale. [month] is 1 to 12; [weekday] is ISO, 1 = Monday. */

/** The month on its own, as in a calendar's title. */
expect fun localMonthName(month: Int): String

/** The short month as written inside a date. */
expect fun localShortMonthName(month: Int): String

expect fun localWeekdayName(weekday: Int): String

/** The narrow form that heads a calendar column. */
expect fun localWeekdayInitial(weekday: Int): String

/** The weekday a week starts on. */
expect fun localFirstWeekday(): Int

/** "Jan 6". */
val CalendarDay.shortText: String get() = "${localShortMonthName(month)} $dayOfMonth"

/** "Wednesday, Jan 6". */
val CalendarDay.headingText: String get() = "${localWeekdayName(weekday)}, $shortText"

/** "January 2027". */
val CalendarDay.monthTitle: String get() = "${localMonthName(month)} $year"

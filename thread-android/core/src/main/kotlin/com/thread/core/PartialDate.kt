package com.thread.core

import java.time.LocalDate
import java.time.YearMonth

/** How much of an event's date is actually known (SRD 3.2). */
enum class DatePrecision { DAY, MONTH, SEASON, YEAR, UNKNOWN }

/**
 * Northern-hemisphere meteorological seasons.
 * Winter of year Y is defined as December (Y-1) through February (Y),
 * so "winter 2018" covers Dec 2017 to Feb 2018 and is grouped under 2018.
 */
enum class Season(val startMonth: Int) {
    WINTER(12), SPRING(3), SUMMER(6), AUTUMN(9)
}

/**
 * A date that may be only partially known. Unknown parts stay null and are never
 * filled with "today" or any other guess (SRD 3.2).
 */
data class PartialDate(
    val precision: DatePrecision,
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
    val season: Season? = null,
) {
    init {
        when (precision) {
            DatePrecision.UNKNOWN ->
                require(year == null && month == null && day == null && season == null) { "unknown date must be empty" }
            DatePrecision.YEAR -> {
                requireYear(year)
                require(month == null && day == null && season == null) { "year precision takes only a year" }
            }
            DatePrecision.SEASON -> {
                requireYear(year)
                require(season != null) { "season precision needs a season" }
                require(month == null && day == null) { "season precision takes no month or day" }
            }
            DatePrecision.MONTH -> {
                requireYear(year)
                require(month != null && month in 1..12) { "invalid month: $month" }
                require(day == null && season == null) { "month precision takes no day or season" }
            }
            DatePrecision.DAY -> {
                requireYear(year)
                require(month != null && month in 1..12) { "invalid month: $month" }
                require(day != null && day in 1..YearMonth.of(year!!, month).lengthOfMonth()) { "invalid day: $day" }
                require(season == null) { "day precision takes no season" }
            }
        }
    }

    val isKnown: Boolean get() = precision != DatePrecision.UNKNOWN

    /** First day the event may have happened on, or null when unknown. */
    fun rangeStart(): LocalDate? = when (precision) {
        DatePrecision.UNKNOWN -> null
        DatePrecision.YEAR -> LocalDate.of(year!!, 1, 1)
        DatePrecision.MONTH -> LocalDate.of(year!!, month!!, 1)
        DatePrecision.DAY -> LocalDate.of(year!!, month!!, day!!)
        DatePrecision.SEASON -> when (season!!) {
            Season.WINTER -> LocalDate.of(year!! - 1, 12, 1)
            else -> LocalDate.of(year!!, season.startMonth, 1)
        }
    }

    /** Last day the event may have happened on, or null when unknown. */
    fun rangeEnd(): LocalDate? = when (precision) {
        DatePrecision.UNKNOWN -> null
        DatePrecision.YEAR -> LocalDate.of(year!!, 12, 31)
        DatePrecision.MONTH -> YearMonth.of(year!!, month!!).atEndOfMonth()
        DatePrecision.DAY -> LocalDate.of(year!!, month!!, day!!)
        DatePrecision.SEASON -> when (season!!) {
            Season.WINTER -> YearMonth.of(year!!, 2).atEndOfMonth()
            else -> YearMonth.of(year!!, season.startMonth + 2).atEndOfMonth()
        }
    }

    /**
     * Timeline ordering key (epoch day). Uses the range start, clamped to the labelled
     * year so a winter does not sort into the previous year's December.
     * Less precise dates therefore sort after precise dates of the same period.
     */
    fun sortKey(): Long? {
        val start = rangeStart() ?: return null
        val yearStart = LocalDate.of(year!!, 1, 1)
        return maxOf(start, yearStart).toEpochDay()
    }

    companion object {
        val Unknown = PartialDate(DatePrecision.UNKNOWN)
        fun ofYear(year: Int) = PartialDate(DatePrecision.YEAR, year = year)
        fun ofSeason(year: Int, season: Season) = PartialDate(DatePrecision.SEASON, year = year, season = season)
        fun ofMonth(year: Int, month: Int) = PartialDate(DatePrecision.MONTH, year = year, month = month)
        fun ofDay(year: Int, month: Int, day: Int) = PartialDate(DatePrecision.DAY, year = year, month = month, day = day)
        fun of(date: LocalDate) = ofDay(date.year, date.monthValue, date.dayOfMonth)

        const val MIN_YEAR = 1800
        const val MAX_YEAR = 2200

        private fun requireYear(year: Int?) {
            require(year != null && year in MIN_YEAR..MAX_YEAR) { "invalid year: $year" }
        }
    }
}

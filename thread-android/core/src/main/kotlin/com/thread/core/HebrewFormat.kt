package com.thread.core

import java.time.LocalDate

/** Hebrew display text. Shows only the parts of a date that were recorded (SRD 4.1). */
object HebrewFormat {
    private val months = listOf(
        "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
        "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
    )

    fun monthName(month: Int): String = months[month - 1]

    fun seasonName(season: Season): String = when (season) {
        Season.WINTER -> "חורף"
        Season.SPRING -> "אביב"
        Season.SUMMER -> "קיץ"
        Season.AUTUMN -> "סתיו"
    }

    const val UNKNOWN_DATE = "תאריך לא ידוע"

    fun date(d: PartialDate, certainty: Certainty = Certainty.EXACT): String {
        val core = when (d.precision) {
            DatePrecision.UNKNOWN -> return UNKNOWN_DATE
            DatePrecision.YEAR -> "${d.year}"
            DatePrecision.SEASON -> "${seasonName(d.season!!)} ${d.year}"
            DatePrecision.MONTH -> "${monthName(d.month!!)} ${d.year}"
            DatePrecision.DAY -> "${d.day} ב${monthName(d.month!!)} ${d.year}"
        }
        return if (certainty == Certainty.APPROXIMATE) "בערך $core" else core
    }

    fun date(d: LocalDate): String = date(PartialDate.of(d))

    /** Short label explaining the precision, shown next to partial dates. */
    fun precisionHint(d: PartialDate): String? = when (d.precision) {
        DatePrecision.DAY -> null
        DatePrecision.MONTH -> "חודש בלבד"
        DatePrecision.SEASON -> "עונה בלבד"
        DatePrecision.YEAR -> "שנה בלבד"
        DatePrecision.UNKNOWN -> null
    }

    fun time(minutes: Int, approximate: Boolean): String {
        val t = "%02d:%02d".format(minutes / 60, minutes % 60)
        return if (approximate) "בערך $t" else t
    }

    /** Parses "HH:mm" or "H:mm". Returns minutes since midnight or null. */
    fun parseTime(text: String): Int? {
        val m = Regex("""^\s*(\d{1,2}):(\d{2})\s*$""").find(text) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h !in 0..23 || min !in 0..59) return null
        return h * 60 + min
    }

    fun mood(mood: Mood): String = when (mood) {
        Mood.HAPPY -> "שמח"
        Mood.CALM -> "רגוע"
        Mood.EXCITED -> "נרגש"
        Mood.GRATEFUL -> "אסיר תודה"
        Mood.SAD -> "עצוב"
        Mood.TENSE -> "מתוח"
        Mood.ANGRY -> "כועס"
        Mood.TIRED -> "עייף"
    }

    fun source(source: EventSource): String = when (source) {
        EventSource.MANUAL -> "הוזן ידנית"
        EventSource.IMPORT -> "ייבוא"
        EventSource.AI_SUGGESTION -> "הצעת AI שאושרה"
        EventSource.AI_SUMMARY -> "סיכום שנוצר ב-AI"
    }

    fun certainty(c: Certainty): String = when (c) {
        Certainty.EXACT -> "מדויק"
        Certainty.APPROXIMATE -> "משוער"
        Certainty.UNKNOWN -> "לא ידוע"
    }

    /** Header for a timeline group, at the requested granularity but never more precise than the data. */
    fun groupHeader(d: PartialDate, grouping: TimelineGrouping): String = when {
        d.precision == DatePrecision.UNKNOWN -> UNKNOWN_DATE
        grouping == TimelineGrouping.YEAR -> "${d.year}"
        grouping == TimelineGrouping.MONTH -> when (d.precision) {
            DatePrecision.DAY, DatePrecision.MONTH -> "${monthName(d.month!!)} ${d.year}"
            DatePrecision.SEASON -> "${seasonName(d.season!!)} ${d.year}"
            else -> "${d.year}"
        }
        else -> date(d)
    }
}

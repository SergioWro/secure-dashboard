package com.thread.core

import java.time.LocalDate

/**
 * A local search (SRD 5.1). Facets combine with AND; several values inside one facet
 * combine with OR (an event with any of the selected people matches).
 */
data class SearchQuery(
    val text: String = "",
    val personIds: Set<String> = emptySet(),
    val placeIds: Set<String> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val anchorIds: Set<String> = emptySet(),
    val from: LocalDate? = null,
    val to: LocalDate? = null,
) {
    val isEmpty: Boolean
        get() = text.isBlank() && personIds.isEmpty() && placeIds.isEmpty() && tagIds.isEmpty() &&
            anchorIds.isEmpty() && from == null && to == null

    val hasFilters: Boolean
        get() = personIds.isNotEmpty() || placeIds.isNotEmpty() || tagIds.isNotEmpty() ||
            anchorIds.isNotEmpty() || from != null || to != null
}

data class SqlStatement(val sql: String, val args: List<Any>)

/**
 * Builds the SQL for [SearchQuery] against the Room schema of the app module.
 *
 * Text matching uses substring LIKE rather than FTS: Hebrew attaches prefixes to words
 * (ב, ל, ה, ו, ש...), so "קפריסין" must also find "בקפריסין". A substring scan is
 * fast enough for a single person's archive and needs no custom tokenizer.
 */
object SearchSql {
    const val EVENTS = "events"

    private val tokenRegex = Regex("""(?<!\S)"([^"]+)"(?!\S)|(\S+)""")

    /** Splits text into terms. A "quoted phrase" stays one term; inner quotes (צה"ל) are kept. */
    fun terms(text: String): List<String> =
        tokenRegex.findAll(text).map { m ->
            (m.groups[1]?.value ?: m.groups[2]!!.value).trim()
        }.filter { it.isNotEmpty() }.toList()

    fun likePattern(term: String): String {
        val escaped = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return "%$escaped%"
    }

    fun build(q: SearchQuery): SqlStatement {
        val where = mutableListOf("e.deleted_at IS NULL")
        val args = mutableListOf<Any>()

        for (term in terms(q.text)) {
            val p = likePattern(term)
            where += """(
                e.title LIKE ? ESCAPE '\' OR e.description LIKE ? ESCAPE '\'
                OR EXISTS (SELECT 1 FROM event_people x JOIN people n ON n.id = x.person_id WHERE x.event_id = e.id AND n.name LIKE ? ESCAPE '\')
                OR EXISTS (SELECT 1 FROM event_places x JOIN places n ON n.id = x.place_id WHERE x.event_id = e.id AND n.name LIKE ? ESCAPE '\')
                OR EXISTS (SELECT 1 FROM event_tags x JOIN tags n ON n.id = x.tag_id WHERE x.event_id = e.id AND n.name LIKE ? ESCAPE '\')
                OR EXISTS (SELECT 1 FROM event_anchors x JOIN anchors n ON n.id = x.anchor_id WHERE x.event_id = e.id AND n.name LIKE ? ESCAPE '\')
            )""".trimIndent()
            repeat(6) { args += p }
        }

        fun facet(ids: Set<String>, table: String, column: String) {
            if (ids.isEmpty()) return
            val marks = ids.joinToString(",") { "?" }
            where += "EXISTS (SELECT 1 FROM $table x WHERE x.event_id = e.id AND x.$column IN ($marks))"
            args.addAll(ids.sorted())
        }
        facet(q.personIds, "event_people", "person_id")
        facet(q.placeIds, "event_places", "place_id")
        facet(q.tagIds, "event_tags", "tag_id")
        facet(q.anchorIds, "event_anchors", "anchor_id")

        // Date range: an event matches when its possible range overlaps the requested one.
        // Events with an unknown date never match a date filter.
        if (q.from != null || q.to != null) {
            where += "e.range_start IS NOT NULL"
            q.from?.let { where += "e.range_end >= ?"; args += it.toEpochDay() }
            q.to?.let { where += "e.range_start <= ?"; args += it.toEpochDay() }
        }

        val sql = "SELECT e.* FROM $EVENTS e WHERE " + where.joinToString("\nAND ") +
            "\nORDER BY e.sort_key DESC, e.created_at DESC"
        return SqlStatement(sql, args)
    }
}

package com.thread.core

import org.json.JSONObject
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Runs the generated SQL against a real SQLite database built from the schema that
 * Room exports for the app module, so the query and the entities cannot drift apart.
 */
class SearchSqlTest {
    private lateinit var db: Connection

    private fun schemaFile(): File {
        val dir = File("../app/schemas/com.thread.app.data.ThreadDatabase")
        return dir.listFiles { f -> f.extension == "json" }!!.maxBy { it.nameWithoutExtension.toInt() }
    }

    @BeforeTest fun setUp() {
        db = DriverManager.getConnection("jdbc:sqlite::memory:")
        val schema = JSONObject(schemaFile().readText()).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        db.createStatement().use { st ->
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                st.execute(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            }
        }
        seed()
    }

    @AfterTest fun tearDown() = db.close()

    private fun exec(sql: String, vararg args: Any?) {
        db.prepareStatement(sql).use { ps ->
            args.forEachIndexed { i, a -> ps.setObject(i + 1, a) }
            ps.executeUpdate()
        }
    }

    private fun event(id: String, title: String?, desc: String?, date: PartialDate, deleted: Boolean = false) {
        exec(
            """INSERT INTO events (id, title, description, date_year, date_month, date_day, date_season,
               date_precision, range_start, range_end, sort_key, time_minutes, time_approximate,
               created_at, updated_at, mood, source, certainty, deleted_at)
               VALUES (?,?,?,?,?,?,?,?,?,?,?,NULL,0,?,?,NULL,'MANUAL','EXACT',?)""",
            id, title, desc, date.year, date.month, date.day, date.season?.name, date.precision.name,
            date.rangeStart()?.toEpochDay(), date.rangeEnd()?.toEpochDay(), date.sortKey(),
            1L, 1L, if (deleted) 5L else null,
        )
    }

    private fun seed() {
        event("e1", "מלון בלימסול", "שבוע בקפריסין עם דנה", PartialDate.ofDay(2019, 7, 10))
        event("e2", "פגישה עם הרופא", "בדיקה תקופתית", PartialDate.ofMonth(2018, 3))
        event("e3", null, "טיול בצפון", PartialDate.ofYear(2018))
        event("e4", "זיכרון ישן", "בית הספר", PartialDate.Unknown)
        event("e5", "נמחק", "קפריסין", PartialDate.ofDay(2020, 1, 1), deleted = true)
        event("e6", "50% הנחה", "קנייה", PartialDate.ofDay(2021, 5, 5))
        exec("INSERT INTO people (id, name) VALUES ('p1', 'דנה')")
        exec("INSERT INTO people (id, name) VALUES ('p2', 'Dr. Levi')")
        exec("INSERT INTO event_people (event_id, person_id) VALUES ('e1','p1')")
        exec("INSERT INTO event_people (event_id, person_id) VALUES ('e2','p2')")
        exec("INSERT INTO places (id, name) VALUES ('l1', 'קפריסין')")
        exec("INSERT INTO event_places (event_id, place_id) VALUES ('e1','l1')")
        exec("INSERT INTO tags (id, name) VALUES ('t1', 'בריאות')")
        exec("INSERT INTO event_tags (event_id, tag_id) VALUES ('e2','t1')")
        exec("INSERT INTO anchors (id, name, description, created_at, updated_at) VALUES ('a1', 'שיקום', NULL, 1, 1)")
        exec("INSERT INTO event_anchors (event_id, anchor_id) VALUES ('e2','a1')")
        exec("INSERT INTO event_anchors (event_id, anchor_id) VALUES ('e3','a1')")
    }

    private fun run(q: SearchQuery): List<String> {
        val stmt = SearchSql.build(q)
        return db.prepareStatement(stmt.sql).use { ps ->
            stmt.args.forEachIndexed { i, a -> ps.setObject(i + 1, a) }
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString("id")) } }
        }
    }

    @Test fun `empty query returns all live events newest first with unknown last`() {
        assertEquals(listOf("e6", "e1", "e2", "e3", "e4"), run(SearchQuery()))
    }

    @Test fun `hebrew prefix is matched by substring`() {
        // "קפריסין" appears as "בקפריסין" in e1's description; e5 is deleted
        assertEquals(listOf("e1"), run(SearchQuery(text = "קפריסין")))
    }

    @Test fun `terms are ANDed and can match related names`() {
        assertEquals(listOf("e1"), run(SearchQuery(text = "דנה מלון")))
        assertEquals(listOf("e2"), run(SearchQuery(text = "levi")))
        assertEquals(listOf("e2"), run(SearchQuery(text = "בריאות")))
        assertEquals(listOf("e2", "e3"), run(SearchQuery(text = "שיקום")))
    }

    @Test fun `like wildcards in input are literal`() {
        assertEquals(listOf("e6"), run(SearchQuery(text = "50%")))
        assertEquals(emptyList(), run(SearchQuery(text = "_")))
    }

    @Test fun `quoted phrase is one term`() {
        assertEquals(listOf("e2"), run(SearchQuery(text = "\"בדיקה תקופתית\"")))
        assertEquals(emptyList(), run(SearchQuery(text = "\"תקופתית בדיקה\"")))
        assertEquals(listOf("""צה"ל"""), SearchSql.terms("""צה"ל"""))
    }

    @Test fun `facets combine`() {
        assertEquals(listOf("e2", "e3"), run(SearchQuery(anchorIds = setOf("a1"))))
        assertEquals(listOf("e1", "e2"), run(SearchQuery(personIds = setOf("p1", "p2"))))
        assertEquals(listOf("e2"), run(SearchQuery(personIds = setOf("p1", "p2"), anchorIds = setOf("a1"))))
    }

    @Test fun `date range overlaps partial dates and skips unknown`() {
        // March 2018 filter: matches the March 2018 event and the year-only 2018 event
        val r = run(SearchQuery(from = LocalDate.of(2018, 3, 10), to = LocalDate.of(2018, 3, 20)))
        assertEquals(listOf("e2", "e3"), r)
        assertEquals(listOf("e6", "e1"), run(SearchQuery(from = LocalDate.of(2019, 1, 1))))
    }
}

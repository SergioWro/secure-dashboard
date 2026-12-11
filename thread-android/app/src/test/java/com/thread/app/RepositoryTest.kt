package com.thread.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thread.app.data.EventDraft
import com.thread.app.data.ThreadDatabase
import com.thread.app.data.ThreadRepository
import com.thread.core.PartialDate
import com.thread.core.SearchQuery
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.util.concurrent.TimeUnit

/**
 * Exercises the real Room DAOs and repository on Robolectric's SQLite.
 * SQLCipher is not used here (its native library does not load on the JVM); the SQL is the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class RepositoryTest {
    private lateinit var db: ThreadDatabase
    private lateinit var repo: ThreadRepository
    private var now = 1_000_000_000_000L

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, ThreadDatabase::class.java).allowMainThreadQueries().build()
        repo = ThreadRepository(db) { now }
    }

    @After fun tearDown() = db.close()

    private suspend fun all() = repo.search(SearchQuery()).first()

    @Test fun `AC-01 saves an event with only a title`() = runTest {
        val id = repo.save(EventDraft(title = "קפה עם דנה"))
        val e = repo.get(id)!!
        assertEquals("קפה עם דנה", e.event.title)
        assertNull(e.event.description)
        assertEquals(PartialDate.Unknown, e.event.partialDate)
    }

    @Test fun `rejects an event with no content`() = runTest {
        try { repo.save(EventDraft(title = "  ", description = "")); fail() } catch (_: IllegalArgumentException) {}
        assertTrue(all().isEmpty())
    }

    @Test fun `AC-03 keeps partial date precision`() = runTest {
        val id = repo.save(EventDraft(title = "טיול", date = PartialDate.ofMonth(2018, 3)))
        assertEquals(PartialDate.ofMonth(2018, 3), repo.get(id)!!.event.partialDate)
    }

    @Test fun `names are shared case-insensitively and pruned when unused`() = runTest {
        val a = repo.save(EventDraft(title = "א", people = listOf("Dana", "דנה")))
        repo.save(EventDraft(title = "ב", people = listOf("dana ")))
        val people = repo.observePeople().first()
        assertEquals(2, people.size)
        assertEquals(2, people.first { it.name == "Dana" }.count)

        repo.save(repo.get(a)!!.let { EventDraft.from(it).copy(people = emptyList()) })
        assertEquals(listOf("Dana"), repo.observePeople().first().map { it.name })
    }

    @Test fun `editing keeps creation time`() = runTest {
        val id = repo.save(EventDraft(title = "ישן"))
        now += 5_000
        repo.save(EventDraft.from(repo.get(id)!!).copy(title = "חדש"))
        val e = repo.get(id)!!.event
        assertEquals("חדש", e.title)
        assertEquals(1_000_000_000_000L, e.createdAt)
        assertEquals(now, e.updatedAt)
    }

    @Test fun `AC-11 deleting an anchor keeps its events`() = runTest {
        val anchor = repo.saveAnchor(null, "שיקום", null)
        val id = repo.save(EventDraft(title = "פיזיותרפיה", anchorIds = setOf(anchor)))
        assertEquals(1, repo.search(SearchQuery(anchorIds = setOf(anchor))).first().size)

        repo.deleteAnchor(anchor)

        val e = repo.get(id)
        assertNotNull(e)
        assertTrue(e!!.anchors.isEmpty())
        assertEquals(1, all().size)
    }

    @Test fun `trash hides, restores and purges after retention`() = runTest {
        val keep = repo.save(EventDraft(title = "נשאר"))
        val gone = repo.save(EventDraft(title = "נמחק", people = listOf("יוסי")))
        repo.moveToTrash(gone)
        assertEquals(listOf(keep), all().map { it.event.id })
        assertEquals(1, repo.observeTrash().first().size)

        repo.restore(gone)
        assertEquals(2, all().size)

        repo.moveToTrash(gone)
        now += TimeUnit.DAYS.toMillis(29)
        assertEquals(0, repo.purgeExpiredTrash())
        now += TimeUnit.DAYS.toMillis(2)
        assertEquals(1, repo.purgeExpiredTrash())
        assertNull(repo.get(gone))
        assertTrue(repo.observePeople().first().isEmpty())
        assertNotNull(repo.get(keep))
    }

    @Test fun `search returns relations and matches related names`() = runTest {
        repo.save(EventDraft(title = "מלון", description = "שבוע בקפריסין", places = listOf("לימסול"), tags = listOf("נסיעות")))
        repo.save(EventDraft(title = "רופא"))
        val r = repo.search(SearchQuery(text = "לימסול")).first()
        assertEquals(1, r.size)
        assertEquals(listOf("לימסול"), r.single().places.map { it.name })
        assertEquals(listOf("נסיעות"), r.single().tags.map { it.name })
        assertEquals(1, repo.search(SearchQuery(text = "קפריסין")).first().size)
    }

    @Test fun `links show in both directions and skip trashed events`() = runTest {
        val a = repo.save(EventDraft(title = "בדיקה"))
        val b = repo.save(EventDraft(title = "טיפול"))
        repo.link(a, b)
        repo.link(a, a) // ignored
        assertEquals(listOf(b), repo.observeLinked(a).first().map { it.event.id })
        assertEquals(listOf(a), repo.observeLinked(b).first().map { it.event.id })
        repo.moveToTrash(b)
        assertTrue(repo.observeLinked(a).first().isEmpty())
        repo.unlink(b, a)
        repo.restore(b)
        assertTrue(repo.observeLinked(a).first().isEmpty())
    }
}

package com.thread.app.data

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.thread.core.Certainty
import com.thread.core.EventRules
import com.thread.core.EventSource
import com.thread.core.Mood
import com.thread.core.PartialDate
import com.thread.core.SearchQuery
import com.thread.core.SearchSql
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import java.util.concurrent.TimeUnit

/** What the edit screen saves. Names are free text; they are matched or created on save. */
data class EventDraft(
    val id: String? = null,
    val title: String = "",
    val description: String = "",
    val date: PartialDate = PartialDate.Unknown,
    val timeMinutes: Int? = null,
    val timeApproximate: Boolean = false,
    val people: List<String> = emptyList(),
    val places: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val anchorIds: Set<String> = emptySet(),
    val mood: Mood? = null,
    val certainty: Certainty = Certainty.EXACT,
    val source: EventSource = EventSource.MANUAL,
) {
    val isValid: Boolean get() = EventRules.hasMeaningfulContent(title, description)

    companion object {
        fun from(e: EventWithRelations) = EventDraft(
            id = e.event.id,
            title = e.event.title.orEmpty(),
            description = e.event.description.orEmpty(),
            date = e.event.partialDate,
            timeMinutes = e.event.timeMinutes,
            timeApproximate = e.event.timeApproximate,
            people = e.people.map { it.name },
            places = e.places.map { it.name },
            tags = e.tags.map { it.name },
            anchorIds = e.anchors.map { it.id }.toSet(),
            mood = e.event.moodEnum,
            certainty = e.event.certaintyEnum,
            source = e.event.sourceEnum,
        )
    }
}

class ThreadRepository(
    private val db: ThreadDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val events = db.events()
    private val catalog = db.catalog()
    private val anchorDao = db.anchors()

    fun search(q: SearchQuery): Flow<List<EventWithRelations>> {
        val stmt = SearchSql.build(q)
        return events.search(SimpleSQLiteQuery(stmt.sql, stmt.args.toTypedArray()))
    }

    fun observe(id: String) = events.observe(id)
    fun observeLinked(id: String) = events.observeLinked(id)
    fun observeTrash() = events.observeTrash()
    fun observeLiveCount() = events.observeLiveCount()
    fun observePeople() = catalog.observePeople()
    fun observePlaces() = catalog.observePlaces()
    fun observeTags() = catalog.observeTags()
    fun observeAnchors() = anchorDao.observeAll()
    fun observeAnchor(id: String) = anchorDao.observe(id)

    suspend fun get(id: String) = events.get(id)

    /**
     * Saves atomically. Returns only after the transaction committed, so the UI never
     * reports success for data that was not written (SRD 13.2).
     */
    suspend fun save(draft: EventDraft): String {
        require(draft.isValid) { "event needs at least one content item" }
        val now = clock()
        val id = draft.id ?: UUID.randomUUID().toString()
        db.withTransaction {
            val existing = draft.id?.let { events.get(it)?.event }
            val d = draft.date
            events.upsert(
                EventEntity(
                    id = id,
                    title = draft.title.trim().ifEmpty { null },
                    description = draft.description.trim().ifEmpty { null },
                    dateYear = d.year, dateMonth = d.month, dateDay = d.day,
                    dateSeason = d.season?.name, datePrecision = d.precision.name,
                    rangeStart = d.rangeStart()?.toEpochDay(), rangeEnd = d.rangeEnd()?.toEpochDay(),
                    sortKey = d.sortKey(),
                    timeMinutes = draft.timeMinutes,
                    timeApproximate = draft.timeMinutes != null && draft.timeApproximate,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    mood = draft.mood?.name,
                    source = draft.source.name,
                    certainty = draft.certainty.name,
                    deletedAt = existing?.deletedAt,
                ),
            )
            events.clearPeople(id); events.clearPlaces(id); events.clearTags(id); events.clearAnchors(id)
            events.addPeople(names(draft.people).map { EventPersonRef(id, personId(it)) })
            events.addPlaces(names(draft.places).map { EventPlaceRef(id, placeId(it)) })
            events.addTags(names(draft.tags).map { EventTagRef(id, tagId(it)) })
            events.addAnchors(draft.anchorIds.map { EventAnchorRef(id, it) })
            pruneOrphans()
        }
        return id
    }

    private fun names(raw: List<String>) =
        raw.mapNotNull(EventRules::normalizeName).distinctBy { it.lowercase() }

    private suspend fun personId(name: String) =
        catalog.personByName(name)?.id ?: newId().also { catalog.insertPerson(PersonEntity(it, name)) }

    private suspend fun placeId(name: String) =
        catalog.placeByName(name)?.id ?: newId().also { catalog.insertPlace(PlaceEntity(it, name)) }

    private suspend fun tagId(name: String) =
        catalog.tagByName(name)?.id ?: newId().also { catalog.insertTag(TagEntity(it, name)) }

    private fun newId() = UUID.randomUUID().toString()

    private suspend fun pruneOrphans() {
        catalog.pruneOrphanPeople(); catalog.pruneOrphanPlaces(); catalog.pruneOrphanTags()
    }

    /** Moves to the trash; recoverable until purged (SRD 10.3). */
    suspend fun moveToTrash(id: String) = events.softDelete(id, clock())
    suspend fun restore(id: String) = events.restore(id)

    suspend fun deleteForever(id: String) = db.withTransaction {
        events.purge(id)
        pruneOrphans()
    }

    suspend fun emptyTrash() = db.withTransaction {
        events.emptyTrash()
        pruneOrphans()
    }

    suspend fun purgeExpiredTrash(): Int = db.withTransaction {
        val cutoff = clock() - TimeUnit.DAYS.toMillis(EventRules.TRASH_RETENTION_DAYS)
        events.purgeDeletedBefore(cutoff).also { pruneOrphans() }
    }

    suspend fun link(a: String, b: String) {
        if (a != b) events.addLink(EventLinkEntity(a, b, clock()))
    }

    suspend fun unlink(a: String, b: String) = events.removeLink(a, b)

    suspend fun saveAnchor(id: String?, name: String, description: String?): String {
        val clean = requireNotNull(EventRules.normalizeName(name)) { "anchor needs a name" }
        val now = clock()
        val anchorId = id ?: newId()
        db.withTransaction {
            val created = id?.let { anchorDao.getCreatedAt(it) } ?: now
            anchorDao.upsert(AnchorEntity(anchorId, clean, description?.trim()?.ifEmpty { null }, created, now))
        }
        return anchorId
    }

    suspend fun deleteAnchor(id: String) = anchorDao.delete(id)
}

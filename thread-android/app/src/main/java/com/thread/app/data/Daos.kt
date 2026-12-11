package com.thread.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Transaction
    @RawQuery(
        observedEntities = [
            EventEntity::class, EventPersonRef::class, EventPlaceRef::class, EventTagRef::class,
            EventAnchorRef::class, PersonEntity::class, PlaceEntity::class, TagEntity::class, AnchorEntity::class,
        ],
    )
    fun search(query: SupportSQLiteQuery): Flow<List<EventWithRelations>>

    @Transaction
    @Query("SELECT * FROM events WHERE id = :id")
    fun observe(id: String): Flow<EventWithRelations?>

    @Transaction
    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun get(id: String): EventWithRelations?

    @Upsert
    suspend fun upsert(event: EventEntity)

    @Query("UPDATE events SET deleted_at = :at WHERE id = :id")
    suspend fun softDelete(id: String, at: Long)

    @Query("UPDATE events SET deleted_at = NULL WHERE id = :id")
    suspend fun restore(id: String)

    @Query("DELETE FROM events WHERE id = :id AND deleted_at IS NOT NULL")
    suspend fun purge(id: String): Int

    @Query("DELETE FROM events WHERE deleted_at IS NOT NULL AND deleted_at < :before")
    suspend fun purgeDeletedBefore(before: Long): Int

    @Query("DELETE FROM events WHERE deleted_at IS NOT NULL")
    suspend fun emptyTrash(): Int

    @Transaction
    @Query("SELECT * FROM events WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
    fun observeTrash(): Flow<List<EventWithRelations>>

    @Query("SELECT COUNT(*) FROM events WHERE deleted_at IS NULL")
    fun observeLiveCount(): Flow<Int>

    // --- relations of one event ---
    @Query("DELETE FROM event_people WHERE event_id = :eventId") suspend fun clearPeople(eventId: String)
    @Query("DELETE FROM event_places WHERE event_id = :eventId") suspend fun clearPlaces(eventId: String)
    @Query("DELETE FROM event_tags WHERE event_id = :eventId") suspend fun clearTags(eventId: String)
    @Query("DELETE FROM event_anchors WHERE event_id = :eventId") suspend fun clearAnchors(eventId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addPeople(refs: List<EventPersonRef>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addPlaces(refs: List<EventPlaceRef>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addTags(refs: List<EventTagRef>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addAnchors(refs: List<EventAnchorRef>)

    // --- links between events (SRD 3.4) ---
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addLink(link: EventLinkEntity)

    @Query("DELETE FROM event_links WHERE (from_id = :a AND to_id = :b) OR (from_id = :b AND to_id = :a)")
    suspend fun removeLink(a: String, b: String)

    @Transaction
    @Query(
        """SELECT e.* FROM events e WHERE e.deleted_at IS NULL AND e.id IN (
             SELECT to_id FROM event_links WHERE from_id = :id
             UNION SELECT from_id FROM event_links WHERE to_id = :id)
           ORDER BY e.sort_key DESC, e.created_at DESC""",
    )
    fun observeLinked(id: String): Flow<List<EventWithRelations>>
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM people WHERE name = :name LIMIT 1") suspend fun personByName(name: String): PersonEntity?
    @Query("SELECT * FROM places WHERE name = :name LIMIT 1") suspend fun placeByName(name: String): PlaceEntity?
    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1") suspend fun tagByName(name: String): TagEntity?

    @Insert suspend fun insertPerson(p: PersonEntity)
    @Insert suspend fun insertPlace(p: PlaceEntity)
    @Insert suspend fun insertTag(t: TagEntity)

    // Counts only live events, so the lists reflect what the user can see.
    @Query(
        """SELECT p.id AS id, p.name AS name, COUNT(e.id) AS count FROM people p
           LEFT JOIN event_people r ON r.person_id = p.id
           LEFT JOIN events e ON e.id = r.event_id AND e.deleted_at IS NULL
           GROUP BY p.id ORDER BY count DESC, p.name""",
    )
    fun observePeople(): Flow<List<NamedCount>>

    @Query(
        """SELECT p.id AS id, p.name AS name, COUNT(e.id) AS count FROM places p
           LEFT JOIN event_places r ON r.place_id = p.id
           LEFT JOIN events e ON e.id = r.event_id AND e.deleted_at IS NULL
           GROUP BY p.id ORDER BY count DESC, p.name""",
    )
    fun observePlaces(): Flow<List<NamedCount>>

    @Query(
        """SELECT t.id AS id, t.name AS name, COUNT(e.id) AS count FROM tags t
           LEFT JOIN event_tags r ON r.tag_id = t.id
           LEFT JOIN events e ON e.id = r.event_id AND e.deleted_at IS NULL
           GROUP BY t.id ORDER BY count DESC, t.name""",
    )
    fun observeTags(): Flow<List<NamedCount>>

    /** Removes names no longer used by any event, live or in the trash. */
    @Query("DELETE FROM people WHERE id NOT IN (SELECT person_id FROM event_people)") suspend fun pruneOrphanPeople()
    @Query("DELETE FROM places WHERE id NOT IN (SELECT place_id FROM event_places)") suspend fun pruneOrphanPlaces()
    @Query("DELETE FROM tags WHERE id NOT IN (SELECT tag_id FROM event_tags)") suspend fun pruneOrphanTags()
}

@Dao
interface AnchorDao {
    @Query(
        """SELECT a.*, COUNT(e.id) AS event_count FROM anchors a
           LEFT JOIN event_anchors r ON r.anchor_id = a.id
           LEFT JOIN events e ON e.id = r.event_id AND e.deleted_at IS NULL
           GROUP BY a.id ORDER BY a.name""",
    )
    fun observeAll(): Flow<List<AnchorWithCount>>

    @Query("SELECT * FROM anchors WHERE id = :id") fun observe(id: String): Flow<AnchorEntity?>

    @Query("SELECT created_at FROM anchors WHERE id = :id") suspend fun getCreatedAt(id: String): Long?

    @Upsert suspend fun upsert(anchor: AnchorEntity)

    /** Cascades only to event_anchors; events stay (SRD 4.2, AC-11). */
    @Query("DELETE FROM anchors WHERE id = :id") suspend fun delete(id: String)
}

package com.thread.app.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.thread.core.Certainty
import com.thread.core.DatePrecision
import com.thread.core.EventSource
import com.thread.core.Mood
import com.thread.core.PartialDate
import com.thread.core.Season

/** SRD 3.1. IDs are UUID strings so records stay unique across backup and restore. */
@Entity(
    tableName = "events",
    indices = [Index("sort_key"), Index("deleted_at")],
)
data class EventEntity(
    @PrimaryKey val id: String,
    val title: String?,
    val description: String?,
    @ColumnInfo(name = "date_year") val dateYear: Int?,
    @ColumnInfo(name = "date_month") val dateMonth: Int?,
    @ColumnInfo(name = "date_day") val dateDay: Int?,
    @ColumnInfo(name = "date_season") val dateSeason: String?,
    @ColumnInfo(name = "date_precision") val datePrecision: String,
    /** Epoch days; null when the date is unknown. Used for date-range search. */
    @ColumnInfo(name = "range_start") val rangeStart: Long?,
    @ColumnInfo(name = "range_end") val rangeEnd: Long?,
    @ColumnInfo(name = "sort_key") val sortKey: Long?,
    /** Minutes since midnight. */
    @ColumnInfo(name = "time_minutes") val timeMinutes: Int?,
    @ColumnInfo(name = "time_approximate") val timeApproximate: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    val mood: String?,
    val source: String,
    val certainty: String,
    /** Soft delete marker (SRD 10.3). Null for live records. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    val partialDate: PartialDate
        get() = PartialDate(
            precision = DatePrecision.valueOf(datePrecision),
            year = dateYear, month = dateMonth, day = dateDay,
            season = dateSeason?.let { Season.valueOf(it) },
        )
    val sourceEnum: EventSource get() = EventSource.valueOf(source)
    val certaintyEnum: Certainty get() = Certainty.valueOf(certainty)
    val moodEnum: Mood? get() = mood?.let { runCatching { Mood.valueOf(it) }.getOrNull() }
}

@Entity(tableName = "people", indices = [Index(value = ["name"], unique = true)])
data class PersonEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
)

@Entity(tableName = "places", indices = [Index(value = ["name"], unique = true)])
data class PlaceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
)

/** Life anchor (SRD 4.2). */
@Entity(tableName = "anchors")
data class AnchorEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

// Join tables cascade on both sides: deleting an anchor removes only the link,
// never the events (AC-11).

@Entity(
    tableName = "event_people", primaryKeys = ["event_id", "person_id"],
    indices = [Index("person_id")],
    foreignKeys = [
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["event_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["person_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EventPersonRef(@ColumnInfo(name = "event_id") val eventId: String, @ColumnInfo(name = "person_id") val personId: String)

@Entity(
    tableName = "event_places", primaryKeys = ["event_id", "place_id"],
    indices = [Index("place_id")],
    foreignKeys = [
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["event_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PlaceEntity::class, parentColumns = ["id"], childColumns = ["place_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EventPlaceRef(@ColumnInfo(name = "event_id") val eventId: String, @ColumnInfo(name = "place_id") val placeId: String)

@Entity(
    tableName = "event_tags", primaryKeys = ["event_id", "tag_id"],
    indices = [Index("tag_id")],
    foreignKeys = [
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["event_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tag_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EventTagRef(@ColumnInfo(name = "event_id") val eventId: String, @ColumnInfo(name = "tag_id") val tagId: String)

@Entity(
    tableName = "event_anchors", primaryKeys = ["event_id", "anchor_id"],
    indices = [Index("anchor_id")],
    foreignKeys = [
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["event_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AnchorEntity::class, parentColumns = ["id"], childColumns = ["anchor_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EventAnchorRef(@ColumnInfo(name = "event_id") val eventId: String, @ColumnInfo(name = "anchor_id") val anchorId: String)

/** Directed link between two events (SRD 3.4). Shown in both directions in the UI. */
@Entity(
    tableName = "event_links", primaryKeys = ["from_id", "to_id"],
    indices = [Index("to_id")],
    foreignKeys = [
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["from_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["to_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EventLinkEntity(
    @ColumnInfo(name = "from_id") val fromId: String,
    @ColumnInfo(name = "to_id") val toId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * A stored file (photo, recording, document) in app-private storage. Shared between
 * events through [EventAttachmentRef], so deleting one event never deletes a file
 * another event still uses (SRD 10.3). UI arrives in phase 4; the table is here now
 * so that phase needs no schema migration for it.
 */
@Entity(tableName = "attachments", indices = [Index(value = ["sha256"], unique = true)])
data class AttachmentEntity(
    @PrimaryKey val id: String,
    /** Path relative to the app's private files dir. */
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    val kind: String,
    val sha256: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    /** Capture time from metadata, if any. A hint, not proof of the event date (SRD 7.1). */
    @ColumnInfo(name = "captured_at") val capturedAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "event_attachments", primaryKeys = ["event_id", "attachment_id"],
    indices = [Index("attachment_id")],
    foreignKeys = [
        ForeignKey(entity = EventEntity::class, parentColumns = ["id"], childColumns = ["event_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AttachmentEntity::class, parentColumns = ["id"], childColumns = ["attachment_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class EventAttachmentRef(
    @ColumnInfo(name = "event_id") val eventId: String,
    @ColumnInfo(name = "attachment_id") val attachmentId: String,
)

data class EventWithRelations(
    @Embedded val event: EventEntity,
    @Relation(
        parentColumn = "id", entityColumn = "id",
        associateBy = Junction(EventPersonRef::class, parentColumn = "event_id", entityColumn = "person_id"),
    ) val people: List<PersonEntity>,
    @Relation(
        parentColumn = "id", entityColumn = "id",
        associateBy = Junction(EventPlaceRef::class, parentColumn = "event_id", entityColumn = "place_id"),
    ) val places: List<PlaceEntity>,
    @Relation(
        parentColumn = "id", entityColumn = "id",
        associateBy = Junction(EventTagRef::class, parentColumn = "event_id", entityColumn = "tag_id"),
    ) val tags: List<TagEntity>,
    @Relation(
        parentColumn = "id", entityColumn = "id",
        associateBy = Junction(EventAnchorRef::class, parentColumn = "event_id", entityColumn = "anchor_id"),
    ) val anchors: List<AnchorEntity>,
)

data class AnchorWithCount(
    @Embedded val anchor: AnchorEntity,
    @ColumnInfo(name = "event_count") val eventCount: Int,
)

data class NamedCount(val id: String, val name: String, val count: Int)

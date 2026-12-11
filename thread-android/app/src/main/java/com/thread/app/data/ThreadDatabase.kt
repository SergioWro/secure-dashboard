package com.thread.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper

@Database(
    entities = [
        EventEntity::class, PersonEntity::class, PlaceEntity::class, TagEntity::class, AnchorEntity::class,
        EventPersonRef::class, EventPlaceRef::class, EventTagRef::class, EventAnchorRef::class,
        EventLinkEntity::class, AttachmentEntity::class, EventAttachmentRef::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ThreadDatabase : RoomDatabase() {
    abstract fun events(): EventDao
    abstract fun catalog(): CatalogDao
    abstract fun anchors(): AnchorDao

    companion object {
        const val NAME = "thread.db"

        /**
         * Future schema changes go here as explicit Migration objects. There is deliberately
         * no fallbackToDestructiveMigration: an update must never wipe data (SRD 13.4, AC-14).
         */
        val MIGRATIONS = arrayOf<androidx.room.migration.Migration>()

        fun build(context: Context, factory: SupportSQLiteOpenHelper.Factory?): ThreadDatabase =
            Room.databaseBuilder(context, ThreadDatabase::class.java, NAME)
                .apply { if (factory != null) openHelperFactory(factory) }
                .addMigrations(*MIGRATIONS)
                .build()
    }
}

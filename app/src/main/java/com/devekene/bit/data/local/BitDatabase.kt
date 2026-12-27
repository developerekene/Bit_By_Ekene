package com.devekene.bit.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MediaTaskEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class BitDatabase : RoomDatabase() {
    abstract fun mediaTaskDao(): MediaTaskDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: BitDatabase? = null

        fun getInstance(context: Context): BitDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BitDatabase::class.java,
                    "bit_local_media.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

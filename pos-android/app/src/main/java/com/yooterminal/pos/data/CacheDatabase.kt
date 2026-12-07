package com.yooterminal.pos.data

import androidx.room.Database
import androidx.room.RoomDatabase

/** SQLite database holding cached response bodies for offline reads. */
@Database(entities = [CacheEntry::class], version = 1, exportSchema = false)
abstract class CacheDatabase : RoomDatabase() {

    abstract fun cacheDao(): CacheDao
}

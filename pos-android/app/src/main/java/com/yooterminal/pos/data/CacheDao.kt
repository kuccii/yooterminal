package com.yooterminal.pos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Room access for the offline response cache. `key` is backticked: KEY is a SQLite word. */
@Dao
interface CacheDao {

    @Query("SELECT * FROM cache_entry WHERE `key` = :key")
    suspend fun read(key: String): CacheEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun write(entry: CacheEntry)

    @Query("DELETE FROM cache_entry")
    suspend fun clear()
}

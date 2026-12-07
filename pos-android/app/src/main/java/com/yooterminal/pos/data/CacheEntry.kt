package com.yooterminal.pos.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One cached HTTP response body, keyed by the request it answers. */
@Entity(tableName = "cache_entry")
data class CacheEntry(
    @PrimaryKey val key: String,
    val body: String,
    val fetchedAt: Long,
)

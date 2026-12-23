package com.example.data.local

import androidx.room.Entity

@Entity(
    tableName = "bookmarks",
    primaryKeys = ["comicUri", "pageIndex"]
)
data class BookmarkEntity(
    val comicUri: String,
    val pageIndex: Int,
    val createdAt: Long = System.currentTimeMillis()
)

package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    @Query("SELECT pageIndex FROM bookmarks WHERE comicUri = :comicUri ORDER BY pageIndex ASC")
    fun observeBookmarkedPages(comicUri: String): Flow<List<Int>>

    @Query("SELECT pageIndex FROM bookmarks WHERE comicUri = :comicUri ORDER BY pageIndex ASC")
    suspend fun getBookmarkedPages(comicUri: String): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE comicUri = :comicUri AND pageIndex = :pageIndex")
    suspend fun delete(comicUri: String, pageIndex: Int)
}

package com.linkorganize.hasib.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks ORDER BY manualOrder ASC, id DESC")
    fun getAllBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE type IN ('LINK', 'VIDEO') ORDER BY manualOrder ASC, id DESC")
    fun getAllLinks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE collectionName = :collection ORDER BY manualOrder ASC, id DESC")
    fun getBookmarksByCollection(collection: String): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE isFavorite = 1 ORDER BY manualOrder ASC, id DESC")
    fun getFavoriteBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE type = 'VIDEO' ORDER BY manualOrder ASC, id DESC")
    fun getVideoBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE type = 'LINK' ORDER BY manualOrder ASC, id DESC")
    fun getLinkBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE tags = '' OR tags IS NULL ORDER BY manualOrder ASC, id DESC")
    fun getUntaggedBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE id = :id LIMIT 1")
    suspend fun getBookmarkById(id: Long): Bookmark?

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun getBookmarkCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: Bookmark): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarks(bookmarks: List<Bookmark>): List<Long>

    @Update
    suspend fun updateBookmark(bookmark: Bookmark)

    @Update
    suspend fun updateBookmarks(bookmarks: List<Bookmark>)

    @Query("UPDATE bookmarks SET collectionName = :collectionName WHERE id = :bookmarkId")
    suspend fun updateBookmarkCollection(bookmarkId: Long, collectionName: String?)

    @Delete
    suspend fun deleteBookmark(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAllBookmarks()

    // Collections
    @Query("SELECT * FROM collections ORDER BY createdAt ASC")
    fun getAllCollections(): Flow<List<BookmarkCollection>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: BookmarkCollection): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollections(collections: List<BookmarkCollection>): List<Long>

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollectionById(id: Long)

    @Query("DELETE FROM collections")
    suspend fun clearAllCollections()
}

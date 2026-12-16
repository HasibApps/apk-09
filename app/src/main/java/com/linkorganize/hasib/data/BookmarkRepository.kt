package com.linkorganize.hasib.data

import kotlinx.coroutines.flow.Flow

class BookmarkRepository(private val dao: BookmarkDao) {

    val allBookmarks: Flow<List<Bookmark>> = dao.getAllBookmarks()
    val allLinks: Flow<List<Bookmark>> = dao.getAllLinks()
    val favoriteBookmarks: Flow<List<Bookmark>> = dao.getFavoriteBookmarks()
    val videoBookmarks: Flow<List<Bookmark>> = dao.getVideoBookmarks()
    val linkBookmarks: Flow<List<Bookmark>> = dao.getLinkBookmarks()
    val untaggedBookmarks: Flow<List<Bookmark>> = dao.getUntaggedBookmarks()
    val allCollections: Flow<List<BookmarkCollection>> = dao.getAllCollections()

    fun getBookmarksByCollection(name: String): Flow<List<Bookmark>> =
        dao.getBookmarksByCollection(name)

    suspend fun insertBookmark(bookmark: Bookmark): Long = dao.insertBookmark(bookmark)

    suspend fun insertBookmarks(bookmarks: List<Bookmark>): List<Long> = dao.insertBookmarks(bookmarks)

    suspend fun updateBookmark(bookmark: Bookmark) = dao.updateBookmark(bookmark)

    suspend fun updateBookmarks(bookmarks: List<Bookmark>) = dao.updateBookmarks(bookmarks)

    suspend fun updateBookmarkCollection(bookmarkId: Long, collectionName: String?) =
        dao.updateBookmarkCollection(bookmarkId, collectionName)

    suspend fun deleteBookmark(bookmark: Bookmark) = dao.deleteBookmark(bookmark)

    suspend fun deleteBookmarkById(id: Long) = dao.deleteBookmarkById(id)

    suspend fun insertCollection(collection: BookmarkCollection): Long =
        dao.insertCollection(collection)

    suspend fun insertCollections(collections: List<BookmarkCollection>): List<Long> =
        dao.insertCollections(collections)

    suspend fun deleteCollection(id: Long) = dao.deleteCollectionById(id)

    suspend fun clearAll() {
        dao.clearAllBookmarks()
        dao.clearAllCollections()
    }
}

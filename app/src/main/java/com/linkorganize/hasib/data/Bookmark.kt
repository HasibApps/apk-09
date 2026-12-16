package com.linkorganize.hasib.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BookmarkType {
    VIDEO,
    LINK,
    IMAGE,
    FILE
}

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val url: String,
    val domain: String = "",
    val thumbnailUrl: String = "",
    val type: BookmarkType = BookmarkType.LINK,
    val collectionName: String? = null,
    val isFavorite: Boolean = false,
    val tags: String = "", // Comma-separated tags
    val createdAt: Long = System.currentTimeMillis(),
    val displayDate: String = "Sep 24, 2026",
    val notes: String = "",
    val manualOrder: Int = 0
)

@Entity(tableName = "collections")
data class BookmarkCollection(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val iconName: String = "folder",
    val colorHex: String = "#7C4DFF",
    val createdAt: Long = System.currentTimeMillis()
)

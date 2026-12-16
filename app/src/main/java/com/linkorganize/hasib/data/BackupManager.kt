package com.linkorganize.hasib.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

object BackupManager {

    fun buildBackupJsonString(
        bookmarks: List<Bookmark>,
        collections: List<BookmarkCollection>
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val collectionsArray = JSONArray()
        for (col in collections) {
            val cObj = JSONObject()
            cObj.put("id", col.id)
            cObj.put("name", col.name)
            cObj.put("iconName", col.iconName)
            cObj.put("colorHex", col.colorHex)
            collectionsArray.put(cObj)
        }
        root.put("collections", collectionsArray)

        val bookmarksArray = JSONArray()
        for (b in bookmarks) {
            val bObj = JSONObject()
            bObj.put("id", b.id)
            bObj.put("title", b.title)
            bObj.put("url", b.url)
            bObj.put("domain", b.domain)
            bObj.put("thumbnailUrl", b.thumbnailUrl)
            bObj.put("type", b.type.name)
            bObj.put("collectionName", b.collectionName ?: "")
            bObj.put("isFavorite", b.isFavorite)
            bObj.put("tags", b.tags)
            bObj.put("createdAt", b.createdAt)
            bObj.put("displayDate", b.displayDate)
            bObj.put("notes", b.notes)
            bObj.put("manualOrder", b.manualOrder)
            bookmarksArray.put(bObj)
        }
        root.put("bookmarks", bookmarksArray)
        return root.toString(2)
    }

    fun parseBackupJsonString(
        jsonStr: String
    ): Pair<List<Bookmark>, List<BookmarkCollection>>? {
        return try {
            val root = JSONObject(jsonStr)
            val restoredCollections = mutableListOf<BookmarkCollection>()
            val restoredBookmarks = mutableListOf<Bookmark>()

            if (root.has("collections")) {
                val colsArray = root.getJSONArray("collections")
                for (i in 0 until colsArray.length()) {
                    val cObj = colsArray.getJSONObject(i)
                    restoredCollections.add(
                        BookmarkCollection(
                            id = 0,
                            name = cObj.optString("name", "Collection"),
                            iconName = cObj.optString("iconName", "folder"),
                            colorHex = cObj.optString("colorHex", "#7C4DFF"),
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }

            if (root.has("bookmarks")) {
                val bmsArray = root.getJSONArray("bookmarks")
                for (i in 0 until bmsArray.length()) {
                    val bObj = bmsArray.getJSONObject(i)
                    val typeStr = bObj.optString("type", BookmarkType.LINK.name)
                    val bookmarkType = try {
                        BookmarkType.valueOf(typeStr)
                    } catch (e: Exception) {
                        BookmarkType.LINK
                    }

                    restoredBookmarks.add(
                        Bookmark(
                            id = 0,
                            title = bObj.optString("title", "Untitled Bookmark"),
                            url = bObj.optString("url", ""),
                            domain = bObj.optString("domain", ""),
                            thumbnailUrl = bObj.optString("thumbnailUrl", ""),
                            type = bookmarkType,
                            collectionName = bObj.optString("collectionName").ifBlank { null },
                            isFavorite = bObj.optBoolean("isFavorite", false),
                            tags = bObj.optString("tags", ""),
                            createdAt = bObj.optLong("createdAt", System.currentTimeMillis()),
                            displayDate = bObj.optString("displayDate", "Sep 24, 2026"),
                            notes = bObj.optString("notes", ""),
                            manualOrder = bObj.optInt("manualOrder", 0)
                        )
                    )
                }
            }

            Pair(restoredBookmarks, restoredCollections)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun exportToJson(
        context: Context,
        uri: Uri,
        bookmarks: List<Bookmark>,
        collections: List<BookmarkCollection>
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = buildBackupJsonString(bookmarks, collections)
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                OutputStreamWriter(outputStream).use { writer ->
                    writer.write(json)
                    writer.flush()
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun importFromJson(
        context: Context,
        uri: Uri
    ): Pair<List<Bookmark>, List<BookmarkCollection>>? = withContext(Dispatchers.IO) {
        try {
            val stringBuilder = java.lang.StringBuilder()
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    var line: String? = reader.readLine()
                    while (line != null) {
                        stringBuilder.append(line)
                        line = reader.readLine()
                    }
                }
            }
            parseBackupJsonString(stringBuilder.toString())
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

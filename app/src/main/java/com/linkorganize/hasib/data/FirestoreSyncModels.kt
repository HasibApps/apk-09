package com.linkorganize.hasib.data

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class FirestoreBookmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val domain: String = "",
    val thumbnailUrl: String = "",
    val type: String = BookmarkType.LINK.name,
    val collectionName: String? = null,
    val favorite: Boolean = false,
    val tags: String = "",
    val displayDate: String = "",
    val notes: String = "",
    val manualOrder: Long = 0L,
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalBookmark(): Bookmark {
        val parsedType = enumValues<BookmarkType>().firstOrNull { it.name == type } ?: BookmarkType.LINK
        val resolvedCreatedAt = if (clientCreatedAt > 0L) {
            clientCreatedAt
        } else {
            createdAt?.toDate()?.time ?: System.currentTimeMillis()
        }
        return Bookmark(
            id = 0,
            title = title.ifBlank { "Untitled Bookmark" },
            url = url,
            domain = domain,
            thumbnailUrl = thumbnailUrl,
            type = parsedType,
            collectionName = collectionName?.takeIf { it.isNotBlank() },
            isFavorite = favorite,
            tags = tags,
            createdAt = resolvedCreatedAt,
            displayDate = displayDate.ifBlank { "Dec 16, 2026" },
            notes = notes,
            manualOrder = manualOrder.toInt().coerceAtLeast(0)
        )
    }

    companion object {
        fun toCreateMap(uid: String, bookmark: Bookmark): Map<String, Any> {
            val safeTitle = bookmark.title.trim().take(500).ifBlank { "Untitled Bookmark" }
            val safeUrl = bookmark.url.trim().take(2048).ifBlank { "https://web.com" }
            val safeCollection = bookmark.collectionName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val rawMap: Map<String, Any?> = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "url" to safeUrl,
                "domain" to bookmark.domain.trim().take(255),
                "thumbnailUrl" to bookmark.thumbnailUrl.trim().take(2048),
                "type" to bookmark.type.name,
                "collectionName" to safeCollection,
                "favorite" to bookmark.isFavorite,
                "tags" to bookmark.tags.trim().take(500),
                "displayDate" to bookmark.displayDate.trim().take(64).ifBlank { "Dec 16, 2026" },
                "notes" to bookmark.notes.trim().take(2000),
                "manualOrder" to bookmark.manualOrder.coerceIn(0, 1_000_000).toLong(),
                "clientCreatedAt" to bookmark.createdAt.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            return rawMap.filterValues { it != null } as Map<String, Any>
        }

        fun toFullUpdateMap(bookmark: Bookmark): Map<String, Any> {
            val safeTitle = bookmark.title.trim().take(500).ifBlank { "Untitled Bookmark" }
            val safeUrl = bookmark.url.trim().take(2048).ifBlank { "https://web.com" }
            val safeCollection: Any = bookmark.collectionName?.trim()?.take(120)
                ?.takeIf { it.isNotEmpty() } ?: FieldValue.delete()
            return mapOf(
                "title" to safeTitle,
                "url" to safeUrl,
                "domain" to bookmark.domain.trim().take(255),
                "thumbnailUrl" to bookmark.thumbnailUrl.trim().take(2048),
                "type" to bookmark.type.name,
                "collectionName" to safeCollection,
                "favorite" to bookmark.isFavorite,
                "tags" to bookmark.tags.trim().take(500),
                "displayDate" to bookmark.displayDate.trim().take(64).ifBlank { "Dec 16, 2026" },
                "notes" to bookmark.notes.trim().take(2000),
                "manualOrder" to bookmark.manualOrder.coerceIn(0, 1_000_000).toLong(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreCollection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val iconName: String = "folder",
    val colorHex: String = "#7C4DFF",
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalCollection(): BookmarkCollection {
        val resolvedCreatedAt = if (clientCreatedAt > 0L) {
            clientCreatedAt
        } else {
            createdAt?.toDate()?.time ?: System.currentTimeMillis()
        }
        return BookmarkCollection(
            id = 0,
            name = name.ifBlank { "Collection" },
            iconName = iconName.ifBlank { "folder" },
            colorHex = colorHex.ifBlank { "#7C4DFF" },
            createdAt = resolvedCreatedAt
        )
    }

    companion object {
        fun toCreateMap(uid: String, collection: BookmarkCollection): Map<String, Any> {
            return mapOf(
                "userId" to uid,
                "name" to collection.name.trim().take(120).ifBlank { "Collection" },
                "iconName" to collection.iconName.trim().take(60).ifBlank { "folder" },
                "colorHex" to collection.colorHex.trim().take(20).ifBlank { "#7C4DFF" },
                "clientCreatedAt" to collection.createdAt.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

object FirestoreDocIds {
    fun forBookmark(url: String): String {
        val normalized = url.trim().ifBlank { "empty" }
        return "bm_${sha256Hex(normalized).take(32)}"
    }

    fun forCollection(name: String): String {
        val normalized = name.trim().lowercase().ifBlank { "collection" }
        return "col_${sha256Hex(normalized).take(32)}"
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

package com.linkorganize.hasib.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.linkorganize.hasib.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (!expectedUserId.isNullOrBlank()) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        }
        return uid
    }

    fun observeBookmarks(userId: String): Flow<List<FirestoreBookmark>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/bookmarks"
        emitAll(
            db.collection("users").document(uid).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreBookmark::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCollections(userId: String): Flow<List<FirestoreCollection>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/collections"
        emitAll(
            db.collection("users").document(uid).collection("collections")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreCollection::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertBookmark(userId: String, bookmark: Bookmark): Result<Unit> {
        val docId = FirestoreDocIds.forBookmark(bookmark.url)
        var docPath = "users/$userId/bookmarks/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(FirestoreBookmark.toFullUpdateMap(bookmark)).await()
            } else {
                docRef.set(FirestoreBookmark.toCreateMap(uid, bookmark)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBookmarkFavorite(
        userId: String,
        bookmark: Bookmark,
        isFavorite: Boolean
    ): Result<Unit> {
        val docId = FirestoreDocIds.forBookmark(bookmark.url)
        var docPath = "users/$userId/bookmarks/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "favorite" to isFavorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(FirestoreBookmark.toCreateMap(uid, bookmark.copy(isFavorite = isFavorite))).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBookmarkCollection(
        userId: String,
        bookmark: Bookmark,
        collectionName: String?
    ): Result<Unit> {
        val docId = FirestoreDocIds.forBookmark(bookmark.url)
        var docPath = "users/$userId/bookmarks/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            val safeCollection = collectionName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "collectionName" to (safeCollection ?: FieldValue.delete()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(FirestoreBookmark.toCreateMap(uid, bookmark.copy(collectionName = safeCollection))).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBookmark(userId: String, bookmarkUrl: String): Result<Unit> {
        val docId = FirestoreDocIds.forBookmark(bookmarkUrl)
        var docPath = "users/$userId/bookmarks/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertCollection(userId: String, collection: BookmarkCollection): Result<Unit> {
        val docId = FirestoreDocIds.forCollection(collection.name)
        var docPath = "users/$userId/collections/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("collections").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to collection.name.trim().take(120).ifBlank { "Collection" },
                        "iconName" to collection.iconName.trim().take(60).ifBlank { "folder" },
                        "colorHex" to collection.colorHex.trim().take(20).ifBlank { "#7C4DFF" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(FirestoreCollection.toCreateMap(uid, collection)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCollection(userId: String, collectionName: String): Result<Unit> {
        val docId = FirestoreDocIds.forCollection(collectionName)
        var docPath = "users/$userId/collections/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("collections").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncLocalItemsToCloud(
        userId: String,
        localBookmarks: List<Bookmark>,
        localCollections: List<BookmarkCollection>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            for (col in localCollections) {
                if (col.name.isBlank()) continue
                val colRef = db.collection("users").document(uid)
                    .collection("collections").document(FirestoreDocIds.forCollection(col.name))
                if (!colRef.get().await().exists()) {
                    colRef.set(FirestoreCollection.toCreateMap(uid, col)).await()
                }
            }
            for (bookmark in localBookmarks) {
                if (bookmark.url.isBlank()) continue
                val bmRef = db.collection("users").document(uid)
                    .collection("bookmarks").document(FirestoreDocIds.forBookmark(bookmark.url))
                if (!bmRef.get().await().exists()) {
                    bmRef.set(FirestoreBookmark.toCreateMap(uid, bookmark)).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllUserData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val bookmarksSnap = db.collection("users").document(uid).collection("bookmarks").get().await()
            val collectionsSnap = db.collection("users").document(uid).collection("collections").get().await()
            val refs = bookmarksSnap.documents.map { it.reference } + collectionsSnap.documents.map { it.reference }
            for (chunk in refs.chunked(400)) {
                val batch = db.batch()
                for (ref in chunk) {
                    batch.delete(ref)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

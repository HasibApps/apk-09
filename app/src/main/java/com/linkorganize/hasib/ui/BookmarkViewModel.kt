package com.linkorganize.hasib.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.linkorganize.hasib.R
import com.linkorganize.hasib.data.BackupManager
import com.linkorganize.hasib.data.Bookmark
import com.linkorganize.hasib.data.BookmarkCollection
import com.linkorganize.hasib.data.BookmarkRepository
import com.linkorganize.hasib.data.BookmarkType
import com.linkorganize.hasib.data.DriveBackupResult
import com.linkorganize.hasib.data.DriveRestoreResult
import com.linkorganize.hasib.data.FirestoreBookmark
import com.linkorganize.hasib.data.FirestoreCollection
import com.linkorganize.hasib.data.FirestoreSyncRepository
import com.linkorganize.hasib.data.GoogleDriveBackupManager
import com.linkorganize.hasib.data.LinkParser
import com.linkorganize.hasib.data.SettingsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class Screen {
    HOME,
    ALL_LINKS,
    NEW_BOOKMARK,
    SETTINGS,
    SORT_BY
}

enum class SortOption(val label: String) {
    BY_DATE_DESC("By date ↓"),
    BY_DATE_ASC("By date ↑"),
    BY_NAME_ASC("By name (A-Z)"),
    BY_NAME_DESC("By name (Z-A)"),
    SITES_ASC("Sites (A-Z)"),
    SITES_DESC("Sites (Z-A)"),
    MANUAL("Manual")
}

enum class ViewMode {
    DETAILED,
    COMPACT,
    GRID
}

data class FilterType(
    val id: String,
    val title: String,
    val isCollection: Boolean = false
)

data class DashboardCounts(
    val allBookmarks: Int = 0,
    val allLinks: Int = 0,
    val facebookVideos: Int = 0,
    val youtubeVideos: Int = 0,
    val tiktokVideos: Int = 0,
    val favorites: Int = 0,
    val videos: Int = 0,
    val links: Int = 0,
    val untagged: Int = 0
)

class BookmarkViewModel(
    private val repository: BookmarkRepository,
    val settingsManager: SettingsManager,
    private val firestoreRepo: FirestoreSyncRepository,
    private val currentUserId: String
) : ViewModel() {

    val isDarkMode: StateFlow<Boolean> = settingsManager.isDarkMode
    val isLoggedIn: StateFlow<Boolean> = settingsManager.isLoggedIn
    val googleEmail: StateFlow<String?> = settingsManager.googleEmail
    val googleDisplayName: StateFlow<String?> = settingsManager.googleDisplayName
    val googlePhotoUrl: StateFlow<String?> = settingsManager.googlePhotoUrl
    val lastDriveBackupName: StateFlow<String?> = settingsManager.lastDriveBackupName
    val lastDriveBackupTime: StateFlow<Long> = settingsManager.lastDriveBackupTime

    private val _currentScreen = MutableStateFlow(Screen.HOME)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    private val _activeFilter = MutableStateFlow(FilterType("all_links", "Create By HASIB BRO"))
    val activeFilter: StateFlow<FilterType> = _activeFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.MANUAL)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.DETAILED)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isDriveBusy = MutableStateFlow(false)
    val isDriveBusy: StateFlow<Boolean> = _isDriveBusy.asStateFlow()

    private val _pendingUrl = MutableStateFlow("")
    val pendingUrl: StateFlow<String> = _pendingUrl.asStateFlow()

    fun setPendingUrl(url: String) {
        _pendingUrl.value = url
    }

    fun clearPendingUrl() {
        _pendingUrl.value = ""
    }

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Two-tier Flow error handling for real-time Cloud Firestore streams
    val cloudBookmarksState: StateFlow<UiState<List<FirestoreBookmark>>> =
        firestoreRepo.observeBookmarks(currentUserId)
            .map<List<FirestoreBookmark>, UiState<List<FirestoreBookmark>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud bookmarks", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync bookmarks"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val cloudCollectionsState: StateFlow<UiState<List<FirestoreCollection>>> =
        firestoreRepo.observeCollections(currentUserId)
            .map<List<FirestoreCollection>, UiState<List<FirestoreCollection>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud collections", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync collections"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private var hasPerformedInitialBookmarkSync = false
    private var hasPerformedInitialCollectionSync = false

    init {
        Firebase.auth.currentUser?.let { user ->
            val email = user.email.orEmpty()
            if (email.isNotBlank()) {
                settingsManager.saveGoogleAccount(
                    email = email,
                    displayName = user.displayName,
                    photoUrl = user.photoUrl?.toString()
                )
            }
        }
        startCloudToLocalBridge()
    }

    private fun startCloudToLocalBridge() {
        viewModelScope.launch {
            cloudCollectionsState.collect { state ->
                if (state is UiState.Success) {
                    val cloudCols = state.data
                    val localCols = repository.allCollections.first()
                    val localColKeys = localCols.map { it.name.trim().lowercase() }.toSet()
                    val missingLocally = cloudCols
                        .filter { it.name.isNotBlank() && !localColKeys.contains(it.name.trim().lowercase()) }
                        .map { it.toLocalCollection() }
                    if (missingLocally.isNotEmpty()) {
                        repository.insertCollections(missingLocally)
                    }
                    if (!hasPerformedInitialCollectionSync) {
                        hasPerformedInitialCollectionSync = true
                        val cloudColKeys = cloudCols.map { it.name.trim().lowercase() }.toSet()
                        val localOnlyCols = localCols.filter {
                            it.name.isNotBlank() && !cloudColKeys.contains(it.name.trim().lowercase())
                        }
                        if (localOnlyCols.isNotEmpty()) {
                            firestoreRepo.syncLocalItemsToCloud(currentUserId, emptyList(), localOnlyCols)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            cloudBookmarksState.collect { state ->
                if (state is UiState.Success) {
                    val cloudItems = state.data
                    val localItems = repository.allBookmarks.first()
                    val localUrls = localItems.map { it.url.trim() }.toSet()
                    val missingLocally = cloudItems
                        .filter { it.url.isNotBlank() && !localUrls.contains(it.url.trim()) }
                        .map { it.toLocalBookmark() }
                    if (missingLocally.isNotEmpty()) {
                        repository.insertBookmarks(missingLocally)
                    }
                    if (!hasPerformedInitialBookmarkSync) {
                        hasPerformedInitialBookmarkSync = true
                        val cloudUrls = cloudItems.map { it.url.trim() }.toSet()
                        val localOnlyItems = localItems.filter {
                            it.url.isNotBlank() && !cloudUrls.contains(it.url.trim())
                        }
                        if (localOnlyItems.isNotEmpty()) {
                            firestoreRepo.syncLocalItemsToCloud(currentUserId, localOnlyItems, emptyList())
                        }
                    }
                }
            }
        }
    }

    val allBookmarks: StateFlow<List<Bookmark>> = repository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val collections: StateFlow<List<BookmarkCollection>> = repository.allCollections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // Single pass off-thread computation for all dashboard counts
    val dashboardCounts: StateFlow<DashboardCounts> = repository.allBookmarks
        .map { list ->
            var allLinks = 0
            var fb = 0
            var yt = 0
            var tt = 0
            var fav = 0
            var vid = 0
            var lnk = 0
            var untagged = 0

            for (item in list) {
                if (item.type == BookmarkType.LINK || item.type == BookmarkType.VIDEO) {
                    allLinks++
                }
                if (item.isFacebookPlatform() && (item.type == BookmarkType.VIDEO || item.type == BookmarkType.LINK)) {
                    fb++
                }
                if (item.isYouTubePlatform() && (item.type == BookmarkType.VIDEO || item.type == BookmarkType.LINK)) {
                    yt++
                }
                if (item.isTikTokPlatform() && (item.type == BookmarkType.VIDEO || item.type == BookmarkType.LINK)) {
                    tt++
                }
                if (item.isFavorite) fav++
                if (item.type == BookmarkType.VIDEO) vid++
                if (item.type == BookmarkType.LINK) lnk++
                if (item.tags.isBlank()) untagged++
            }

            DashboardCounts(
                allBookmarks = list.size,
                allLinks = allLinks,
                facebookVideos = fb,
                youtubeVideos = yt,
                tiktokVideos = tt,
                favorites = fav,
                videos = vid,
                links = lnk,
                untagged = untagged
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardCounts())

    // Precompute collection counts in one pass
    val collectionCounts: StateFlow<Map<String, Int>> = repository.allBookmarks
        .map { list ->
            val map = HashMap<String, Int>()
            for (b in list) {
                val col = b.collectionName?.trim()?.lowercase()
                if (!col.isNullOrEmpty()) {
                    map[col] = (map[col] ?: 0) + 1
                }
            }
            map
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    // Current displayed list filtered, searched, and sorted on Dispatchers.Default for lag-free scroll
    val displayedBookmarks: StateFlow<List<Bookmark>> = combine(
        repository.allBookmarks,
        _activeFilter,
        _searchQuery,
        _sortOption
    ) { bookmarks, filter, query, sort ->
        val filtered = when (filter.id) {
            "all_bookmarks" -> bookmarks
            "all_links" -> bookmarks.filter { it.type == BookmarkType.LINK || it.type == BookmarkType.VIDEO }
            "facebook_videos" -> bookmarks.filter {
                it.isFacebookPlatform() && (it.type == BookmarkType.VIDEO || it.type == BookmarkType.LINK)
            }
            "youtube_videos" -> bookmarks.filter {
                it.isYouTubePlatform() && (it.type == BookmarkType.VIDEO || it.type == BookmarkType.LINK)
            }
            "tiktok_videos" -> bookmarks.filter {
                it.isTikTokPlatform() && (it.type == BookmarkType.VIDEO || it.type == BookmarkType.LINK)
            }
            "favorites" -> bookmarks.filter { it.isFavorite }
            "videos" -> bookmarks.filter { it.type == BookmarkType.VIDEO }
            "links" -> bookmarks.filter { it.type == BookmarkType.LINK }
            "without_tags" -> bookmarks.filter { it.tags.isBlank() }
            else -> {
                if (filter.isCollection) {
                    bookmarks.filter { it.collectionName.equals(filter.title, ignoreCase = true) }
                } else {
                    bookmarks
                }
            }
        }

        val searched = if (query.isBlank()) {
            filtered
        } else {
            val q = query.trim()
            filtered.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.domain.contains(q, ignoreCase = true) ||
                    it.url.contains(q, ignoreCase = true)
            }
        }

        when (sort) {
            SortOption.BY_DATE_DESC -> searched.sortedByDescending { it.createdAt }
            SortOption.BY_DATE_ASC -> searched.sortedBy { it.createdAt }
            SortOption.BY_NAME_ASC -> searched.sortedBy { it.title.lowercase() }
            SortOption.BY_NAME_DESC -> searched.sortedByDescending { it.title.lowercase() }
            SortOption.SITES_ASC -> searched.sortedBy { it.domain.lowercase() }
            SortOption.SITES_DESC -> searched.sortedByDescending { it.domain.lowercase() }
            SortOption.MANUAL -> searched.sortedBy { it.manualOrder }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun navigateTo(screen: Screen) {
        _currentScreen.value = screen
    }

    fun openFilter(filterId: String, title: String, isCollection: Boolean = false) {
        _activeFilter.value = FilterType(filterId, title, isCollection)
        _searchQuery.value = ""
        _isSearchActive.value = false
        _isSelectionMode.value = false
        _selectedIds.value = emptySet()
        _currentScreen.value = Screen.ALL_LINKS
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun toggleViewMode() {
        _viewMode.value = when (_viewMode.value) {
            ViewMode.DETAILED -> ViewMode.COMPACT
            ViewMode.COMPACT -> ViewMode.GRID
            ViewMode.GRID -> ViewMode.DETAILED
        }
    }

    fun toggleSelectionMode() {
        val next = !_isSelectionMode.value
        _isSelectionMode.value = next
        if (!next) {
            _selectedIds.value = emptySet()
        }
    }

    fun toggleItemSelection(id: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        _selectedIds.value = current
    }

    fun selectAll(select: Boolean) {
        if (select) {
            _selectedIds.value = displayedBookmarks.value.map { it.id }.toSet()
        } else {
            _selectedIds.value = emptySet()
        }
    }

    fun deleteSelected() {
        viewModelScope.launch {
            val ids = _selectedIds.value
            val toDelete = allBookmarks.value.filter { ids.contains(it.id) }
            toDelete.forEach { item ->
                repository.deleteBookmarkById(item.id)
                firestoreRepo.deleteBookmark(currentUserId, item.url)
            }
            _selectedIds.value = emptySet()
            _isSelectionMode.value = false
            _statusMessage.value = "Deleted ${ids.size} bookmarks"
        }
    }

    fun moveSelectedToCollection(collectionName: String?) {
        viewModelScope.launch {
            val ids = _selectedIds.value
            val targets = allBookmarks.value.filter { ids.contains(it.id) }
            targets.forEach { item ->
                repository.updateBookmarkCollection(item.id, collectionName)
                firestoreRepo.updateBookmarkCollection(currentUserId, item, collectionName)
            }
            _selectedIds.value = emptySet()
            _isSelectionMode.value = false
            _statusMessage.value = if (collectionName != null) {
                "Added ${ids.size} items to $collectionName"
            } else {
                "Removed ${ids.size} items from collection"
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSearch() {
        _isSearchActive.value = !_isSearchActive.value
        if (!_isSearchActive.value) {
            _searchQuery.value = ""
        }
    }

    fun setDarkMode(enabled: Boolean) {
        settingsManager.setDarkMode(enabled)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showStatus(msg: String) {
        _statusMessage.value = msg
    }

    fun connectGoogleDriveAccount(accessToken: String, selectedEmail: String?) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val userInfo = GoogleDriveBackupManager.fetchUserInfo(accessToken, selectedEmail)
                val email = userInfo?.email ?: selectedEmail.orEmpty()
                if (email.isNotBlank()) {
                    settingsManager.saveGoogleAccount(
                        email = email,
                        displayName = userInfo?.name,
                        photoUrl = userInfo?.photoUrl
                    )
                    _statusMessage.value = "Google Drive connected: $email"
                } else {
                    _statusMessage.value = "Failed to verify Gmail account."
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun backupToGoogleDrive(context: Context, accessToken: String) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val appName = context.getString(R.string.app_name)
                val jsonContent = BackupManager.buildBackupJsonString(
                    bookmarks = allBookmarks.value,
                    collections = collections.value
                )
                when (val result = GoogleDriveBackupManager.backupToGoogleDrive(accessToken, appName, jsonContent)) {
                    is DriveBackupResult.Success -> {
                        settingsManager.saveLastDriveBackup(result.fileName)
                        _statusMessage.value = "Saved to Google Drive: ${result.fileName}"
                    }
                    is DriveBackupResult.Error -> {
                        _statusMessage.value = result.message
                    }
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun restoreFromGoogleDrive(context: Context, accessToken: String) {
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val appName = context.getString(R.string.app_name)
                when (val result = GoogleDriveBackupManager.restoreFromGoogleDrive(accessToken, appName)) {
                    is DriveRestoreResult.Success -> {
                        val parsed = BackupManager.parseBackupJsonString(result.jsonContent)
                        if (parsed != null) {
                            val (bookmarks, cols) = parsed
                            val restoredCounts = restoreParsedData(bookmarks, cols)
                            settingsManager.saveLastDriveBackup(result.fileName)
                            _statusMessage.value =
                                "Restored ${restoredCounts.first} bookmarks from ${result.fileName}"
                        } else {
                            _statusMessage.value = "Backup file ${result.fileName} is invalid JSON."
                        }
                    }
                    is DriveRestoreResult.Error -> {
                        _statusMessage.value = result.message
                    }
                }
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun setBookmarkCollection(bookmark: Bookmark, collectionName: String?) {
        viewModelScope.launch {
            repository.updateBookmarkCollection(bookmark.id, collectionName)
            firestoreRepo.updateBookmarkCollection(currentUserId, bookmark, collectionName)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to sync collection update" }
            _statusMessage.value = if (collectionName != null) {
                "Added to collection: $collectionName"
            } else {
                "Removed from collection"
            }
        }
    }

    fun addBookmarkFromUrl(
        url: String,
        collection: String? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val metadata = LinkParser.parseUrl(url)
                val newBookmark = Bookmark(
                    title = metadata.title,
                    url = metadata.url,
                    domain = metadata.domain,
                    thumbnailUrl = metadata.thumbnailUrl,
                    type = metadata.type,
                    collectionName = collection,
                    displayDate = metadata.displayDate,
                    createdAt = System.currentTimeMillis()
                )
                repository.insertBookmark(newBookmark)
                firestoreRepo.upsertBookmark(currentUserId, newBookmark)
                _statusMessage.value = "Bookmark added: ${metadata.title.take(30)}..."
                onSuccess?.invoke()
                _currentScreen.value = Screen.ALL_LINKS
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Failed to parse link: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun addCustomMediaBookmark(
        title: String,
        uriString: String,
        type: BookmarkType,
        domainLabel: String,
        thumbnailUrl: String = ""
    ) {
        viewModelScope.launch {
            val date = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
            val bookmark = Bookmark(
                title = title,
                url = uriString,
                domain = domainLabel,
                thumbnailUrl = thumbnailUrl,
                type = type,
                displayDate = date,
                createdAt = System.currentTimeMillis()
            )
            repository.insertBookmark(bookmark)
            firestoreRepo.upsertBookmark(currentUserId, bookmark)
            _statusMessage.value = "Added $domainLabel"
            _currentScreen.value = Screen.ALL_LINKS
        }
    }

    fun toggleFavorite(bookmark: Bookmark) {
        viewModelScope.launch {
            val updated = bookmark.copy(isFavorite = !bookmark.isFavorite)
            repository.updateBookmark(updated)
            firestoreRepo.updateBookmarkFavorite(currentUserId, bookmark, updated.isFavorite)
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmark)
            firestoreRepo.deleteBookmark(currentUserId, bookmark.url)
            _statusMessage.value = "Bookmark deleted"
        }
    }

    fun updateBookmarkDetails(
        bookmark: Bookmark,
        newTitle: String,
        newThumbnailUrl: String,
        newCollection: String?
    ) {
        viewModelScope.launch {
            val updated = bookmark.copy(
                title = newTitle.trim(),
                thumbnailUrl = newThumbnailUrl.trim(),
                collectionName = newCollection
            )
            repository.updateBookmark(updated)
            firestoreRepo.upsertBookmark(currentUserId, updated)
            _statusMessage.value = "Bookmark updated"
        }
    }

    fun refreshBookmarkMetadata(bookmark: Bookmark) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val metadata = LinkParser.parseUrl(bookmark.url)
                val updated = bookmark.copy(
                    title = if (metadata.title.isNotBlank()) metadata.title else bookmark.title,
                    thumbnailUrl = if (metadata.thumbnailUrl.isNotBlank()) metadata.thumbnailUrl else bookmark.thumbnailUrl,
                    domain = if (metadata.domain.isNotBlank()) metadata.domain else bookmark.domain,
                    type = metadata.type
                )
                repository.updateBookmark(updated)
                firestoreRepo.upsertBookmark(currentUserId, updated)
                _statusMessage.value = "Updated: ${updated.title.take(30)}..."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = "Failed to refresh: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun createCollection(name: String, onCreated: ((BookmarkCollection) -> Unit)? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val existing = collections.value.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            if (existing != null) {
                onCreated?.invoke(existing)
                return@launch
            }
            val collection = BookmarkCollection(
                name = name.trim(),
                iconName = "folder",
                colorHex = "#7C4DFF"
            )
            val id = repository.insertCollection(collection)
            firestoreRepo.upsertCollection(currentUserId, collection)
            _statusMessage.value = "Collection '$name' created"
            onCreated?.invoke(collection.copy(id = id))
        }
    }

    fun deleteCollection(collection: BookmarkCollection) {
        viewModelScope.launch {
            repository.deleteCollection(collection.id)
            firestoreRepo.deleteCollection(currentUserId, collection.name)
            _statusMessage.value = "Collection '${collection.name}' deleted"
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAll()
            firestoreRepo.clearAllUserData(currentUserId)
            _statusMessage.value = "All data cleared (0 bookmarks)"
        }
    }

    fun exportData(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = BackupManager.exportToJson(
                context = context,
                uri = uri,
                bookmarks = allBookmarks.value,
                collections = collections.value
            )
            _isLoading.value = false
            if (success) {
                Toast.makeText(context, "Data successfully exported!", Toast.LENGTH_LONG).show()
                _statusMessage.value = "Data exported successfully!"
            } else {
                Toast.makeText(context, "Export failed. Please check permissions.", Toast.LENGTH_LONG).show()
                _statusMessage.value = "Export failed"
            }
        }
    }

    fun restoreData(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = BackupManager.importFromJson(context, uri)
            if (result != null) {
                val (bookmarks, cols) = result
                val counts = restoreParsedData(bookmarks, cols)
                _isLoading.value = false
                Toast.makeText(
                    context,
                    "Restored ${counts.first} bookmarks & ${counts.second} collections!",
                    Toast.LENGTH_LONG
                ).show()
                _statusMessage.value = "Restored ${counts.first} items"
            } else {
                _isLoading.value = false
                Toast.makeText(context, "Failed to read JSON backup file.", Toast.LENGTH_LONG).show()
                _statusMessage.value = "Restore failed"
            }
        }
    }

    private suspend fun restoreParsedData(
        bookmarks: List<Bookmark>,
        cols: List<BookmarkCollection>
    ): Pair<Int, Int> {
        val existingColNames = collections.value.map { it.name.trim().lowercase() }.toMutableSet()
        val newCols = cols.filter { col ->
            val key = col.name.trim().lowercase()
            if (key.isNotEmpty() && !existingColNames.contains(key)) {
                existingColNames.add(key)
                true
            } else {
                false
            }
        }
        if (newCols.isNotEmpty()) repository.insertCollections(newCols)

        val existingUrls = allBookmarks.value.map { it.url.trim() }.toMutableSet()
        val newBookmarks = bookmarks.filter { b ->
            val u = b.url.trim()
            if (u.isNotEmpty() && !existingUrls.contains(u)) {
                existingUrls.add(u)
                true
            } else {
                false
            }
        }
        if (newBookmarks.isNotEmpty()) repository.insertBookmarks(newBookmarks)

        if (newBookmarks.isNotEmpty() || newCols.isNotEmpty()) {
            firestoreRepo.syncLocalItemsToCloud(currentUserId, newBookmarks, newCols)
        }

        return Pair(newBookmarks.size, newCols.size)
    }

    fun openUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open URL: $url", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareLink(context: Context, bookmark: Bookmark) {
        try {
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, "${bookmark.title}\n${bookmark.url}")
                type = "text/plain"
            }
            val shareIntent = Intent.createChooser(sendIntent, "Share bookmark")
            shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(shareIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Sharing failed", Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "BookmarkVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

fun Bookmark.isFacebookPlatform(): Boolean =
    domain.contains("facebook", ignoreCase = true) ||
        domain.contains("fb.watch", ignoreCase = true) ||
        domain.contains("fb.com", ignoreCase = true) ||
        url.contains("facebook.com", ignoreCase = true) ||
        url.contains("fb.watch", ignoreCase = true) ||
        url.contains("fb.com", ignoreCase = true)

fun Bookmark.isYouTubePlatform(): Boolean =
    domain.contains("youtube", ignoreCase = true) ||
        domain.contains("youtu.be", ignoreCase = true) ||
        url.contains("youtube.com", ignoreCase = true) ||
        url.contains("youtu.be", ignoreCase = true)

fun Bookmark.isTikTokPlatform(): Boolean =
    domain.contains("tiktok", ignoreCase = true) ||
        url.contains("tiktok.com", ignoreCase = true)

package com.linkorganize.hasib.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linkorganize.hasib.data.AppDatabase
import com.linkorganize.hasib.data.BackupManager
import com.linkorganize.hasib.data.Bookmark
import com.linkorganize.hasib.data.BookmarkCollection
import com.linkorganize.hasib.data.BookmarkRepository
import com.linkorganize.hasib.data.BookmarkType
import com.linkorganize.hasib.data.LinkParser
import com.linkorganize.hasib.data.SettingsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

class BookmarkViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: BookmarkRepository
    val settingsManager = SettingsManager(application)
    val isDarkMode: StateFlow<Boolean> = settingsManager.isDarkMode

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

    // Multi-selection state
    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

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

    init {
        val database = AppDatabase.getDatabase(application)
        repository = BookmarkRepository(database.bookmarkDao())
    }

    val allBookmarks: StateFlow<List<Bookmark>> = repository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val collections: StateFlow<List<BookmarkCollection>> = repository.allCollections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Derived counts - all initialized strictly to 0
    val allBookmarksCount: StateFlow<Int> = repository.allBookmarks
        .combine(MutableStateFlow(0)) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allLinksCount: StateFlow<Int> = repository.allLinks
        .combine(MutableStateFlow(0)) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val favoritesCount: StateFlow<Int> = repository.favoriteBookmarks
        .combine(MutableStateFlow(0)) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val videosCount: StateFlow<Int> = repository.videoBookmarks
        .combine(MutableStateFlow(0)) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val linksCount: StateFlow<Int> = repository.linkBookmarks
        .combine(MutableStateFlow(0)) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val untaggedCount: StateFlow<Int> = repository.untaggedBookmarks
        .combine(MutableStateFlow(0)) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Current displayed list based on active filter, search query, and sort option
    val displayedBookmarks: StateFlow<List<Bookmark>> = combine(
        repository.allBookmarks,
        _activeFilter,
        _searchQuery,
        _sortOption
    ) { bookmarks, filter, query, sort ->
        val filtered = when (filter.id) {
            "all_bookmarks" -> bookmarks
            "all_links" -> bookmarks.filter { it.type == BookmarkType.LINK || it.type == BookmarkType.VIDEO }
            "favorites" -> bookmarks.filter { it.isFavorite }
            "fb", "yt", "tt" -> bookmarks.filter { com.linkorganize.hasib.data.isFrom(it.url, filter.id) }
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
            filtered.filter {
                it.title.contains(query, ignoreCase = true) ||
                        it.domain.contains(query, ignoreCase = true) ||
                        it.url.contains(query, ignoreCase = true)
            }
        }

        // Apply sorting
        when (sort) {
            SortOption.BY_DATE_DESC -> searched.sortedByDescending { it.createdAt }
            SortOption.BY_DATE_ASC -> searched.sortedBy { it.createdAt }
            SortOption.BY_NAME_ASC -> searched.sortedBy { it.title.lowercase() }
            SortOption.BY_NAME_DESC -> searched.sortedByDescending { it.title.lowercase() }
            SortOption.SITES_ASC -> searched.sortedBy { it.domain.lowercase() }
            SortOption.SITES_DESC -> searched.sortedByDescending { it.domain.lowercase() }
            SortOption.MANUAL -> searched.sortedBy { it.manualOrder }
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
            ids.forEach { id ->
                repository.deleteBookmarkById(id)
            }
            _selectedIds.value = emptySet()
            _isSelectionMode.value = false
            _statusMessage.value = "Deleted ${ids.size} bookmarks"
        }
    }

    fun moveSelectedToCollection(collectionName: String?) {
        viewModelScope.launch {
            val ids = _selectedIds.value
            ids.forEach { id ->
                repository.updateBookmarkCollection(id, collectionName)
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

    // Assign bookmark to collection
    fun setBookmarkCollection(bookmark: Bookmark, collectionName: String?) {
        viewModelScope.launch {
            repository.updateBookmarkCollection(bookmark.id, collectionName)
            _statusMessage.value = if (collectionName != null) {
                "Added to collection: $collectionName"
            } else {
                "Removed from collection"
            }
        }
    }

    // Add smart parsed link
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
                _statusMessage.value = "Bookmark added: ${metadata.title.take(30)}..."
                onSuccess?.invoke()
                _currentScreen.value = Screen.ALL_LINKS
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
            _statusMessage.value = "Added $domainLabel"
            _currentScreen.value = Screen.ALL_LINKS
        }
    }

    fun toggleFavorite(bookmark: Bookmark) {
        viewModelScope.launch {
            val updated = bookmark.copy(isFavorite = !bookmark.isFavorite)
            repository.updateBookmark(updated)
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmark)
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
                _statusMessage.value = "Updated: ${updated.title.take(30)}..."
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
            val collection = BookmarkCollection(
                name = name.trim(),
                iconName = "folder",
                colorHex = "#7C4DFF"
            )
            val id = repository.insertCollection(collection)
            _statusMessage.value = "Collection '$name' created"
            onCreated?.invoke(collection.copy(id = id))
        }
    }

    fun deleteCollection(collection: BookmarkCollection) {
        viewModelScope.launch {
            repository.deleteCollection(collection.id)
            _statusMessage.value = "Collection '${collection.name}' deleted"
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAll()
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
            _isLoading.value = false
            if (result != null) {
                val (bookmarks, cols) = result
                if (cols.isNotEmpty()) repository.insertCollections(cols)
                if (bookmarks.isNotEmpty()) repository.insertBookmarks(bookmarks)
                Toast.makeText(
                    context,
                    "Restored ${bookmarks.size} bookmarks & ${cols.size} collections!",
                    Toast.LENGTH_LONG
                ).show()
                _statusMessage.value = "Restored ${bookmarks.size} items"
            } else {
                Toast.makeText(context, "Failed to read JSON backup file.", Toast.LENGTH_LONG).show()
                _statusMessage.value = "Restore failed"
            }
        }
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
}

package com.linkorganize.hasib.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.linkorganize.hasib.data.Bookmark
import com.linkorganize.hasib.data.BookmarkType
import com.linkorganize.hasib.ui.components.AddToCollectionDialog
import com.linkorganize.hasib.ui.components.EditBookmarkDialog
import com.linkorganize.hasib.ui.theme.BlueFAB
import com.linkorganize.hasib.ui.theme.BluePrimary
import com.linkorganize.hasib.ui.theme.CollectionPurple
import com.linkorganize.hasib.ui.theme.FavoriteRed
import com.linkorganize.hasib.ui.theme.YoutubeRed
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllLinksScreen(
    viewModel: BookmarkViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val displayedBookmarks by viewModel.displayedBookmarks.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSearchActive by viewModel.isSearchActive.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()

    var showAiDialog by remember { mutableStateOf(false) }
    var bookmarkToAssignCollection by remember { mutableStateOf<Bookmark?>(null) }
    var showBatchCollectionDialog by remember { mutableStateOf(false) }
    var bookmarkToEdit by remember { mutableStateOf<Bookmark?>(null) }

    BackHandler {
        if (isSelectionMode) {
            viewModel.toggleSelectionMode()
        } else if (isSearchActive) {
            viewModel.toggleSearch()
        } else {
            viewModel.navigateTo(Screen.HOME)
        }
    }

    // AI Assistant Dialog
    if (showAiDialog) {
        AlertDialog(
            onDismissRequest = { showAiDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "AI Assistant",
                    tint = BluePrimary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "AI Smart Assistant",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Smart Link Analysis",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Total Bookmarks in view: ${displayedBookmarks.size}\n" +
                                "• Current Sort: ${sortOption.label}\n" +
                                "• Paste any link from YouTube, Facebook, TikTok, or Chrome to automatically extract titles and video thumbnails.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAiDialog = false }) {
                    Text("OK", color = BluePrimary)
                }
            }
        )
    }

    // Add to Collection Dialog for single bookmark
    bookmarkToAssignCollection?.let { bookmark ->
        AddToCollectionDialog(
            bookmark = bookmark,
            collections = collections,
            onDismiss = { bookmarkToAssignCollection = null },
            onSelectCollection = { collectionName ->
                viewModel.setBookmarkCollection(bookmark, collectionName)
                bookmarkToAssignCollection = null
            },
            onCreateCollection = { newName ->
                viewModel.createCollection(newName)
            }
        )
    }

    // Batch Add to Collection Dialog
    if (showBatchCollectionDialog && selectedIds.isNotEmpty()) {
        val dummyBookmark = Bookmark(
            title = "${selectedIds.size} Selected Bookmarks",
            url = ""
        )
        AddToCollectionDialog(
            bookmark = dummyBookmark,
            collections = collections,
            onDismiss = { showBatchCollectionDialog = false },
            onSelectCollection = { colName ->
                viewModel.moveSelectedToCollection(colName)
                showBatchCollectionDialog = false
            },
            onCreateCollection = { newName ->
                viewModel.createCollection(newName)
            }
        )
    }

    // Edit Bookmark Dialog (Title / Thumbnail / Collection)
    bookmarkToEdit?.let { bookmark ->
        EditBookmarkDialog(
            bookmark = bookmark,
            onDismiss = { bookmarkToEdit = null },
            onSave = { newTitle, newThumb, newCol ->
                viewModel.updateBookmarkDetails(bookmark, newTitle, newThumb, newCol)
                bookmarkToEdit = null
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        if (!isSearchActive) {
                            Text(
                                text = buildAnnotatedString {
                                    if (activeFilter.title == "Create By HASIB BRO") {
                                        append("Create By ")
                                        withStyle(style = SpanStyle(fontWeight = FontWeight.Black)) {
                                            append("HASIB BRO")
                                        }
                                    } else {
                                        withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                                            append(activeFilter.title)
                                        }
                                    }
                                },
                                fontSize = 19.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { viewModel.setSearchQuery(it) },
                                placeholder = { Text("Search links or domains...") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 8.dp)
                                    .testTag("search_text_field"),
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (isSelectionMode) {
                                    viewModel.toggleSelectionMode()
                                } else if (isSearchActive) {
                                    viewModel.toggleSearch()
                                } else {
                                    viewModel.navigateTo(Screen.HOME)
                                }
                            },
                            modifier = Modifier.testTag("all_links_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = BluePrimary
                            )
                        }
                    },
                    actions = {
                        if (!isSearchActive) {
                            IconButton(
                                onClick = { showAiDialog = true },
                                modifier = Modifier.testTag("ai_sparkle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "AI Assistant",
                                    tint = BluePrimary
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.toggleSearch() },
                            modifier = Modifier.testTag("search_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isSearchActive) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = if (isSearchActive) "Close Search" else "Search",
                                tint = BluePrimary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )

                // Subheader matching Screenshot_20260928-172936.png
                // Left: "X bookmarks" (e.g. "0 bookmarks")
                // Right: ⇅ (Sort)  ☵ (View mode)  ☑ (Select mode)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${displayedBookmarks.size} bookmarks",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Normal
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 1. Sort icon (⇅) -> navigates to SortByScreen
                        IconButton(
                            onClick = { viewModel.navigateTo(Screen.SORT_BY) },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = "Sort by: ${sortOption.label}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // 2. View style toggle icon (☵ / Grid)
                        IconButton(
                            onClick = { viewModel.toggleViewMode() },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("view_mode_toggle_button")
                        ) {
                            Icon(
                                imageVector = when (viewMode) {
                                    ViewMode.DETAILED -> Icons.AutoMirrored.Filled.ViewList
                                    ViewMode.COMPACT -> Icons.Default.GridView
                                    ViewMode.GRID -> Icons.AutoMirrored.Filled.ViewList
                                },
                                contentDescription = "Toggle view layout",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 3. Multi-selection toggle (☑)
                        IconButton(
                            onClick = { viewModel.toggleSelectionMode() },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("multi_select_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isSelectionMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = "Select items",
                                tint = if (isSelectionMode) BluePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    thickness = 0.6.dp
                )
            }
        },
        bottomBar = {
            // Multi-selection action bottom bar
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val allSelected = selectedIds.size == displayedBookmarks.size && displayedBookmarks.isNotEmpty()
                    TextButton(onClick = { viewModel.selectAll(!allSelected) }) {
                        Text(if (allSelected) "Deselect All" else "Select All")
                    }

                    Row {
                        Button(
                            onClick = { showBatchCollectionDialog = true },
                            enabled = selectedIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = CollectionPurple)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("To Collection (${selectedIds.size})")
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = { viewModel.deleteSelected() },
                            enabled = selectedIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = FavoriteRed)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = { viewModel.navigateTo(Screen.NEW_BOOKMARK) },
                    shape = CircleShape,
                    containerColor = BlueFAB,
                    contentColor = Color.White,
                    modifier = Modifier
                        .padding(bottom = 16.dp, end = 8.dp)
                        .testTag("all_links_add_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add bookmark",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        if (displayedBookmarks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = "No Links",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (searchQuery.isNotEmpty()) "No links found for \"$searchQuery\"" else "No saved links yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the blue '+' button to add videos, PDFs, or links from Facebook, YouTube, TikTok, or Chrome.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            when (viewMode) {
                ViewMode.GRID -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(8.dp)
                    ) {
                        items(
                            items = displayedBookmarks,
                            key = { it.id },
                            contentType = { "bookmark_grid" }
                        ) { bookmark ->
                            BookmarkGridItem(
                                bookmark = bookmark,
                                isSelectionMode = isSelectionMode,
                                isSelected = selectedIds.contains(bookmark.id),
                                onToggleSelect = { viewModel.toggleItemSelection(bookmark.id) },
                                onClick = {
                                    if (isSelectionMode) {
                                        viewModel.toggleItemSelection(bookmark.id)
                                    } else {
                                        viewModel.openUrl(context, bookmark.url)
                                    }
                                },
                                onAddToCollection = {
                                    bookmarkToAssignCollection = bookmark
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(bookmark) },
                                onDelete = { viewModel.deleteBookmark(bookmark) },
                                onShare = { viewModel.shareLink(context, bookmark) },
                                onEdit = { bookmarkToEdit = bookmark },
                                onRefresh = { viewModel.refreshBookmarkMetadata(bookmark) }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        items(
                            items = displayedBookmarks,
                            key = { it.id },
                            contentType = { "bookmark_list" }
                        ) { bookmark ->
                            SwipeableBookmarkItem(
                                bookmark = bookmark,
                                isSelectionMode = isSelectionMode,
                                isSelected = selectedIds.contains(bookmark.id),
                                isCompact = (viewMode == ViewMode.COMPACT),
                                onToggleSelect = { viewModel.toggleItemSelection(bookmark.id) },
                                onClick = {
                                    if (isSelectionMode) {
                                        viewModel.toggleItemSelection(bookmark.id)
                                    } else {
                                        viewModel.openUrl(context, bookmark.url)
                                    }
                                },
                                onAddToCollection = {
                                    bookmarkToAssignCollection = bookmark
                                },
                                onToggleFavorite = {
                                    viewModel.toggleFavorite(bookmark)
                                },
                                onCopyUrl = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Link", bookmark.url)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "URL copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                onShare = {
                                    viewModel.shareLink(context, bookmark)
                                },
                                onDelete = {
                                    viewModel.deleteBookmark(bookmark)
                                },
                                onEdit = {
                                    bookmarkToEdit = bookmark
                                },
                                onRefresh = {
                                    viewModel.refreshBookmarkMetadata(bookmark)
                                }
                            )

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                thickness = 0.6.dp,
                                modifier = Modifier.padding(start = if (viewMode == ViewMode.COMPACT) 64.dp else 104.dp, end = 16.dp)
                            )
                        }

                        item(contentType = "footer_spacer") {
                            Spacer(modifier = Modifier.height(88.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Swipeable bookmark item that matches Screenshot_20260928-172936.png
 * Swiping or clicking reveals:
 * 1. Share button (grey)
 * 2. Add/Move to Collection button (purple)
 * 3. Delete button (red)
 */
@Composable
fun SwipeableBookmarkItem(
    bookmark: Bookmark,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isCompact: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onAddToCollection: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyUrl: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    val maxSwipe = -210f

    val draggableState = rememberDraggableState { delta ->
        val newOffset = (offsetX + delta).coerceIn(maxSwipe, 0f)
        offsetX = newOffset
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Background revealed action buttons (Grey Share, Purple Collection, Red Delete)
        // Exactly as depicted in Screenshot_20260928-172936.png
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(210.dp)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Share (Grey)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(0xFF757575))
                    .clickable {
                        offsetX = 0f
                        onShare()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Collection (Purple)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(0xFF673AB7))
                    .clickable {
                        offsetX = 0f
                        onAddToCollection()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CreateNewFolder,
                    contentDescription = "Add to Collection",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Delete (Red)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(0xFFE53935))
                    .clickable {
                        offsetX = 0f
                        onDelete()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Foreground content
        Row(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .background(MaterialTheme.colorScheme.background)
                .fillMaxWidth()
                .clickable {
                    if (offsetX < -10f) {
                        offsetX = 0f
                    } else {
                        onClick()
                    }
                }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal
                )
                .padding(horizontal = 16.dp, vertical = if (isCompact) 8.dp else 12.dp)
                .testTag("bookmark_item_${bookmark.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = BluePrimary),
                    modifier = Modifier.padding(end = 8.dp)
                )
            }

            // Thumbnail on the left
            val context = LocalContext.current
            val thumbWidth = if (isCompact) 56.dp else 76.dp
            val thumbHeight = if (isCompact) 42.dp else 54.dp

            Box(
                modifier = Modifier
                    .size(width = thumbWidth, height = thumbHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                var imageFailed by remember(bookmark.thumbnailUrl) { mutableStateOf(false) }
                if (bookmark.thumbnailUrl.isNotBlank() && !imageFailed) {
                    val imageRequest = remember(bookmark.thumbnailUrl) {
                        ImageRequest.Builder(context)
                            .data(bookmark.thumbnailUrl)
                            .size(240, 180)
                            .memoryCacheKey("${bookmark.thumbnailUrl}_list")
                            .diskCacheKey(bookmark.thumbnailUrl)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = bookmark.title,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    FallbackMediaIcon(type = bookmark.type, domain = bookmark.domain)
                }

                // Play overlay icon for videos
                if (bookmark.type == BookmarkType.VIDEO) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Center: Title + Domain & Date
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Text(
                    text = bookmark.title,
                    fontSize = if (isCompact) 13.5.sp else 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = if (isCompact) 17.sp else 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Favorite red heart
                    if (bookmark.isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = FavoriteRed,
                            modifier = Modifier
                                .size(13.dp)
                                .padding(end = 2.dp)
                        )
                    } else if (bookmark.domain.contains("youtube.com") || bookmark.domain.contains("youtu.be")) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "YouTube",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(14.dp)
                                .padding(end = 2.dp)
                        )
                    }

                    val subtitleDomainDate = remember(bookmark.id, bookmark.domain, bookmark.displayDate) {
                        "${bookmark.domain.ifEmpty { "link" }} · ${bookmark.displayDate}"
                    }

                    Text(
                        text = subtitleDomainDate,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!bookmark.collectionName.isNullOrBlank()) {
                        Text(
                            text = " · [${bookmark.collectionName}]",
                            fontSize = 11.5.sp,
                            color = CollectionPurple,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Right side: Three dot menu
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("bookmark_menu_${bookmark.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open in Browser") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.OpenInBrowser,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onClick()
                            }
                        )

                        // Requirement 2: Add to Collection
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (bookmark.collectionName != null) "Change Collection" else "Add to Collection"
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = CollectionPurple
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onAddToCollection()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Edit Details") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = BluePrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Refresh Info") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = BluePrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text(if (bookmark.isFavorite) "Remove from Favorites" else "Add to Favorites") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (bookmark.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (bookmark.isFavorite) FavoriteRed else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Copy Link") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onCopyUrl()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BookmarkGridItem(
    bookmark: Bookmark,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onAddToCollection: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onRefresh: () -> Unit
) {
    var gridMenuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Column {
            val context = LocalContext.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                var imageFailed by remember(bookmark.thumbnailUrl) { mutableStateOf(false) }
                if (bookmark.thumbnailUrl.isNotBlank() && !imageFailed) {
                    val imageRequest = remember(bookmark.thumbnailUrl) {
                        ImageRequest.Builder(context)
                            .data(bookmark.thumbnailUrl)
                            .size(380, 260)
                            .memoryCacheKey("${bookmark.thumbnailUrl}_grid")
                            .diskCacheKey(bookmark.thumbnailUrl)
                            .build()
                    }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = bookmark.title,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    FallbackMediaIcon(type = bookmark.type, domain = bookmark.domain)
                }

                if (bookmark.type == BookmarkType.VIDEO) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = bookmark.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = bookmark.domain,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box {
                    IconButton(
                        onClick = { gridMenuExpanded = true },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (gridMenuExpanded) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { gridMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Open in Browser") },
                                leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                                onClick = { gridMenuExpanded = false; onClick() }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Details") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = BluePrimary) },
                                onClick = { gridMenuExpanded = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = { Text("Refresh Info") },
                                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = BluePrimary) },
                                onClick = { gridMenuExpanded = false; onRefresh() }
                            )
                            DropdownMenuItem(
                                text = { Text("Add to Collection") },
                                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, tint = CollectionPurple) },
                                onClick = { gridMenuExpanded = false; onAddToCollection() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (bookmark.isFavorite) "Unfavorite" else "Favorite") },
                                leadingIcon = { Icon(Icons.Default.Favorite, contentDescription = null, tint = FavoriteRed) },
                                onClick = { gridMenuExpanded = false; onToggleFavorite() }
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = { gridMenuExpanded = false; onShare() }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { gridMenuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }
        }

        if (isSelectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(checkedColor = BluePrimary),
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

@Composable
private fun FallbackMediaIcon(type: BookmarkType, domain: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val icon = when (type) {
            BookmarkType.VIDEO -> Icons.Default.PlayCircleFilled
            BookmarkType.IMAGE -> Icons.Default.Favorite
            else -> Icons.Default.Link
        }
        val tint = when {
            domain.contains("youtube.com") -> YoutubeRed
            domain.contains("facebook.com") -> BluePrimary
            else -> BluePrimary
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = 0.8f),
            modifier = Modifier.size(28.dp)
        )
    }
}

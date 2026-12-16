package com.linkorganize.hasib.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linkorganize.hasib.ui.components.CreateCollectionDialog
import com.linkorganize.hasib.ui.theme.BlueFAB
import com.linkorganize.hasib.ui.theme.CollectionPurple
import com.linkorganize.hasib.ui.theme.FacebookBlue
import com.linkorganize.hasib.ui.theme.FavoriteRed
import com.linkorganize.hasib.ui.theme.YoutubeRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: BookmarkViewModel,
    modifier: Modifier = Modifier
) {
    val counts by viewModel.dashboardCounts.collectAsStateWithLifecycle()
    val collectionCounts by viewModel.collectionCounts.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()

    var showCreateCollectionDialog by remember { mutableStateOf(false) }

    if (showCreateCollectionDialog) {
        CreateCollectionDialog(
            onDismiss = { showCreateCollectionDialog = false },
            onConfirm = { name ->
                viewModel.createCollection(name)
                showCreateCollectionDialog = false
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { /* Intentionally clean as per reference screenshot */ },
                actions = {
                    IconButton(
                        onClick = { viewModel.navigateTo(Screen.SETTINGS) },
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.navigateTo(Screen.NEW_BOOKMARK) },
                shape = CircleShape,
                containerColor = BlueFAB,
                contentColor = Color.White,
                modifier = Modifier
                    .padding(bottom = 16.dp, end = 8.dp)
                    .testTag("home_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add bookmark",
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // Top Section: All bookmarks, All Links & Platform Video Sections
            DashboardRow(
                icon = Icons.Default.CloudQueue,
                iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                title = "All bookmarks",
                count = counts.allBookmarks,
                showDot = true,
                testTag = "row_all_bookmarks",
                onClick = {
                    viewModel.openFilter("all_bookmarks", "All bookmarks")
                }
            )

            DashboardRow(
                icon = Icons.Default.Inbox,
                iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                title = "All Links",
                count = counts.allLinks,
                showDot = true,
                testTag = "row_all_links",
                onClick = {
                    viewModel.openFilter("all_links", "Create By HASIB BRO")
                }
            )

            DashboardRow(
                icon = Icons.Default.OndemandVideo,
                iconTint = FacebookBlue,
                title = "Facebook videos",
                count = counts.facebookVideos,
                showDot = true,
                testTag = "row_facebook_videos",
                onClick = {
                    viewModel.openFilter("facebook_videos", "Facebook videos")
                }
            )

            DashboardRow(
                icon = Icons.Default.SmartDisplay,
                iconTint = YoutubeRed,
                title = "Youtube Videos",
                count = counts.youtubeVideos,
                showDot = true,
                testTag = "row_youtube_videos",
                onClick = {
                    viewModel.openFilter("youtube_videos", "Youtube Videos")
                }
            )

            DashboardRow(
                icon = Icons.Default.MusicNote,
                iconTint = Color(0xFFEE1D52),
                title = "Tiktok Videos",
                count = counts.tiktokVideos,
                showDot = true,
                testTag = "row_tiktok_videos",
                onClick = {
                    viewModel.openFilter("tiktok_videos", "Tiktok Videos")
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                thickness = 0.8.dp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Section: Collections
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Collections",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    fontWeight = FontWeight.Normal
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showCreateCollectionDialog = true },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("add_collection_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Collection",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { showCreateCollectionDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "More Collection Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Real Collections Items
            if (collections.isEmpty()) {
                Text(
                    text = "No collections yet. Tap + to create one.",
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            } else {
                for (col in collections) {
                    val count = collectionCounts[col.name.trim().lowercase()] ?: 0
                    DashboardRow(
                        icon = Icons.Default.Folder,
                        iconTint = CollectionPurple,
                        title = col.name,
                        count = count,
                        showDot = true,
                        testTag = "collection_${col.name}",
                        onClick = {
                            viewModel.openFilter("collection_${col.id}", col.name, isCollection = true)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                thickness = 0.8.dp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Section: Filters
            Text(
                text = "Filters",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                fontWeight = FontWeight.Normal,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            DashboardRow(
                icon = Icons.Default.FavoriteBorder,
                iconTint = FavoriteRed,
                title = "Favorites",
                count = counts.favorites,
                showDot = false,
                testTag = "filter_favorites",
                onClick = {
                    viewModel.openFilter("favorites", "Favorites")
                }
            )

            DashboardRow(
                icon = Icons.Default.PlayCircleOutline,
                iconTint = Color(0xFF5C6BC0),
                title = "Videos",
                count = counts.videos,
                showDot = false,
                testTag = "filter_videos",
                onClick = {
                    viewModel.openFilter("videos", "Videos")
                }
            )

            DashboardRow(
                icon = Icons.Default.Link,
                iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                title = "Links",
                count = counts.links,
                showDot = false,
                testTag = "filter_links",
                onClick = {
                    viewModel.openFilter("links", "Links")
                }
            )

            DashboardRow(
                icon = Icons.Default.Tag,
                iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                title = "Without tags",
                count = counts.untagged,
                showDot = false,
                testTag = "filter_without_tags",
                onClick = {
                    viewModel.openFilter("without_tags", "Without tags")
                }
            )

            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun DashboardRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    count: Int,
    showDot: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )

        Spacer(modifier = Modifier.width(20.dp))

        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = count.toString(),
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.Normal
            )

            if (showDot) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "·",
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

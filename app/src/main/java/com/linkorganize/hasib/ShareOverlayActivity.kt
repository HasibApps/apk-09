package com.linkorganize.hasib

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.linkorganize.hasib.data.AppDatabase
import com.linkorganize.hasib.data.Bookmark
import com.linkorganize.hasib.data.BookmarkCollection
import com.linkorganize.hasib.data.BookmarkType
import com.linkorganize.hasib.data.FirestoreSyncRepository
import com.linkorganize.hasib.data.LinkParser
import com.linkorganize.hasib.data.ParsedMetadata
import com.linkorganize.hasib.data.SettingsManager
import com.linkorganize.hasib.ui.components.CreateCollectionDialog
import com.linkorganize.hasib.ui.theme.BluePrimary
import com.linkorganize.hasib.ui.theme.CollectionPurple
import com.linkorganize.hasib.ui.theme.FacebookBlue
import com.linkorganize.hasib.ui.theme.InstagramPurple
import com.linkorganize.hasib.ui.theme.MyApplicationTheme
import com.linkorganize.hasib.ui.theme.YoutubeRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

class ShareOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sharedUrl = extractSharedUrl(intent)
        val sharedSubject = intent?.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()

        if (sharedUrl.isNullOrBlank()) {
            Toast.makeText(this, "No valid link found to save", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val settingsManager = SettingsManager(this)
        val dao = AppDatabase.getDatabase(applicationContext).bookmarkDao()

        setContent {
            val isDarkMode by settingsManager.isDarkMode.collectAsStateWithLifecycle()
            MyApplicationTheme(darkTheme = isDarkMode) {
                ShareOverlaySheet(
                    sharedUrl = sharedUrl,
                    initialSubject = sharedSubject,
                    dao = dao,
                    onDismiss = { finish() },
                    onSaved = {
                        Toast.makeText(
                            this@ShareOverlayActivity,
                            "Saved to Link Organizer!",
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                )
            }
        }
    }

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_VIEW) {
            return null
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.dataString
            ?: return null

        val urlPattern = Pattern.compile("""https?://[\w\d:#@%/;$()~_?+\-=.&]+""")
        val matcher = urlPattern.matcher(text)
        return if (matcher.find()) matcher.group() else null
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }
}

@Composable
private fun ShareOverlaySheet(
    sharedUrl: String,
    initialSubject: String,
    dao: com.linkorganize.hasib.data.BookmarkDao,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firestoreRepo = remember(context) { FirestoreSyncRepository(context.applicationContext) }
    val collections by dao.getAllCollections().collectAsStateWithLifecycle(initialValue = emptyList())

    var isParsing by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var parsedMetadata by remember { mutableStateOf<ParsedMetadata?>(null) }
    var titleInput by remember { mutableStateOf(initialSubject) }
    var selectedCollection by remember { mutableStateOf<String?>(null) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }

    BackHandler {
        onDismiss()
    }

    LaunchedEffect(sharedUrl) {
        visible = true
        isParsing = true
        val parsed = try {
            LinkParser.parseUrl(sharedUrl)
        } catch (_: Exception) {
            null
        }
        parsedMetadata = parsed
        if (parsed != null) {
            if (titleInput.isBlank() || !isGenericFallbackTitle(parsed.title)) {
                titleInput = parsed.title
            }
        } else if (titleInput.isBlank()) {
            titleInput = sharedUrl
        }
        isParsing = false
    }

    if (showCreateCollectionDialog) {
        CreateCollectionDialog(
            onDismiss = { showCreateCollectionDialog = false },
            onConfirm = { newName ->
                showCreateCollectionDialog = false
                scope.launch {
                    val existing = collections.firstOrNull { it.name.equals(newName.trim(), ignoreCase = true) }
                    if (existing == null) {
                        val newCol = BookmarkCollection(name = newName.trim())
                        withContext(Dispatchers.IO) {
                            dao.insertCollection(newCol)
                        }
                        Firebase.auth.currentUser?.uid?.let { uid ->
                            firestoreRepo.upsertCollection(uid, newCol)
                        }
                    }
                    selectedCollection = newName.trim()
                }
            }
        )
    }

    val platformInfo = remember(sharedUrl, parsedMetadata) {
        detectPlatformBadge(parsedMetadata?.domain ?: sharedUrl)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                onDismiss()
            }
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { /* consume touches inside sheet */ }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    // Drag Pill Handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Header Row: App Logo + Title + Platform Badge + Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_link_organize_logo),
                            contentDescription = "Link Organizer Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Save to Link Organizer",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Quick save without leaving this app",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = platformInfo.second.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = platformInfo.first,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = platformInfo.second,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("share_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(14.dp))

                    // Link Metadata Preview Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 82.dp, height = 58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                val thumbUrl = parsedMetadata?.thumbnailUrl.orEmpty()
                                var imageFailed by remember(thumbUrl) { mutableStateOf(false) }

                                if (isParsing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = BluePrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (thumbUrl.isNotBlank() && !imageFailed) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(thumbUrl)
                                            .size(240, 180)
                                            .build(),
                                        contentDescription = "Thumbnail",
                                        contentScale = ContentScale.Crop,
                                        onError = { imageFailed = true },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Link,
                                        contentDescription = null,
                                        tint = platformInfo.second,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                if (!isParsing && parsedMetadata?.type == BookmarkType.VIDEO) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isParsing) {
                                        "Fetching title & thumbnail..."
                                    } else {
                                        parsedMetadata?.domain?.ifBlank { platformInfo.first }
                                            ?: platformInfo.first
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = platformInfo.second
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = sharedUrl,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Editable Title Input
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Video / Link Title") },
                        placeholder = { Text("Enter or edit title") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_title_input")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Collection Picker Chips
                    Text(
                        text = "Collection",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCollection == null,
                                onClick = { selectedCollection = null },
                                label = { Text("None") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BluePrimary.copy(alpha = 0.14f),
                                    selectedLabelColor = BluePrimary
                                )
                            )
                        }

                        items(collections, key = { it.id }) { col ->
                            val isSelected = selectedCollection.equals(col.name, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCollection = col.name },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = CollectionPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(col.name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CollectionPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = CollectionPurple
                                )
                            )
                        }

                        item {
                            AssistChip(
                                onClick = { showCreateCollectionDialog = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = BluePrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("New") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Bottom Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(25.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .weight(0.36f)
                                .testTag("share_cancel_button")
                        ) {
                            Text("Cancel")
                        }

                        Button(
                            onClick = {
                                if (isSaving) return@Button
                                isSaving = true
                                scope.launch {
                                    val meta = parsedMetadata
                                    val finalDomain = meta?.domain?.ifBlank { extractFallbackDomain(sharedUrl) }
                                        ?: extractFallbackDomain(sharedUrl)
                                    val finalType = meta?.type ?: inferTypeFromUrl(sharedUrl, finalDomain)
                                    val finalDate = meta?.displayDate
                                        ?: SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
                                    val finalTitle = titleInput.trim().ifBlank {
                                        meta?.title?.ifBlank { finalDomain } ?: finalDomain
                                    }

                                    val bookmark = Bookmark(
                                        title = finalTitle,
                                        url = meta?.url ?: sharedUrl,
                                        domain = finalDomain,
                                        thumbnailUrl = meta?.thumbnailUrl.orEmpty(),
                                        type = finalType,
                                        collectionName = selectedCollection,
                                        displayDate = finalDate,
                                        createdAt = System.currentTimeMillis()
                                    )
                                    withContext(Dispatchers.IO) {
                                        dao.insertBookmark(bookmark)
                                    }
                                    Firebase.auth.currentUser?.uid?.let { uid ->
                                        firestoreRepo.upsertBookmark(uid, bookmark)
                                    }
                                    onSaved()
                                }
                            },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(25.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                            modifier = Modifier
                                .height(50.dp)
                                .weight(0.64f)
                                .testTag("share_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.BookmarkAdded,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Save Bookmark",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

private fun isGenericFallbackTitle(title: String): Boolean {
    val lower = title.lowercase()
    return lower.startsWith("saved page from") ||
        lower == "new bookmark" ||
        lower == "facebook video" ||
        lower == "tiktok video"
}

private fun detectPlatformBadge(domainOrUrl: String): Pair<String, Color> {
    val lower = domainOrUrl.lowercase()
    return when {
        lower.contains("facebook") || lower.contains("fb.watch") || lower.contains("fb.com") ->
            "Facebook" to FacebookBlue
        lower.contains("youtube") || lower.contains("youtu.be") ->
            "YouTube" to YoutubeRed
        lower.contains("tiktok") ->
            "TikTok" to Color(0xFFEE1D52)
        lower.contains("instagram") ->
            "Instagram" to InstagramPurple
        else ->
            "Web Link" to BluePrimary
    }
}

private fun extractFallbackDomain(url: String): String {
    return try {
        val host = java.net.URI(url).host.orEmpty()
        if (host.startsWith("www.")) host.substring(4) else host.ifBlank { "web.com" }
    } catch (_: Exception) {
        "web.com"
    }
}

private fun inferTypeFromUrl(url: String, domain: String): BookmarkType {
    val lower = "$domain $url".lowercase()
    return if (
        lower.contains("youtube") ||
        lower.contains("youtu.be") ||
        lower.contains("tiktok") ||
        lower.contains("fb.watch") ||
        lower.contains("facebook.com/watch") ||
        lower.contains("facebook.com/reel") ||
        lower.contains("facebook.com/share/v") ||
        lower.contains("facebook.com/share/r") ||
        lower.contains("/videos/")
    ) {
        BookmarkType.VIDEO
    } else {
        BookmarkType.LINK
    }
}

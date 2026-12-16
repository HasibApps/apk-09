package com.linkorganize.hasib

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linkorganize.hasib.ui.AllLinksScreen
import com.linkorganize.hasib.ui.BookmarkViewModel
import com.linkorganize.hasib.ui.HomeScreen
import com.linkorganize.hasib.ui.NewBookmarkScreen
import com.linkorganize.hasib.ui.Screen
import com.linkorganize.hasib.ui.SettingsScreen
import com.linkorganize.hasib.ui.SortByScreen
import com.linkorganize.hasib.ui.theme.MyApplicationTheme
import java.util.regex.Pattern

class MainActivity : ComponentActivity() {

    private val viewModel: BookmarkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIncomingShareIntent(intent)

        setContent {
            val isDarkMode by viewModel.isDarkMode.collectAsStateWithLifecycle()
            val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
            val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

            LaunchedEffect(statusMessage) {
                statusMessage?.let {
                    Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                    viewModel.clearStatusMessage()
                }
            }

            MyApplicationTheme(darkTheme = isDarkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "ScreenTransition"
                    ) { screen ->
                        when (screen) {
                            Screen.HOME -> HomeScreen(viewModel = viewModel)
                            Screen.ALL_LINKS -> AllLinksScreen(viewModel = viewModel)
                            Screen.NEW_BOOKMARK -> NewBookmarkScreen(viewModel = viewModel)
                            Screen.SETTINGS -> SettingsScreen(viewModel = viewModel)
                            Screen.SORT_BY -> SortByScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
            val url = extractUrl(sharedText) ?: if (sharedText.isNotBlank() && (sharedText.startsWith("http://") || sharedText.startsWith("https://"))) sharedText.trim() else null

            // Clear intent action so it does not trigger again on recreation / rotation
            intent.action = null
            intent.removeExtra(Intent.EXTRA_TEXT)

            if (url != null) {
                // Do NOT auto-save without user confirmation!
                // Navigate to New Bookmark screen and prefill the URL field
                viewModel.setPendingUrl(url)
                viewModel.navigateTo(Screen.NEW_BOOKMARK)
            }
        }
    }

    private fun extractUrl(text: String): String? {
        val pattern = Pattern.compile("https?://[\\w\\d:#@%/;$()~_?\\+-=\\\\\\.&]+")
        val matcher = pattern.matcher(text)
        return if (matcher.find()) {
            matcher.group()
        } else null
    }
}

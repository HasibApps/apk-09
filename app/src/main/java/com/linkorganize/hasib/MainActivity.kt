package com.linkorganize.hasib

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.linkorganize.hasib.data.AppDatabase
import com.linkorganize.hasib.data.BookmarkRepository
import com.linkorganize.hasib.data.FirestoreSyncRepository
import com.linkorganize.hasib.data.SettingsManager
import com.linkorganize.hasib.ui.AllLinksScreen
import com.linkorganize.hasib.ui.BookmarkViewModel
import com.linkorganize.hasib.ui.HomeScreen
import com.linkorganize.hasib.ui.LoginScreen
import com.linkorganize.hasib.ui.NewBookmarkScreen
import com.linkorganize.hasib.ui.Screen
import com.linkorganize.hasib.ui.SettingsScreen
import com.linkorganize.hasib.ui.SortByScreen
import com.linkorganize.hasib.ui.components.attemptAutoSignIn
import com.linkorganize.hasib.ui.components.authStateFlow
import com.linkorganize.hasib.ui.components.signOutFromFirebase
import com.linkorganize.hasib.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val rootSettings = SettingsManager(applicationContext)

        setContent {
            val isDarkMode by rootSettings.isDarkMode.collectAsStateWithLifecycle()

            MyApplicationTheme(darkTheme = isDarkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent(auth = Firebase.auth)
                }
            }
        }
    }
}

@Composable
private fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var isAutoSigningIn by remember { mutableStateOf(auth.currentUser == null) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { isAutoSigningIn = false },
                onUnauthenticated = { isAutoSigningIn = false },
                scope = scope
            )
        } else {
            isAutoSigningIn = false
        }
    }

    val user = currentUser
    if (user == null) {
        LoginScreen(
            onAuthSuccess = { isAutoSigningIn = false },
            isAutoSigningIn = isAutoSigningIn
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: BookmarkViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val dao = AppDatabase.getDatabase(app).bookmarkDao()
                        BookmarkViewModel(
                            repository = BookmarkRepository(dao),
                            settingsManager = SettingsManager(app),
                            firestoreRepo = FirestoreSyncRepository(db),
                            currentUserId = uid
                        )
                    }
                }
            )

            AuthenticatedAppShell(
                viewModel = viewModel,
                onSignOut = {
                    signOutFromFirebase(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    viewModel: BookmarkViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "ScreenTransition"
    ) { screen ->
        when (screen) {
            Screen.HOME -> HomeScreen(viewModel = viewModel)
            Screen.ALL_LINKS -> AllLinksScreen(viewModel = viewModel)
            Screen.NEW_BOOKMARK -> NewBookmarkScreen(viewModel = viewModel)
            Screen.SETTINGS -> SettingsScreen(viewModel = viewModel, onSignOut = onSignOut)
            Screen.SORT_BY -> SortByScreen(viewModel = viewModel)
        }
    }
}

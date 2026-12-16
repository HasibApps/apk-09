package com.linkorganize.hasib.ui.components

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.linkorganize.hasib.data.GoogleDriveBackupManager

class GoogleDriveAuthController(
    val launchAccountPicker: () -> Unit,
    val authorizeAndRun: (accountEmail: String?, onToken: (accessToken: String, email: String?) -> Unit) -> Unit
)

@Composable
fun rememberGoogleDriveAuthController(
    onAuthError: (String) -> Unit
): GoogleDriveAuthController {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    var pendingEmail by remember { mutableStateOf<String?>(null) }
    var pendingCallback by remember { mutableStateOf<((String, String?) -> Unit)?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val act = activity
        val callback = pendingCallback
        val email = pendingEmail
        pendingCallback = null

        if (act == null) {
            onAuthError("Activity unavailable for Google authorization.")
            return@rememberLauncherForActivityResult
        }

        if (activityResult.resultCode != Activity.RESULT_OK || activityResult.data == null) {
            onAuthError("Google Drive permission was cancelled.")
            return@rememberLauncherForActivityResult
        }

        try {
            val authResult = Identity.getAuthorizationClient(act)
                .getAuthorizationResultFromIntent(activityResult.data)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) {
                callback?.invoke(token, email)
            } else {
                onAuthError("Google Drive access token was empty.")
            }
        } catch (e: ApiException) {
            onAuthError("Google authorization failed (code ${e.statusCode}): ${e.localizedMessage ?: "Check SHA-1 & OAuth setup"}")
        } catch (e: Exception) {
            onAuthError("Google authorization error: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    val startAuthorization: (String?, (String, String?) -> Unit) -> Unit = { email, onToken ->
        val act = activity
        if (act == null) {
            onAuthError("Unable to find host Activity.")
        } else {
            pendingEmail = email
            pendingCallback = onToken
            val request = GoogleDriveBackupManager.buildAuthorizationRequest(email)
            Identity.getAuthorizationClient(act)
                .authorize(request)
                .addOnSuccessListener { authResult ->
                    if (authResult.hasResolution()) {
                        val pendingIntent = authResult.pendingIntent
                        if (pendingIntent != null) {
                            consentLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        } else {
                            pendingCallback = null
                            onAuthError("Missing consent PendingIntent from Google Play Services.")
                        }
                    } else {
                        val token = authResult.accessToken
                        pendingCallback = null
                        if (!token.isNullOrBlank()) {
                            onToken(token, email)
                        } else {
                            onAuthError("Google returned an empty access token.")
                        }
                    }
                }
                .addOnFailureListener { e ->
                    pendingCallback = null
                    val code = (e as? ApiException)?.statusCode
                    val detail = if (code != null) {
                        "Google Drive API error ($code). Ensure SHA-1 & Drive API (drive.file) are configured in Google Cloud Console."
                    } else {
                        e.localizedMessage ?: "Failed to connect to Google Drive API."
                    }
                    onAuthError(detail)
                }
        }
    }

    var pickerCallback by remember { mutableStateOf<((String, String?) -> Unit)?>(null) }

    val accountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = pickerCallback
        pickerCallback = null
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val selectedEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!selectedEmail.isNullOrBlank() && cb != null) {
                startAuthorization(selectedEmail, cb)
            } else {
                onAuthError("No Gmail account selected.")
            }
        } else {
            onAuthError("Gmail account selection cancelled.")
        }
    }

    return remember(activity) {
        GoogleDriveAuthController(
            launchAccountPicker = {
                // Use authorizeAndRun with picker explicitly via specialized call below
            },
            authorizeAndRun = { email, onToken ->
                if (email == null) {
                    pickerCallback = onToken
                    accountPickerLauncher.launch(GoogleDriveBackupManager.buildAccountPickerIntent())
                } else {
                    startAuthorization(email, onToken)
                }
            }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

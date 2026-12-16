package com.linkorganize.hasib.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE)

    private val _isDarkMode = MutableStateFlow(prefs.getBoolean("dark_mode_enabled", false))
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    private val _isLoggedIn = MutableStateFlow(prefs.getBoolean("is_logged_in", false))
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _googleEmail = MutableStateFlow(prefs.getString("google_email", null))
    val googleEmail: StateFlow<String?> = _googleEmail.asStateFlow()

    private val _googleDisplayName = MutableStateFlow(prefs.getString("google_display_name", null))
    val googleDisplayName: StateFlow<String?> = _googleDisplayName.asStateFlow()

    private val _googlePhotoUrl = MutableStateFlow(prefs.getString("google_photo_url", null))
    val googlePhotoUrl: StateFlow<String?> = _googlePhotoUrl.asStateFlow()

    private val _lastDriveBackupName = MutableStateFlow(prefs.getString("last_drive_backup_name", null))
    val lastDriveBackupName: StateFlow<String?> = _lastDriveBackupName.asStateFlow()

    private val _lastDriveBackupTime = MutableStateFlow(prefs.getLong("last_drive_backup_time", 0L))
    val lastDriveBackupTime: StateFlow<Long> = _lastDriveBackupTime.asStateFlow()

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean("dark_mode_enabled", enabled).apply()
        _isDarkMode.value = enabled
    }

    fun saveGoogleAccount(email: String, displayName: String?, photoUrl: String?) {
        prefs.edit()
            .putBoolean("is_logged_in", true)
            .putString("google_email", email)
            .putString("google_display_name", displayName ?: email.substringBefore("@"))
            .putString("google_photo_url", photoUrl)
            .apply()
        _isLoggedIn.value = true
        _googleEmail.value = email
        _googleDisplayName.value = displayName ?: email.substringBefore("@")
        _googlePhotoUrl.value = photoUrl
    }

    fun saveLastDriveBackup(fileName: String, timestamp: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString("last_drive_backup_name", fileName)
            .putLong("last_drive_backup_time", timestamp)
            .apply()
        _lastDriveBackupName.value = fileName
        _lastDriveBackupTime.value = timestamp
    }
}

package com.linkorganize.hasib.data

import android.accounts.Account
import android.content.Intent
import android.net.Uri
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class GoogleUserInfo(
    val email: String,
    val name: String,
    val photoUrl: String?
)

sealed class DriveBackupResult {
    data class Success(val fileName: String, val version: Int) : DriveBackupResult()
    data class Error(val message: String) : DriveBackupResult()
}

sealed class DriveRestoreResult {
    data class Success(val fileName: String, val version: Int, val jsonContent: String) : DriveRestoreResult()
    data class Error(val message: String) : DriveRestoreResult()
}

data class DriveFileEntry(
    val id: String,
    val name: String,
    val modifiedTime: String,
    val version: Int
)

object GoogleDriveBackupManager {

    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    const val SCOPE_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"

    private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
    private const val USER_INFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"

    private val VERSION_PATTERN = Pattern.compile("""_v(\d+)\.json$""", Pattern.CASE_INSENSITIVE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun buildAccountPickerIntent(): Intent {
        val options = AccountPicker.AccountChooserOptions.Builder()
            .setAllowableAccountsTypes(listOf("com.google"))
            .setAlwaysShowAccountPicker(true)
            .build()
        return AccountPicker.newChooseAccountIntent(options)
    }

    fun buildAuthorizationRequest(accountEmail: String? = null): AuthorizationRequest {
        val scopes = listOf(
            Scope(SCOPE_DRIVE_FILE),
            Scope(SCOPE_EMAIL),
            Scope(SCOPE_PROFILE)
        )
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, "com.google"))
        }
        return builder.build()
    }

    suspend fun fetchUserInfo(accessToken: String, fallbackEmail: String? = null): GoogleUserInfo? =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(USER_INFO_URL)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val json = JSONObject(body)
                            val email = json.optString("email").ifBlank { fallbackEmail.orEmpty() }
                            val name = json.optString("name").ifBlank { email.substringBefore("@") }
                            val pic = json.optString("picture").ifBlank { null }
                            if (email.isNotBlank()) {
                                return@withContext GoogleUserInfo(email = email, name = name, photoUrl = pic)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
            if (!fallbackEmail.isNullOrBlank()) {
                GoogleUserInfo(
                    email = fallbackEmail,
                    name = fallbackEmail.substringBefore("@"),
                    photoUrl = null
                )
            } else {
                null
            }
        }

    suspend fun backupToGoogleDrive(
        accessToken: String,
        appName: String,
        jsonContent: String
    ): DriveBackupResult = withContext(Dispatchers.IO) {
        try {
            val folderId = findOrCreateFolder(accessToken, appName)
                ?: return@withContext DriveBackupResult.Error("Could not create or access '$appName' folder in Google Drive.")

            val existingFiles = listFilesInFolder(accessToken, folderId)
            val maxVersion = existingFiles.maxOfOrNull { it.version } ?: 0
            val nextVersion = maxVersion + 1
            val fileName = "${appName}_v${nextVersion}.json"

            val metadataJson = JSONObject().apply {
                put("name", fileName)
                put("mimeType", "application/json")
                put("parents", org.json.JSONArray().put(folderId))
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(
                    metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .addPart(
                    jsonContent.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url(DRIVE_UPLOAD_URL)
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            client.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    DriveBackupResult.Success(fileName = fileName, version = nextVersion)
                } else {
                    DriveBackupResult.Error("Drive upload failed (${response.code}): ${extractApiError(respBody)}")
                }
            }
        } catch (e: Exception) {
            DriveBackupResult.Error("Drive backup failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun restoreFromGoogleDrive(
        accessToken: String,
        appName: String
    ): DriveRestoreResult = withContext(Dispatchers.IO) {
        try {
            val folderId = findFolder(accessToken, appName)
                ?: return@withContext DriveRestoreResult.Error("No '$appName' folder found in Google Drive yet.")

            val files = listFilesInFolder(accessToken, folderId)
                .filter { it.name.endsWith(".json", ignoreCase = true) }

            if (files.isEmpty()) {
                return@withContext DriveRestoreResult.Error("No backup .json files found inside '$appName' folder.")
            }

            // Pick highest version number (_vN.json), falling back to latest modifiedTime
            val latestFile = files.maxWithOrNull(
                compareBy<DriveFileEntry> { it.version }.thenBy { it.modifiedTime }
            ) ?: return@withContext DriveRestoreResult.Error("No valid backup file found.")

            val downloadUrl = "$DRIVE_FILES_URL/${latestFile.id}?alt=media"
            val request = Request.Builder()
                .url(downloadUrl)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful && body.isNotBlank()) {
                    DriveRestoreResult.Success(
                        fileName = latestFile.name,
                        version = latestFile.version,
                        jsonContent = body
                    )
                } else {
                    DriveRestoreResult.Error("Drive download failed (${response.code}): ${extractApiError(body)}")
                }
            }
        } catch (e: Exception) {
            DriveRestoreResult.Error("Drive restore failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    private fun findFolder(accessToken: String, folderName: String): String? {
        val escaped = folderName.replace("'", "\\'")
        val query = "name = '$escaped' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val url = "$DRIVE_FILES_URL?q=${Uri.encode(query)}&fields=files(id,name)&pageSize=10"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            val json = JSONObject(body)
            val files = json.optJSONArray("files") ?: return null
            if (files.length() > 0) {
                return files.getJSONObject(0).optString("id").ifBlank { null }
            }
        }
        return null
    }

    private fun findOrCreateFolder(accessToken: String, folderName: String): String? {
        val existing = findFolder(accessToken, folderName)
        if (existing != null) return existing

        val bodyJson = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()

        val request = Request.Builder()
            .url(DRIVE_FILES_URL)
            .header("Authorization", "Bearer $accessToken")
            .post(bodyJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val respBody = response.body?.string().orEmpty()
            val json = JSONObject(respBody)
            return json.optString("id").ifBlank { null }
        }
    }

    private fun listFilesInFolder(accessToken: String, folderId: String): List<DriveFileEntry> {
        val query = "'$folderId' in parents and trashed = false"
        val url = "$DRIVE_FILES_URL?q=${Uri.encode(query)}&fields=files(id,name,modifiedTime)&pageSize=100"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val result = mutableListOf<DriveFileEntry>()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string().orEmpty()
            val json = JSONObject(body)
            val files = json.optJSONArray("files") ?: return emptyList()
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val id = f.optString("id")
                val name = f.optString("name")
                val modTime = f.optString("modifiedTime")
                if (id.isNotBlank() && name.isNotBlank()) {
                    result.add(
                        DriveFileEntry(
                            id = id,
                            name = name,
                            modifiedTime = modTime,
                            version = parseVersionNumber(name)
                        )
                    )
                }
            }
        }
        return result
    }

    fun parseVersionNumber(fileName: String): Int {
        val matcher = VERSION_PATTERN.matcher(fileName.trim())
        return if (matcher.find()) {
            matcher.group(1)?.toIntOrNull() ?: 0
        } else {
            0
        }
    }

    private fun extractApiError(rawBody: String): String {
        return try {
            val json = JSONObject(rawBody)
            json.optJSONObject("error")?.optString("message")?.ifBlank { rawBody.take(120) }
                ?: rawBody.take(120)
        } catch (_: Exception) {
            rawBody.take(120).ifBlank { "Unknown error" }
        }
    }
}

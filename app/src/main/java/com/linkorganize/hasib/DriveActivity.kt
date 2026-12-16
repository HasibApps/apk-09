package com.linkorganize.hasib
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.linkorganize.hasib.data.*
import com.google.android.gms.auth.*
import com.google.android.gms.auth.api.signin.GoogleSignIn
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

class DriveActivity : ComponentActivity() {
    private val name = "Link Organizer"
    private val http = OkHttpClient()
    private var token = ""
    private val pick = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val a = GoogleSignIn.getSignedInAccountFromIntent(it.data)
        if (a.isSuccessful) { prefs(this).edit().putString("email", a.result.email).apply(); done("Connected: ${a.result.email}") } else done("Connect failed")
    }
    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) run() else finish() }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (b != null) return
        if (intent.getStringExtra("a") == "c") signIn(this).signOut().addOnCompleteListener { pick.launch(signIn(this).signInIntent) } else run()
    }
    private fun done(m: String) { Toast.makeText(applicationContext, m, Toast.LENGTH_LONG).show(); finish() }
    private fun run() {
        Toast.makeText(this, "অপেক্ষা করুন...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            try {
                done(withContext(Dispatchers.IO) {
                    token = GoogleAuthUtil.getToken(applicationContext, GoogleSignIn.getLastSignedInAccount(applicationContext)!!.account!!, "oauth2:$DRIVE")
                    if (intent.getStringExtra("a") == "b") backup() else restore()
                })
            } catch (e: UserRecoverableAuthException) { consent.launch(e.intent!!) }
            catch (e: Exception) { done("Failed: ${e.message}") }
        }
    }
    private fun call(url: String, body: RequestBody? = null): String {
        val q = Request.Builder().url(url).header("Authorization", "Bearer $token")
        if (body != null) q.post(body)
        return http.newCall(q.build()).execute().use { check(it.isSuccessful) { "Drive error ${it.code}" }; it.body!!.string() }
    }
    private val api = "https://www.googleapis.com/drive/v3/files"
    private val json = "application/json".toMediaType()
    private fun find(q: String) = JSONObject(call("$api?pageSize=1000&fields=files(id,name)&q=" + Uri.encode("$q and trashed=false"))).getJSONArray("files")
    private fun folder(): String {
        val f = find("name='$name' and mimeType='application/vnd.google-apps.folder'")
        if (f.length() > 0) return f.getJSONObject(0).getString("id")
        val meta = JSONObject().put("name", name).put("mimeType", "application/vnd.google-apps.folder")
        return JSONObject(call(api, meta.toString().toRequestBody(json))).getString("id")
    }
    private fun latest(dir: String): Pair<Int, String?> {
        val f = find("'$dir' in parents")
        val re = Regex(Regex.escape(name) + "_v(\\d+)\\.json")
        return (0 until f.length()).map { f.getJSONObject(it) }
            .mapNotNull { o -> re.matchEntire(o.getString("name"))?.let { it.groupValues[1].toInt() to o.getString("id") } }
            .maxByOrNull { it.first } ?: (0 to null)
    }
    private suspend fun backup(): String {
        val dao = AppDatabase.getDatabase(applicationContext).bookmarkDao()
        val file = File(cacheDir, "backup.json")
        check(BackupManager.exportToJson(this, Uri.fromFile(file), dao.getAllBookmarks().first(), dao.getAllCollections().first()))
        val dir = folder()
        val n = "${name}_v${latest(dir).first + 1}.json"
        val meta = JSONObject().put("name", n).put("parents", org.json.JSONArray().put(dir))
        val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(meta.toString().toRequestBody(json)).addPart(file.asRequestBody(json)).build()
        call("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart", body)
        return "Saved $n"
    }
    private suspend fun restore(): String {
        val (v, id) = latest(folder())
        if (id == null) return "কোনো backup পাওয়া যায়নি"
        val file = File(cacheDir, "restore.json").apply { writeText(call("$api/$id?alt=media")) }
        val (items, cols) = checkNotNull(BackupManager.importFromJson(this, Uri.fromFile(file)))
        val dao = AppDatabase.getDatabase(applicationContext).bookmarkDao()
        val urls = dao.getAllBookmarks().first().map { it.url }.toSet()
        val names = dao.getAllCollections().first().map { it.name }.toSet()
        dao.insertCollections(cols.filter { it.name !in names })
        val new = items.filter { it.url !in urls }
        dao.insertBookmarks(new)
        return "v$v থেকে ${new.size} টি restore হয়েছে"
    }
}

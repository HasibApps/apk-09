package com.linkorganize.hasib
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import com.linkorganize.hasib.ui.BookmarkViewModel
class ShareActivity : ComponentActivity() {
    private val vm: BookmarkViewModel by viewModels()
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val url = Regex("https?://\\S+").find(intent.getStringExtra(Intent.EXTRA_TEXT) ?: "")?.value ?: return finish()
        setContentView(R.layout.activity_share)
        findViewById<TextView>(R.id.url).text = url
        findViewById<View>(R.id.root).setOnClickListener { finish() }
        findViewById<View>(R.id.save).setOnClickListener { it.isEnabled = false; (it as TextView).text = "Saving..."; vm.addBookmarkFromUrl(url) { finish() } }
    }
}

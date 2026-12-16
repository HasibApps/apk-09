package com.linkorganize.hasib
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
class LoginActivity : ComponentActivity() {
    private val pick = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        try {
            val a = GoogleSignIn.getSignedInAccountFromIntent(it.data).getResult(ApiException::class.java)
            prefs(this).edit().putString("email", a.email).apply(); open()
        } catch (e: ApiException) { Toast.makeText(this, "Sign-in failed: ${e.statusCode}", Toast.LENGTH_LONG).show() }
    }
    private fun open() { startActivity(Intent(this, MainActivity::class.java)); finish() }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (prefs(this).contains("email")) return open()
        setContentView(R.layout.activity_login)
        findViewById<android.view.View>(R.id.google).setOnClickListener { pick.launch(signIn(this).signInIntent) }
    }
}

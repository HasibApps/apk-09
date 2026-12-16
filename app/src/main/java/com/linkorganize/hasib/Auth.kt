package com.linkorganize.hasib
import android.content.Context
import com.google.android.gms.auth.api.signin.*
import com.google.android.gms.common.api.Scope
const val DRIVE = "https://www.googleapis.com/auth/drive.file"
fun signIn(c: Context) = GoogleSignIn.getClient(c, GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail().requestScopes(Scope(DRIVE)).build())
fun prefs(c: Context) = c.getSharedPreferences("auth", 0)

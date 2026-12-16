package com.linkorganize.hasib.data
fun isFrom(url: String, k: String): Boolean {
    val h = android.net.Uri.parse(url.trim()).host?.lowercase() ?: return false
    val d = when (k) { "fb" -> listOf("facebook.com", "fb.watch"); "yt" -> listOf("youtube.com", "youtu.be"); else -> listOf("tiktok.com") }
    return d.any { h == it || h.endsWith(".$it") }
}

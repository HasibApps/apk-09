package com.linkorganize.hasib.data

import android.net.Uri
import android.os.Build
import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class ParsedMetadata(
    val title: String,
    val url: String,
    val domain: String,
    val thumbnailUrl: String,
    val type: BookmarkType,
    val displayDate: String
)

object LinkParser {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private const val UA_FB_CRAWLER =
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    private const val UA_TWITTER_BOT =
        "Twitterbot/1.0"
    private const val UA_BROWSER =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    private val YOUTUBE_REGEX = Pattern.compile(
        "^.*(youtu.be/|v/|u/\\w/|embed/|watch\\?v=|&v=|shorts/)([^#&?]*).*",
        Pattern.CASE_INSENSITIVE
    )

    suspend fun parseUrl(rawUrl: String): ParsedMetadata = withContext(Dispatchers.IO) {
        var cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            cleanUrl = "https://$cleanUrl"
        }

        val domain = extractDomain(cleanUrl)
        val currentDate = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())

        // 1. Check YouTube
        if (domain.contains("youtube.com") || domain.contains("youtu.be")) {
            return@withContext parseYouTube(cleanUrl, domain, currentDate)
        }

        // 2. Check Facebook
        if (domain.contains("facebook.com") || domain.contains("fb.watch") || domain.contains("fb.com")) {
            return@withContext parseFacebook(cleanUrl, domain, currentDate)
        }

        // 3. Check TikTok
        if (domain.contains("tiktok.com")) {
            return@withContext parseTikTok(cleanUrl, domain, currentDate)
        }

        // 4. General Web / Instagram / Chrome Videos / URLs
        return@withContext parseGenericWeb(cleanUrl, domain, currentDate)
    }

    private fun extractDomain(url: String): String {
        return try {
            val uri = URI(url)
            val host = uri.host ?: ""
            if (host.startsWith("www.")) host.substring(4) else host
        } catch (e: Exception) {
            try {
                val uri = Uri.parse(url)
                val host = uri.host ?: ""
                if (host.startsWith("www.")) host.substring(4) else host
            } catch (ex: Exception) {
                "web.com"
            }
        }
    }

    private fun extractYouTubeVideoId(url: String): String? {
        val matcher = YOUTUBE_REGEX.matcher(url)
        return if (matcher.matches() && matcher.group(2)?.length == 11) {
            matcher.group(2)
        } else null
    }

    private suspend fun parseYouTube(url: String, domain: String, date: String): ParsedMetadata {
        val videoId = extractYouTubeVideoId(url)
        val defaultThumb = if (videoId != null) {
            "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
        } else {
            "https://images.unsplash.com/photo-1588702547919-26089e690ecc?w=400&q=80"
        }

        var title = if (videoId != null) "YouTube Video - $videoId" else "YouTube Link"
        var finalThumb = defaultThumb

        try {
            val oEmbedUrl = "https://www.youtube.com/oembed?url=" + Uri.encode(url) + "&format=json"
            val request = Request.Builder()
                .url(oEmbedUrl)
                .header("User-Agent", UA_BROWSER)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (!body.isNullOrEmpty()) {
                        val json = JSONObject(body)
                        if (json.has("title")) title = json.getString("title")
                        if (json.has("thumbnail_url")) finalThumb = json.getString("thumbnail_url")
                    }
                }
            }
        } catch (e: Exception) {
            // Keep fallback
        }

        return ParsedMetadata(
            title = decodeHtmlEntities(title),
            url = url,
            domain = if (domain.isNotEmpty()) domain else "youtube.com",
            thumbnailUrl = cleanImageUrl(finalThumb),
            type = BookmarkType.VIDEO,
            displayDate = date
        )
    }

    /**
     * Specialized Facebook parser that handles Facebook Watch, Reels, Posts, and fb.watch shortlinks.
     * Uses Facebook's crawler user agent to bypass login walls and extract full OpenGraph metadata & CDN thumbnails.
     */
    private suspend fun parseFacebook(url: String, domain: String, date: String): ParsedMetadata {
        var title = ""
        var thumb = ""
        var isVideo = true

        // Try with Facebook external hit crawler first, then fallback to Twitterbot
        val userAgents = listOf(UA_FB_CRAWLER, UA_TWITTER_BOT)

        for (ua in userAgents) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val html = response.body?.string() ?: ""

                        if (html.isNotBlank()) {
                            // 1. Extract Title
                            val ogTitle = extractTagContent(html, "property=\"og:title\"")
                                .ifEmpty { extractTagContent(html, "name=\"twitter:title\"") }
                            val ogDesc = extractTagContent(html, "property=\"og:description\"")
                                .ifEmpty { extractTagContent(html, "name=\"description\"") }
                                .ifEmpty { extractTagContent(html, "name=\"twitter:description\"") }

                            // If title is missing or generic (e.g. "Facebook" or "Log in to Facebook"), use description
                            val cleanOgTitle = cleanFacebookTitle(ogTitle)
                            val cleanOgDesc = cleanFacebookTitle(ogDesc)

                            title = when {
                                cleanOgTitle.isNotBlank() && !isGenericFacebookTitle(cleanOgTitle) -> cleanOgTitle
                                cleanOgDesc.isNotBlank() && !isGenericFacebookTitle(cleanOgDesc) -> cleanOgDesc
                                else -> extractTitleFromJson(html)
                            }

                            // 2. Extract Thumbnail
                            val ogImage = extractTagContent(html, "property=\"og:image\"")
                                .ifEmpty { extractTagContent(html, "property=\"og:image:url\"") }
                                .ifEmpty { extractTagContent(html, "property=\"og:image:secure_url\"") }
                                .ifEmpty { extractTagContent(html, "name=\"twitter:image\"") }

                            if (ogImage.isNotBlank() && !isFacebookIconOrSprite(ogImage)) {
                                thumb = cleanImageUrl(ogImage)
                            } else {
                                // Search embedded JSON / script tags for high-res video thumbnail on scontent/fbcdn
                                thumb = extractFacebookThumbnailFromHtml(html)
                            }

                            // Check og:type
                            val ogType = extractTagContent(html, "property=\"og:type\"")
                            if (ogType.contains("video", ignoreCase = true) ||
                                url.contains("/watch") || url.contains("/reel") ||
                                url.contains("/videos/") || url.contains("fb.watch") || url.contains("/share/v/") || url.contains("/share/r/")
                            ) {
                                isVideo = true
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Try next UA
            }

            if (title.isNotBlank() && thumb.isNotBlank()) {
                break
            }
        }

        // Clean extracted title
        title = cleanFacebookTitle(title)
        if (title.isBlank() || isGenericFacebookTitle(title)) {
            val videoId = extractFacebookVideoId(url)
            title = if (videoId != null) "Facebook Video ($videoId)" else "Facebook Video"
        }

        // Fallback thumbnail if still empty
        if (thumb.isBlank()) {
            thumb = "https://images.unsplash.com/photo-1611162616305-c69b3fa7fbe0?w=600&q=80"
        }

        return ParsedMetadata(
            title = decodeHtmlEntities(title),
            url = url,
            domain = "facebook.com",
            thumbnailUrl = thumb,
            type = if (isVideo) BookmarkType.VIDEO else BookmarkType.LINK,
            displayDate = date
        )
    }

    private fun extractFacebookVideoId(url: String): String? {
        val patterns = listOf(
            Pattern.compile("(?:v=|videos/|reel/|share/[vr]/)([0-9]+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("fb\\.watch/([a-zA-Z0-9_-]+)", Pattern.CASE_INSENSITIVE)
        )
        for (p in patterns) {
            val m = p.matcher(url)
            if (m.find()) {
                return m.group(1)
            }
        }
        return null
    }

    private fun cleanFacebookTitle(raw: String): String {
        var text = decodeHtmlEntities(raw)
        // Strip trailing brandings
        text = text.replace(Regex("""\s*\|\s*Facebook\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*Facebook\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()

        // Facebook video titles often have format: "<Views/Reactions Stats> | <Actual Title>"
        if (text.contains(" | ")) {
            val parts = text.split(" | ")
            val meaningfulPart = parts.firstOrNull { part ->
                !part.contains("views", ignoreCase = true) &&
                        !part.contains("view", ignoreCase = true) &&
                        !part.contains("likes", ignoreCase = true) &&
                        !part.contains("觀看", ignoreCase = true) &&
                        !part.contains("心情", ignoreCase = true) &&
                        !part.contains("comments", ignoreCase = true) &&
                        !part.matches(Regex("""^[\d\s,.\u00a0KMkm]+$"""))
            }
            if (!meaningfulPart.isNullOrBlank()) {
                text = meaningfulPart.trim()
            }
        }
        return text.trim()
    }

    private fun isGenericFacebookTitle(title: String): Boolean {
        val lower = title.lowercase().trim()
        return lower == "facebook" ||
                lower == "log in to facebook" ||
                lower == "log into facebook" ||
                lower == "error facebook" ||
                lower.startsWith("security check") ||
                lower.startsWith("notice")
    }

    private fun isFacebookIconOrSprite(url: String): Boolean {
        return url.contains("rsrc.php") ||
                url.contains("static.xx.fbcdn.net/rsrc.php") ||
                url.contains("favicon") ||
                url.endsWith(".ico")
    }

    private fun extractFacebookThumbnailFromHtml(html: String): String {
        // Look for JSON structures containing thumbnail URI
        val jsonPatterns = listOf(
            Pattern.compile("""\"(?:preferred_thumbnail|thumbnailImage|video_thumbnail)\"\s*:\s*\{[^\}]*?\"uri\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""\"thumbnail\"\s*:\s*\{[^\}]*?\"(?:image|uri)\"\s*:\s*(?:\{[^\}]*?\"uri\"\s*:\s*)?\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""\"image\"\s*:\s*\{[^\}]*?\"uri\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""\"display_url\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE)
        )

        for (pattern in jsonPatterns) {
            val matcher = pattern.matcher(html)
            while (matcher.find()) {
                val candidate = cleanImageUrl(matcher.group(1) ?: "")
                if (candidate.isNotBlank() && !isFacebookIconOrSprite(candidate) &&
                    (candidate.contains("scontent") || candidate.contains("fbcdn.net"))
                ) {
                    return candidate
                }
            }
        }

        // Fallback: search for any direct scontent image URL in the payload
        val scontentPattern = Pattern.compile(
            """(https?(?::|%3A)(?:\\\\/|/|%2F){2}[^"'\s<>]+?(?:scontent|fbcdn\.net)[^"'\s<>]+?\.(?:jpg|jpeg|png|webp)[^"'\s<>]*)""",
            Pattern.CASE_INSENSITIVE
        )
        val scontentMatcher = scontentPattern.matcher(html)
        while (scontentMatcher.find()) {
            val raw = scontentMatcher.group(1) ?: ""
            val clean = cleanImageUrl(raw)
            if (!isFacebookIconOrSprite(clean) && (clean.contains("scontent") || clean.contains("fbcdn.net"))) {
                return clean
            }
        }

        return ""
    }

    private fun extractTitleFromJson(html: String): String {
        val patterns = listOf(
            Pattern.compile("""\"meta\"\s*:\s*\{[^\}]*?\"title\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""\"props\"\s*:\s*\{[^\}]*?\"title\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""\"video_title\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""\"name\"\s*:\s*\"([^\"]+)\"""", Pattern.CASE_INSENSITIVE)
        )
        for (pattern in patterns) {
            val matcher = pattern.matcher(html)
            if (matcher.find()) {
                val t = matcher.group(1) ?: ""
                val cleaned = cleanFacebookTitle(t)
                if (cleaned.isNotBlank() && !isGenericFacebookTitle(cleaned)) {
                    return cleaned
                }
            }
        }
        return ""
    }

    private suspend fun parseTikTok(url: String, domain: String, date: String): ParsedMetadata {
        var resolvedUrl = url
        if (domain.contains("vt.tiktok.com") || domain.contains("vm.tiktok.com")) {
            try {
                val redirectReq = Request.Builder()
                    .url(url)
                    .header("User-Agent", UA_BROWSER)
                    .get()
                    .build()
                client.newCall(redirectReq).execute().use { resp ->
                    val finalUrl = resp.request.url.toString()
                    if (finalUrl.contains("tiktok.com")) {
                        resolvedUrl = finalUrl.substringBefore("?")
                    }
                }
            } catch (_: Exception) {
            }
        }

        var title = "TikTok Video"
        var thumb = "https://images.unsplash.com/photo-1611162617213-7d7a39e9b1d7?w=400&q=80"

        try {
            val oEmbedUrl = "https://www.tiktok.com/oembed?url=" + Uri.encode(resolvedUrl)
            val request = Request.Builder()
                .url(oEmbedUrl)
                .header("User-Agent", UA_BROWSER)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (!body.isNullOrEmpty()) {
                        val json = JSONObject(body)
                        if (json.has("title") && json.getString("title").isNotBlank()) {
                            title = json.getString("title")
                        }
                        if (json.has("thumbnail_url")) {
                            thumb = json.getString("thumbnail_url")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Keep defaults
        }

        return ParsedMetadata(
            title = decodeHtmlEntities(title),
            url = url,
            domain = "tiktok.com",
            thumbnailUrl = cleanImageUrl(thumb),
            type = BookmarkType.VIDEO,
            displayDate = date
        )
    }

    private suspend fun parseGenericWeb(url: String, domain: String, date: String): ParsedMetadata {
        var title = ""
        var thumb = ""
        var isVideo = domain.contains("vimeo.com") || domain.contains("dailymotion.com") ||
                domain.contains("twitch.tv")

        // First attempt with crawler UA, second with browser UA
        val uas = listOf(UA_TWITTER_BOT, UA_BROWSER)

        for (ua in uas) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val html = response.body?.string() ?: ""
                        if (html.isNotBlank()) {
                            title = extractTagContent(html, "property=\"og:title\"")
                                .ifEmpty { extractTagContent(html, "name=\"twitter:title\"") }
                                .ifEmpty { extractTitleFromHtml(html) }

                            thumb = extractTagContent(html, "property=\"og:image\"")
                                .ifEmpty { extractTagContent(html, "property=\"og:image:url\"") }
                                .ifEmpty { extractTagContent(html, "name=\"twitter:image\"") }

                            val ogType = extractTagContent(html, "property=\"og:type\"")
                            if (ogType.contains("video", ignoreCase = true)) {
                                isVideo = true
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Try next
            }
            if (title.isNotBlank()) break
        }

        if (title.isBlank()) {
            title = when {
                domain.contains("instagram.com") -> "Instagram Post / Reel"
                domain.isNotEmpty() -> "Saved Page from $domain"
                else -> "New Bookmark"
            }
        }

        if (thumb.isBlank()) {
            thumb = when {
                domain.contains("instagram.com") -> "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=400&q=80"
                else -> "https://images.unsplash.com/photo-1555066931-4365d14bab8c?w=400&q=80"
            }
        }

        return ParsedMetadata(
            title = decodeHtmlEntities(title),
            url = url,
            domain = if (domain.isNotEmpty()) domain else "web.com",
            thumbnailUrl = cleanImageUrl(thumb),
            type = if (isVideo) BookmarkType.VIDEO else BookmarkType.LINK,
            displayDate = date
        )
    }

    private fun extractTagContent(html: String, attributeMarker: String): String {
        val pattern1 = Pattern.compile(
            "<meta[^>]*?" + Pattern.quote(attributeMarker) + "[^>]*?content=[\"'](.*?)[\"']",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )
        val matcher1 = pattern1.matcher(html)
        if (matcher1.find()) {
            return matcher1.group(1)?.trim() ?: ""
        }

        val pattern2 = Pattern.compile(
            "<meta[^>]*?content=[\"'](.*?)[\"'][^>]*?" + Pattern.quote(attributeMarker),
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )
        val matcher2 = pattern2.matcher(html)
        if (matcher2.find()) {
            return matcher2.group(1)?.trim() ?: ""
        }
        return ""
    }

    private fun extractTitleFromHtml(html: String): String {
        val pattern = Pattern.compile("<title>(.*?)</title>", Pattern.CASE_INSENSITIVE or Pattern.DOTALL)
        val matcher = pattern.matcher(html)
        return if (matcher.find()) {
            matcher.group(1)?.trim() ?: ""
        } else ""
    }

    fun cleanImageUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        var cleaned = rawUrl
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("&amp;", "&")
            .replace("\\u0025", "%")
            .replace("\\", "")
            .trim()
        cleaned = cleaned.trimEnd('"', '\'', ')', ']', '}', '>', ';')
        return cleaned
    }

    fun decodeHtmlEntities(text: String): String {
        if (text.isBlank()) return ""
        var result = text
        try {
            result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                Html.fromHtml(result, Html.FROM_HTML_MODE_LEGACY).toString()
            } else {
                @Suppress("DEPRECATION")
                Html.fromHtml(result).toString()
            }
        } catch (e: Exception) {
            result = result
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
        }
        // Decode Unicode escapes like \u0026, \u2019
        try {
            val unicodeRegex = Regex("""\\u([0-9a-fA-F]{4})""")
            result = unicodeRegex.replace(result) { mr ->
                val code = mr.groupValues[1].toInt(16)
                code.toChar().toString()
            }
        } catch (e: Exception) {
            // Ignore
        }
        return result.replace("\n", " ").trim()
    }
}

package com.linkorganize.hasib

import com.linkorganize.hasib.data.Bookmark
import com.linkorganize.hasib.data.BookmarkType
import com.linkorganize.hasib.data.GoogleDriveBackupManager
import com.linkorganize.hasib.data.LinkParser
import com.linkorganize.hasib.ui.isFacebookPlatform
import com.linkorganize.hasib.ui.isTikTokPlatform
import com.linkorganize.hasib.ui.isYouTubePlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun testCleanImageUrl_unescapesSlashesAndAmpersands() {
        val raw = """https:\/\/scontent-tpe5-1.xx.fbcdn.net\/v\/t39\/img.jpg?oh=123&amp;oe=456\""""
        val cleaned = LinkParser.cleanImageUrl(raw)
        assertEquals("https://scontent-tpe5-1.xx.fbcdn.net/v/t39/img.jpg?oh=123&oe=456", cleaned)
    }

    @Test
    fun testDecodeHtmlEntities_removesEscapes() {
        val raw = "How to share with friends. &amp; Family"
        val decoded = LinkParser.decodeHtmlEntities(raw)
        assertEquals("How to share with friends. & Family", decoded)
    }

    @Test
    fun testPlatformDetectors_identifyFacebookYouTubeAndTikTok() {
        val fb = Bookmark(
            title = "FB Reel",
            url = "https://fb.watch/abc123/",
            domain = "fb.watch",
            type = BookmarkType.VIDEO
        )
        val yt = Bookmark(
            title = "YT Short",
            url = "https://youtu.be/dQw4w9WgXcQ",
            domain = "youtu.be",
            type = BookmarkType.VIDEO
        )
        val tt = Bookmark(
            title = "TikTok Clip",
            url = "https://vt.tiktok.com/ZSNx123/",
            domain = "tiktok.com",
            type = BookmarkType.VIDEO
        )

        assertTrue(fb.isFacebookPlatform())
        assertFalse(fb.isYouTubePlatform())
        assertTrue(yt.isYouTubePlatform())
        assertFalse(yt.isTikTokPlatform())
        assertTrue(tt.isTikTokPlatform())
        assertFalse(tt.isFacebookPlatform())
    }

    @Test
    fun testGoogleDriveBackupVersionParser() {
        assertEquals(1, GoogleDriveBackupManager.parseVersionNumber("Link Organizer_v1.json"))
        assertEquals(2, GoogleDriveBackupManager.parseVersionNumber("Link Organizer_v2.json"))
        assertEquals(14, GoogleDriveBackupManager.parseVersionNumber("Link Organizer_v14.json"))
        assertEquals(0, GoogleDriveBackupManager.parseVersionNumber("notes.txt"))
    }
}

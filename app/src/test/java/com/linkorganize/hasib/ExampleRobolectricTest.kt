package com.linkorganize.hasib

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.linkorganize.hasib.data.BackupManager
import com.linkorganize.hasib.data.Bookmark
import com.linkorganize.hasib.data.BookmarkCollection
import com.linkorganize.hasib.data.BookmarkType
import com.linkorganize.hasib.data.SettingsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Link Organizer", appName)
    }

    @Test
    fun `backup json string round trip preserves bookmarks and collections`() {
        val collections = listOf(BookmarkCollection(id = 1, name = "Tech"))
        val bookmarks = listOf(
            Bookmark(
                id = 10,
                title = "Compose Tips",
                url = "https://www.youtube.com/watch?v=12345678901",
                domain = "youtube.com",
                thumbnailUrl = "https://img.youtube.com/vi/12345678901/hqdefault.jpg",
                type = BookmarkType.VIDEO,
                collectionName = "Tech",
                isFavorite = true,
                manualOrder = 3
            )
        )

        val json = BackupManager.buildBackupJsonString(bookmarks, collections)
        val parsed = BackupManager.parseBackupJsonString(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.first.size)
        assertEquals(1, parsed.second.size)
        assertEquals("Compose Tips", parsed.first[0].title)
        assertEquals("Tech", parsed.first[0].collectionName)
        assertEquals(3, parsed.first[0].manualOrder)
        assertTrue(parsed.first[0].isFavorite)
    }

    @Test
    fun `google login persistence remains saved across SettingsManager instances`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val first = SettingsManager(context)
        first.saveGoogleAccount("hasib@gmail.com", "Hasib Bro", null)

        val reloaded = SettingsManager(context)
        assertTrue(reloaded.isLoggedIn.value)
        assertEquals("hasib@gmail.com", reloaded.googleEmail.value)
        assertEquals("Hasib Bro", reloaded.googleDisplayName.value)
    }
}

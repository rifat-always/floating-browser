package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.database.BrowserRepository
import com.example.database.MiniFloatDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: MiniFloatDatabase
    private lateinit var repo: BrowserRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MiniFloatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = BrowserRepository(db.bookmarkDao(), db.historyDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches MiniFloat`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("MiniFloat", appName)
    }

    @Test
    fun `bookmarks toggle adds and removes entries`() = runBlocking {
        val added = repo.toggleBookmark("Android", "https://developer.android.com")
        assertTrue(added)
        assertEquals(1, repo.bookmarks.first().size)

        val removed = repo.toggleBookmark("Android", "https://developer.android.com")
        assertFalse(removed)
        assertEquals(0, repo.bookmarks.first().size)
    }

    @Test
    fun `history records searches and clears cleanly`() = runBlocking {
        repo.recordVisit("Kotlin Docs", "https://kotlinlang.org")
        repo.recordVisit("Example Domain", "https://example.com")

        val filtered = repo.searchHistory("kotlin").first()
        assertEquals(1, filtered.size)
        assertEquals("https://kotlinlang.org", filtered.first().url)

        repo.clearHistory()
        assertTrue(repo.recentHistory.first().isEmpty())
    }
}

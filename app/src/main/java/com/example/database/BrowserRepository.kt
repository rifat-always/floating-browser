package com.example.database

import kotlinx.coroutines.flow.Flow

class BrowserRepository(
    private val bookmarkDao: BookmarkDao,
    private val historyDao: HistoryDao
) {
    val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAllBookmarks()
    val recentHistory: Flow<List<HistoryEntity>> = historyDao.observeRecentHistory(100)
    val recentQuickSites: Flow<List<HistoryEntity>> = historyDao.observeRecentHistory(8)

    fun observeIsBookmarked(url: String): Flow<Boolean> = bookmarkDao.observeIsBookmarked(url)

    fun searchHistory(query: String): Flow<List<HistoryEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) recentHistory else historyDao.searchHistory(trimmed)
    }

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        if (url.isBlank() || url == "about:blank") return false
        return if (bookmarkDao.isBookmarked(url)) {
            bookmarkDao.deleteByUrl(url)
            false
        } else {
            bookmarkDao.insertBookmark(
                BookmarkEntity(
                    title = title.ifBlank { url },
                    url = url
                )
            )
            true
        }
    }

    suspend fun addBookmark(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        bookmarkDao.insertBookmark(BookmarkEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun removeBookmark(id: Long) {
        bookmarkDao.deleteById(id)
    }

    suspend fun recordVisit(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        historyDao.insertHistory(
            HistoryEntity(
                title = title.ifBlank { url },
                url = url,
                visitedAt = System.currentTimeMillis()
            )
        )
        historyDao.trimOldEntries(500)
    }

    suspend fun deleteHistoryItem(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearHistory() {
        historyDao.clearHistory()
    }

    suspend fun clearAllBookmarks() {
        bookmarkDao.clearAllBookmarks()
    }
}

package com.example

import com.example.browser.TrackerBlocker
import com.example.browser.UrlUtils
import com.example.settings.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun domainInputResolvesWithHttps() {
        val result = UrlUtils.resolveInputToUrl("developer.android.com", SearchEngine.GOOGLE)
        assertEquals("https://developer.android.com", result)
    }

    @Test
    fun plainQueryUsesConfiguredSearchEngine() {
        val result = UrlUtils.resolveInputToUrl("compose window manager", SearchEngine.GOOGLE)
        assertEquals("https://www.google.com/search?q=compose+window+manager", result)

        val ddgResult = UrlUtils.resolveInputToUrl("kotlin flow", SearchEngine.DUCKDUCKGO)
        assertEquals("https://duckduckgo.com/?q=kotlin+flow", ddgResult)
    }

    @Test
    fun blockedSchemesDoNotExecuteDirectly() {
        val jsResult = UrlUtils.resolveInputToUrl("javascript:alert(1)", SearchEngine.GOOGLE)
        assertTrue(jsResult.startsWith("https://www.google.com/search?q="))

        val fileResult = UrlUtils.resolveInputToUrl("file:///etc/passwd", SearchEngine.GOOGLE)
        assertTrue(fileResult.startsWith("https://www.google.com/search?q="))
    }

    @Test
    fun safeWebUrlCheckAllowsOnlyHttpAndHttps() {
        assertTrue(UrlUtils.isSafeWebUrl("https://example.com"))
        assertTrue(UrlUtils.isSafeWebUrl("http://example.com"))
        assertFalse(UrlUtils.isSafeWebUrl("javascript:alert(1)"))
        assertFalse(UrlUtils.isSafeWebUrl("file:///sdcard/test.html"))
        assertEquals("example.com", UrlUtils.extractHost("https://www.example.com/docs"))
    }

    @Test
    fun trackerBlockerMatchesKnownHostsAndSubdomains() {
        assertTrue(TrackerBlocker.isBlockedHost("doubleclick.net"))
        assertTrue(TrackerBlocker.isBlockedHost("ad.doubleclick.net"))
        assertTrue(TrackerBlocker.isBlockedHost("www.google-analytics.com"))
        assertFalse(TrackerBlocker.isBlockedHost("developer.android.com"))
        assertFalse(TrackerBlocker.isBlockedHost("wikipedia.org"))
    }
}

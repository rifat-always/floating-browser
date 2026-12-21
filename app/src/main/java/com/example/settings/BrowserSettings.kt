package com.example.settings

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class SearchEngine(val label: String, val searchUrlTemplate: String, val homeUrl: String) {
    GOOGLE("Google", "https://www.google.com/search?q=%s", "https://www.google.com"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com"),
    BING("Bing", "https://www.bing.com/search?q=%s", "https://www.bing.com"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s", "https://search.brave.com")
}

enum class WindowSizePreset(
    val label: String,
    val widthFraction: Float,
    val heightFraction: Float
) {
    COMPACT("Compact (75% × 45%)", 0.75f, 0.45f),
    STANDARD("Standard (85% × 55%)", 0.85f, 0.55f),
    LARGE("Large (92% × 70%)", 0.92f, 0.70f)
}

enum class BubbleSizePreset(val label: String, val sizeDp: Int) {
    SMALL("Small (48 dp)", 48),
    MEDIUM("Medium (58 dp)", 58),
    LARGE("Large (68 dp)", 68)
}

data class BrowserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val windowSizePreset: WindowSizePreset = WindowSizePreset.STANDARD,
    val bubbleSizePreset: BubbleSizePreset = BubbleSizePreset.MEDIUM,
    val javaScriptEnabled: Boolean = true,
    val desktopMode: Boolean = false,
    val safeBrowsingEnabled: Boolean = true,
    val dataSaverNoImages: Boolean = false,
    val trackerBlockingEnabled: Boolean = true,
    val windowOpacity: Float = 1.0f,
    val textZoomPercent: Int = 100,
    val unpinBadgeX: Int = -1,
    val unpinBadgeY: Int = -1
)

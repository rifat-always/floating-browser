package com.example.browser

/**
 * Ultra-lightweight O(1) host-suffix tracker and ad domain blocker.
 * Uses a static HashSet with zero regex evaluation to minimize CPU and memory overhead.
 */
object TrackerBlocker {

    private val BLOCKED_HOSTS: Set<String> = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "googletagmanager.com",
        "google-analytics.com",
        "ssl.google-analytics.com",
        "analytics.google.com",
        "connect.facebook.net",
        "pixel.facebook.com",
        "ads.facebook.com",
        "an.facebook.com",
        "ads-twitter.com",
        "analytics.twitter.com",
        "ads.linkedin.com",
        "snap.licdn.com",
        "px.ads.linkedin.com",
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "criteo.com",
        "criteo.net",
        "outbrain.com",
        "taboola.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "indexww.com",
        "sharethrough.com",
        "quantserve.com",
        "scorecardresearch.com",
        "chartbeat.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "clarity.ms",
        "bat.bing.com",
        "ads.yahoo.com",
        "gemini.yahoo.com",
        "admob.com",
        "app-measurement.com",
        "crashlytics.com",
        "sentry.io",
        "newrelic.com",
        "nr-data.net",
        "omtrdc.net",
        "2o7.net",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "exelator.com",
        "tapad.com",
        "moatads.com",
        "iasds01.com",
        "adsafeprotected.com",
        "bidswitch.net",
        "smartadserver.com",
        "yieldmo.com",
        "revcontent.com",
        "mgid.com",
        "popads.net",
        "propellerads.com"
    )

    fun isBlockedHost(rawHost: String?): Boolean {
        if (rawHost.isNullOrBlank()) return false
        var candidate = rawHost.lowercase().trimEnd('.')
        while (candidate.isNotEmpty()) {
            if (candidate in BLOCKED_HOSTS) return true
            val dotIndex = candidate.indexOf('.')
            if (dotIndex < 0) break
            candidate = candidate.substring(dotIndex + 1)
        }
        return false
    }
}

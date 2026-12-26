package com.custom.glassdiscover.mine

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fetches one public address. It sends no cookies and nothing about the person. */
object Net {
    class Answer(val code: Int, val url: String, val body: ByteArray, val type: String, val etag: String?, val modified: String?)

    private const val MAX_BYTES = 4_000_000
    private const val TIMEOUT_MS = 12_000
    const val USER_AGENT = "FeedForNocebo/1.0 (feed reader)" // with "Android" in it, YouTube and others send their phone pages

    /** Replaced in tests. */
    @JvmField
    var fetcher: (url: String, etag: String?, modified: String?) -> Answer = ::fetch

    fun get(url: String, etag: String? = null, modified: String? = null): Answer = fetcher(url, etag, modified)

    /** Only sites on the internet, over a safe connection: no phone, router or home network addresses. */
    fun allowed(address: String): Boolean {
        val url = runCatching { URL(address) }.getOrNull() ?: return false
        val host = url.host.lowercase()
        return url.protocol == "https" && url.userInfo == null && (url.port == -1 || url.port == 443) &&
            host.contains('.') && !host.endsWith(".local") && !host.endsWith(".internal") &&
            !host.contains(':') && !host.matches(Regex("[0-9.]+"))
    }

    private fun fetch(address: String, etag: String?, modified: String?): Answer {
        var next = address
        repeat(6) {
            if (!allowed(next)) throw IOException("address not allowed")
            val http = URL(next).openConnection() as HttpURLConnection
            try {
                http.instanceFollowRedirects = false
                http.connectTimeout = TIMEOUT_MS
                http.readTimeout = TIMEOUT_MS
                http.setRequestProperty("User-Agent", USER_AGENT)
                http.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/json;q=0.9, text/html;q=0.8, */*;q=0.5")
                if (URL(next).host.endsWith("youtube.com")) http.setRequestProperty("Accept-Language", "en")
                etag?.let { http.setRequestProperty("If-None-Match", it) }
                modified?.let { http.setRequestProperty("If-Modified-Since", it) }
                val code = http.responseCode
                val forward = http.getHeaderField("Location")
                if (code in 300..399 && code != 304 && forward != null) {
                    next = URL(URL(next), forward).toString().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                    return@repeat
                }
                val body = if (code == 200) read(http) else ByteArray(0)
                return Answer(code, next, body, http.contentType.orEmpty(), http.getHeaderField("ETag"), http.getHeaderField("Last-Modified"))
            } finally {
                http.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    private fun read(http: HttpURLConnection): ByteArray = http.inputStream.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) break // the start is enough, for a page and for a feed
        }
        out.toByteArray()
    }
}

package com.custom.glassdiscover.mine

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fetches one public address. It sends no cookies and nothing about the person. */
object Net {
    class Answer(val code: Int, val url: String, val body: ByteArray, val type: String, val etag: String?, val modified: String?)

    private const val MAX_BYTES = 4_000_000
    private const val TIMEOUT_MS = 12_000
    const val USER_AGENT = "${com.custom.glassdiscover.bridge.Launcher.AGENT}/1.0 (feed reader)" // with "Android" in it, YouTube and others send their phone pages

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

    enum class Saved { OK, TOO_BIG, STOPPED, FAILED }

    /** Replaced in tests. */
    @JvmField
    var saver: (url: String, to: File, most: Long, stop: () -> Boolean) -> Saved = ::download

    /** A long sound, straight into a file. Whatever isn't [Saved.OK] leaves a file that is worth nothing. */
    fun save(url: String, to: File, most: Long, stop: () -> Boolean): Saved = saver(url, to, most, stop)

    private fun download(address: String, to: File, most: Long, stop: () -> Boolean): Saved = download(address, to, most, { true }) { stop() }

    /** A new version of this app, from GitHub and from where GitHub keeps its files, and from nowhere else. */
    fun saveApp(url: String, to: File, most: Long, stop: (got: Long) -> Boolean): Saved =
        download(url, to, most, { it == "github.com" || it.endsWith(".githubusercontent.com") }, stop)

    /** One file from [host], and from nowhere else. */
    fun saveFrom(host: String, url: String, to: File, most: Long, stop: (got: Long) -> Boolean): Saved = download(url, to, most, { it == host }, stop)

    private fun download(address: String, to: File, most: Long, from: (host: String) -> Boolean, stop: (got: Long) -> Boolean): Saved {
        var next = address
        repeat(8) {
            if (!allowed(next) || !from(URL(next).host.lowercase())) return Saved.FAILED
            val http = URL(next).openConnection() as HttpURLConnection
            try {
                http.instanceFollowRedirects = false
                http.connectTimeout = TIMEOUT_MS
                http.readTimeout = 2 * TIMEOUT_MS
                http.setRequestProperty("User-Agent", USER_AGENT)
                http.setRequestProperty("Accept-Encoding", "identity") // or its length would stay unknown
                val code = http.responseCode
                val forward = http.getHeaderField("Location")
                if (code in 300..399 && forward != null) {
                    next = URL(URL(next), forward).toString().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                    return@repeat
                }
                if (code != 200 || http.contentType.orEmpty().startsWith("text/")) return Saved.FAILED
                val length = http.contentLengthLong
                if (length > most) return Saved.TOO_BIG
                var got = 0L
                http.inputStream.use { input ->
                    to.outputStream().use { out ->
                        val buffer = ByteArray(65_536)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            got += n
                            if (got > most) return Saved.TOO_BIG
                            if (stop(got)) return Saved.STOPPED
                            out.write(buffer, 0, n)
                        }
                    }
                }
                return if (got > 0 && (length < 0 || got == length)) Saved.OK else Saved.FAILED
            } finally {
                http.disconnect()
            }
        }
        return Saved.FAILED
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

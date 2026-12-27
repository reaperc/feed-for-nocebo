package com.custom.glassdiscover.read

import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Tones
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.text.DateFormat
import java.util.Date

/**
 * Writes an article as a page of our own. Everything from the site goes in as escaped text, a link, or a picture's
 * address, and the page's own rules allow no scripts at all.
 */
object ArticlePage {
    class Style(val look: Palette, val font: String, val corners: Int, val tone: String, val pictures: Boolean, val top: Int = 0, val edge: String = "")

    private const val RULES = "default-src 'none'; img-src https:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'"

    fun safe(text: String): String {
        val out = StringBuilder(text.length + 16)
        text.forEach { c ->
            when (c) {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '"' -> out.append("&quot;")
                '\'' -> out.append("&#39;")
                else -> if (c == '\n' || c == '\t' || c >= ' ') out.append(c)
            }
        }
        return out.toString()
    }

    private fun web(url: String): String? = url.takeIf { it.matches(Regex("https?://\\S+")) }

    private fun runs(of: JSONArray?): String = buildString {
        for (i in 0 until (of?.length() ?: 0)) {
            val run = of!!.optJSONArray(i) ?: continue
            val flags = run.optInt(1)
            val link = web(run.optString(2))
            if (link != null) append("<a href=\"").append(safe(link)).append("\">")
            if (flags and 1 != 0) append("<b>")
            if (flags and 2 != 0) append("<i>")
            if (flags and 4 != 0) append("<code>")
            append(safe(run.optString(0)).replace("\n", "<br>"))
            if (flags and 4 != 0) append("</code>")
            if (flags and 2 != 0) append("</i>")
            if (flags and 1 != 0) append("</b>")
            if (link != null) append("</a>")
        }
    }

    private fun page(style: Style, lang: String, rtl: Boolean, body: String): String {
        val c = style.look
        fun hex(color: Int) = Tones.hex(color)
        val round = if (style.corners < 0) 12 else style.corners
        val tone = when (style.tone) { "grey" -> "img{filter:grayscale(1)}"; "soft" -> "img{filter:brightness(.78)}"; else -> "" }
        return "<!doctype html><html${if (lang.isEmpty()) "" else " lang=\"${safe(lang)}\""}${if (rtl) " dir=\"rtl\"" else ""}><head><meta charset=\"utf-8\">" +
            "<meta http-equiv=\"Content-Security-Policy\" content=\"$RULES\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<meta name=\"referrer\" content=\"no-referrer\"><meta name=\"color-scheme\" content=\"${if (c.dark) "dark" else "light"}\"><style>" +
            "html,body{margin:0;background:${hex(c.page)}}body{color:${hex(c.ink)};font:18px/1.65 ${style.font.ifEmpty { "Roboto,system-ui,sans-serif" }};padding:${20 + style.top}px 20px 40px;overflow-wrap:break-word;-webkit-text-size-adjust:none}" +
            "h1{font-size:1.5em;line-height:1.25;margin:0 0 .4em}h2{font-size:1.15em;line-height:1.35;margin:1.5em 0 .4em}p{margin:0 0 1em}a{color:${hex(c.accent)}}" +
            ".by{color:${hex(c.soft)};font-size:.8em;line-height:1.5;margin:0 0 1.4em}figure{margin:1.3em -20px}figure img{display:block;width:100%;height:auto;min-height:40px;background:${hex(c.card)}}" +
            "figcaption{color:${hex(c.soft)};font-size:.78em;line-height:1.45;padding:8px 20px 0}blockquote{margin:0 0 1em;padding-inline-start:16px;border-inline-start:3px solid ${hex(c.accent)}}" +
            "ul{margin:0 0 1em;padding-inline-start:1.2em}li{margin:0 0 .4em}pre{white-space:pre-wrap;background:${hex(c.card)};padding:12px 14px;border-radius:${round}px;font:.85em/1.5 monospace}code{font-family:monospace}" +
            ".box{background:${hex(c.card)};border-radius:${round}px;padding:16px 18px}$tone${style.edge}</style></head><body>${if (style.edge.isEmpty()) "" else "<div class=\"edge\"></div>"}$body</body></html>"
    }

    fun article(from: JSONObject, style: Style): String {
        val host = runCatching { URL(from.optString("url")).host.removePrefix("www.") }.getOrDefault("")
        val day = from.optLong("when").takeIf { it > 0 }?.let { DateFormat.getDateInstance(DateFormat.LONG).format(Date(it)) }
        val by = listOfNotNull(from.optString("site").ifEmpty { host }.ifEmpty { null }, from.optString("by").ifEmpty { null }, day).joinToString(" · ")
        val out = StringBuilder("<h1>").append(safe(from.optString("title"))).append("</h1><p class=\"by\">").append(safe(by)).append("</p>")
        val blocks = from.optJSONArray("blocks") ?: JSONArray()
        var list = false
        for (i in 0 until blocks.length()) {
            val b = blocks.optJSONObject(i) ?: continue
            val kind = b.optString("k")
            if (list != (kind == "li")) { out.append(if (list) "</ul>" else "<ul>"); list = !list }
            when (kind) {
                "img" -> {
                    val at = web(b.optString("u"))?.takeIf { it.startsWith("https:") }
                    if (at != null && style.pictures) {
                        out.append("<figure><img loading=\"lazy\" alt=\"").append(safe(b.optString("a"))).append("\" src=\"").append(safe(at)).append("\">")
                        if (b.optString("c").isNotEmpty()) out.append("<figcaption>").append(safe(b.optString("c"))).append("</figcaption>")
                        out.append("</figure>")
                    }
                }
                "h" -> out.append("<h2>").append(runs(b.optJSONArray("r"))).append("</h2>")
                "q" -> out.append("<blockquote>").append(runs(b.optJSONArray("r"))).append("</blockquote>")
                "pre" -> out.append("<pre>").append(runs(b.optJSONArray("r"))).append("</pre>")
                "li" -> out.append("<li>").append(runs(b.optJSONArray("r"))).append("</li>")
                else -> out.append("<p>").append(runs(b.optJSONArray("r"))).append("</p>")
            }
        }
        if (list) out.append("</ul>")
        return page(style, from.optString("lang"), from.optBoolean("rtl"), out.toString())
    }

    /** While it loads, or why there is no article. */
    fun note(title: String, words: String, style: Style): String =
        page(style, "", false, (if (title.isEmpty()) "" else "<h1>${safe(title)}</h1>") + "<p class=\"box\">${safe(words)}</p>")
}

package com.custom.glassdiscover.read

import com.custom.glassdiscover.mine.MyFeed
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Shape
import com.custom.glassdiscover.theme.Tones
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Locale
import java.text.DateFormat
import java.util.Date

/**
 * Writes an article as a page of our own. Everything from the site goes in as escaped text, a link, or a picture's
 * address, and the page's own rules allow no scripts at all.
 */
object ArticlePage {
    class Style @JvmOverloads constructor(
        val look: Palette, val font: String, val corners: Int, val tone: String, val pictures: Boolean, val top: Int = 0, val edge: String = "",
        /** One of [Shape]: what the article stands on, as in the feed. */
        val shape: Int = Shape.USUAL,
        /** Room for the buttons that lie over the end of the page. */
        val low: Int = 0,
        val animate: Boolean = false,
        /** How long it takes to read, in words. Null leaves it out. */
        val time: ((minutes: Int) -> String)? = null,
        /** A tap on a picture opens it. Its link has no other meaning, and leads nowhere outside the app. */
        val opens: Boolean = false,
        /** How far down the person was, from 0 to 1. Pictures up to there come at once, so that the page has its real height. */
        val place: Double = 0.0,
        /** The part that is being read aloud lights up. Each block gets its number then, and the page the colors for it. */
        val follows: Boolean = false,
        /** A finger that rests picks words, and marked lines have this color behind them. Null leaves both out. */
        val marked: Int? = null,
        /** The strip behind the clock slides away with the clock. */
        val leaves: Boolean = false,
        /** A line for the translator stands under the author. Its words come later: see [offer]. Each block has its number then. */
        val offers: Boolean = false,
        /** What stands on that line from the start. */
        val offer: String = ""
    )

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

    /** The line for the translator: some words, and links that only mean something to the app. */
    fun offer(words: String, links: List<Pair<String, String>>): String =
        (if (words.isEmpty()) "" else "<span>${safe(words)}</span>") + links.joinToString("") { (what, says) -> "<a class=\"tr\" role=\"button\" href=\"https://${MyFeed.HOST}/translate/$what\">${safe(says)}</a>" }

    /** What a link on that line asks for. */
    fun offerOf(host: String?, path: String?): String? = if (host == MyFeed.HOST) path?.removePrefix("/translate/")?.takeIf { it != path && it.isNotEmpty() } else null

    /** Puts translated blocks in their places on the page. Its own rules stay as they are, and the text is as escaped as before. */
    fun swap(blocks: List<Pair<Int, JSONArray>>, lang: String, rtl: Boolean): String {
        val all = JSONObject().apply { blocks.forEach { (n, words) -> put(n.toString(), if (n >= CAPTION || n == -1) safe(plain(words)) else runs(words)) } }
        return "(() => { const all = $all, page = document.documentElement; page.lang = ${JSONObject.quote(lang.replace("zh_hant", "zh-Hant"))}; page.dir = ${if (rtl) "'rtl'" else "'ltr'"}; for (const n in all) { const e = document.querySelector((n < $CAPTION ? '[data-b=\"' : '[data-c=\"') + n + '\"]'); if (e) e.innerHTML = all[n]; } })()"
    }

    /** The words under a picture are numbered from here on. */
    const val CAPTION = 100_000

    fun plain(words: JSONArray): String = (0 until words.length()).joinToString("") { words.optJSONArray(it)?.optString(0).orEmpty() }

    /** Everything of [article] that can be translated, with its number. */
    fun parts(article: JSONObject): List<Pair<Int, JSONArray>> {
        fun one(text: String) = JSONArray().put(JSONArray().put(text).put(0).put(""))
        val out = ArrayList<Pair<Int, JSONArray>>()
        article.optString("title").takeIf { it.isNotBlank() }?.let { out += -1 to one(it) }
        val blocks = article.optJSONArray("blocks") ?: return out
        for (i in 0 until blocks.length()) {
            val b = blocks.optJSONObject(i) ?: continue
            when (b.optString("k")) {
                "img" -> b.optString("c").takeIf { it.isNotBlank() }?.let { out += CAPTION + i to one(it) }
                "pre" -> {}
                else -> b.optJSONArray("r")?.takeIf { plain(it).isNotBlank() }?.let { out += i to it }
            }
        }
        return out
    }

    /** The same article with these blocks instead of its own. */
    fun with(article: JSONObject, blocks: List<Pair<Int, JSONArray>>) {
        val all = article.optJSONArray("blocks")
        blocks.forEach { (n, words) ->
            when {
                n == -1 -> article.put("title", plain(words))
                n >= CAPTION -> all?.optJSONObject(n - CAPTION)?.put("c", plain(words))
                else -> all?.optJSONObject(n)?.put("r", words)
            }
        }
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

    private fun see(color: Int, a: Double) = "rgba(${color shr 16 and 255},${color shr 8 and 255},${color and 255},${"%.3f".format(Locale.ROOT, a)})"

    /** A picture's address inside of CSS, where it can't end the text it stands in. */
    private fun cssUrl(url: String) = "url(\"" + url.replace(Regex("[\"'\\\\()<>\\s]")) { m -> "%" + "%02X".format(m.value[0].code) } + "\")"

    /** What the feed's style means for one long text. The colors were already made to read well on all of it. */
    private fun shaped(style: Style): String {
        val c = style.look
        fun hex(color: Int) = Tones.hex(color)
        val usual = when (style.shape) { Shape.BUBBLES -> 28; Shape.GLASS -> 22; else -> 16 }
        val r = if (style.corners < 0) usual else style.corners
        val sheet = "body{padding:${10 + style.top}px 8px ${style.low + 18}px}.sheet{position:relative;isolation:isolate;overflow:hidden;border-radius:${r}px;padding:22px 16px 10px;margin:0 0 10px}figure{margin-inline:-16px}figcaption{padding-inline:16px}"
        return when (style.shape) {
            Shape.CARDS -> "$sheet.sheet{background:${hex(c.card)}}.sheet pre,.sheet .box,.sheet img{background:${hex(c.page)}}"
            Shape.OUTLINED -> "$sheet.sheet{border:1px solid ${hex(c.line)}}"
            Shape.BUBBLES -> sheet + (0..2).joinToString("") { ".t$it{background:${hex(c.extra.getOrElse(it) { c.card })}}" } +
                "figure{margin-inline:-8px}figure img{border-radius:${if (style.corners < 0) 20 else style.corners}px}figcaption{padding-inline:8px}.sheet h2:first-child{margin-top:0}"
            Shape.GLASS -> {
                fun light(at: String, i: Int, part: Double) = c.extra.getOrElse(i) { c.accent }.let { "radial-gradient(circle 78vw at $at,${see(it, c.clear.glow * part)},${see(it, 0.0)} 100%)" }
                val white = 0xFFFFFF
                sheet + "html{background:${hex(c.page)}}html body{background:transparent}" +
                    "html::before{content:'';position:fixed;z-index:-1;inset:0 0 -14vh;pointer-events:none;background:${light("12% 34%", 0, 1.0)},${light("96% 60%", 1, 1.0)},${light("28% 96%", 2, 0.8)},${light("78% -4%", 2, 0.9)}}" +
                    ".sheet{background:${see(white, Shape.pane(c.dark))};box-shadow:inset 0 0 0 1px ${see(if (c.dark) white else 0, if (c.dark) 0.12 else 0.08)},inset 0 1px 0 ${see(white, if (c.dark) 0.16 else 0.7)}}" +
                    ".glow{position:absolute;z-index:-1;left:-24px;right:-24px;top:-24px;height:340px;background:center/cover no-repeat;opacity:${"%.3f".format(Locale.ROOT, c.clear.shine)};" +
                    "filter:blur(24px) ${if (c.dark) "saturate(1.7) brightness(.7)" else "saturate(1.5) contrast(.6) brightness(1.25)"};-webkit-mask-image:linear-gradient(#000 55%,transparent);mask-image:linear-gradient(#000 55%,transparent)}" +
                    ".sheet pre,.box{background:${see(white, Shape.pane(c.dark))}}"
            }
            Shape.BIG -> "h1{font-size:1.7em;line-height:1.2}.poster{display:grid;grid-template-columns:minmax(0,1fr);margin:-${20 + style.top}px -20px 16px;background:#111}.poster>*{grid-area:1/1;min-width:0}.poster img{display:block;width:100%;height:100%;min-height:92vw;max-height:130vh;object-fit:cover}" +
                ".poster h1{align-self:end;margin:0;padding:72px 20px 18px;color:#fff;background:linear-gradient(rgba(0,0,0,0),rgba(0,0,0,.76) 64px);pointer-events:none;position:relative}figure{margin-block:1.6em}"
            Shape.TIGHT -> "body{font-size:16px;line-height:1.5;padding:${12 + style.top}px 16px ${style.low + 12}px}h1{font-size:1.35em;margin-bottom:.25em}h2{margin:1em 0 .25em}p{margin-bottom:.6em}.by{margin-bottom:.8em}figure{margin:.8em -16px}figcaption{padding-inline:16px;padding-top:5px}li{margin-bottom:.2em}"
            Shape.LINES -> "h2,.by,blockquote{position:relative}.by{padding-bottom:1.1em;border-bottom:1px solid ${hex(c.line)}}h2{border-top:1px solid ${hex(c.line)};padding-top:1.1em}figure{border-block:1px solid ${hex(c.line)}}figcaption{padding-bottom:10px}"
            else -> ""
        }
    }

    /** The article rises in, and pictures and headings come along with the finger. All of it is CSS, so the page still needs no scripts. */
    private fun moving(style: Style): String {
        if (!style.animate) return ""
        val rise = "@keyframes rise{from{opacity:0;transform:translateY(28px)}}.in{animation:rise .42s cubic-bezier(.2,.9,.25,1.1) both}.in+.in{animation-delay:.06s}"
        val along = "@supports (animation-timeline:view()){@keyframes come{from{opacity:.25;transform:translateY(26px) scale(.96)}}@keyframes near{from{opacity:.2;transform:translateY(18px)}}" +
            "figure img{animation:come linear both;animation-timeline:view();animation-range:entry 0% entry 70%}main h2,blockquote,pre{animation:near linear both;animation-timeline:view();animation-range:entry 0% entry 140%}" +
            (if (style.shape == Shape.GLASS) "@keyframes drift{to{transform:translateY(-14vh)}}html::before{animation:drift linear both;animation-timeline:scroll(root)}" else "") + "}"
        return "$rise$along.wait i{animation:wait 1.3s ease-in-out infinite}@keyframes wait{50%{opacity:.45}}"
    }

    private fun page(style: Style, lang: String, rtl: Boolean, body: String): String {
        val c = style.look
        fun hex(color: Int) = Tones.hex(color)
        val round = if (style.corners < 0) 12 else style.corners
        val tone = when (style.tone) { "grey" -> "img{filter:grayscale(1)}"; "soft" -> "img{filter:brightness(.78)}"; else -> "" }
        return "<!doctype html><html${if (lang.isEmpty()) "" else " lang=\"${safe(lang)}\""}${if (rtl) " dir=\"rtl\"" else ""}><head><meta charset=\"utf-8\">" +
            "<meta http-equiv=\"Content-Security-Policy\" content=\"$RULES\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<meta name=\"referrer\" content=\"no-referrer\"><meta name=\"color-scheme\" content=\"${if (c.dark) "dark" else "light"}\"><style>" +
            "html,body{margin:0;background:${hex(c.page)}}body{color:${hex(c.ink)};font:18px/1.65 ${style.font.ifEmpty { "Roboto,system-ui,sans-serif" }};padding:${20 + style.top}px 20px ${style.low + 24}px;overflow-wrap:break-word;-webkit-text-size-adjust:none}" +
            "h1{font-size:1.5em;line-height:1.25;margin:0 0 .4em}h2{font-size:1.15em;line-height:1.35;margin:1.5em 0 .4em}p{margin:0 0 1em}a{color:${hex(c.accent)}}" +
            ".by{color:${hex(c.soft)};font-size:.8em;line-height:1.5;margin:0 0 1.4em}figure{margin:1.3em -20px;overflow:hidden}figure img{display:block;width:100%;height:auto;min-height:40px;background:${hex(c.card)}}.pic{display:block;-webkit-tap-highlight-color:transparent}" +
            "figcaption{color:${hex(c.soft)};font-size:.78em;line-height:1.45;padding:8px 20px 0}blockquote{margin:0 0 1em;padding-inline-start:16px;border-inline-start:3px solid ${hex(c.accent)}}" +
            "ul{margin:0 0 1em;padding-inline-start:1.2em}li{margin:0 0 .4em}pre{white-space:pre-wrap;background:${hex(c.card)};padding:12px 14px;border-radius:${round}px;font:.85em/1.5 monospace}code{font-family:monospace}" +
            ".box{background:${hex(c.card)};border-radius:${round}px;padding:16px 18px}.wait{color:${hex(c.soft)};font-size:.8em}.wait i{display:block;height:.95em;margin:0 0 .8em;border-radius:7px;background:${hex(Tones.mix(c.page, c.ink, 0.11))}}.wait i:nth-child(3n){width:62%}" +
            "${shaped(style)}$tone${style.edge}${moving(style)}${reading(style)}${picking(style)}${leaving(style)}${offering(style)}</style></head><body>${if (style.edge.isEmpty()) "" else "<div class=\"edge\"></div>"}$body</body></html>"
    }

    /** The part that is read aloud, and the word in it. An older web view only lights up the whole paragraph. */
    private fun reading(style: Style): String {
        if (!style.follows) return ""
        val c = style.look
        val under = Tones.hex(Tones.mix(c.page, c.accent, if (c.dark) 0.34 else 0.24))
        return "::highlight(reading){background-color:$under;color:${Tones.hex(c.ink)}}::highlight(word){background-color:${Tones.hex(c.accent)};color:${Tones.hex(c.onAccent)}}.reading{background:$under;color:${Tones.hex(c.ink)};border-radius:6px;box-shadow:0 0 0 5px $under}"
    }

    private fun picking(style: Style): String {
        val color = style.marked ?: return ""
        val c = style.look
        val mark = "background-color:${Tones.hex(color)};color:${Tones.hex(c.ink)}"
        val pick = "background-color:${Tones.hex(c.accent)};color:${Tones.hex(c.onAccent)}"
        return "::highlight(mark){$mark}::highlight(pick){$pick}.marked{$mark}.picked{$pick}"
    }

    private fun offering(style: Style): String {
        if (!style.offers) return ""
        val c = style.look
        val round = if (style.corners < 0) 999 else style.corners
        return "#tr{color:${Tones.hex(c.soft)};font-size:.8em;line-height:1.5;margin:-.5em 0 1.5em}#tr:empty{display:none}#tr span{display:block;margin:0 0 .7em}" +
            ".tr{display:inline-block;padding:9px 16px;margin:0 8px 6px 0;border:1px solid ${Tones.hex(c.soft)};border-radius:${round}px;color:${Tones.hex(c.accent)};font-weight:600;text-decoration:none;-webkit-tap-highlight-color:transparent}.tr:active{opacity:.6}"
    }

    private fun leaving(style: Style) = if (!style.leaves) "" else ".edge{${if (style.animate) "transition:transform .2s ease-out;" else ""}will-change:transform}.bare .edge{transform:translateY(-110%)}"

    /** Whole minutes at an easy pace, and at least one: 220 words, or 500 signs where words have no spaces between them. */
    fun minutes(from: JSONObject): Int {
        val blocks = from.optJSONArray("blocks") ?: return 1
        var words = 0
        var signs = 0
        for (i in 0 until blocks.length()) {
            val runs = blocks.optJSONObject(i)?.takeIf { it.optString("k") != "img" }?.optJSONArray("r") ?: continue
            var inside = false
            for (j in 0 until runs.length()) runs.optJSONArray(j)?.optString(0).orEmpty().forEach { c ->
                if (c in '\u3040'..'\u30ff' || c in '\u3400'..'\u9fff' || c in '\uac00'..'\ud7af') { signs++; inside = false }
                else if (c.isLetterOrDigit()) { if (!inside) words++; inside = true }
                else if (c != '\'' && c != '\u2019' && c != '-') inside = false
            }
        }
        return Math.round(words / 220.0 + signs / 500.0).toInt().coerceAtLeast(1)
    }

    /** The addresses of the pictures that [article] shows, in its order. */
    fun pictures(from: JSONObject): List<Pair<String, String>> {
        val blocks = from.optJSONArray("blocks") ?: return emptyList()
        return (0 until blocks.length()).mapNotNull { blocks.optJSONObject(it) }.filter { it.optString("k") == "img" }
            .mapNotNull { b -> web(b.optString("u"))?.takeIf { it.startsWith("https:") }?.let { it to b.optString("c").ifEmpty { b.optString("a") } } }
    }

    /** The number in the link around a picture, or null for any other link. */
    fun pictureOf(host: String?, path: String?): Int? = if (host == MyFeed.HOST) path?.removePrefix("/picture/")?.toIntOrNull() else null

    fun article(from: JSONObject, style: Style): String {
        val host = runCatching { URL(from.optString("url")).host.removePrefix("www.") }.getOrDefault("")
        val day = from.optLong("when").takeIf { it > 0 }?.let { DateFormat.getDateInstance(DateFormat.LONG).format(Date(it)) }
        val by = listOfNotNull(from.optString("site").ifEmpty { host }.ifEmpty { null }, from.optString("by").ifEmpty { null }, day, style.time?.invoke(minutes(from))).joinToString(" · ")
        val blocks = from.optJSONArray("blocks") ?: JSONArray()
        fun no(i: Int) = if (style.follows || style.marked != null || style.offers) " data-b=\"$i\"" else ""
        val title = "<h1${no(-1)}>${safe(from.optString("title"))}</h1>"
        val under = "<p class=\"by\">${safe(by)}</p>" + if (style.offers) "<div id=\"tr\" aria-live=\"polite\">${style.offer}</div>" else ""
        var pictures = 0
        val early = Math.ceil(style.place * blocks.length()).toInt() + if (style.place > 0) 2 else 0

        fun image(b: JSONObject, i: Int): String? {
            val at = web(b.optString("u"))?.takeIf { it.startsWith("https:") } ?: return null
            val n = pictures++
            if (!style.pictures) return null
            val room = if (b.optInt("w") > 0 && b.optInt("h") > 0) " width=\"${b.optInt("w")}\" height=\"${b.optInt("h")}\"" else ""
            val img = "<img${if (i < early) "" else " loading=\"lazy\""}$room alt=\"${safe(b.optString("a"))}\" src=\"${safe(at)}\">"
            return if (style.opens) "<a class=\"pic\" href=\"https://${MyFeed.HOST}/picture/$n\">$img</a>" else img
        }

        val out = StringBuilder()
        val first = blocks.optJSONObject(0)?.takeIf { it.optString("k") == "img" }
        var from1 = 0
        val poster = if (style.shape == Shape.BIG && style.pictures && first != null) image(first, 0) else null
        if (poster != null) {
            from1 = 1
            out.append("<header class=\"poster in\">").append(poster).append(title).append("</header>").append(under)
            first!!.optString("c").takeIf { it.isNotEmpty() }?.let { out.append("<p class=\"by\"${if (style.offers) " data-c=\"$CAPTION\"" else ""}>").append(safe(it)).append("</p>") }
        }
        val sheets = style.shape in setOf(Shape.CARDS, Shape.OUTLINED, Shape.BUBBLES, Shape.GLASS)
        out.append(if (sheets) "<main><section class=\"sheet t0 in\">" else "<main class=\"in\">")
        if (style.shape == Shape.GLASS && style.pictures) first?.let { web(it.optString("u")) }?.takeIf { it.startsWith("https:") }?.let { out.append("<div class=\"glow\" style=\"background-image:").append(safe(cssUrl(it))).append("\"></div>") }
        if (poster == null) out.append(title).append(under)
        var list = false
        var tint = 0
        var room = 0 // how much text the bubble has so far
        for (i in from1 until blocks.length()) {
            val b = blocks.optJSONObject(i) ?: continue
            val kind = b.optString("k")
            if (list != (kind == "li")) { out.append(if (list) "</ul>" else "<ul>"); list = !list }
            if (style.shape == Shape.BUBBLES && !list && room > 0 && (kind == "h" || kind == "p" && room > 1100)) {
                tint = (tint + 1) % 3
                room = 0
                out.append("</section><section class=\"sheet t$tint in\">")
            }
            val words = b.optJSONArray("r")
            for (j in 0 until (words?.length() ?: 0)) room += words?.optJSONArray(j)?.optString(0)?.length ?: 0
            when (kind) {
                "img" -> image(b, i)?.let {
                    out.append("<figure>").append(it)
                    if (b.optString("c").isNotEmpty()) out.append("<figcaption${if (style.offers) " data-c=\"${CAPTION + i}\"" else ""}>").append(safe(b.optString("c"))).append("</figcaption>")
                    out.append("</figure>")
                }
                "h" -> out.append("<h2${no(i)}>").append(runs(words)).append("</h2>")
                "q" -> out.append("<blockquote${no(i)}>").append(runs(words)).append("</blockquote>")
                "pre" -> out.append("<pre>").append(runs(words)).append("</pre>")
                "li" -> out.append("<li${no(i)}>").append(runs(words)).append("</li>")
                else -> out.append("<p${no(i)}>").append(runs(words)).append("</p>")
            }
        }
        if (list) out.append("</ul>")
        out.append(if (sheets) "</section></main>" else "</main>")
        return page(style, from.optString("lang"), from.optBoolean("rtl"), out.toString())
    }

    /** Every marked line, one card for each article. The links have a meaning only to the app: see [ReaderPanel]. */
    fun marks(all: List<Highlights.Mark>, title: String, none: String, words: Map<String, String>, style: Style): String {
        val c = style.look
        fun link(what: String, id: String) = "<a class=\"do\" href=\"https://${MyFeed.HOST}/mark/$what/${safe(id)}\">${safe(words.getValue(what))}</a>"
        val css = "<style>.of{color:${Tones.hex(c.soft)};font-size:.8em;line-height:1.45;margin:1.9em 0 .7em}.of b{display:block;color:${Tones.hex(c.ink)};font-size:1.25em}" +
            ".line{background:${Tones.hex(c.card)};border-radius:${if (style.corners < 0) 14 else style.corners}px;padding:14px 16px 4px;margin:0 0 10px}.line .go{display:block;color:inherit;text-decoration:none;border-inline-start:4px solid ${Tones.hex(style.marked ?: c.accent)};padding-inline-start:12px;white-space:pre-line}" +
            ".do{display:inline-block;padding:11px 18px 11px 0;font-size:.8em;font-weight:600;text-decoration:none}.top .do{padding-block:4px 0}</style>"
        val out = StringBuilder(css).append("<main class=\"in\"><h1>").append(safe(title)).append("</h1>")
        if (all.isEmpty()) out.append("<p class=\"box\">").append(safe(none)).append("</p>") else out.append("<div class=\"top\">").append(link("send", "all")).append(link("file", "all")).append("</div>")
        all.groupBy { Highlights.key(it.url) }.values.forEach { same ->
            val one = same.first()
            val host = runCatching { URL(one.url).host.removePrefix("www.") }.getOrDefault("")
            val day = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(same.maxOf { it.at }))
            out.append("<div class=\"of\"><b>").append(safe(one.title)).append("</b>").append(safe("${one.source.ifEmpty { host }} · $day")).append("</div>")
            // In the order of the article
            same.sortedWith(compareBy({ it.parts[0].block }, { it.parts[0].from })).forEach { m ->
                out.append("<div class=\"line\" id=\"m-${safe(m.id)}\"><a class=\"go\" href=\"https://${MyFeed.HOST}/mark/open/${safe(m.id)}\">").append(safe(m.words)).append("</a>")
                    .append(link("share", m.id)).append(link("copy", m.id)).append(link("remove", m.id)).append("</div>")
            }
        }
        return page(style, "", false, out.append("</main>").toString())
    }

    /** What a link on that page asks for: "open" and which one. Null for any other link. */
    fun markOf(host: String?, path: String?): Pair<String, String>? =
        if (host == MyFeed.HOST) path?.removePrefix("/mark/")?.takeIf { it != path }?.split('/')?.takeIf { it.size == 2 }?.let { it[0] to it[1] } else null

    /** Why there is no article. */
    fun note(title: String, words: String, style: Style): String =
        page(style, "", false, titled(title, style, "<p class=\"box\">${safe(words)}</p>"))

    /** While it loads: the shape of a text that isn't there yet. */
    fun waiting(title: String, words: String, style: Style): String =
        page(style, "", false, titled(title, style, "<div class=\"wait\"><p>${safe(words)}</p>${"<i></i>".repeat(8)}</div>"))

    private fun titled(title: String, style: Style, rest: String): String {
        val all = (if (title.isEmpty()) "" else "<h1>${safe(title)}</h1>") + rest
        return if (style.shape in setOf(Shape.CARDS, Shape.OUTLINED, Shape.BUBBLES, Shape.GLASS)) "<main><section class=\"sheet t0\">$all</section></main>" else "<main>$all</main>"
    }
}

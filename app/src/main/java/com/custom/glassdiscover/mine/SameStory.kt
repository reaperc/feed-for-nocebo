package com.custom.glassdiscover.mine

import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.ln

/**
 * Finds reports of the same news from different sites, by their headlines alone and on the phone alone. Two different
 * stories in one card would hide one of them, so whatever is in doubt stays apart.
 */
object SameStory {
    class Item(val title: String, val source: String, val time: Long, val dated: Boolean = true)

    /** What a headline comes down to. [words] are in order, [set] has each once. */
    private class Told(val item: Item, val whole: String, val words: List<String>, val turns: Set<String>, val asks: Boolean, val judges: Boolean, val leaks: Boolean, val kinds: Set<String>) {
        val set = words.toHashSet()
        var weight: Map<String, Double> = emptyMap()
    }

    /** Gives stories that belong together the same "k". The others get none. */
    fun mark(stories: List<JSONObject>) {
        val at = stories.indices.filter { canStack(stories[it]) }
        val found = groups(at.map { stories[it].let { s -> Item(s.optString("t"), s.optString("s"), s.optLong("d"), s.optBoolean("dated", true)) } })
        at.forEachIndexed { i, n -> if (found[i] >= 0) stories[n].put("k", found[i]) }
    }

    /** Only stories to read. A video, an episode, or a post is its maker's own, and a comic is no news. */
    private fun canStack(s: JSONObject) = !s.has("a") && !s.has("p") && !s.optBoolean("w") && !YouTube.isVideo(s.optString("u"))

    // The page asks again and again for the same stories
    private var lastKey = 0L
    private var last = IntArray(0)

    /** For each story the number of its group, or -1. */
    @Synchronized
    fun groups(items: List<Item>): IntArray {
        val key = items.fold(items.size.toLong()) { k, i -> ((k * 31 + i.title.hashCode()) * 31 + i.source.hashCode()) * 31 + i.time }
        if (key != lastKey || last.size != items.size) { last = find(items); lastKey = key }
        return last
    }

    private fun find(items: List<Item>): IntArray {
        val all = items.map(::read)
        val often = HashMap<String, Int>()
        all.forEach { t -> t.set.forEach { often.merge(it, 1, Int::plus) } }
        // What few headlines say tells more than what many say
        all.forEach { t -> t.weight = t.set.associateWith { (ln((all.size + 20.0) / often.getValue(it)) / 5).coerceIn(0.05, 1.0) } }

        val out = IntArray(items.size) { -1 }
        val groups = ArrayList<MutableList<Int>>()
        val with = HashMap<String, MutableList<Int>>() // the groups that have a word
        for (i in all.indices.sortedBy { items[it].time }) {
            val near = all[i].set.flatMap { with[it].orEmpty() }.groupingBy { it }.eachCount().filter { it.value >= 2 }.keys
            val best = near.map { g -> g to fit(all, i, groups[g]) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
            val g = best ?: groups.size.also { groups.add(ArrayList()) }
            groups[g].add(i)
            all[i].set.forEach { w -> with.getOrPut(w) { ArrayList() }.let { if (g !in it) it.add(g) } }
        }
        groups.filter { it.size > 1 }.forEachIndexed { n, g -> g.forEach { out[it] = n } }
        return out
    }

    /** How well a story goes with a whole group, or 0. It has to match at least half of it and contradict none. */
    private fun fit(all: List<Told>, i: Int, group: List<Int>): Double {
        val each = group.map { same(all[i], all[it]) }
        if (each.any { it < 0 }) return 0.0
        val yes = each.count { it > 0 }
        return if (yes * 2 >= group.size) each.sum() / group.size else 0.0
    }

    /** Above 0 when two headlines tell the same news, 0 when that isn't sure, and below 0 when they can't. */
    private fun same(a: Told, b: Told): Double {
        // Nothing goes twice from one site: what it wrote again is something new
        if (a.item.source.equals(b.item.source, ignoreCase = true)) return NO
        if (kotlin.math.abs(a.item.time - b.item.time) > WINDOW_MS) return NO
        if (a.whole == b.whole && a.whole.count { it == ' ' } >= 4 && a.words.size >= 3) return 1.0
        if (!a.item.dated || !b.item.dated) return 0.0
        // Two reviews, or two answers to a question, are two things to read
        if (a.asks || b.asks || a.judges || b.judges) return NO
        if (a.kinds != b.kinds) return NO
        if (a.turns != b.turns && (a.turns intersect b.turns).isEmpty() && (a.turns.isNotEmpty() && b.turns.isNotEmpty() || (a.turns + b.turns).any { it in STRONG })) return NO

        val shared = a.set.count { it in b.set }
        if (shared < 2 || 2.0 * (shared + 2) / (a.set.size + b.set.size) < 0.25) return 0.0
        val one = joined(a, b)
        val two = joined(b, a)
        val both = one intersect two
        val onlyA = one - two
        val onlyB = two - one
        val numbersA = onlyA.filter { w -> w.any(Char::isDigit) }
        val numbersB = onlyB.filter { w -> w.any(Char::isDigit) }
        if (numbersA.isNotEmpty() && numbersB.isNotEmpty()) return NO
        if (both.size < 3) return 0.0
        fun weigh(words: Set<String>) = words.sumOf { a.weight[it] ?: b.weight[it] ?: 1.0 }
        val alike = 2 * weigh(both) / (weigh(one) + weigh(two))
        val enough = if (a.leaks || b.leaks) LEAK else if (both.size == 3) SHORT else USUAL
        if (alike < enough) return 0.0
        if (onlyA.isNotEmpty() && onlyB.isNotEmpty() && pattern(a, onlyA) == pattern(b, onlyB) && !sameStart(a, b)) return NO
        return alike
    }

    /** The words of [a], with two of them as one where [b] writes them so: full screen, fullscreen. */
    private fun joined(a: Told, b: Told): Set<String> {
        val out = a.set.toHashSet()
        for (i in 0 until a.words.size - 1) {
            val both = a.words[i] + a.words[i + 1]
            if (both in b.set && both !in a.set) { out.remove(a.words[i]); out.remove(a.words[i + 1]); out.add(both) }
        }
        return out
    }

    /** One sentence with another name in it is other news: "Bank of X holds rates", "Bank of Y holds rates". */
    private fun pattern(t: Told, own: Set<String>): List<String> {
        val out = ArrayList<String>()
        t.words.forEach { val w = if (it in own) "_" else it; if (w != "_" || out.lastOrNull() != "_") out.add(w) }
        return out
    }

    /** Word for word the same beginning, which says enough by itself. Only how it goes on differs. */
    private fun sameStart(a: Told, b: Told): Boolean {
        val same = a.words.zip(b.words).takeWhile { (x, y) -> x == y }.map { it.first }
        return same.size >= 4 && same.any { w -> w.any(Char::isDigit) }
    }

    // ---- reading a headline ------------------------------------------------------------------

    private fun read(item: Item): Told {
        val raw = rawWords(item.title)
        val turns = HashSet<String>()
        val words = ArrayList<String>()
        raw.forEachIndexed { i, w ->
            val turn = TURNS[w] ?: if (w == "off" && i > 0 && raw[i - 1] in CALLS) "=off" else null
            if (turn != null) turns.add(turn)
            if (w !in EMPTY) words.add(turn ?: stem(w))
        }
        return Told(
            item, raw.joinToString(" "), words, turns, raw.firstOrNull() in ASKS || item.title.trim().endsWith("?"), raw.any { it in JUDGES },
            raw.any { it in LEAKS }, raw.filterTo(HashSet()) { it in KINDS }
        )
    }

    private fun rawWords(title: String): List<String> {
        var t = Normalizer.normalize(title, Normalizer.Form.NFKD).replace(MARKS, "").lowercase()
        t = t.replace(OWNER, "").replace(QUOTES, "").replace(THOUSANDS, "$1$2").replace(MILLIONS, "$1m").replace(QUAKE, "$1")
        return WORD.findAll(t).map { it.value }.toList()
    }

    private fun stem(word: String): String {
        if (word.length < 4 || word.any(Char::isDigit) || word.any { it > '\u024F' }) return word
        var w = word
        if (w.endsWith("ies") && w.length > 4) w = w.dropLast(3) + "y"
        else if (w.endsWith("sses") || w.endsWith("shes") || w.endsWith("ches") || w.endsWith("xes") || w.endsWith("zes")) w = w.dropLast(2)
        else if (w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us")) w = w.dropLast(1)
        if (w.endsWith("ing") && w.length > 5) w = w.dropLast(3) else if (w.endsWith("ed") && w.length > 4) w = w.dropLast(2)
        if (w.length > 3 && w[w.length - 1] == w[w.length - 2] && w.last() !in "lsez") w = w.dropLast(1)
        return if (w.endsWith("e") && w.length > 4) w.dropLast(1) else w
    }

    private const val NO = -1.0
    private const val WINDOW_MS = 40 * 3_600_000L
    private const val USUAL = 0.55
    private const val SHORT = 0.7
    /** There are many leaks about one phone, and they sound alike. */
    private const val LEAK = 0.75

    private val MARKS = Regex("\\p{M}+")
    private val OWNER = Regex("['\u2019\u2018]s\\b")
    private val QUOTES = Regex("['\u2019\u2018]")
    private val THOUSANDS = Regex("(\\d),(\\d{3})")
    private val MILLIONS = Regex("(\\d+(?:\\.\\d+)?)\\s?(?:million|mln|m)\\b")
    private val QUAKE = Regex("\\bm\\s?(\\d\\.\\d)")
    private val WORD = Regex("\\d+(?:\\.\\d+)+|[\\p{L}\\p{N}]+")

    private fun words(text: String) = text.trim().split(Regex("\\s+")).toHashSet()

    /** They say nothing about which news it is. */
    private val EMPTY = words(
        """a an the and or but nor so yet of to in on at by for from with without into onto over under up down off out about after before during as than then that this these those there here
        it its is are was were be been being am do does did done has have had having will would could should may might must can cant wont not no yes i you he she we they me my your our their his her him them us
        who whom which what when where why how whos whats heres theres just now new newest latest last next more most very too also still even ever already again another other some any all every each both few many much only own same such one
        get gets getting got give gives gave go goes going gone went come comes coming came make makes making made take takes taking took say says said see sees seen look looks looking set sets let lets want wants use uses using used need needs
        like via per vs amid ahead near way back time today year years week month day days finally officially official reportedly according report reports reported reveal reveals revealed confirm confirms confirmed announce announces announced
        unveil unveils unveiled launch launches launched release releases released introduce introduces introduced show shows showing roll rolls rolling rolled add adds adding added bring brings bringing brought exclusive breaking live
        update updates updated video photo photos news story big biggest huge major good better great something anything everything thing things people user users
        der die das den dem ein eine und oder fur mit von im ist auf zu le la les un une des et du en est pour dans sur el los las y con por para que del al il lo gli di e per che non o os as da na em het een van op te zijn"""
    )

    /** What happens to a thing. Two headlines that disagree here don't tell the same. */
    private val TURNS: Map<String, String> = listOf(
        "later" to "delay delays delayed delaying postpone postpones postponed scrub scrubs scrubbed",
        "off" to "cancel cancels canceled cancelled scrap scraps scrapped axe axes axed",
        "stop" to "halt halts halted end ends ended ending drop drops dropped dropping",
        "up" to "raise raises raised raising hike hikes hiked rise rises rising rose increase increases increased jump jumps jumped surge surges surged lift lifts lifted",
        "down" to "cut cuts cutting fall falls falling fell lower lowers lowered slash slashes slashed plunge plunges plunged",
        "hold" to "hold holds held keep keeps kept",
        "yes" to "approve approves approved pass passes passed",
        "no" to "reject rejects rejected deny denies denied block blocks blocked refuse refuses refused veto vetoes vetoed",
        "win" to "win wins won beat beats defeat defeats defeated",
        "lose" to "lose loses lost",
        "death" to "die dies died dead death"
    ).flatMap { (turn, all) -> all.split(' ').map { it to "=$turn" } }.toMap()
    private val STRONG = setOf("=later", "=off", "=no", "=death")
    private val CALLS = setOf("call", "calls", "called", "calling")

    /** The start of an answer, a guide or a list. */
    private val ASKS = words("how what where when why who which is are should can do does will everything best")
    private val JUDGES = words("review opinion quiz podcast interview explained guide deals hands")
    private val LEAKS = words("leak leaks leaked rumor rumors rumored rumour rumours tipped")
    /** The bigger and the smaller phone of one name, and a film's trailer or the film, are different things. */
    private val KINDS = words("pro max plus ultra mini lite fe trailer teaser poster beta")
}

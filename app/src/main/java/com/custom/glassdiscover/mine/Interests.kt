package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Learn my interests. While it's on, the names in Discover's headlines and in the stories that the person opens are
 * counted, on the phone alone. A name that comes back over several days becomes a topic on My feed, which looks it up
 * at Bing News like any other topic. One that nobody wrote about or opened for two weeks leaves again. What the person
 * added stays, and so does what they kept.
 */
class Interests(context: Context) {
    private val app = context.applicationContext ?: context
    private val file = File(app.filesDir, "interests.json")

    /** One name: the days on which it was in a headline, how many headlines, and how often a story with it was opened. */
    private class Seen(var name: String, val days: ArrayList<Long>, var heads: Int, var opens: Int, val openDays: ArrayList<Long>, var sure: Boolean) {
        val last get() = maxOf(days.lastOrNull() ?: 0, openDays.lastOrNull() ?: 0)
        /** What is opened says more than what is only shown. */
        fun points(now: Long) = days.count { now - it < RECENT } * 2 + minOf(heads, 12) + openDays.count { now - it < RECENT } * 4 + minOf(opens, 6) * 2
        fun isTopic(words: Int): Boolean {
            val on = (days + openDays).distinct().size
            // A single word that was only ever seen among other capitals may be any word at all
            if (!sure && (words < 2 || days.size < 4)) return false
            return on >= 3 && heads + opens >= 4 || on >= 2 && openDays.size >= 2 && opens >= 3
        }
    }

    private class State(val names: LinkedHashMap<String, Seen>, val told: LinkedHashMap<Int, Long>, var turned: Long)

    // ---- counting ----------------------------------------------------------------------------

    /** Headlines that Discover showed. The same one counts once, however often the feed is opened. */
    fun shown(titles: List<String>) = count(titles, opened = false)

    /** A story that the person opened. */
    fun opened(title: String) = count(listOf(title), opened = true)

    private fun count(titles: List<String>, opened: Boolean) {
        if (!isOn(app)) return
        synchronized(LOCK) {
            val all = read()
            val now = today()
            var changed = false
            val sources = Sources.list(app).mapTo(HashSet()) { it.name.lowercase() }
            titles.take(120).forEach { raw ->
                val title = raw.trim().take(300)
                val number = (title.lowercase() + if (opened) "!" else "").hashCode()
                if (title.length < 8 || all.told.put(number, now) != null) return@forEach
                changed = true
                Keywords.of(title).forEach { k ->
                    val key = k.name.lowercase()
                    if (key in sources) return@forEach
                    val seen = all.names.remove(key) ?: Seen(k.name, ArrayList(), 0, 0, ArrayList(), false)
                    all.names[key] = seen // the newest at the end
                    if (k.sure && !seen.sure) { seen.sure = true; seen.name = k.name }
                    if (opened) { seen.opens++; if (seen.openDays.lastOrNull() != now) seen.openDays.add(now) }
                    else { seen.heads++; if (seen.days.lastOrNull() != now) seen.days.add(now) }
                }
            }
            if (changed) write(all)
        }
    }

    // ---- what becomes a topic ----------------------------------------------------------------

    /** Names worth a topic, the best first. One of "Galaxy S27" and "Samsung Galaxy S27" is enough. */
    fun ideas(): List<String> = synchronized(LOCK) {
        val now = today()
        val no = removed(app).mapTo(HashSet()) { it.lowercase() }
        val good = read().names.filter { (key, s) -> now - s.last <= GONE_AFTER && s.isTopic(key.split(' ').size) && key !in no }
            .entries.sortedByDescending { it.value.points(now) }
        val out = ArrayList<Pair<String, Seen>>()
        good.forEach { (key, s) ->
            val near = out.indexOfFirst { within(it.first, key) || within(key, it.first) }
            when {
                near < 0 -> out += key to s
                // The longer name says more, unless hardly anyone writes it
                key.length > out[near].first.length && s.points(now) * 10 >= out[near].second.points(now) * 6 -> out[near] = key to s
            }
        }
        out.map { it.second.name }
    }

    /** Whether all words of [small] stand together in [big]. */
    private fun within(small: String, big: String) = " $big ".contains(" $small ")

    /**
     * Once in a while: puts new topics on My feed, and takes off the learned ones that have gone quiet. It asks Bing
     * News, so not on the screen's own thread. True when the list of sites is another one now.
     */
    fun turn(sites: MySites, force: Boolean = false): Boolean {
        if (!isOn(app)) return false
        val now = Now.ms()
        val ideas = synchronized(LOCK) {
            val all = read()
            if (!force && now - all.turned in 0 until TURN_MS) return false
            write(all.also { it.turned = now })
            ideas()
        }
        var changed = false
        val day = today()
        val names = synchronized(LOCK) { read().names }
        // Out: not in a headline and not opened for two weeks. A topic that came from another phone starts to count here
        sites.list().filter { it.auto }.forEach { site ->
            val topic = Topics.of(site.feed)?.lowercase() ?: return@forEach
            val last = names.filterKeys { within(topic, it) || it == topic }.values.maxOfOrNull { it.last } ?: 0L
            val since = maxOf(last, site.since)
            if (day - since > GONE_AFTER) { sites.remove(site.id); changed = true; note("$topic left", quiet = true) }
        }
        val mine = sites.list().mapNotNull { Topics.of(it.feed)?.lowercase() }
        var room = MOST - sites.list().count { it.auto }
        var asked = 0
        for (idea in ideas) {
            if (room <= 0 || asked >= AT_ONCE) break
            val key = idea.lowercase()
            if (mine.any { it == key || within(it, key) || within(key, it) }) continue
            asked++
            if (sites.addTopic(idea, auto = day) == MySites.Added.OK) { room--; changed = true }
        }
        note("names=${names.size} ideas=${ideas.size} asked=$asked topics=${sites.list().count { it.auto }}")
        return changed
    }

    private fun note(what: String, quiet: Boolean = false) { if (!quiet) OverlayDiagnostics.recordInterests(app, what) }

    /** Only what was counted. The topics it led to stay until the person removes them. */
    fun forget() = synchronized(LOCK) { file.delete() }

    fun holds(): Int = synchronized(LOCK) { read().names.size }

    // ---- on the phone ------------------------------------------------------------------------

    private fun longs(a: JSONArray?): ArrayList<Long> = ArrayList((0 until (a?.length() ?: 0)).map { a!!.optLong(it) })

    private fun read(): State {
        val all = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
        val names = LinkedHashMap<String, Seen>()
        val now = today()
        val saved = all.optJSONArray("names") ?: JSONArray()
        for (i in 0 until saved.length()) {
            val one = saved.optJSONObject(i) ?: continue
            val seen = Seen(one.optString("n"), longs(one.optJSONArray("d")), one.optInt("h"), one.optInt("o"), longs(one.optJSONArray("e")), one.optBoolean("s"))
            seen.days.removeAll { now - it >= KEEP }
            seen.openDays.removeAll { now - it >= KEEP }
            // A clock that was set wrong must not keep a name for ever
            if (seen.name.isNotEmpty() && seen.last > 0 && seen.last <= now + 1) names[seen.name.lowercase()] = seen
        }
        val told = LinkedHashMap<Int, Long>()
        val t = all.optJSONArray("told") ?: JSONArray()
        for (i in 0 until t.length()) t.optJSONArray(i)?.let { if (now - it.optLong(1) < KEEP) told[it.optInt(0)] = it.optLong(1) }
        return State(names, told, all.optLong("turned"))
    }

    private fun write(all: State) {
        // Names seen once, long ago, go first
        val names = all.names.values.toList().let { if (it.size <= MOST_NAMES) it else it.sortedByDescending { s -> s.last * 100 + s.points(today()) }.take(MOST_NAMES) }
        val told = all.told.entries.toList().takeLast(MOST_TOLD)
        val out = JSONObject().put("turned", all.turned).put("told", JSONArray(told.map { JSONArray().put(it.key).put(it.value) }))
            .put("names", JSONArray(names.map { JSONObject().put("n", it.name).put("d", JSONArray(it.days as List<*>)).put("h", it.heads).put("o", it.opens).put("e", JSONArray(it.openDays as List<*>)).put("s", it.sure) }))
        val part = File(file.path + ".new")
        part.writeText(out.toString())
        part.renameTo(file)
    }

    companion object {
        private val LOCK = Any()
        private const val DAY = 86_400_000L
        const val MOST = 10
        private const val AT_ONCE = 3
        private const val RECENT = 21L
        const val GONE_AFTER = 14L
        private const val KEEP = 35L
        private const val TURN_MS = 3 * 3_600_000L
        private const val MOST_NAMES = 1200
        private const val MOST_TOLD = 2500
        private const val REMOVED = "interests_removed"
        private const val MOST_REMOVED = 200

        fun today() = Now.ms() / DAY
        fun isOn(context: Context) = FeedOptions.isOn(context, FeedOptions.LEARN)

        /** Topics that the person doesn't want to see again. */
        fun removed(context: Context): List<String> = ThemePreferences.prefs(context).getString(REMOVED, "").orEmpty().split('\n').filter { it.isNotBlank() }

        private fun setRemoved(context: Context, all: List<String>) =
            ThemePreferences.prefs(context).edit().putString(REMOVED, all.map(Topics::clean).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.takeLast(MOST_REMOVED).joinToString("\n")).commit()

        fun never(context: Context, topic: String) = setRemoved(context, removed(context).filter { !it.equals(topic, ignoreCase = true) } + topic)
        fun allow(context: Context, topic: String) = setRemoved(context, removed(context).filter { !it.equals(topic, ignoreCase = true) })

        /** From a backup. */
        fun merge(context: Context, more: JSONArray?) {
            val all = (0 until minOf(more?.length() ?: 0, MOST_REMOVED)).map { more!!.optString(it) }
            if (all.isNotEmpty()) setRemoved(context, all + removed(context))
        }
    }
}

/** The names in a headline: people, things, teams, games. Whatever is in doubt is marked as not sure. */
object Keywords {
    class Keyword(val name: String, val sure: Boolean)

    private val WORD = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}'\u2019.&+-]*")
    /** The end of a sentence, a colon, a quote: a name doesn't go on over these. */
    private val BREAK = Regex("[,;:!?()\\[\\]\"\u201C\u201D|/\u2013\u2014]|\\s[-\u2022\u00B7]\\s|\\.\\s|\\s&\\s|\\s['\u2018]|['\u2019]\\s")
    private val ROMAN = Regex("[IVX]+")
    private const val LONGEST = 4

    private fun words(text: String) = text.trim().split(Regex("\\s+")).toHashSet()

    /** They may stand in the middle of a name: Lord of the Rings. */
    private val INSIDE = words("of the de la da del van von no")

    /** Never a name by themselves, however they are written. */
    private val COMMON = words(
        """a an the and or but nor so yet of to in on at by for from with without into onto over under up down off out about after before during as than then that this these those there here
        it its is are was were be been being am do does did done has have had having will would could should may might must can cant won't can't don't doesn't didn't isn't aren't not no yes i i'm i've you you're he she we we're they me my your our their his her him them us
        who whom which what when where why how who's what's here's there's it's that's let's just now new newest latest last next more most very too also still even ever already again another other some any all every each both few many much only own same such one two three four five six seven eight nine ten first second third
        get gets getting got give gives gave go goes going gone went come comes coming came make makes making made take takes taking took say says said see sees seen look looks looking set sets let lets want wants use uses using used need needs try tries tried find finds found know knows think thinks feel feels help helps keep keeps kept leave leaves left
        like via per vs vs. versus amid ahead near way ways back time times today yesterday tomorrow year years week weeks month months day days night morning weekend finally officially official reportedly according report reports reported reveal reveals revealed confirm confirms confirmed announce announces announced
        unveil unveils unveiled launch launches launched release releases released introduce introduces introduced show shows showing shown roll rolls rolling rolled add adds adding added bring brings bringing brought exclusive breaking live
        update updates updated upgrade upgrades video videos photo photos picture pictures news story stories big bigger biggest huge major good better best great top worst bad something anything everything nothing thing things people person user users fans fan man woman men women kids family
        review reviews hands-on opinion guide explained explains deal deals sale sales price prices cost costs cheap cheaper free buy buying save savings off discount offer offers amazon's prime black friday cyber
        plan plans plus could's start starts started end ends ended win wins won lose loses lost beat beats hit hits face faces turn turns turned open opens opened close closes closed call calls called ask asks asked tell tells told warn warns warned claim claims claimed push pushes pull pulls pay pays paid work works working run runs running move moves moved change changes changed
        rumor rumors rumour rumours leak leaks leaked leaker tipped teaser trailer trailers episode episodes season series movie movies film films show's game games gaming player players team teams match matches final finals score scores result results record records star stars actor singer album song songs tour
        phone phones app apps feature features device devices tech technology company companies ceo boss startup tablet laptop watch camera battery screen display chip software hardware android's beta version stable design
        study scientists researchers science research health doctor doctors expert experts experts' court judge police government president minister state states city world country countries national international global local report's
        war attack attacks dead death dies died killed crash fire storm weather snow rain heat election vote votes law bill tax money bank stock stocks market markets economy
        home house car cars food recipe recipes travel hotel book books art music tv radio podcast quiz interview
        january february march april may june july august september october november december monday tuesday wednesday thursday friday saturday sunday spring summer autumn fall winter christmas easter halloween thanksgiving new year's
        us u.s u.s. usa uk u.k u.k. eu un america american americans britain british england english europe european china chinese russia russian japan japanese india indian france french germany german canada canadian australia australian israel israeli iran iranian ukraine ukrainian north south east west northern southern eastern western
        mr mrs ms dr sir lady king queen prince princess am pm est pst gmt inc ltd co corp llc ai pc
        how-to must-have must-see need-to-know long short high low hot cold old young real true full half early late soon hard easy simple quick fast slow small large little next-gen upcoming possible amazing perfect ultimate secret hidden wild weird strange surprising shocking
        against between behind beyond around across along through throughout until while because since if whether though although per despite instead rather maybe perhaps almost nearly really actually probably never always often sometimes once twice
        wins's says's reader readers editor editors staff team's daily weekly times post news' today's week's year's part parts list lists ranked ranking everything's reasons reason tips tip tricks trick question questions answer answers"""
    )

    private fun plain(word: String) = word.lowercase().replace('\u2019', '\'').removeSuffix("'s").trim('.', '\'', '-', '+', '&')
    private fun isBig(word: String) = word.first().isUpperCase() || word.drop(1).any { it.isUpperCase() }
    private fun isCommon(word: String) = plain(word).let { it in COMMON || it.isEmpty() }
    private fun isNumber(word: String) = word.all { it.isDigit() || it == '.' || it == ',' }
    /** iPhone, OpenAI, NASA, PS6: nobody writes a common word like that. */
    private fun looksLikeName(word: String) = word.length >= 3 && word.any { it.isLetter() } && (word.drop(1).any { it.isUpperCase() } || word.any { it.isDigit() } && word.first().isUpperCase())

    private class Run(val words: List<String>, val first: Boolean)

    fun of(title: String): List<Keyword> {
        // Without spaces between words, a name can't be told from the rest
        if (title.any { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' }) return emptyList()
        // "Headline - The Verge": who wrote it is no interest of its own
        val text = title.replace(Regex("\\s[-|\u2013\u2014]\\s[^-|\u2013\u2014]{2,30}$"), "")
        val all = WORD.findAll(text).map { it.value }.toList()
        val long = all.filter { it.length >= 4 && !isNumber(it) && !looksLikeName(it) }
        // Title Case, or all of it shouted: here a capital says nothing
        val capitals = long.size >= 3 && long.count { it.first().isUpperCase() } > long.size * 0.66
        val shouted = all.count { it.length > 1 && it == it.uppercase() && it.any(Char::isLetter) } > all.size / 2
        if (shouted) return emptyList()
        val out = LinkedHashMap<String, Keyword>()
        fun put(words: List<String>, sure: Boolean) {
            val name = words.joinToString(" ").replace('\u2019', '\'').removeSuffix("'s").trim('.', '\'', '-', '&', ' ')
            if (name.length < 3 && name !in setOf("F1", "Go") || name.length > 40 || name.none { it.isLetter() }) return
            val key = name.lowercase()
            if (key in COMMON || ROMAN.matches(name) || out[key]?.sure == true) return
            out[key] = Keyword(name, sure)
        }
        var at = 0
        for (part in text.split(BREAK)) {
            val words = WORD.findAll(part).map { it.value }.toList()
            runs(words).forEach { run ->
                val w = run.words
                val named = w.any(::looksLikeName)
                val sure = !capitals && (w.size > 1 || !run.first || named) || capitals && w.size == 1 && looksLikeName(w[0])
                if (w.size <= LONGEST) put(w, sure)
                // Out of a longer one, what stands together in it
                if (w.size > 2) for (size in 2 until minOf(w.size, LONGEST + 1)) for (i in 0..w.size - size) {
                    val some = w.subList(i, i + size)
                    if (plain(some.first()) !in INSIDE && plain(some.last()) !in INSIDE && !isNumber(some.first())) put(some, sure && !capitals)
                }
                if (w.size > 1) w.filter { looksLikeName(it) && it.none(Char::isDigit) }.forEach { put(listOf(it), true) }
            }
            at += words.size
        }
        return out.values.take(24)
    }

    /** Words with a capital that stand together, with their number: Galaxy S27, Switch 2, Lord of the Rings. */
    private fun runs(words: List<String>): List<Run> {
        val out = ArrayList<Run>()
        var run = ArrayList<String>()
        var start = 0
        fun end() {
            while (run.isNotEmpty() && plain(run.last()) in INSIDE) run.removeAt(run.size - 1)
            if (run.isNotEmpty()) out += Run(run, start == 0)
            run = ArrayList()
        }
        words.forEachIndexed { i, w ->
            val next = words.getOrNull(i + 1)
            when {
                run.isNotEmpty() && isNumber(w) && w.length <= 4 && w.toDoubleOrNull()?.let { it < 1900 || it > 2100 } != false -> run.add(w)
                run.isNotEmpty() && plain(w) in INSIDE && next != null && (isBig(next) && !isCommon(next) || plain(next) in INSIDE) -> run.add(w)
                isBig(w) && !isCommon(w) -> { if (run.isEmpty()) start = i; run.add(w); if (w.endsWith("'s") || w.endsWith("\u2019s")) end() }
                else -> end()
            }
        }
        end()
        return out
    }
}

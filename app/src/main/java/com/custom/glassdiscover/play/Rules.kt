package com.custom.glassdiscover.play

import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The rules of the hidden game, apart from how it looks, so that they can be tested. A paper plane at the bottom folds
 * and throws ink at stories that come down, and they break into pieces. Everything here is a copy: the feed under the
 * game never hears of it. Sizes are in pixels, and [dp] is one dp.
 */
class Rules(val width: Float, val height: Float, val top: Float, private val dp: Float, private val calm: Boolean, seed: Long) {
    enum class Gift { TRIPLE, HEART, SHRED }
    enum class Sound { THROW, CRACK, BURST, GIFT, HURT, OVER, WAVE }

    /** A story that comes down. [art] says which picture it carries, and [cells] which of its pieces are left. */
    class Card(val art: Int, var x: Float, var y: Float, val w: Float, val h: Float, val cols: Int, val rows: Int, val boss: Boolean) {
        val cells = BooleanArray(cols * rows) { true }
        var left = cells.size
        var sway = 0f
        var fromX = 0f; var fromY = 0f; var fromW = 0f; var fromH = 0f // where it was on the page, for the start
        var strength = if (boss) 2 else 1
        val worn = if (boss) IntArray(cells.size) else IntArray(0)
    }

    class Bit(val art: Int, val col: Int, val row: Int, val cols: Int, val rows: Int, var x: Float, var y: Float, val w: Float, val h: Float, var vx: Float, var vy: Float, var turn: Float, val spin: Float, var life: Float)
    class Shot(var x: Float, var y: Float, val vx: Float)
    class Fall(val gift: Gift, var x: Float, var y: Float)
    class Blob(var x: Float, var y: Float, val vx: Float, val vy: Float)
    class Word(val text: String, var x: Float, var y: Float, var life: Float)

    private val random = Random(seed)
    val cards = ArrayList<Card>()
    val bits = ArrayList<Bit>()
    val shots = ArrayList<Shot>()
    val gifts = ArrayList<Fall>()
    val blobs = ArrayList<Blob>()
    val words = ArrayList<Word>()

    val floor = height - 116 * dp
    val planeY = height - 78 * dp
    var plane = width / 2
    var aim = width / 2
    var score = 0
    var combo = 0
    var best = 0
    var wave = 0
    var hearts = 3
    var triple = 0f
    var safe = 0f
    var shred = 0f
    var shake = 0f
    var intro = 0f
    var broken = 0
    val over get() = hearts <= 0
    private var sinceHit = 0f
    private var sinceShot = 0f
    private var clock = 0f
    private var nextArt = 0
    private var arts = 1
    var heard: (Sound) -> Unit = {}

    /** The stories that are on the page now, as x, y, width and height. They lift off from where they are. */
    fun start(places: List<FloatArray>, howManyArts: Int) {
        arts = max(1, howManyArts)
        wave = 1
        var y = top + 64 * dp
        places.take(5).forEachIndexed { i, p ->
            val w = min(width * 0.6f, p[2])
            val h = (w * p[3] / max(1f, p[2])).coerceIn(56 * dp, height * 0.2f)
            val x = if (i % 2 == 0) 14 * dp else width - w - 14 * dp
            cards += Card(i, x, y, w, h, 8, max(2, (h / (w / 8)).toInt().coerceAtMost(6)), false).apply { fromX = p[0]; fromY = p[1]; fromW = p[2]; fromH = p[3] }
            y -= h + 22 * dp
        }
        nextArt = min(places.size, 5)
        if (cards.isEmpty()) bring() else intro = 1f
    }

    private fun bring() {
        val boss = wave % 5 == 0
        if (boss) {
            val w = width * 0.8f
            cards += Card(art(), (width - w) / 2, top - 130 * dp, w, 120 * dp, 10, 4, true)
            return
        }
        val rows = min(2 + wave / 2, 5)
        val w = (width - 42 * dp) / 2
        for (r in 0 until rows) for (side in 0..1) {
            if (side == 1 && random.nextInt(4) == 0) continue
            val h = (62 + random.nextInt(24)) * dp
            cards += Card(art(), 14 * dp + side * (w + 14 * dp), top - (r + 1) * 104 * dp, w, h, 6, 3, false).apply { sway = if (wave > 2 && random.nextInt(3) == 0) random.nextFloat() * 6f + 0.1f else 0f }
        }
    }

    private fun art(): Int = (nextArt % arts).also { nextArt++ }

    fun times() = 1 + min(combo / 12, 7)
    private fun speed() = (15f + 4f * wave) * dp

    fun step(seconds: Float) {
        val dt = min(seconds, 0.04f)
        if (over) { debris(dt); return }
        clock += dt
        if (intro > 0) { intro = max(0f, intro - dt / 0.9f); debris(dt); return }
        val before = plane
        plane += (aim.coerceIn(22 * dp, width - 22 * dp) - plane) * min(1f, dt * 18)
        lean = ((plane - before) / max(dt, 0.001f) / (900 * dp)).coerceIn(-1f, 1f)
        triple = max(0f, triple - dt); safe = max(0f, safe - dt); shred = max(0f, shred - dt); shake = max(0f, shake - dt)
        sinceHit += dt
        if (sinceHit > 1.6f) combo = 0
        sinceShot += dt
        if (sinceShot > 0.15f) {
            sinceShot = 0f
            shots += Shot(plane, planeY - 20 * dp, 0f)
            if (triple > 0) { shots += Shot(plane, planeY - 16 * dp, -110 * dp); shots += Shot(plane, planeY - 16 * dp, 110 * dp) }
            heard(Sound.THROW)
        }
        for (c in cards) {
            c.y += (if (c.boss) speed() * 0.55f else speed()) * dt
            if (c.boss) c.x = (width - c.w) / 2 + sin(clock * 0.9f) * (width - c.w) / 2 * 0.9f
            else if (c.sway > 0) c.x = (c.x + cos(clock * 1.4f + c.sway) * 14 * dp * dt * 2).coerceIn(6 * dp, width - c.w - 6 * dp)
            if (c.boss && c.y > top && random.nextFloat() < dt * 1.1f) blobs += Blob(c.x + c.w * random.nextFloat(), c.y + c.h, (random.nextFloat() - 0.5f) * 90 * dp, 190 * dp)
        }
        fly(dt)
        val landed = cards.filter { it.y + it.h > floor }
        landed.forEach { c -> burst(c, false); cards -= c; if (safe <= 0) hurt() }
        for (g in gifts.toList()) {
            g.y += 120 * dp * dt
            if (abs(g.x - plane) < 34 * dp && abs(g.y - planeY) < 34 * dp) { gifts -= g; take(g.gift) } else if (g.y > height + 30 * dp) gifts -= g
        }
        for (b in blobs.toList()) {
            b.x += b.vx * dt; b.y += b.vy * dt
            if (abs(b.x - plane) < 20 * dp && abs(b.y - planeY) < 18 * dp) { blobs -= b; if (safe <= 0) hurt() } else if (b.y > height) blobs -= b
        }
        debris(dt)
        if (!over && cards.isEmpty()) {
            wave++
            score += 250
            words += Word("Page $wave", width / 2, height * 0.4f, 1.6f)
            heard(Sound.WAVE)
            bring()
        }
    }

    var lean = 0f
        private set

    private fun fly(dt: Float) {
        for (s in shots.toList()) {
            s.y -= 760 * dp * dt
            s.x += s.vx * dt
            if (s.y < top + 52 * dp) { shots -= s; continue }
            val c = cards.firstOrNull { s.x >= it.x && s.x <= it.x + it.w && s.y >= it.y && s.y <= it.y + it.h } ?: continue
            val col = ((s.x - c.x) / (c.w / c.cols)).toInt().coerceIn(0, c.cols - 1)
            // The lowest piece that is left in this column takes the hit; through a hole it flies on
            val row = ((s.y - c.y) / (c.h / c.rows)).toInt().coerceIn(0, c.rows - 1)
            if (!c.cells[row * c.cols + col]) continue
            shots -= s
            hit(c, col, row)
        }
    }

    private fun hit(c: Card, col: Int, row: Int) {
        sinceHit = 0f
        val i = row * c.cols + col
        if (c.boss && ++c.worn[i] < c.strength) { heard(Sound.CRACK); return }
        knock(c, col, row)
        // Paper tears: a neighbor or two comes along
        listOf(col - 1 to row, col + 1 to row, col to row - 1).filter { random.nextInt(if (c.boss) 5 else 2) == 0 }.forEach { (x, y) -> if (x in 0 until c.cols && y in 0 until c.rows) knock(c, x, y) }
        heard(Sound.CRACK)
        if (c.left <= c.cells.size * 0.4f) {
            cards -= c
            burst(c, true)
            broken++
            val points = (if (c.boss) 1500 else 100) * times()
            score += points
            words += Word("+$points", c.x + c.w / 2, c.y + c.h / 2, 0.9f)
            heard(Sound.BURST)
            if (!calm) shake = if (c.boss) 0.5f else 0.16f
            val roll = random.nextInt(100)
            if (c.boss || roll < 16) gifts += Fall(when { c.boss || roll < 4 -> Gift.HEART; roll < 12 -> Gift.TRIPLE; else -> Gift.SHRED }, c.x + c.w / 2, c.y + c.h / 2)
        }
    }

    private fun knock(c: Card, col: Int, row: Int) {
        val i = row * c.cols + col
        if (!c.cells[i]) return
        c.cells[i] = false
        c.left--
        combo++
        best = max(best, combo)
        score += 10 * times()
        bit(c, col, row, 1f)
    }

    private fun bit(c: Card, col: Int, row: Int, force: Float) {
        if (bits.size >= (if (calm) 40 else 170)) return
        val w = c.w / c.cols
        val h = c.h / c.rows
        val x = c.x + w * (col + 0.5f)
        val out = (x - (c.x + c.w / 2)) / c.w
        bits += Bit(c.art, col, row, c.cols, c.rows, x, c.y + h * (row + 0.5f), w, h, (out * 340 + (random.nextFloat() - 0.5f) * 160) * dp * force, -(60 + random.nextFloat() * 190) * dp * force, 0f, (random.nextFloat() - 0.5f) * 620, 0.7f + random.nextFloat() * 0.5f)
    }

    private fun burst(c: Card, byPlayer: Boolean) {
        for (i in c.cells.indices) if (c.cells[i]) { bit(c, i % c.cols, i / c.cols, if (byPlayer) 1.5f else 0.7f); if (byPlayer) { combo++; best = max(best, combo) } }
        c.left = 0
    }

    private fun hurt() {
        if (over) return
        hearts--
        combo = 0
        safe = 1.8f
        if (!calm) shake = 0.35f
        heard(if (over) Sound.OVER else Sound.HURT)
    }

    private fun take(gift: Gift) {
        heard(Sound.GIFT)
        score += 50
        when (gift) {
            Gift.TRIPLE -> { triple = 9f; words += Word("Triple ink", plane, planeY - 40 * dp, 1f) }
            Gift.HEART -> { hearts = min(5, hearts + 1); words += Word("Coffee break", plane, planeY - 40 * dp, 1f) }
            Gift.SHRED -> {
                shred = 0.5f
                words += Word("Shredder", width / 2, height * 0.35f, 1f)
                cards.filter { !it.boss && it.y + it.h > top }.forEach { c -> cards -= c; burst(c, true); broken++; score += 100 * times() }
                cards.filter { it.boss }.forEach { c -> for (col in 0 until c.cols) knock(c, col, c.rows - 1) }
                heard(Sound.BURST)
            }
        }
    }

    private fun debris(dt: Float) {
        for (b in bits.toList()) {
            b.vy += 620 * dp * dt; b.x += b.vx * dt; b.y += b.vy * dt; b.turn += b.spin * dt; b.life -= dt
            if (b.life <= 0) bits -= b
        }
        for (w in words.toList()) { w.y -= 34 * dp * dt; w.life -= dt; if (w.life <= 0) words -= w }
    }
}

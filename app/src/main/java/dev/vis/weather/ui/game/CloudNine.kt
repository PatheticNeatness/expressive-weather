package dev.vis.weather.ui.game

import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The rules and physics of Cloud Nine, without any drawing. You drop balls into a box; two of the same level that
 * touch merge into the next one, up to level nine. The game ends when balls stay piled up above the line.
 *
 * Lengths are in box widths: x runs from 0 to 1, y from 0 (top) to [HEIGHT].
 */
class CloudNine(private val random: Random = Random.Default) {
    class Ball(var level: Int, var x: Float, var y: Float) {
        /** Grows to the full size of its level, so a merge pushes its neighbours aside instead of throwing them. */
        var r = 0f
        var vx = 0f
        var vy = 0f
        var angle = 0f
        var age = 0f
        /** How long it has been resting above the line. */
        var above = 0f
        internal var px = 0f
        internal var py = 0f
        internal var gone = false
    }

    /** A merge that just happened, for the pop animation. */
    class Pop(val x: Float, val y: Float, val level: Int, var age: Float = 0f)

    val balls = ArrayList<Ball>()
    val pops = ArrayList<Pop>()
    var score = 0
        private set
    var over = false
        private set
    /** The ball you're about to drop, and the one after it. */
    var held = draw()
        private set
    var next = draw()
        private set
    /** Seconds until the next ball can be dropped. */
    var wait = 0f
        private set
    /** Merges since the last call to [takeMerges], the highest level first. */
    private var merged = 0
    private var left = 0f

    private fun draw(): Int = when (random.nextInt(10)) {
        in 0..3 -> 1
        in 4..6 -> 2
        in 7..8 -> 3
        else -> 4
    }

    /** Keeps the held ball inside the walls. */
    fun clampAim(x: Float): Float = radius(held).let { x.coerceIn(it, 1f - it) }

    fun drop(x: Float): Boolean {
        if (over || wait > 0f) return false
        // A hair off centre, so a stack of equal balls topples instead of balancing.
        val nudge = (random.nextFloat() - 0.5f) * 0.002f
        balls += Ball(held, clampAim(x + nudge), DROP_Y).also { it.r = radius(held) }
        held = next
        next = draw()
        wait = DROP_WAIT
        return true
    }

    /** The highest level merged since the last call, or 0. */
    fun takeMerges(): Int = merged.also { merged = 0 }

    /** Moves the game on by [seconds], in fixed steps so it plays the same at any frame rate. */
    fun advance(seconds: Float) {
        if (over) return
        left += min(seconds, 0.05f)
        while (left >= STEP && !over) {
            left -= STEP
            step()
        }
    }

    private fun step() {
        wait = (wait - STEP).coerceAtLeast(0f)
        for (b in balls) {
            b.age += STEP
            val full = radius(b.level)
            if (b.r < full) b.r = min(full, b.r + full * STEP / GROW)
            b.vy += GRAVITY * STEP
            b.px = b.x
            b.py = b.y
            b.x += b.vx * STEP
            b.y += b.vy * STEP
        }
        repeat(ITERATIONS) { separate() }
        merge()
        for (b in balls) {
            var vx = (b.x - b.px) / STEP
            var vy = (b.y - b.py) / STEP
            val speed = hypot(vx, vy)
            if (speed > MAX_SPEED) { vx *= MAX_SPEED / speed; vy *= MAX_SPEED / speed }
            // Balls squeezed in a pile hop, but aren't shot out of the box.
            vy = vy.coerceAtLeast(-MAX_HOP)
            b.vx = vx * DAMPING
            b.vy = vy * DAMPING
            b.angle += (b.x - b.px) / b.r.coerceAtLeast(0.01f)
            val resting = b.y - b.r < LINE && b.age > 1f && hypot(b.vx, b.vy) < 0.25f
            b.above = if (resting) b.above + STEP else 0f
            // Too long above the line, or pushed out at the top.
            if (b.above > PATIENCE || b.y < 0f) over = true
        }
        pops.forEach { it.age += STEP }
        pops.removeAll { it.age > POP_TIME }
    }

    private fun separate() {
        for (i in balls.indices) {
            val a = balls[i]
            for (j in i + 1 until balls.size) {
                val b = balls[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val min = a.r + b.r
                val d2 = dx * dx + dy * dy
                if (d2 >= min * min) continue
                val d = sqrt(d2)
                val nx = if (d > 1e-5f) dx / d else 0f
                val ny = if (d > 1e-5f) dy / d else 1f
                val overlap = min - d
                // Bigger balls are heavier.
                val ma = a.r * a.r
                val mb = b.r * b.r
                val wa = mb / (ma + mb)
                a.x -= nx * overlap * wa
                a.y -= ny * overlap * wa
                b.x += nx * overlap * (1 - wa)
                b.y += ny * overlap * (1 - wa)
            }
        }
        for (b in balls) {
            b.x = b.x.coerceIn(b.r, 1f - b.r)
            if (b.y > HEIGHT - b.r) {
                b.y = HEIGHT - b.r
                // The floor holds on to balls a little, or they'd slide forever.
                b.x += (b.px - b.x) * 0.02f
            }
        }
    }

    private fun merge() {
        var any = false
        val made = ArrayList<Ball>(2)
        for (i in balls.indices) {
            val a = balls[i]
            if (a.gone) continue
            for (j in i + 1 until balls.size) {
                val b = balls[j]
                if (b.gone || b.level != a.level) continue
                if (hypot(b.x - a.x, b.y - a.y) > (a.r + b.r) * TOUCH) continue
                a.gone = true
                b.gone = true
                any = true
                val x = (a.x + b.x) / 2
                val y = (a.y + b.y) / 2
                val level = a.level + 1
                score += level * (level + 1) / 2
                merged = maxOf(merged, level)
                pops += Pop(x, y, min(level, LEVELS))
                // Two of the highest clear each other away.
                if (level <= LEVELS) {
                    made += Ball(level, x, y).also { n -> n.r = min(a.r, b.r); n.px = x; n.py = y; n.angle = a.angle }
                }
                break
            }
        }
        if (any) {
            balls.removeAll { it.gone }
            balls += made
        }
    }

    companion object {
        const val LEVELS = 9
        const val HEIGHT = 1.5f
        /** Balls that stay above this end the game. */
        const val LINE = 0.28f
        const val DROP_Y = 0.14f
        const val POP_TIME = 0.35f
        /** Seconds a ball may rest above the line. */
        const val PATIENCE = 1.5f
        private const val DROP_WAIT = 0.45f
        private const val STEP = 1f / 240f
        private const val ITERATIONS = 4
        private const val GRAVITY = 4.5f
        private const val MAX_SPEED = 3f
        private const val MAX_HOP = 0.8f
        private const val DAMPING = 0.9985f
        private const val GROW = 0.15f
        private const val TOUCH = 1.01f
        private val RADII = floatArrayOf(0.054f, 0.075f, 0.102f, 0.132f, 0.165f, 0.2f, 0.24f, 0.285f, 0.335f)

        fun radius(level: Int): Float = RADII[level - 1]
    }
}

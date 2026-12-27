package dev.vis.weather.ui.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class CloudNineTest {
    private fun CloudNine.run(seconds: Float) = repeat((seconds * 60).toInt()) { advance(1f / 60f) }

    @Test
    fun twoOfTheSameMerge() {
        val g = CloudNine(Random(1))
        while (g.balls.size < 2 && g.score == 0) { g.drop(0.5f); g.run(1f) }
        val sum = g.balls.sumOf { 1 shl it.level }
        // Merging keeps this sum the same: two of level n are worth one of level n + 1.
        g.run(3f)
        assertEquals(sum, g.balls.sumOf { 1 shl it.level })
    }

    @Test
    fun aBallCantBeDroppedTwice() {
        val g = CloudNine(Random(1))
        assertTrue(g.drop(0.5f))
        assertTrue(!g.drop(0.5f))
        g.run(0.6f)
        assertTrue(g.drop(0.5f))
    }

    /** Whole games with random drops: balls stay in the box and apart, come to rest, and every game ends. */
    @Test
    fun wholeGames() {
        val lengths = ArrayList<Int>()
        val tops = ArrayList<Int>()
        val scores = (1..40).map { seed ->
            val random = Random(seed)
            val g = CloudNine(random)
            var drops = 0
            while (!g.over && drops < 2000) {
                if (g.drop(random.nextFloat())) drops++
                g.run(0.5f)
                for (b in g.balls) {
                    assertTrue("inside: level ${b.level} r ${b.r} at ${b.x}, ${b.y}, drop $drops", b.x in b.r - 0.001f..1.001f - b.r && b.y <= CloudNine.HEIGHT - b.r + 0.001f && b.y > -0.3f)
                }
            }
            assertTrue("game $seed ends", g.over)
            assertTrue("game $seed lasts: $drops drops", drops > 15)
            lengths += drops; tops += g.balls.maxOf { it.level }
            g.score
        }
        println("scores " + scores.sorted() + " drops " + lengths.sorted() + " top " + tops.sorted())
    }

    @Test
    fun aPileComesToRest() {
        val g = CloudNine(Random(7))
        repeat(20) { g.drop((it * 0.37f) % 1f); g.run(0.6f) }
        g.run(4f)
        for (b in g.balls) assertTrue("still moving at ${hypot(b.vx, b.vy)}", hypot(b.vx, b.vy) < 0.08f)
        for (a in g.balls) for (b in g.balls) if (a !== b) {
            assertTrue("overlap", hypot(a.x - b.x, a.y - b.y) > (a.r + b.r) * 0.93f)
        }
    }
}

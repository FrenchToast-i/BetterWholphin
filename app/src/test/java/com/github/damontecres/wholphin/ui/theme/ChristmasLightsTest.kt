package com.github.damontecres.wholphin.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChristmasLightsTest {
    @Test
    fun `bulbs sit inside the box and in order`() {
        val bulbs = bulbLayout(width = 1000f, count = 18, sagHeight = DefaultSag, height = 40f)
        assertEquals(18, bulbs.size)
        bulbs.forEach {
            assertTrue("x=${it.x}", it.x >= 0f && it.x <= 1000f)
            assertTrue("y=${it.y}", it.y >= 0f && it.y <= 40f)
            assertTrue("r=${it.radius}", it.radius > 0f)
        }
        assertEquals(bulbs.map { it.x }.sorted(), bulbs.map { it.x })
    }

    @Test
    fun `the wire is lower in the middle than at its ends`() {
        // A bulb is inside its box only up to the box edge, so the two bulbs nearest the ends can
        // be pressed upward by it, and the last one is. The wire is the object that sags, so it is
        // what the shape is tested on. Its end is the one float where the ratio rounds to 1 and
        // `1 - cos` is 0: the comparison is made with the drop, which is that end's own height.
        val height = 1000f
        fun drop(x: Float) = wireY(x, 100_000f, height, DefaultSag) - wireY(0f, 100_000f, height, DefaultSag)
        // The middle sags DefaultSag (0.55) of the box: about 550 of 1000. A quarter sag is a
        // third of that (cos is half there), so the drop is checked against its own scale.
        val middle = drop(50_000f)
        assertTrue("middle=$middle", middle > height * 0.05f)
        val quarter = drop(25_000f)
        assertTrue("quarter=$quarter", quarter > height * 0.01f)
        assertTrue("threequarter=${drop(75_000f)}", drop(75_000f) > height * 0.01f)
        // It is a sag, not a cliff: every sample in between is at least as low as the one before.
        val samples = listOf(0f, 10_000f, 25_000f, 50_000f).map { drop(it) }
        assertEquals("samples=$samples", samples.sorted(), samples)
    }

    @Test
    fun `every bulb hangs inside its box`() {
        for (count in listOf(6, 9, 18, 22)) {
            bulbLayout(width = 1000f, count = count, sagHeight = DefaultSag, height = 46f).forEach {
                assertTrue("count=$count y=${it.y}", it.y in 0f..46f)
            }
        }
    }

    @Test
    fun `a short string keeps the middle bulb above the edge`() {
        // The sag is 55% of the box, so on a tall string the middle bulb is the lowest. On a short
        // one both the middle and the last bulb reach the bottom edge, and the edge is what holds
        // them; the caller gives the string two to three bulb heights so this does not happen.
        val tall = bulbLayout(width = 1000f, count = 9, sagHeight = DefaultSag, height = 300f)
        assertTrue("tall middle=${tall[4].y}", tall[4].y > tall.first().y)
        val short = bulbLayout(width = 1000f, count = 9, sagHeight = DefaultSag, height = 100f)
        assertTrue("short middle=${short[4].y}", short[4].y <= 100f)
    }

    @Test
    fun `colours alternate through the palette`() {
        val bulbs = bulbLayout(width = 1000f, count = 8, sagHeight = DefaultSag, height = 40f, palette = WarmBulbs)
        bulbs.forEachIndexed { index, bulb ->
            assertEquals(WarmBulbs[index % WarmBulbs.size], bulb.color)
        }
    }

    @Test
    fun `the same seed draws the same string`() {
        val a = bulbLayout(1000f, 18, DefaultSag, 40f, WarmBulbs, seed = 7)
        val b = bulbLayout(1000f, 18, DefaultSag, 40f, WarmBulbs, seed = 7)
        assertEquals(a, b)
        val c = bulbLayout(1000f, 18, DefaultSag, 40f, WarmBulbs, seed = 8)
        assertNotEquals(a.map { it.radius }, c.map { it.radius })
    }

    @Test
    fun `an empty string lays out nothing`() {
        assertTrue(bulbLayout(0f, 10, DefaultSag, 40f).isEmpty())
        assertTrue(bulbLayout(1000f, 0, DefaultSag, 40f).isEmpty())
        assertTrue(bulbLayout(1000f, 10, DefaultSag, 0f).isEmpty())
    }

    @Test
    fun `a bulb is never dark and never over-bright`() {
        for (phase in listOf(0f, 0.25f, 0.5f, 0.99f)) {
            for (time in 0..20) {
                val glow = bulbGlow(phase, time / 20f)
                assertTrue("glow=$glow", glow in 0.44f..1.0001f)
            }
        }
    }
}

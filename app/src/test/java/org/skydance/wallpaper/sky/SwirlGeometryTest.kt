package org.skydance.wallpaper.sky

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for THE SWIRLS: size, position and colours of each swirl at time 0
 * and after half of its period. W = 1080, H = 2400.
 *
 * Periods: s1 turns once in 80 s, s4 once in 120 s. A drift takes 34 s (s2)
 * or 46 s (s3) one way and the same time back, so the full drift period is
 * 68 s and 92 s; half of the period is the far end of the drift.
 */
class SwirlGeometryTest {

    private val w = 1080.0
    private val h = 2400.0
    private val eps = 1e-6

    private val colours = SkyBlend.coloursAt(java.time.LocalTime.of(14, 0))
    private val c0 = colours.stops[0]
    private val c1 = colours.stops[1]
    private val c2 = colours.stops[2]
    private val c3 = colours.stops[3]

    private fun at(seconds: Double) = Swirls.layout(w, h, (seconds * 1000).toLong(), colours).associateBy { it.id }

    @Test
    fun drawOrderIsS1S4S2S3() {
        assertEquals(listOf("s1", "s4", "s2", "s3"), Swirls.layout(w, h, 0, colours).map { it.id })
    }

    @Test
    fun s1IsALargeSweepThatTurnsClockwiseIn80Seconds() {
        for ((t, angle) in listOf(0.0 to 40.0, 40.0 to 220.0, 80.0 to 40.0)) {
            val s = at(t).getValue("s1")
            assertEquals(SwirlKind.SWEEP, s.kind)
            assertEquals(1.60 * w, s.size, eps)
            assertEquals(0.50 * w, s.centerX, eps)
            assertEquals(0.50 * h, s.centerY, eps)
            assertEquals(0.60, s.opacity, eps)
            assertEquals("s1 angle at $t s", angle, s.angleDegrees, eps)
            assertEquals(listOf(c0, c2, c3, c1, c0), s.colours)
        }
    }

    @Test
    fun s4IsASweepThatTurnsCounterclockwiseIn120Seconds() {
        for ((t, angle) in listOf(0.0 to 200.0, 60.0 to 20.0, 30.0 to 110.0)) {
            val s = at(t).getValue("s4")
            assertEquals(SwirlKind.SWEEP, s.kind)
            assertEquals(0.90 * w, s.size, eps)
            assertEquals(0.55 * w, s.centerX, eps)
            assertEquals(0.70 * h, s.centerY, eps)
            assertEquals(0.50, s.opacity, eps)
            assertEquals("s4 angle at $t s", angle, s.angleDegrees, eps)
            assertEquals(listOf(c3, c1, c0, c2, c3), s.colours)
        }
    }

    @Test
    fun s2DriftsFromItsStartPositionAndBack() {
        val size = 0.55 * w
        val startX = -0.12 * w + size / 2
        val startY = 0.25 * h + size / 2

        val s0 = at(0.0).getValue("s2")
        assertEquals(SwirlKind.RADIAL, s0.kind)
        assertEquals(size, s0.size, eps)
        assertEquals(startX, s0.centerX, eps)
        assertEquals(startY, s0.centerY, eps)
        assertEquals(0.80, s0.opacity, eps)
        assertEquals(listOf(c3), s0.colours)

        val half = at(34.0).getValue("s2")
        assertEquals(size * 1.25, half.size, eps)
        assertEquals(startX + 0.32 * size, half.centerX, eps)
        assertEquals(startY - 0.22 * size, half.centerY, eps)

        val back = at(68.0).getValue("s2")
        assertEquals(startX, back.centerX, eps)
        assertEquals(size, back.size, eps)

        // Ease-in-out: at a quarter of the period the shape is half way,
        // because the CSS curve cubic-bezier(0.42, 0, 0.58, 1) is symmetric.
        val quarter = at(17.0).getValue("s2")
        assertEquals(startX + 0.16 * size, quarter.centerX, 1e-3)
        // ...and early on it moves slower than linear.
        val early = at(3.4).getValue("s2")
        val linear = startX + 0.32 * size * 0.1
        assert(early.centerX < linear) { "ease-in-out starts slowly" }
    }

    @Test
    fun s3StartsAtTheEndPositionAndDriftsBack() {
        val size = 0.50 * w
        val startX = w + 0.12 * w - size / 2
        val startY = -0.25 * h + size / 2
        val endX = startX + 0.32 * size
        val endY = startY - 0.22 * size

        val s0 = at(0.0).getValue("s3")
        assertEquals(SwirlKind.RADIAL, s0.kind)
        assertEquals(size * 1.25, s0.size, eps)
        assertEquals(endX, s0.centerX, eps)
        assertEquals(endY, s0.centerY, eps)
        assertEquals(0.75, s0.opacity, eps)
        assertEquals(listOf(c1), s0.colours)

        val half = at(46.0).getValue("s3")
        assertEquals(size, half.size, eps)
        assertEquals(startX, half.centerX, eps)
        assertEquals(startY, half.centerY, eps)
    }

    @Test
    fun swirlsUseTheCurrentColours() {
        val night = SkyBlend.coloursAt(java.time.LocalTime.of(23, 30))
        val s = Swirls.layout(w, h, 0, night).associateBy { it.id }
        assertEquals(night.stops[3], s.getValue("s2").colours.single())
        assertEquals(night.stops[1], s.getValue("s3").colours.single())
    }
}

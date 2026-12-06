package org.skydance.wallpaper.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrainAndMotionTest {

    @Test
    fun grainTileRepeatsWithoutSeams() {
        val noise = FractalNoise(seed = Grain.SEED, baseFrequency = 0.9, octaves = 3, tileSize = 240)
        // With stitching the noise field has a period of exactly 240 px,
        // so the pixel after the right edge continues the left edge.
        for (y in 0 until 240 step 7) {
            assertEquals(noise.sample(0.5, y + 0.5), noise.sample(240.5, y + 0.5), 1e-9)
            assertEquals(noise.sample(y + 0.5, 0.5), noise.sample(y + 0.5, 240.5), 1e-9)
        }
    }

    @Test
    fun grainTileIsMonochromeAndNotFlat() {
        val tile = Grain.makeTile()
        assertEquals(240 * 240, tile.size)
        val min = tile.min()
        val max = tile.max()
        assertTrue("range $min..$max", max - min > 0.3)
        assertTrue(min >= 0.0 && max <= 1.0)
        val mean = tile.average()
        assertTrue("mean $mean near 0.5", mean in 0.4..0.6)
    }

    @Test
    fun grainBlendIsOverlayAtOpacity018() {
        assertEquals(0.18, Grain.OPACITY, 1e-12)
        // Overlay of mid grey changes nothing.
        assertEquals(0.3, Grain.overlay(0.3, 0.5), 1e-12)
        // Dark base, light grain: 2ab, mixed at 18 %.
        assertEquals(0.82 * 0.2 + 0.18 * (2 * 0.2 * 0.9), Grain.overlay(0.2, 0.9), 1e-12)
        // Light base, dark grain: 1 - 2(1-a)(1-b), mixed at 18 %.
        assertEquals(0.82 * 0.8 + 0.18 * (1 - 2 * 0.2 * 0.9), Grain.overlay(0.8, 0.1), 1e-12)
    }

    @Test
    fun frameDelayIsThirtyFpsWhenMovingAndOnceAMinuteOtherwise() {
        assertEquals(34L, FramePolicy.delayMillis(moving = true, nowMillis = 0))
        // 12:00:20.500 -> next whole minute in 39.5 s.
        val now = 12 * 3_600_000L + 20_500L
        assertEquals(39_500L, FramePolicy.delayMillis(moving = false, nowMillis = now))
        // Exactly on the minute -> one full minute.
        assertEquals(60_000L, FramePolicy.delayMillis(moving = false, nowMillis = 60_000L))
    }

    @Test
    fun swirlsMoveOnlyWhenAllowed() {
        assertTrue(FramePolicy.swirlsMove(userWantsMotion = true, batterySaver = false, animationsRemoved = false))
        assertEquals(false, FramePolicy.swirlsMove(userWantsMotion = false, batterySaver = false, animationsRemoved = false))
        assertEquals(false, FramePolicy.swirlsMove(userWantsMotion = true, batterySaver = true, animationsRemoved = false))
        assertEquals(false, FramePolicy.swirlsMove(userWantsMotion = true, batterySaver = false, animationsRemoved = true))
    }
}

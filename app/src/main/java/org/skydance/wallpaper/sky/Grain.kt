package org.skydance.wallpaper.sky

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Fractal noise as SVG feTurbulence type="fractalNoise" with
 * stitchTiles="stitch", after the reference code in the SVG 1.1
 * specification (section 15.22). One colour channel is used, so the grain
 * is monochrome.
 */
class FractalNoise(seed: Long, baseFrequency: Double, private val octaves: Int, private val tileSize: Int) {

    private val lattice = IntArray(B + B + 2)
    private val gradient = Array(B + B + 2) { DoubleArray(2) }
    private val freq: Double
    private val stitchWidth: Int
    private val stitchWrap: Int

    init {
        var s = setupSeed(seed)
        // Only channel 0 is needed, but the generator is advanced for all four
        // channels so the numbers match the reference for the same seed.
        val all = Array(4) { Array(B) { DoubleArray(2) } }
        for (k in 0 until 4) {
            for (i in 0 until B) {
                if (k == 0) lattice[i] = i
                for (j in 0 until 2) {
                    s = random(s)
                    all[k][i][j] = ((s % (B + B)) - B).toDouble() / B
                }
                val len = sqrt(all[k][i][0] * all[k][i][0] + all[k][i][1] * all[k][i][1])
                all[k][i][0] /= len
                all[k][i][1] /= len
            }
        }
        var i = B - 1
        while (i > 0) {
            val k = lattice[i]
            s = random(s)
            val j = (s % B).toInt()
            lattice[i] = lattice[j]
            lattice[j] = k
            i--
        }
        for (n in 0 until B) gradient[n] = all[0][n].copyOf()
        for (n in 0 until B + 2) {
            lattice[B + n] = lattice[n]
            gradient[B + n] = gradient[n].copyOf()
        }

        // Stitching: adjust the frequency so a whole number of lattice cells fits the tile.
        val lo = floor(tileSize * baseFrequency) / tileSize
        val hi = ceil(tileSize * baseFrequency) / tileSize
        freq = if (lo > 0 && baseFrequency / lo < hi / baseFrequency) lo else hi
        stitchWidth = (tileSize * freq + 0.5).toInt()
        stitchWrap = PERLIN_N + stitchWidth
    }

    /** Raw fractal sum at pixel coordinate (x, y). */
    fun turbulence(x: Double, y: Double): Double {
        var vx = x * freq
        var vy = y * freq
        var ratio = 1.0
        var width = stitchWidth
        var wrap = stitchWrap
        var sum = 0.0
        repeat(octaves) {
            sum += noise2(vx, vy, width, wrap) / ratio
            vx *= 2
            vy *= 2
            ratio *= 2
            width *= 2
            wrap = 2 * wrap - PERLIN_N
        }
        return sum
    }

    /** Colour value from 0 to 1, as feTurbulence writes it: (sum + 1) / 2. */
    fun sample(x: Double, y: Double): Double = ((turbulence(x, y) + 1.0) / 2.0).coerceIn(0.0, 1.0)

    private fun noise2(x: Double, y: Double, width: Int, wrap: Int): Double {
        val tx = x + PERLIN_N
        var bx0 = tx.toInt()
        var bx1 = bx0 + 1
        val rx0 = tx - tx.toInt()
        val rx1 = rx0 - 1.0
        val ty = y + PERLIN_N
        var by0 = ty.toInt()
        var by1 = by0 + 1
        val ry0 = ty - ty.toInt()
        val ry1 = ry0 - 1.0
        if (bx0 >= wrap) bx0 -= width
        if (bx1 >= wrap) bx1 -= width
        if (by0 >= wrap) by0 -= width
        if (by1 >= wrap) by1 -= width
        bx0 = bx0 and BM
        bx1 = bx1 and BM
        by0 = by0 and BM
        by1 = by1 and BM
        val i = lattice[bx0]
        val j = lattice[bx1]
        val b00 = lattice[i + by0]
        val b10 = lattice[j + by0]
        val b01 = lattice[i + by1]
        val b11 = lattice[j + by1]
        val sx = rx0 * rx0 * (3.0 - 2.0 * rx0)
        val sy = ry0 * ry0 * (3.0 - 2.0 * ry0)
        var q = gradient[b00]
        var u = rx0 * q[0] + ry0 * q[1]
        q = gradient[b10]
        var v = rx1 * q[0] + ry0 * q[1]
        val a = u + sx * (v - u)
        q = gradient[b01]
        u = rx0 * q[0] + ry1 * q[1]
        q = gradient[b11]
        v = rx1 * q[0] + ry1 * q[1]
        val b = u + sx * (v - u)
        return a + sy * (b - a)
    }

    private companion object {
        const val B = 0x100
        const val BM = 0xFF
        const val PERLIN_N = 0x1000
        const val RAND_M = 2147483647L
        const val RAND_A = 16807L
        const val RAND_Q = 127773L
        const val RAND_R = 2836L

        fun setupSeed(seed: Long): Long {
            var s = seed
            if (s <= 0) s = -(s % (RAND_M - 1)) + 1
            if (s > RAND_M - 1) s = RAND_M - 1
            return s
        }

        fun random(seed: Long): Long {
            var r = RAND_A * (seed % RAND_Q) - RAND_R * (seed / RAND_Q)
            if (r <= 0) r += RAND_M
            return r
        }
    }
}

/** THE GRAIN: a 240 × 240 tile of monochrome fractal noise, blended with "overlay" at 0.18. */
object Grain {
    const val TILE = 240
    const val SEED = 7L
    const val BASE_FREQUENCY = 0.9
    const val OCTAVES = 3

    /** strength 0.3 × opacity at full strength 0.6 */
    const val OPACITY = 0.3 * 0.6

    /** Grain values from 0 to 1, row by row. */
    fun makeTile(): DoubleArray {
        val noise = FractalNoise(SEED, BASE_FREQUENCY, OCTAVES, TILE)
        return DoubleArray(TILE * TILE) { i -> noise.sample(i % TILE + 0.5, i / TILE + 0.5) }
    }

    /** The tile as opaque grey ARGB pixels, for an Android bitmap. */
    fun makeTileArgb(): IntArray = makeTile().let { t ->
        IntArray(t.size) { i ->
            val v = Math.round(t[i] * 255).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }

    /** "overlay" of [grain] on [base] (both 0..1), mixed at [OPACITY]. */
    fun overlay(base: Double, grain: Double): Double {
        val blended = if (base <= 0.5) 2 * base * grain else 1 - 2 * (1 - base) * (1 - grain)
        return (1 - OPACITY) * base + OPACITY * blended
    }
}

object FramePolicy {
    /** At most 30 frames per second. */
    const val MOVING_FRAME_MILLIS = 34L

    fun swirlsMove(userWantsMotion: Boolean, batterySaver: Boolean, animationsRemoved: Boolean) =
        userWantsMotion && !batterySaver && !animationsRemoved

    /** Delay to the next frame: ~30 fps when moving, else at the start of the next minute. */
    fun delayMillis(moving: Boolean, nowMillis: Long): Long =
        if (moving) MOVING_FRAME_MILLIS else 60_000L - Math.floorMod(nowMillis, 60_000L)
}

package org.skydance.wallpaper.sky

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The four blurred swirls, drawn at low resolution.
 *
 * The blur radius is 64 dp (used as the standard deviation of a Gaussian,
 * like CSS blur(64px)). At 420 dpi that is 168 px, so the result has no
 * detail finer than a few dozen pixels. The layer is therefore drawn on a
 * grid of [step] × [step] pixels, about one tenth of the blur radius, and
 * scaled up with bilinear filtering. This keeps a frame cheap (a few
 * milliseconds) and is the same in the app, the preview, the fallback
 * picture and the screenshot test.
 *
 * Each swirl is drawn alone, blurred alone and then composited
 * (source-over) in draw order, as separate blurred elements would be.
 */
class SwirlLayer(val width: Int, val height: Int, density: Double) {
    /** Blur standard deviation in screen pixels. */
    val blurPx: Double = 64.0 * density

    /** Size of one layer pixel in screen pixels. */
    val step: Int = max(1, floor(blurPx / 10.0).toInt())

    /** Layer size; pixel (i, j) has its centre at screen ((i + 0.5) × step, (j + 0.5) × step). */
    val layerWidth: Int = ceil(width.toDouble() / step).toInt()
    val layerHeight: Int = ceil(height.toDouble() / step).toInt()

    private val sigma = blurPx / step

    /** Content farther than 3 σ outside the screen has no visible effect, so it is cut off. */
    private val pad = ceil(3 * sigma).toInt()
    private val bw = layerWidth + 2 * pad
    private val bh = layerHeight + 2 * pad
    private val boxes = boxSizesForGauss(sigma, 3)

    private val swirl = FloatArray(bw * bh * 4)
    private val scratch = FloatArray(bw * bh * 4)
    private val accum = FloatArray(bw * bh * 4)

    /**
     * Renders the swirls. Returns premultiplied RGBA floats (0..1),
     * [layerWidth] × [layerHeight], row by row. The array is reused by the
     * next call.
     */
    fun render(colours: SkyColours, swirlTimeMillis: Long): FloatArray {
        accum.fill(0f)
        for (s in Swirls.layout(width.toDouble(), height.toDouble(), swirlTimeMillis, colours)) {
            swirl.fill(0f)
            rasterize(s)
            for (box in boxes) {
                boxBlur(swirl, scratch, horizontal = true, radius = (box - 1) / 2)
                boxBlur(scratch, swirl, horizontal = false, radius = (box - 1) / 2)
            }
            // source-over
            var i = 0
            while (i < accum.size) {
                val inv = 1f - swirl[i + 3]
                accum[i] = swirl[i] + accum[i] * inv
                accum[i + 1] = swirl[i + 1] + accum[i + 1] * inv
                accum[i + 2] = swirl[i + 2] + accum[i + 2] * inv
                accum[i + 3] = swirl[i + 3] + accum[i + 3] * inv
                i += 4
            }
        }
        val out = FloatArray(layerWidth * layerHeight * 4)
        for (j in 0 until layerHeight) {
            System.arraycopy(accum, ((j + pad) * bw + pad) * 4, out, j * layerWidth * 4, layerWidth * 4)
        }
        return out
    }

    private fun rasterize(s: SwirlState) {
        val radius = s.size / 2
        val stops = s.colours.map { floatArrayOf((it.r / 255).toFloat(), (it.g / 255).toFloat(), (it.b / 255).toFloat()) }
        val segments = stops.size - 1
        val minI = max(0, floor((s.centerX - radius) / step - 0.5 + pad).toInt())
        val maxI = minOf(bw - 1, ceil((s.centerX + radius) / step - 0.5 + pad).toInt())
        val minJ = max(0, floor((s.centerY - radius) / step - 0.5 + pad).toInt())
        val maxJ = minOf(bh - 1, ceil((s.centerY + radius) / step - 0.5 + pad).toInt())
        for (j in minJ..maxJ) {
            val dy = (j - pad + 0.5) * step - s.centerY
            for (i in minI..maxI) {
                val dx = (i - pad + 0.5) * step - s.centerX
                val d = sqrt(dx * dx + dy * dy)
                // Circle mask with a one-pixel soft edge.
                val coverage = ((radius - d) / step + 0.5).coerceIn(0.0, 1.0)
                if (coverage <= 0.0) continue
                val r: Float
                val g: Float
                val b: Float
                var alpha = coverage * s.opacity
                when (s.kind) {
                    SwirlKind.SWEEP -> {
                        // Angle from 12 o'clock, clockwise (screen y points down).
                        var deg = Math.toDegrees(atan2(dx, -dy)) - s.angleDegrees
                        deg = ((deg % 360.0) + 360.0) % 360.0
                        val pos = deg / 360.0 * segments
                        val k = minOf(pos.toInt(), segments - 1)
                        val f = (pos - k).toFloat()
                        val a = stops[k]
                        val c = stops[k + 1]
                        r = a[0] + (c[0] - a[0]) * f
                        g = a[1] + (c[1] - a[1]) * f
                        b = a[2] + (c[2] - a[2]) * f
                    }
                    SwirlKind.RADIAL -> {
                        // Centre colour to transparent at the edge, interpolated
                        // premultiplied (as CSS does), so the hue stays the same.
                        alpha *= (1.0 - d / radius).coerceIn(0.0, 1.0)
                        r = stops[0][0]
                        g = stops[0][1]
                        b = stops[0][2]
                    }
                }
                val o = (j * bw + i) * 4
                val af = alpha.toFloat()
                swirl[o] = r * af
                swirl[o + 1] = g * af
                swirl[o + 2] = b * af
                swirl[o + 3] = af
            }
        }
    }

    /** Box blur with transparent outside, all four channels, running sums. */
    private fun boxBlur(src: FloatArray, dst: FloatArray, horizontal: Boolean, radius: Int) {
        val lines = if (horizontal) bh else bw
        val len = if (horizontal) bw else bh
        val stride = if (horizontal) 4 else bw * 4
        val norm = 1f / (2 * radius + 1)
        for (line in 0 until lines) {
            val base = if (horizontal) line * bw * 4 else line * 4
            for (c in 0 until 4) {
                var sum = 0f
                for (k in 0..minOf(radius, len - 1)) sum += src[base + k * stride + c]
                for (x in 0 until len) {
                    dst[base + x * stride + c] = sum * norm
                    val add = x + radius + 1
                    val remove = x - radius
                    if (add < len) sum += src[base + add * stride + c]
                    if (remove >= 0) sum -= src[base + remove * stride + c]
                }
            }
        }
    }

    /** Converts a rendered layer to un-premultiplied ARGB ints (for Bitmap.setPixels). */
    fun toArgb(layer: FloatArray, out: IntArray = IntArray(layerWidth * layerHeight)): IntArray {
        for (p in out.indices) {
            val a = layer[p * 4 + 3]
            if (a <= 0f) {
                out[p] = 0
                continue
            }
            fun ch(v: Float) = Math.round(v / a * 255f).coerceIn(0, 255)
            out[p] = (Math.round(a * 255f).coerceIn(0, 255) shl 24) or
                (ch(layer[p * 4]) shl 16) or (ch(layer[p * 4 + 1]) shl 8) or ch(layer[p * 4 + 2])
        }
        return out
    }

    companion object {
        /** Box widths whose repeated application approximates a Gaussian of [sigma] (Kutskir). */
        fun boxSizesForGauss(sigma: Double, n: Int): IntArray {
            val wIdeal = sqrt(12 * sigma * sigma / n + 1)
            var wl = floor(wIdeal).toInt()
            if (wl % 2 == 0) wl--
            val wu = wl + 2
            val mIdeal = (12 * sigma * sigma - n * wl * wl - 4 * n * wl - 3 * n) / (-4 * wl - 4)
            val m = Math.round(mIdeal).toInt()
            return IntArray(n) { if (it < m) wl else wu }
        }
    }
}

/** The whole wallpaper as pixels, in pure Kotlin: gradient, swirls, grain. */
object SkyImage {
    private val grainTile by lazy { Grain.makeTile() }

    /** Opaque ARGB pixels, row by row. */
    fun render(
        width: Int,
        height: Int,
        density: Double,
        colours: SkyColours,
        swirlTimeMillis: Long,
        grain: Boolean,
    ): IntArray {
        val layer = SwirlLayer(width, height, density)
        val swirls = layer.render(colours, swirlTimeMillis)
        val lw = layer.layerWidth
        val lh = layer.layerHeight
        val step = layer.step.toDouble()
        val tile = if (grain) grainTile else null
        val out = IntArray(width * height)
        val sample = FloatArray(4)
        for (y in 0 until height) {
            val g = SkyGradient.colourAt(colours, (y + 0.5) / height)
            val gr = g.r / 255
            val gg = g.g / 255
            val gb = g.b / 255
            val v = ((y + 0.5) / step - 0.5).coerceIn(0.0, lh - 1.0)
            val j0 = minOf(v.toInt(), lh - 2).coerceAtLeast(0)
            val fy = (v - j0).toFloat()
            val j1 = minOf(j0 + 1, lh - 1)
            for (x in 0 until width) {
                val u = ((x + 0.5) / step - 0.5).coerceIn(0.0, lw - 1.0)
                val i0 = minOf(u.toInt(), lw - 2).coerceAtLeast(0)
                val fx = (u - i0).toFloat()
                val i1 = minOf(i0 + 1, lw - 1)
                for (c in 0 until 4) {
                    val a = swirls[(j0 * lw + i0) * 4 + c] + (swirls[(j0 * lw + i1) * 4 + c] - swirls[(j0 * lw + i0) * 4 + c]) * fx
                    val b = swirls[(j1 * lw + i0) * 4 + c] + (swirls[(j1 * lw + i1) * 4 + c] - swirls[(j1 * lw + i0) * 4 + c]) * fx
                    sample[c] = a + (b - a) * fy
                }
                val inv = 1.0 - sample[3]
                var r = sample[0] + gr * inv
                var gg2 = sample[1] + gg * inv
                var b = sample[2] + gb * inv
                if (tile != null) {
                    val n = tile[(y % Grain.TILE) * Grain.TILE + (x % Grain.TILE)]
                    r = Grain.overlay(r, n)
                    gg2 = Grain.overlay(gg2, n)
                    b = Grain.overlay(b, n)
                }
                out[y * width + x] = (0xFF shl 24) or
                    (Math.round(r * 255).toInt().coerceIn(0, 255) shl 16) or
                    (Math.round(gg2 * 255).toInt().coerceIn(0, 255) shl 8) or
                    Math.round(b * 255).toInt().coerceIn(0, 255)
            }
        }
        return out
    }
}

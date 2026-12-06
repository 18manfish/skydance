package org.skydance.wallpaper.sky

enum class SwirlKind { SWEEP, RADIAL }

/**
 * Where a swirl is at one moment. All lengths are in pixels.
 * [angleDegrees] is the start angle of a sweep, from 12 o'clock, clockwise.
 * [colours] are the sweep stops at equal spacing, or the single centre
 * colour of a radial swirl (which fades to transparent at the edge).
 */
data class SwirlState(
    val id: String,
    val kind: SwirlKind,
    val centerX: Double,
    val centerY: Double,
    val size: Double,
    val opacity: Double,
    val angleDegrees: Double,
    val colours: List<Rgb>,
)

object Swirls {
    const val S1_TURN_MILLIS = 80_000L
    const val S4_TURN_MILLIS = 120_000L
    const val S2_DRIFT_MILLIS = 34_000L // one way; back takes the same time
    const val S3_DRIFT_MILLIS = 46_000L

    /** The swirls in draw order (s1, s4, s2, s3) at [timeMillis] of the animation. */
    fun layout(width: Double, height: Double, timeMillis: Long, colours: SkyColours): List<SwirlState> {
        val c0 = colours.c0
        val c1 = colours.c1
        val c2 = colours.c2
        val c3 = colours.c3
        val w = width
        val h = height

        val s1Turn = Math.floorMod(timeMillis, S1_TURN_MILLIS).toDouble() / S1_TURN_MILLIS
        val s4Turn = Math.floorMod(timeMillis, S4_TURN_MILLIS).toDouble() / S4_TURN_MILLIS

        val s1 = SwirlState(
            "s1", SwirlKind.SWEEP, 0.50 * w, 0.50 * h, 1.60 * w, 0.60,
            normalize(40.0 + 360.0 * s1Turn), listOf(c0, c2, c3, c1, c0),
        )
        val s4 = SwirlState(
            "s4", SwirlKind.SWEEP, 0.55 * w, 0.70 * h, 0.90 * w, 0.50,
            normalize(200.0 - 360.0 * s4Turn), listOf(c3, c1, c0, c2, c3),
        )

        val s2Size = 0.55 * w
        val s2 = drift(
            "s2", left = -0.12 * w, top = 0.25 * h, size = s2Size, opacity = 0.80, colour = c3,
            progress = driftProgress(timeMillis, S2_DRIFT_MILLIS),
        )
        val s3Size = 0.50 * w
        val s3 = drift(
            "s3", left = w + 0.12 * w - s3Size, top = -0.25 * h, size = s3Size, opacity = 0.75, colour = c1,
            progress = 1.0 - driftProgress(timeMillis, S3_DRIFT_MILLIS), // phase reversed
        )
        return listOf(s1, s4, s2, s3)
    }

    /** 0 at the start position, 1 at the end position; goes there and back with ease-in-out. */
    fun driftProgress(timeMillis: Long, oneWayMillis: Long): Double {
        val m = Math.floorMod(timeMillis, 2 * oneWayMillis)
        val linear = if (m <= oneWayMillis) m.toDouble() / oneWayMillis else (2 * oneWayMillis - m).toDouble() / oneWayMillis
        return Easing.easeInOut(linear)
    }

    private fun drift(
        id: String, left: Double, top: Double, size: Double, opacity: Double, colour: Rgb, progress: Double,
    ): SwirlState {
        val cx = left + size / 2 + 0.32 * size * progress
        val cy = top + size / 2 - 0.22 * size * progress
        // CSS transform-origin is the centre, so the shape grows around its centre.
        val scaled = size * (1.0 + 0.25 * progress)
        return SwirlState(id, SwirlKind.RADIAL, cx, cy, scaled, opacity, 0.0, listOf(colour))
    }

    private fun normalize(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0
}

/** CSS "ease-in-out": cubic-bezier(0.42, 0, 0.58, 1). */
object Easing {
    private const val X1 = 0.42
    private const val X2 = 0.58

    private fun bezier(t: Double, p1: Double, p2: Double): Double {
        val u = 1 - t
        return 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t
    }

    fun easeInOut(x: Double): Double {
        if (x <= 0.0) return 0.0
        if (x >= 1.0) return 1.0
        var lo = 0.0
        var hi = 1.0
        var t = x
        repeat(60) {
            t = (lo + hi) / 2
            if (bezier(t, X1, X2) < x) lo = t else hi = t
        }
        return bezier(t, 0.0, 1.0)
    }
}

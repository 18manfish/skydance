package org.skydance.wallpaper.sky

import java.time.LocalTime
import java.time.ZonedDateTime

/** An sRGB colour with channels from 0 to 255 (not rounded, so blends stay exact). */
data class Rgb(val r: Double, val g: Double, val b: Double) {
    fun lerp(to: Rgb, f: Double) = Rgb(r + (to.r - r) * f, g + (to.g - g) * f, b + (to.b - b) * f)

    /** Opaque ARGB int, rounded. */
    fun toArgb(): Int {
        fun ch(v: Double) = Math.round(v).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    companion object {
        fun hex(hex: String): Rgb {
            val v = hex.removePrefix("#").toInt(16)
            return Rgb(((v shr 16) and 0xFF).toDouble(), ((v shr 8) and 0xFF).toDouble(), (v and 0xFF).toDouble())
        }
    }
}

/** The four "current colours" c0..c3: gradient stops at 0 %, 33 %, 67 % and 100 % from the top. */
data class SkyColours(val stops: List<Rgb>) {
    init {
        require(stops.size == 4)
    }

    val c0 get() = stops[0]
    val c1 get() = stops[1]
    val c2 get() = stops[2]
    val c3 get() = stops[3]
}

data class Sky(val name: String, val time: LocalTime, val colours: SkyColours)

object Skies {
    private fun sky(time: String, name: String, vararg hex: String) =
        Sky(name, LocalTime.parse(time), SkyColours(hex.map { Rgb.hex(it) }))

    /** The ten skies, in time order. */
    val all: List<Sky> = listOf(
        sky("04:58", "Astronomical Dawn", "#0B1026", "#1B2350", "#3A3F7A", "#6E5A93"),
        sky("06:12", "Blue Hour", "#1E2A5A", "#3E5A9A", "#8FA6CF", "#D7C3D3"),
        sky("06:47", "First Light", "#4B5E9C", "#A58CB8", "#F2A7A0", "#FFD3A5"),
        sky("08:30", "Morning Haze", "#8FB8E0", "#BFD6EC", "#E8EEF3", "#F7EFE2"),
        sky("12:04", "High Noon", "#2D7FD3", "#5FA4E8", "#A9CFF3", "#E9F4FD"),
        sky("15:40", "Afternoon Gold", "#6FA3D8", "#B9C9D9", "#EBD7B1", "#F6C58A"),
        sky("17:55", "Golden Hour", "#F2C14E", "#F29A4A", "#E8644C", "#A63D55"),
        sky("18:22", "Sunset Fire", "#2B1B4A", "#8A2F5E", "#E8554A", "#FFB45E"),
        sky("18:48", "Dusk Violet", "#141B3D", "#3D2C6B", "#8C4F8E", "#E58A86"),
        sky("23:30", "Midnight", "#04060F", "#0A1024", "#14213F", "#22355E"),
    )
}

/** THE BLEND RULE. */
object SkyBlend {
    private const val DAY_SECONDS = 86_400.0

    /** Colours for the local wall-clock time of [time] in its own zone (DST is in the local time). */
    fun coloursAt(time: ZonedDateTime): SkyColours = coloursAt(time.toLocalTime())

    fun coloursAt(time: LocalTime): SkyColours {
        val skies = Skies.all
        val now = time.toSecondOfDay() + time.nano / 1e9
        // The earlier sky: the last one at or before now; before 04:58 it is
        // Midnight of the previous day.
        val index = skies.indexOfLast { it.time.toSecondOfDay() <= now }.let { if (it < 0) skies.lastIndex else it }
        val from = skies[index]
        val to = skies[(index + 1) % skies.size]
        val fromSeconds = from.time.toSecondOfDay().toDouble()
        val span = (to.time.toSecondOfDay() - fromSeconds).let { if (it <= 0) it + DAY_SECONDS else it }
        val elapsed = (now - fromSeconds).let { if (it < 0) it + DAY_SECONDS else it }
        val fraction = elapsed / span
        if (fraction == 0.0) return from.colours
        return SkyColours(from.colours.stops.zip(to.colours.stops) { a, b -> a.lerp(b, fraction) })
    }
}

/** The vertical gradient (CSS angle 180 degrees) with stops at 0, 0.33, 0.67 and 1. */
object SkyGradient {
    val POSITIONS = doubleArrayOf(0.0, 0.33, 0.67, 1.0)

    /** Colour at [t] from 0 (top) to 1 (bottom). */
    fun colourAt(colours: SkyColours, t: Double): Rgb {
        val s = colours.stops
        if (t <= 0.0) return s[0]
        if (t >= 1.0) return s[3]
        var i = 0
        while (i < 2 && t > POSITIONS[i + 1]) i++
        val f = (t - POSITIONS[i]) / (POSITIONS[i + 1] - POSITIONS[i])
        return s[i].lerp(s[i + 1], f)
    }
}

package org.skydance.wallpaper.sky

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Tests for THE BLEND RULE. The expected values are calculated here from the
 * hex colours of the table, independently of the production code.
 */
class SkyBlendTest {

    private val zurich = ZoneId.of("Europe/Zurich")

    // Hex stops copied from the specification.
    private val highNoon = listOf("#2D7FD3", "#5FA4E8", "#A9CFF3", "#E9F4FD")
    private val afternoonGold = listOf("#6FA3D8", "#B9C9D9", "#EBD7B1", "#F6C58A")
    private val midnight = listOf("#04060F", "#0A1024", "#14213F", "#22355E")
    private val astronomicalDawn = listOf("#0B1026", "#1B2350", "#3A3F7A", "#6E5A93")
    private val blueHour = listOf("#1E2A5A", "#3E5A9A", "#8FA6CF", "#D7C3D3")

    private fun channels(hex: String): DoubleArray {
        val v = hex.removePrefix("#").toInt(16)
        return doubleArrayOf(((v shr 16) and 0xFF).toDouble(), ((v shr 8) and 0xFF).toDouble(), (v and 0xFF).toDouble())
    }

    private fun expectedBlend(from: List<String>, to: List<String>, fraction: Double): List<DoubleArray> =
        from.indices.map { i ->
            val a = channels(from[i])
            val b = channels(to[i])
            DoubleArray(3) { c -> a[c] + (b[c] - a[c]) * fraction }
        }

    private fun assertColours(expected: List<DoubleArray>, actual: SkyColours, message: String) {
        val stops = actual.stops
        assertEquals("$message: four stops", 4, stops.size)
        for (i in 0 until 4) {
            assertEquals("$message stop $i red", expected[i][0], stops[i].r, 1e-9)
            assertEquals("$message stop $i green", expected[i][1], stops[i].g, 1e-9)
            assertEquals("$message stop $i blue", expected[i][2], stops[i].b, 1e-9)
        }
    }

    private fun exactly(hexes: List<String>) = hexes.map { channels(it) }

    @Test
    fun atTheTimeOfASkyTheColoursAreExactlyThatSky() {
        assertColours(exactly(highNoon), SkyBlend.coloursAt(LocalTime.of(12, 4, 0)), "12:04:00")
        assertColours(exactly(blueHour), SkyBlend.coloursAt(LocalTime.of(6, 12, 0)), "06:12:00")
        assertColours(exactly(midnight), SkyBlend.coloursAt(LocalTime.of(23, 30, 0)), "23:30:00")
        assertColours(exactly(astronomicalDawn), SkyBlend.coloursAt(LocalTime.of(4, 58, 0)), "04:58:00")
    }

    @Test
    fun at1400TheColoursBlendHighNoonAndAfternoonGold() {
        // 12:04 -> 15:40 is 216 minutes. 12:04 -> 14:00 is 116 minutes.
        val fraction = 116.0 / 216.0
        assertColours(
            expectedBlend(highNoon, afternoonGold, fraction),
            SkyBlend.coloursAt(LocalTime.of(14, 0, 0)),
            "14:00:00",
        )
    }

    @Test
    fun at0200TheColoursBlendMidnightAndDawnOverMidnight() {
        // 23:30 -> 04:58 on the next day is 30 + 298 = 328 minutes.
        // 23:30 -> 02:00 is 30 + 120 = 150 minutes.
        val fraction = 150.0 / 328.0
        assertColours(
            expectedBlend(midnight, astronomicalDawn, fraction),
            SkyBlend.coloursAt(LocalTime.of(2, 0, 0)),
            "02:00:00",
        )
    }

    @Test
    fun justBeforeMidnightTheBlendHasStarted() {
        // 23:59:59 is 29 min 59 s = 1799 s after Midnight; the span is 328 min = 19680 s.
        val fraction = 1799.0 / 19680.0
        assertColours(
            expectedBlend(midnight, astronomicalDawn, fraction),
            SkyBlend.coloursAt(LocalTime.of(23, 59, 59)),
            "23:59:59",
        )
    }

    @Test
    fun springForwardInZurichFollowsTheLocalTime() {
        // 29 March 2026: at 02:00 CET the clocks go to 03:00 CEST.
        // 00:30 UTC = 01:30 CET (before the change).
        val before = ZonedDateTime.ofInstant(Instant.parse("2026-03-29T00:30:00Z"), zurich)
        assertEquals(LocalTime.of(1, 30), before.toLocalTime())
        assertColours(
            expectedBlend(midnight, astronomicalDawn, (30.0 + 90.0) / 328.0),
            SkyBlend.coloursAt(before),
            "29 March 01:30 CET",
        )

        // 01:30 UTC = 03:30 CEST (after the change). One real hour later, but
        // two hours later on the clock. The sky follows the clock.
        val after = ZonedDateTime.ofInstant(Instant.parse("2026-03-29T01:30:00Z"), zurich)
        assertEquals(LocalTime.of(3, 30), after.toLocalTime())
        assertColours(
            expectedBlend(midnight, astronomicalDawn, (30.0 + 210.0) / 328.0),
            SkyBlend.coloursAt(after),
            "29 March 03:30 CEST",
        )

        // 10:04 UTC = 12:04 CEST: exactly High Noon.
        val noon = ZonedDateTime.ofInstant(Instant.parse("2026-03-29T10:04:00Z"), zurich)
        assertColours(exactly(highNoon), SkyBlend.coloursAt(noon), "29 March 12:04 CEST")
    }

    @Test
    fun fallBackInZurichFollowsTheLocalTime() {
        // 25 October 2026: at 03:00 CEST the clocks go back to 02:00 CET.
        // 02:30 local time happens twice; both give the same sky.
        val firstTime = ZonedDateTime.ofInstant(Instant.parse("2026-10-25T00:30:00Z"), zurich)
        val secondTime = ZonedDateTime.ofInstant(Instant.parse("2026-10-25T01:30:00Z"), zurich)
        assertEquals(LocalTime.of(2, 30), firstTime.toLocalTime())
        assertEquals(LocalTime.of(2, 30), secondTime.toLocalTime())
        val expected = expectedBlend(midnight, astronomicalDawn, (30.0 + 150.0) / 328.0)
        assertColours(expected, SkyBlend.coloursAt(firstTime), "25 October 02:30 CEST")
        assertColours(expected, SkyBlend.coloursAt(secondTime), "25 October 02:30 CET")

        // 11:04 UTC = 12:04 CET: exactly High Noon.
        val noon = ZonedDateTime.ofInstant(Instant.parse("2026-10-25T11:04:00Z"), zurich)
        assertColours(exactly(highNoon), SkyBlend.coloursAt(noon), "25 October 12:04 CET")
    }

    @Test
    fun theTableHasTenSkiesInTimeOrder() {
        assertEquals(10, Skies.all.size)
        assertEquals(
            listOf(
                "Astronomical Dawn", "Blue Hour", "First Light", "Morning Haze", "High Noon",
                "Afternoon Gold", "Golden Hour", "Sunset Fire", "Dusk Violet", "Midnight",
            ),
            Skies.all.map { it.name },
        )
        val times = Skies.all.map { it.time }
        assertEquals(times.sorted(), times)
    }
}

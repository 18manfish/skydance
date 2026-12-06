package org.skydance.wallpaper.sky

import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalTime
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Screenshot test of the wallpaper on a 1080 × 2400 screen (density 2.625,
 * 420 dpi) at 06:12, 12:04, 18:22 and 23:30, swirls at the fixed phase,
 * grain on.
 *
 * The reference PNGs are kept in app/src/test/screenshots. To record them
 * again, run:
 *   ./gradlew :app:testDebugUnitTest -Dsky.recordScreenshots=true
 *
 * The image comes from the same pure-Kotlin renderer that the app uses for
 * the "Changing picture" mode and for the preview. See README, "Testing".
 */
class WallpaperScreenshotTest {

    private val dir = File(System.getProperty("sky.screenshotDir") ?: "src/test/screenshots")
    private val record = System.getProperty("sky.recordScreenshots") == "true"

    private fun check(name: String, time: LocalTime) {
        val width = 1080
        val height = 2400
        val pixels = SkyImage.render(
            width = width,
            height = height,
            density = 2.625,
            colours = SkyBlend.coloursAt(time),
            swirlTimeMillis = 0L,
            grain = true,
        )
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, width, height, pixels, 0, width)
        val file = File(dir, "$name.png")
        if (record || !file.exists()) {
            dir.mkdirs()
            ImageIO.write(image, "png", file)
            if (!record) throw AssertionError("No reference for $name; recorded ${file.path}. Run the test again.")
            return
        }
        val reference = ImageIO.read(file)
        assertTrue("size of $name", reference.width == width && reference.height == height)
        var different = 0
        var worst = 0
        for (y in 0 until height) for (x in 0 until width) {
            val a = pixels[y * width + x]
            val b = reference.getRGB(x, y)
            var d = 0
            for (shift in intArrayOf(16, 8, 0)) d = maxOf(d, abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)))
            worst = maxOf(worst, d)
            if (d > 1) different++
        }
        assertTrue("$name: $different pixels differ by more than 1 (worst $worst)", different < width * height / 1000)
    }

    @Test fun blueHour0612() = check("sky_0612_blue_hour", LocalTime.of(6, 12))
    @Test fun highNoon1204() = check("sky_1204_high_noon", LocalTime.of(12, 4))
    @Test fun sunsetFire1822() = check("sky_1822_sunset_fire", LocalTime.of(18, 22))
    @Test fun midnight2330() = check("sky_2330_midnight", LocalTime.of(23, 30))
}

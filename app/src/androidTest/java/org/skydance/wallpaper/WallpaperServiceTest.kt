package org.skydance.wallpaper

import android.app.WallpaperInfo
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.media.ImageReader
import android.service.wallpaper.WallpaperService
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * Instrumented test: the wallpaper service starts and draws a frame.
 * Run on a phone or an emulator: ./gradlew :app:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class WallpaperServiceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun serviceIsDeclaredAsALiveWallpaper() {
        val intent = Intent(WallpaperService.SERVICE_INTERFACE).setPackage(context.packageName)
        val services = context.packageManager.queryIntentServices(intent, PackageManager.GET_META_DATA)
        assertEquals(1, services.size)
        val info = WallpaperInfo(context, services.single())
        assertEquals(SkyWallpaperService::class.java.name, info.serviceName)
    }

    @Test
    fun engineDrawsAFrameOnASurface() {
        val reader = ImageReader.newInstance(108, 240, PixelFormat.RGBA_8888, 2)
        try {
            val before = SkyWallpaperService.framesDrawn.get()
            FrameDrawer(context).draw(reader.surface, 108, 240, nowMillis = System.currentTimeMillis())
            assertTrue(SkyWallpaperService.framesDrawn.get() > before)
            val image = reader.acquireLatestImage()
            assertNotNull("a frame arrived on the surface", image)
            image.use {
                val plane = it.planes[0]
                val buffer = plane.buffer
                // The sky is never fully transparent.
                assertTrue((buffer.get(3).toInt() and 0xFF) == 0xFF)
            }
        } finally {
            reader.close()
        }
    }

    @Test
    fun systemPreviewStartsTheServiceAndItDrawsAFrame() {
        val before = SkyWallpaperService.framesDrawn.get()
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(context, SkyWallpaperService::class.java),
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        UiDevice.getInstance(instrumentation).wakeUp()
        context.startActivity(intent)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
        while (SkyWallpaperService.framesDrawn.get() == before && System.nanoTime() < deadline) {
            Thread.sleep(100)
        }
        UiDevice.getInstance(instrumentation).pressBack()
        assertTrue(
            "the system wallpaper preview started the service and it drew a frame",
            SkyWallpaperService.framesDrawn.get() > before,
        )
    }
}

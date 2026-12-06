package org.skydance.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.WindowManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.skydance.wallpaper.sky.SkyImage
import java.util.concurrent.TimeUnit

/**
 * THE FALLBACK MODE ("Changing picture"): renders the current sky with the
 * swirls at a fixed phase and the grain, at the size of the screen, and sets
 * it for the home screen and the lock screen.
 */
class PictureWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val settings = SkySettings(applicationContext)
        if (settings.mode != Mode.PICTURE) return Result.success()

        val display = applicationContext.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val displayContext = applicationContext.createDisplayContext(display)
        val bounds = displayContext.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val width = bounds.width()
        val height = bounds.height()
        val density = displayContext.resources.displayMetrics.density.toDouble()

        val pixels = SkyImage.render(
            width = width,
            height = height,
            density = density,
            colours = settings.colours(System.currentTimeMillis()),
            swirlTimeMillis = 0L,
            grain = settings.grain,
        )
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        WallpaperManager.getInstance(applicationContext)
            .setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        bitmap.recycle()
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "sky-picture"
        private const val NOW = "sky-picture-now"

        /** Starts or stops the 15-minute task to match the selected mode. */
        fun apply(context: Context, mode: Mode) {
            val work = WorkManager.getInstance(context)
            if (mode == Mode.PICTURE) {
                work.enqueueUniquePeriodicWork(
                    PERIODIC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<PictureWorker>(15, TimeUnit.MINUTES).build(),
                )
                work.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PictureWorker>().build())
            } else {
                work.cancelUniqueWork(PERIODIC)
                work.cancelUniqueWork(NOW)
            }
        }

        /** Sets the picture again now (after a settings change). */
        fun refresh(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PictureWorker>().build())
        }
    }
}

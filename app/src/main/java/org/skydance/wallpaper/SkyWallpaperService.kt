package org.skydance.wallpaper

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import org.skydance.wallpaper.sky.FramePolicy
import java.util.concurrent.atomic.AtomicLong

/**
 * The live wallpaper. It draws only while it is visible: at most 30 frames
 * per second when the swirls move, else once a minute at the start of the
 * minute.
 */
class SkyWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val thread = HandlerThread("sky-render").apply { start() }
        private val render = Handler(thread.looper)
        private val drawer = FrameDrawer(this@SkyWallpaperService)
        private val settings = SkySettings(this@SkyWallpaperService)

        @Volatile private var visible = false
        @Volatile private var width = 0
        @Volatile private var height = 0

        private val frame = Runnable { drawFrame() }

        /** Time, time zone, battery saver: draw again at once. */
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = drawNow()
        }
        private val scaleListener = ValueAnimator.DurationScaleChangeListener { drawNow() }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(false)
            registerReceiver(
                receiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                },
                RECEIVER_NOT_EXPORTED,
            )
            ValueAnimator.registerDurationScaleChangeListener(scaleListener)
            settings.prefs.registerOnSharedPreferenceChangeListener(this)
        }

        override fun onDestroy() {
            visible = false
            render.removeCallbacksAndMessages(null)
            unregisterReceiver(receiver)
            ValueAnimator.unregisterDurationScaleChangeListener(scaleListener)
            settings.prefs.unregisterOnSharedPreferenceChangeListener(this)
            thread.quitSafely()
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) = drawNow()

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (isVisible) drawNow() else render.removeCallbacks(frame)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w
            height = h
            drawNow()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            drawNow()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            render.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        private fun drawNow() {
            render.removeCallbacks(frame)
            render.post(frame)
        }

        private fun drawFrame() {
            if (!visible || width == 0 || height == 0) return
            val moving = drawer.swirlsMove()
            val now = System.currentTimeMillis()
            val holder = surfaceHolder
            try {
                val canvas = holder.lockHardwareCanvas() ?: return
                try {
                    drawer.draw(canvas, width, height, now, moving)
                } finally {
                    holder.unlockCanvasAndPost(canvas)
                }
            } catch (e: IllegalStateException) {
                // The surface went away between the check and the lock.
                Log.w(TAG, "frame skipped", e)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "frame skipped", e)
            }
            if (visible) render.postDelayed(frame, FramePolicy.delayMillis(moving, System.currentTimeMillis()))
        }
    }

    companion object {
        private const val TAG = "SkyWallpaper"

        /** Frames drawn in this process. Used by the instrumented test. */
        val framesDrawn = AtomicLong()
    }
}

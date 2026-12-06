package org.skydance.wallpaper

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.PowerManager
import android.view.Surface
import org.skydance.wallpaper.sky.FramePolicy
import org.skydance.wallpaper.sky.Grain
import org.skydance.wallpaper.sky.SkyGradient
import org.skydance.wallpaper.sky.SwirlLayer

/**
 * Draws one frame on an Android canvas: gradient, swirls (s1, s4, s2, s3),
 * grain. The swirl layer comes from [SwirlLayer]; the GPU scales it up and
 * blends the grain with BlendMode.OVERLAY.
 */
class FrameDrawer(private val context: Context) {
    private val settings = SkySettings(context)
    private val power = context.getSystemService(PowerManager::class.java)
    private val density = context.resources.displayMetrics.density.toDouble()

    private var layer: SwirlLayer? = null
    private var layerBitmap: Bitmap? = null
    private var layerPixels: IntArray? = null

    private val gradientPaint = Paint().apply { isDither = true }
    private val layerPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val grainPaint: Paint by lazy {
        val tile = Bitmap.createBitmap(Grain.makeTileArgb(), Grain.TILE, Grain.TILE, Bitmap.Config.ARGB_8888)
        Paint().apply {
            shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            blendMode = BlendMode.OVERLAY
            alpha = Math.round(Grain.OPACITY * 255).toInt()
        }
    }
    private val dst = RectF()

    /** True if the swirls move now (user setting, battery saver, "Remove animations"). */
    fun swirlsMove(): Boolean = FramePolicy.swirlsMove(
        userWantsMotion = settings.movingSwirls,
        batterySaver = power?.isPowerSaveMode == true,
        animationsRemoved = !ValueAnimator.areAnimatorsEnabled(),
    )

    /** Locks [surface], draws a frame and posts it. */
    fun draw(surface: Surface, width: Int, height: Int, nowMillis: Long) {
        val canvas = surface.lockHardwareCanvas()
        try {
            draw(canvas, width, height, nowMillis, swirlsMove())
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
    }

    fun draw(canvas: Canvas, width: Int, height: Int, nowMillis: Long, moving: Boolean) {
        val colours = settings.colours(nowMillis)

        gradientPaint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            colours.stops.map { it.toArgb() }.toIntArray(),
            SkyGradient.POSITIONS.map { it.toFloat() }.toFloatArray(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(gradientPaint)

        val l = layer?.takeIf { it.width == width && it.height == height }
            ?: SwirlLayer(width, height, density).also {
                layer = it
                layerBitmap = Bitmap.createBitmap(it.layerWidth, it.layerHeight, Bitmap.Config.ARGB_8888)
                layerPixels = IntArray(it.layerWidth * it.layerHeight)
            }
        val pixels = l.toArgb(l.render(colours, if (moving) nowMillis else 0L), layerPixels!!)
        val bitmap = layerBitmap!!
        bitmap.setPixels(pixels, 0, l.layerWidth, 0, 0, l.layerWidth, l.layerHeight)
        dst.set(0f, 0f, (l.layerWidth * l.step).toFloat(), (l.layerHeight * l.step).toFloat())
        canvas.drawBitmap(bitmap, null, dst, layerPaint)

        if (settings.grain) canvas.drawPaint(grainPaint)
        SkyWallpaperService.framesDrawn.incrementAndGet()
    }
}

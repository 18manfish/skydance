package org.skydance.wallpaper

import android.content.Context
import android.content.SharedPreferences
import org.skydance.wallpaper.sky.SkyBlend
import org.skydance.wallpaper.sky.SkyColours
import org.skydance.wallpaper.sky.Skies
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

enum class Mode { LIVE, PICTURE }

/**
 * The app's settings. They are kept in device-protected storage so the live
 * wallpaper can draw the sky before the first unlock after a restart.
 */
class SkySettings(context: Context) {
    val prefs: SharedPreferences = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var mode: Mode
        get() = if (prefs.getString(KEY_MODE, null) == Mode.PICTURE.name) Mode.PICTURE else Mode.LIVE
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    /** "Moving swirls", default off. */
    var movingSwirls: Boolean
        get() = prefs.getBoolean(KEY_MOVING, false)
        set(value) = prefs.edit().putBoolean(KEY_MOVING, value).apply()

    /** Index into [Skies.all], or -1 for "Follow the time of day" (default). */
    var fixedSky: Int
        get() = prefs.getInt(KEY_SKY, -1).takeIf { it in Skies.all.indices } ?: -1
        set(value) = prefs.edit().putInt(KEY_SKY, value).apply()

    /** Grain, default on. */
    var grain: Boolean
        get() = prefs.getBoolean(KEY_GRAIN, true)
        set(value) = prefs.edit().putBoolean(KEY_GRAIN, value).apply()

    /**
     * The current colours. The zone is read again on every call, so a change
     * of time zone or of daylight saving time gives the correct sky at once.
     */
    fun colours(nowMillis: Long): SkyColours {
        val sky = fixedSky
        if (sky >= 0) return Skies.all[sky].colours
        return SkyBlend.coloursAt(ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), ZoneId.systemDefault()))
    }

    companion object {
        const val FILE = "sky"
        const val KEY_MODE = "mode"
        const val KEY_MOVING = "moving_swirls"
        const val KEY_SKY = "sky"
        const val KEY_GRAIN = "grain"
    }
}

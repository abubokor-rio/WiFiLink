package com.wifilink.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StyleRes
import com.wifilink.app.R

/**
 * Owns the light/dark choice without AppCompat's night mode.
 *
 * AppCompat's setDefaultNightMode() recreates the Activity, which is what
 * caused the black flash and the visible delay. Here the choice is just a
 * boolean pref: the Activity applies the matching theme with setTheme() and
 * re-inflates its content view in place — no recreation, no flash.
 */
object Appearance {

    private const val FILE = "wifi_link_settings"
    private const val KEY = "night_v1"

    fun isNight(context: Context): Boolean {
        val store = store(context)
        if (!store.contains(KEY)) {
            // First launch follows the system setting.
            val systemNight = (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return systemNight
        }
        return store.getBoolean(KEY, false)
    }

    fun flip(context: Context) {
        store(context).edit().putBoolean(KEY, !isNight(context)).apply()
    }

    @StyleRes
    fun themeRes(context: Context): Int =
        if (isNight(context)) R.style.Theme_WiFiLink_Night else R.style.Theme_WiFiLink

    /** Icon showing the theme a tap will switch TO. */
    fun iconFor(context: Context): Int =
        if (isNight(context)) R.drawable.sun_link else R.drawable.moon_link

    private fun store(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

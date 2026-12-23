package ru.romas.nothingschedule

import android.content.Context
import android.content.SharedPreferences

object Preferences {
    private fun appearance(context: Context): SettingsStore.Store = SettingsStore.of(context,"appearance")
    @JvmStatic fun welcomeAccepted(context: Context) = appearance(context).getBoolean("welcome_accepted", false)
    @JvmStatic fun acceptWelcome(context: Context) = appearance(context).edit().putBoolean("welcome_accepted", true).apply()
    @JvmStatic fun theme(context: Context) = ThemeCatalog.normalize(appearance(context).getInt("theme", 0))
    @JvmStatic fun setTheme(context: Context, theme: Int) = appearance(context).edit().putInt("theme", theme).apply()
    @JvmStatic fun widgetTheme(context: Context, id: Int) = appearance(context).getInt("widget_theme_$id", -1).let { if (it < 0) -1 else ThemeCatalog.normalize(it) }
    @JvmStatic fun setWidgetTheme(context: Context, id: Int, theme: Int) = appearance(context).edit().putInt("widget_theme_$id", theme).apply()
    @JvmStatic fun showWidgetDetails(context: Context, id: Int) = appearance(context).getBoolean("widget_details_$id", true)
    @JvmStatic fun setWidgetDetails(context: Context, id: Int, show: Boolean) = appearance(context).edit().putBoolean("widget_details_$id", show).apply()
    @JvmStatic fun forgetWidget(context: Context, id: Int) = appearance(context).edit().remove("widget_theme_$id").remove("widget_details_$id").apply()
    @JvmStatic fun textScale(context: Context) = appearance(context).getFloat("text_scale", 1f)
    @JvmStatic fun setTextScale(context: Context, scale: Float) = appearance(context).edit().putFloat("text_scale", scale).apply()
    @JvmStatic fun interval(context: Context) = appearance(context).getInt("interval", 30)
    @JvmStatic fun setInterval(context: Context, minutes: Int) = appearance(context).edit().putInt("interval", minutes).apply()
    @JvmStatic fun notification(context: Context, key: String) = appearance(context).getBoolean(key, false)
    @JvmStatic fun setNotification(context: Context, key: String, enabled: Boolean) = appearance(context).edit().putBoolean(key, enabled).apply()
    @JvmStatic fun glanceEnabled(context: Context) = appearance(context).getBoolean("glance_renderer", false)
    @JvmStatic fun setGlanceEnabled(context: Context, enabled: Boolean) = appearance(context).edit().putBoolean("glance_renderer",enabled).apply()
}
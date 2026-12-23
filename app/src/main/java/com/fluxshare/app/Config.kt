package com.fluxshare.app

import android.content.SharedPreferences
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.util.Locale

/** (colour for dark theme) to (colour for light theme) */
val ACCENTS = listOf(
    Color(0xFF7CB8FF) to Color(0xFF1F5FE6),
    Color(0xFF6EE7B7) to Color(0xFF047857),
    Color(0xFFC4A1FF) to Color(0xFF6D28D9),
    Color(0xFFFF9EC1) to Color(0xFFD1246B),
    Color(0xFFFFB870) to Color(0xFFC2560C),
    Color(0xFFB8C2D1) to Color(0xFF4B5563),
)

/** User preferences. Change them through [edit] so they are saved. */
object Config {
    private lateinit var prefs: SharedPreferences
    var theme by mutableStateOf(0)
    var lang by mutableStateOf("en")
    var accent by mutableStateOf(0)
    var deviceName by mutableStateOf("")
    var intro by mutableStateOf(true)
    var haptics by mutableStateOf(true)
    var keepOn by mutableStateOf(true)
    var columns by mutableStateOf(4)
    var systemApps by mutableStateOf(false)

    fun load(p: SharedPreferences) {
        prefs = p
        val device = Locale.getDefault().language
        theme = p.getInt("theme", 0)
        lang = p.getString("lang", null) ?: if (LANGUAGES.any { it.first == device }) device else "en"
        accent = p.getInt("accent", 0)
        deviceName = p.getString("name", "") ?: ""
        intro = p.getBoolean("splash", true)
        haptics = p.getBoolean("haptics", true)
        keepOn = p.getBoolean("keepOn", true)
        columns = p.getInt("columns", 4).coerceIn(3, 5)
        systemApps = p.getBoolean("systemApps", false)
    }

    fun edit(change: Config.() -> Unit) {
        change()
        prefs.edit()
            .putInt("theme", theme).putString("lang", lang).putInt("accent", accent)
            .putString("name", deviceName).putBoolean("splash", intro).putBoolean("haptics", haptics)
            .putBoolean("keepOn", keepOn).putInt("columns", columns).putBoolean("systemApps", systemApps)
            .apply()
    }
}

fun buzz(view: View) {
    if (Config.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}

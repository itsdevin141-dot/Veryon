package com.movtery.zalithlauncher.ui.theme

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import com.movtery.zalithlauncher.setting.AllSettings

object ThemeManager {
    const val THEME_RED = "red"
    const val THEME_YELLOW = "yellow"
    const val THEME_GREEN = "green"
    const val THEME_OCEAN = "ocean"

    data class ThemeColors(
        val background: Int,
        val menuTop: Int,
        val accent: Int,
        val text: Int,
        val iconColor: Int
    )

    fun getCurrentTheme(): String = AllSettings.launcherTheme.getValue()

    fun setTheme(theme: String) {
        AllSettings.launcherTheme.put(theme).save()
    }

    fun getThemeColors(theme: String = getCurrentTheme()): ThemeColors = when (theme) {
        THEME_OCEAN -> ThemeColors(
            background = Color.parseColor("#061B2B"),
            menuTop = Color.parseColor("#075985"),
            accent = Color.parseColor("#0EA5E9"),
            text = Color.parseColor("#E0F7FF"),
            iconColor = Color.parseColor("#38BDF8")
        )
        THEME_RED -> ThemeColors(
            background = Color.parseColor("#1A0A0A"),
            menuTop = Color.parseColor("#8B0000"),
            accent = Color.parseColor("#CC0000"),
            text = Color.parseColor("#FFE0E0"),
            iconColor = Color.parseColor("#FF6B6B")
        )
        THEME_YELLOW -> ThemeColors(
            background = Color.parseColor("#1A1500"),
            menuTop = Color.parseColor("#8B7000"),
            accent = Color.parseColor("#CCA000"),
            text = Color.parseColor("#FFF5D0"),
            iconColor = Color.parseColor("#FFD700")
        )
        THEME_GREEN -> ThemeColors(
            background = Color.parseColor("#0A1A0A"),
            menuTop = Color.parseColor("#006B00"),
            accent = Color.parseColor("#008B00"),
            text = Color.parseColor("#D0FFD0"),
            iconColor = Color.parseColor("#00CC00")
        )
        else -> getThemeColors(THEME_OCEAN)
    }

    fun applyThemeToView(view: android.view.View, theme: String = getCurrentTheme()) {
        val colors = getThemeColors(theme)
        view.setBackgroundColor(colors.background)
    }
}

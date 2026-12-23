package com.dxjzjj.kgconcept.autosign.ui

import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * Appearance preferences shared by the settings screen, the top bar and the
 * bottom bar, so all three always reflect the same switches.
 */
class AppearanceState(private val prefs: SharedPreferences) {

    /** Light / dark / follow-system, before the Monet switch is applied. */
    var scheme by mutableStateOf(
        when (prefs.getString(KEY_SCHEME, null)) {
            ColorSchemeMode.Light.name -> ColorSchemeMode.Light
            ColorSchemeMode.Dark.name -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        })

    /** Take the palette from the wallpaper (Monet). */
    var monet by mutableStateOf(prefs.getBoolean(KEY_MONET, false))

    /**
     * Manual seed colour. It exists because several ROMs (MIUI/HyperOS among
     * them) ship without the wallpaper palette provider, so Monet can only fall
     * back to the stock Android palette there. When this switch is on, the
     * palette is generated from [customColor] instead of the wallpaper.
     */
    var customColorEnabled by mutableStateOf(prefs.getBoolean(KEY_CUSTOM_COLOR_ON, false))

    /** The seed currently driving the palette, always fully opaque. */
    var customColor by mutableStateOf(Color(prefs.getInt(KEY_CUSTOM_COLOR, DEFAULT_CUSTOM_COLOR)))

    /**
     * The seed the picker is showing right now.
     *
     * It is deliberately separate from [customColor]: recolouring the whole tree
     * (every blur, lens and glass layer included) once per drag frame is what
     * makes a live picker feel like it is stuttering. The swatch and the hex
     * label follow this value immediately, and the palette is rebuilt when the
     * finger rests, via [applyCustomColor].
     */
    var editingColor by mutableStateOf(customColor)

    /** How the bars treat their backdrop. Needs Android 12 for real blur. */
    var barEffect by mutableStateOf(
        BarEffect.of(prefs.getString(KEY_BAR_EFFECT, null)))

    /** Floating pill bar instead of an opaque one. */
    var floatingBar by mutableStateOf(prefs.getBoolean(KEY_FLOATING, true))

    fun saveScheme(mode: ColorSchemeMode) {
        scheme = mode
        prefs.edit().putString(KEY_SCHEME, mode.name).apply()
    }

    fun saveMonet(enabled: Boolean) {
        monet = enabled
        val editor = prefs.edit().putBoolean(KEY_MONET, enabled)
        if (enabled) {
            customColorEnabled = false
            editor.putBoolean(KEY_CUSTOM_COLOR_ON, false)
        }
        editor.apply()
    }

    /**
     * Switches the manual seed on or off. Turning it on clears the wallpaper
     * switch: the two are alternative sources for the same palette, and leaving
     * both on would show two checked switches that do the same thing.
     */
    fun saveCustomColorEnabled(enabled: Boolean) {
        customColorEnabled = enabled
        val editor = prefs.edit().putBoolean(KEY_CUSTOM_COLOR_ON, enabled)
        if (enabled) {
            monet = false
            editor.putBoolean(KEY_MONET, false)
        }
        editor.apply()
    }

    /**
     * Picker callback. Records the drag without repainting the whole theme.
     *
     * Alpha is kept as dragged so the picker's own alpha slider does not snap
     * back under the finger; [applyCustomColor] drops it before the palette is
     * rebuilt, because a translucent seed only yields a washed-out grey set.
     */
    fun previewCustomColor(color: Color) {
        editingColor = color
    }

    /** Pushes the dragged colour into the palette and saves it. */
    fun applyCustomColor() {
        saveCustomColor(editingColor, syncEditor = false)
    }

    /** One-shot change (a preset tap, or a programmatic reset). */
    fun saveCustomColor(color: Color, syncEditor: Boolean = true) {
        val opaque = color.copy(alpha = 1f)
        if (syncEditor) editingColor = opaque
        if (opaque.toArgb() == customColor.toArgb()) {
            persistCustomColor()
            return
        }
        customColor = opaque
        persistCustomColor()
    }

    /** Writes [customColor] if it differs from what is on disk. */
    fun persistCustomColor() {
        val next = customColor.toArgb()
        if (prefs.getInt(KEY_CUSTOM_COLOR, DEFAULT_CUSTOM_COLOR) == next) return
        prefs.edit().putInt(KEY_CUSTOM_COLOR, next).apply()
    }

    fun saveBarEffect(effect: BarEffect) {
        barEffect = effect
        prefs.edit().putString(KEY_BAR_EFFECT, effect.name).apply()
    }

    fun saveFloatingBar(enabled: Boolean) {
        floatingBar = enabled
        prefs.edit().putBoolean(KEY_FLOATING, enabled).apply()
    }

    val isDarkNow: Boolean
        get() = when (scheme) {
            ColorSchemeMode.Dark -> true
            ColorSchemeMode.Light -> false
            else -> false // resolved against the system in rememberThemeController
        }

    /**
     * Maps the switches onto one Miuix mode. The Monet variants mirror the plain
     * ones, so switching the palette source keeps the light/dark choice.
     *
     * A custom colour also needs a Monet* mode: those are the only modes where
     * [ThemeController] looks at `keyColor` at all, and a custom colour is
     * exactly "Monet, but with a seed I chose".
     */
    val effectiveMode: ColorSchemeMode
        get() = when (scheme) {
            ColorSchemeMode.Light -> if (dynamicPalette) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
            ColorSchemeMode.Dark -> if (dynamicPalette) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
            else -> if (dynamicPalette) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        }

    /** Either palette source turns the generated palette on; custom wins. */
    val dynamicPalette: Boolean
        get() = customColorEnabled || monet

    /**
     * The seed handed to Miuix, or null to let the platform palette drive it.
     *
     * Null matters: [ThemeController] only calls the platform in Monet mode when
     * `keyColor` is null. A non-null [Color.Unspecified] is not null, so it used
     * to generate a palette out of transparent black — which is why wallpaper
     * colouring looked like the stock grey no matter what the wallpaper was.
     */
    val themeKeyColor: Color?
        get() = if (customColorEnabled) customColor else null

    companion object {
        const val KEY_SCHEME = "theme_scheme"
        const val KEY_MONET = "theme_monet"
        const val KEY_BAR_EFFECT = "theme_bar_effect"
        const val KEY_FLOATING = "theme_floating_bar"
        const val KEY_CUSTOM_COLOR_ON = "theme_custom_color_on"
        const val KEY_CUSTOM_COLOR = "theme_custom_color"

        /** Miuix blue, a sane starting seed for "my wallpaper is blue". */
        val DEFAULT_CUSTOM_COLOR = 0xFF3482FF.toInt()
    }
}

/** Builds the controller MiuixTheme needs from the current switches. */
@Composable
fun rememberThemeController(state: AppearanceState): ThemeController {
    val systemDark = isSystemInDarkTheme()
    val dark = when (state.scheme) {
        ColorSchemeMode.Dark -> true
        ColorSchemeMode.Light -> false
        else -> systemDark
    }
    val mode = state.effectiveMode
    val keyColor = state.themeKeyColor
    return remember(mode, dark, keyColor) {
        ThemeController(
            colorSchemeMode = mode,
            lightColors = lightColorScheme(),
            darkColors = darkColorScheme(),
            keyColor = keyColor,
            isDark = dark,
        )
    }
}

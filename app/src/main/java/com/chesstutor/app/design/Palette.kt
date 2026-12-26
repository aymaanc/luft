package com.chesstutor.app.design

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Light or dark. [SYSTEM] follows the phone's setting (the default). */
enum class Appearance(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    ;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        val DEFAULT = SYSTEM

        fun fromName(name: String?): Appearance = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Every colour role in one mode, as plain ARGB values so they can be tested on
 * the JVM. Compose code reads them through [CtColors]. Values come from
 * `docs/design-language.md` section 2.
 */
data class CtPalette(
    val dark: Boolean,
    val bg: Long,
    /** Tiles, chips, list rows and secondary buttons. */
    val surface: Long,
    /** Hero cards, dialogs and bubbles. */
    val raised: Long,
    val line: Long,
    /** Progress tracks and switches that are off. Text and text2 may sit on it. */
    val track: Long,
    val text: Long,
    val text2: Long,
    /** Icons, progress, selection and the odd accent word. */
    val accent: Long,
    val onAccent: Long,
    /** The main button of a screen. */
    val primary: Long,
    val onPrimary: Long,
    val navPill: Long,
    val navIcon: Long,
    val success: Long,
    val onSuccess: Long,
    val error: Long,
    val onError: Long,
    /** A switch's track when it is off (the white knob marks it). */
    val switchOff: Long,
) {
    /** Text colour and the backgrounds it is allowed on. Tested to meet WCAG AA (4.5:1). */
    val textPairs: List<Pair<Long, List<Long>>>
        get() = listOf(
            text to listOf(bg, surface, raised, track),
            text2 to listOf(bg, surface, raised, track),
            accent to listOf(bg, surface, raised),
            success to listOf(bg, surface, raised),
            error to listOf(bg, surface, raised),
            onPrimary to listOf(primary),
            onAccent to listOf(accent),
            onSuccess to listOf(success),
            onError to listOf(error),
            navIcon to listOf(navPill),
            // Selected chips draw their label in the background colour on a full accent fill,
            // and the eval bar labels White's share (drawn in text) in the background colour.
            bg to listOf(text, accent, success, error),
        )
}

object Palette {
    val LIGHT = CtPalette(
        dark = false,
        bg = 0xFFFFFFFF, surface = 0xFFF3F3F3, raised = 0xFFFFFFFF, line = 0xFFE7E7E7, track = 0xFFE7E7E7,
        text = 0xFF0A0A0A, text2 = 0xFF5F5F5F,
        accent = 0xFF0A0A0A, onAccent = 0xFFFFFFFF,
        primary = 0xFF0A0A0A, onPrimary = 0xFFFFFFFF,
        navPill = 0xFFEDEDED, navIcon = 0xFF0A0A0A,
        success = 0xFF1F7A4A, onSuccess = 0xFFFFFFFF,
        error = 0xFFC0392B, onError = 0xFFFFFFFF,
        switchOff = 0xFFCFCFCF,
    )
    val DARK = CtPalette(
        dark = true,
        bg = 0xFF000000, surface = 0xFF121212, raised = 0xFF141414, line = 0xFF242424, track = 0xFF2A2A2A,
        text = 0xFFF5F5F5, text2 = 0xFFA0A0A0,
        accent = 0xFFF5F5F5, onAccent = 0xFF000000,
        primary = 0xFFF5F5F5, onPrimary = 0xFF000000,
        navPill = 0xFF262626, navIcon = 0xFFF5F5F5,
        success = 0xFF6CC08E, onSuccess = 0xFF000000,
        error = 0xFFEC7A6A, onError = 0xFF000000,
        switchOff = 0xFF3A3A3A,
    )
    val ALL: List<CtPalette> = listOf(LIGHT, DARK)

    fun of(dark: Boolean): CtPalette = if (dark) DARK else LIGHT

    /** WCAG 2.x contrast ratio between two opaque ARGB colours (1.0 to 21.0). */
    fun contrastRatio(a: Long, b: Long): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    fun relativeLuminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}

/**
 * The colours of the metal icons (D64), for a page that belongs to one of them: a clock's stats
 * take its metal's colour for the graph and the glow behind the icon. The same in every theme;
 * each mode has its own shade so lines and marks keep 3:1 on its backgrounds (PaletteContrastTest).
 */
enum class MetalHue(val light: Long, val dark: Long) {
    GOLD(0xFF8F6608, 0xFFE8BC3E),
    EMBER(0xFFB1431C, 0xFFF0814F),
    JADE(0xFF1B7D48, 0xFF4CC985),
    TEAL(0xFF137872, 0xFF45C7BC),
    COBALT(0xFF2459C4, 0xFF6E9CF5),
    VIOLET(0xFF6B42D6, 0xFFA88EFB),
    ;

    fun of(dark: Boolean): Long = if (dark) this.dark else light
}

/**
 * Move-grade colours (design language section 2), the same in every theme. Each grade has a
 * fill for badges and the board tint, an ink for the symbol on that fill, and a text colour for
 * the grade written on the page. In light mode the text colours are darker shades of the fills,
 * because the fills themselves are too light to read as text (all tested in PaletteContrastTest).
 */
enum class GradeColor(
    val lightFill: Long,
    val lightInk: Long,
    val lightText: Long,
    val darkFill: Long,
    val darkInk: Long,
    /** Best, excellent, good, book, forced and miss carry an icon, not a symbol: their ink only needs 3:1. */
    val iconOnly: Boolean = false,
) {
    BRILLIANT(0xFF1C8AA3, 0xFF13110E, 0xFF166E82, 0xFF4CC3D9, 0xFF13110E),
    GREAT(0xFF4769CC, 0xFFFFFFFF, 0xFF395EC8, 0xFF8AA4F0, 0xFF13110E),
    BEST(0xFF2E8650, 0xFFFFFFFF, 0xFF277144, 0xFF6CC08E, 0xFF13110E, iconOnly = true),
    EXCELLENT(0xFF4C9A62, 0xFFFFFFFF, 0xFF356E45, 0xFF86C99B, 0xFF13110E, iconOnly = true),
    GOOD(0xFF6A8D71, 0xFF13110E, 0xFF506A55, 0xFF93AE98, 0xFF13110E, iconOnly = true),
    BOOK(0xFF8A7356, 0xFFFFFFFF, 0xFF746148, 0xFFB59E80, 0xFF13110E, iconOnly = true),
    FORCED(0xFF7F7F7F, 0xFFFFFFFF, 0xFF626262, 0xFFB3B3B3, 0xFF13110E, iconOnly = true),
    INACCURACY(0xFFB07A0C, 0xFF13110E, 0xFF855C09, 0xFFE8B44A, 0xFF13110E),
    MISS(0xFFC2416E, 0xFFFFFFFF, 0xFFAD3962, 0xFFF07AA0, 0xFF13110E, iconOnly = true),
    MISTAKE(0xFFC9601A, 0xFF13110E, 0xFFA04D15, 0xFFEE8B4A, 0xFF13110E),
    BLUNDER(0xFFBF3728, 0xFFFFFFFF, 0xFFB93527, 0xFFEC6A5C, 0xFF13110E),
    ;

    fun fill(dark: Boolean): Long = if (dark) darkFill else lightFill
    fun ink(dark: Boolean): Long = if (dark) darkInk else lightInk
    /** Dark backgrounds read the fill itself as text. */
    fun text(dark: Boolean): Long = if (dark) darkFill else lightText
}

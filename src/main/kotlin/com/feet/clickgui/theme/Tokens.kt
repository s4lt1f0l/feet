package com.feet.clickgui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.feet.clickgui.ClickGUIModule
import com.feet.utils.render.Corners
import net.minecraft.util.ARGB

/**
 * Design tokens for the Feet GUI. All colors are ARGB ints.
 *
 * Surfaces step up in elevation (base → raised → overlay). The accent is the user's
 * Click GUI color and is only used for "on" state, selection and focus.
 */
object Tokens {

    // Surfaces
    const val BASE = 0xF2111317.toInt()
    const val RAISED = 0xFF191B20.toInt()
    const val OVERLAY = 0xFF22252B.toInt()
    const val CONTROL = 0xFF2A2E35.toInt()
    const val CONTROL_HOVER = 0xFF343943.toInt()
    const val LINE = 0xFF2C3038.toInt()
    const val SCRIM = 0x99000000.toInt()
    const val SHADOW = 0x80000000.toInt()

    // Text
    const val TEXT = 0xFFF2F3F5.toInt()
    const val TEXT_SECONDARY = 0xB3F2F3F5.toInt()
    const val TEXT_MUTED = 0x73F2F3F5.toInt()

    // Status
    const val DANGER = 0xFFE5484D.toInt()
    const val WARNING = 0xFFF5A524.toInt()
    const val SUCCESS = 0xFF3DD68C.toInt()

    val accent: Int get() = ClickGUIModule.clickGUIColor.rgba or (0xFF shl 24)
    val accentSoft: Int get() = alpha(accent, 0.18f)
    val accentHover: Int get() = mix(accent, 0xFFFFFFFF.toInt(), 0.15f)

    // Spacing (4px grid)
    const val S1 = 2
    const val S2 = 4
    const val S3 = 8
    const val S4 = 12
    const val S5 = 16

    // Sizes
    const val ROW_HEIGHT = 20
    const val CONTROL_HEIGHT = 14
    const val TEXT_HEIGHT = 8

    // Radii
    const val R_SMALL = 3f
    const val R_MEDIUM = 5f
    const val R_LARGE = 8f
    val SMALL = Corners(R_SMALL)
    val MEDIUM = Corners(R_MEDIUM)
    val LARGE = Corners(R_LARGE)

    // Motion (ms)
    const val FAST = 120
    const val NORMAL = 160
    const val SLOW = 200

    fun alpha(color: Int, factor: Float): Int =
        ARGB.color((ARGB.alpha(color) * factor.coerceIn(0f, 1f)).toInt(), color)

    fun mix(from: Int, to: Int, progress: Float): Int = ARGB.srgbLerp(progress.coerceIn(0f, 1f), from, to)
}

/** Width available to a setting row. Settings read this instead of a hardcoded width. */
val LocalRowWidth = staticCompositionLocalOf { 160 }

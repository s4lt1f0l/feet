package com.feet.utils.ui

import com.feet.FeetMod.mc
import com.feet.clickgui.ClickGUIModule
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FontDescription
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence

/** Font choice for Feet's menus (Click GUI, HUD editor). HUDs and world text always use Minecraft's font. */
enum class FontChoice {
    NOTO_SANS, MINECRAFT;

    override fun toString() = when (this) {
        NOTO_SANS -> "Noto Sans Bold"
        MINECRAFT -> "Minecraft"
    }
}

/**
 * Measures and draws menu text in the font picked in Click GUI settings. Noto Sans Bold is bundled as a TTF font provider
 * (assets/feet/font/noto_sans_bold_N.json). Every menu text call goes through here so measuring and drawing always agree.
 */
object GuiFont {
    /**
     * One font definition per oversample (noto_sans_bold_1 .. noto_sans_bold_6): Minecraft draws TTF glyph bitmaps without smoothing,
     * so the bitmap must be rasterized at the real screen scale. A bigger bitmap shrunk with nearest sampling drops
     * thin strokes (letters look hollow / broken); a smaller one looks blurry.
     */
    private val NOTO_SANS: Array<FontDescription> = Array(MAX_OVERSAMPLE) { i ->
        FontDescription.Resource(Identifier.fromNamespaceAndPath("feet", "noto_sans_bold_${i + 1}"))
    }

    val active: Boolean get() = ClickGUIModule.font == FontChoice.NOTO_SANS

    /** Screen pixels per GUI pixel of the menu being drawn: Click GUI Size in the Click GUI, GUI Scale elsewhere. */
    private fun pixelScale(): Int {
        val scale = if (mc.gui.screen() === com.feet.clickgui.ClickGUI) ClickGUIModule.clickGuiScale.toDouble()
        else mc.window.guiScale.toDouble()
        return Math.round(scale).toInt().coerceIn(1, MAX_OVERSAMPLE)
    }

    fun component(text: String): Component =
        if (active) Component.literal(text).withStyle { it.withFont(NOTO_SANS[pixelScale() - 1]) } else Component.literal(text)

    fun width(text: String): Int = if (active) mc.font.width(component(text)) else mc.font.width(text)

    fun width(text: FormattedCharSequence): Int = mc.font.width(text)

    /** Word-wrapped lines of [text], already in the menu font. */
    fun split(text: String, width: Int): List<FormattedCharSequence> = mc.font.split(component(text), width)
}

private const val MAX_OVERSAMPLE = 6

fun GuiGraphicsExtractor.guiText(text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) {
    if (GuiFont.active) text(mc.font, GuiFont.component(text), x, y, color, shadow)
    else text(mc.font, text, x, y, color, shadow)
}

fun GuiGraphicsExtractor.guiText(text: FormattedCharSequence, x: Int, y: Int, color: Int, shadow: Boolean = false) {
    text(mc.font, text, x, y, color, shadow)
}

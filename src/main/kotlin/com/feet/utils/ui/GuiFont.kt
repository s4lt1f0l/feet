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
    INTER, MINECRAFT;

    override fun toString() = when (this) {
        INTER -> "Inter"
        MINECRAFT -> "Minecraft"
    }
}

/**
 * Measures and draws menu text in the font picked in Click GUI settings. Inter is bundled as a TTF font provider
 * (assets/feet/font/inter.json). Every menu text call goes through here so measuring and drawing always agree.
 */
object GuiFont {
    private val INTER: FontDescription = FontDescription.Resource(Identifier.fromNamespaceAndPath("feet", "inter"))

    val active: Boolean get() = ClickGUIModule.font == FontChoice.INTER

    fun component(text: String): Component =
        if (active) Component.literal(text).withStyle { it.withFont(INTER) } else Component.literal(text)

    fun width(text: String): Int = if (active) mc.font.width(component(text)) else mc.font.width(text)

    fun width(text: FormattedCharSequence): Int = mc.font.width(text)

    /** Word-wrapped lines of [text], already in the menu font. */
    fun split(text: String, width: Int): List<FormattedCharSequence> = mc.font.split(component(text), width)
}

fun GuiGraphicsExtractor.guiText(text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) {
    if (GuiFont.active) text(mc.font, GuiFont.component(text), x, y, color, shadow)
    else text(mc.font, text, x, y, color, shadow)
}

fun GuiGraphicsExtractor.guiText(text: FormattedCharSequence, x: Int, y: Int, color: Int, shadow: Boolean = false) {
    text(mc.font, text, x, y, color, shadow)
}

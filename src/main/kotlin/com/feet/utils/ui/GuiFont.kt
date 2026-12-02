package com.feet.utils.ui

import com.feet.FeetMod.mc
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence

/** Measures menu text (Click GUI, HUD editor) in Minecraft's font. Every menu text call goes through here. */
object GuiFont {
    fun width(text: String): Int = mc.font.width(text)

    fun width(text: FormattedCharSequence): Int = mc.font.width(text)

    /** Word-wrapped lines of [text]. */
    fun split(text: String, width: Int): List<FormattedCharSequence> = mc.font.split(Component.literal(text), width)
}

fun GuiGraphicsExtractor.guiText(text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) {
    text(mc.font, text, x, y, color, shadow)
}

fun GuiGraphicsExtractor.guiText(text: FormattedCharSequence, x: Int, y: Int, color: Int, shadow: Boolean = false) {
    text(mc.font, text, x, y, color, shadow)
}

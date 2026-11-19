package com.feet.features.impl.skyblock

import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.features.Module
import com.feet.utils.ChromaTextColor
import com.feet.utils.Color
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.TextColor
import net.minecraft.util.Mth
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object Clock : Module(
    name = "Clock",
    description = "Shows the time each chat message was received."
) {
    private val format by SelectorSetting("Format", TimeFormat.HOUR_24, "How the timestamp is written.")
    private val colorMode by SelectorSetting("Color Mode", ColorMode.STATIC, "Single color or animated rainbow.")
    private val color by ColorSetting("Color", Color(170, 170, 170), desc = "Color of the timestamp.")
        .withDependency { colorMode == ColorMode.STATIC }
    private val chromaSpeed by NumberSetting("Chroma Speed", 3f, 1.0..10.0, 0.5, desc = "How fast the rainbow cycles.")
        .withDependency { colorMode == ColorMode.CHROMA }
    private val chromaWave by NumberSetting("Chroma Wave", 4f, 0.0..20.0, 1.0, desc = "Hue shift between characters. 0 = whole timestamp same color.")
        .withDependency { colorMode == ColorMode.CHROMA }

    @Suppress("unused")
    private enum class TimeFormat(private val label: String, val formatter: DateTimeFormatter) {
        HOUR_24("24h [HH:mm]", DateTimeFormatter.ofPattern("HH:mm", Locale.US)),
        HOUR_12("12h [h:mm AM]", DateTimeFormatter.ofPattern("h:mm a", Locale.US));

        override fun toString() = label
    }

    private enum class ColorMode { STATIC, CHROMA }

    /**
     * One marker TextColor per character position. Distinct RGB values keep adjacent
     * characters from being merged into one style run; TextColorMixin swaps in the live color.
     */
    private val chromaMarkers: List<TextColor> = List(16) { i ->
        TextColor.fromRgb(i).also { (it as ChromaTextColor).`feet$setChromaIndex`(i) }
    }

    /** Called from TextColorMixin every time a chroma marker color is read (i.e. every frame it is drawn). */
    @JvmStatic
    fun chromaColor(index: Int): Int {
        val hue = (System.currentTimeMillis() % 100_000L) / 1000f * chromaSpeed * 0.1f - index * chromaWave * 0.01f
        return Mth.hsvToRgb(hue - Mth.floor(hue), 0.8f, 1f) and 0xFFFFFF
    }

    /** Called from ChatComponentMixin for every message added to chat. */
    @JvmStatic
    fun addTimestamp(message: Component): Component {
        if (!enabled) return message
        val text = "[${LocalTime.now().format(format.formatter)}] "
        val stamp: MutableComponent = when (colorMode) {
            ColorMode.STATIC -> Component.literal(text).withColor(color.rgba and 0xFFFFFF)
            ColorMode.CHROMA -> Component.empty().also { root ->
                text.forEachIndexed { i, c ->
                    val marker = chromaMarkers[i.coerceAtMost(chromaMarkers.lastIndex)]
                    root.append(Component.literal(c.toString()).withStyle { it.withColor(marker) })
                }
            }
        }
        return Component.empty().append(stamp).append(message)
    }
}

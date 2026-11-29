package com.feet.clickgui.settings.impl

import androidx.compose.runtime.*
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.mojang.blaze3d.platform.InputConstants
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.*
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.clickgui.ui.*
import com.feet.clickgui.ClickGUIModule
import com.feet.utils.Color
import com.feet.utils.Color.Companion.darker
import com.feet.utils.Color.Companion.hsbMax
import com.feet.utils.Color.Companion.withAlpha
import com.feet.utils.Colors
import com.feet.utils.render.*
import com.feet.utils.ui.compose.*
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.resources.Identifier
import kotlin.math.roundToInt
import com.feet.clickgui.ui.kit.GuiText
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

class ColorSetting(
    name: String,
    override val default: Color,
    private val allowAlpha: Boolean = false,
    desc: String,
    private val startExpanded: Boolean = false
) : RenderableSetting<Color>(name, desc), Saving {

    override var value: Color by mutableStateOf(default.copy())

    private val hexLength = if (allowAlpha) 8 else 6

    private val hex: String get() = value.hex(allowAlpha)

    fun applyHex(hex: String) {
        val digits = hex.filter { it.isHex() }
        if (digits.length != hexLength || digits == this.hex) return
        value = Color(digits.padEnd(8, 'F'))
    }

    @Composable
    override fun Content() {
        KitRow {
            GuiText({ "#$hex" }, color = { if (Popover.isOpenFor(this@ColorSetting)) Tokens.TEXT_SECONDARY else Tokens.TEXT_MUTED })
            lateinit var swatch: UiNode
            swatch = KitSwatch({ value.rgba }) { Popover.toggle(swatch, this@ColorSetting) { Picker() } }
        }
    }

    /** Popover content: SV square, hue bar, optional alpha bar, hex field, favorites. */
    @Composable
    private fun Picker() {
        val color = value
        Column {
            Row(spacing = GAP) {
                SaturationBrightness(color).size(PICKER_WIDTH - (BAR_WIDTH + GAP) * (if (allowAlpha) 2 else 1), PICKER_HEIGHT)
                val hue = animateFloatAsState(color.hue, MARKER_DURATION)
                Canvas { graphics ->
                    graphics.roundedTexture(x, y, right, bottom, HUE_GRADIENT, corners = BAR_CORNERS)
                    graphics.drawMarker(this, hue.value)
                }.size(BAR_WIDTH, PICKER_HEIGHT).draggable { _, y -> value = Color(y, value.saturation, value.brightness, value.alphaFloat) }
                if (allowAlpha) AlphaBar(color)
            }
            Box().height(GAP + 3)
            Box {
                KitTextField(hex, ::applyHex, maxLength = hexLength).width(HEX_WIDTH)
                Row(spacing = GAP) {
                    repeat(FAVORITE_SLOTS) { slot ->
                        Canvas { graphics ->
                            val saved = ClickGUIModule.favoriteColors[slot]
                            graphics.roundedRect(x, y, right, bottom, saved?.rgba ?: Tokens.CONTROL, Tokens.R_SMALL)
                            graphics.roundedOutline(x, y, right, bottom, Tokens.LINE, 1f, Tokens.R_SMALL)
                            if (saved == null) graphics.guiText("+", x + (width - GuiFont.width("+")) / 2, y + (height - 8) / 2, Tokens.TEXT_MUTED, false)
                        }.size(TEXT_FIELD_HEIGHT).hint("Click: apply. Right-click: save current color here.")
                            .clickable(onRightClick = { ClickGUIModule.favoriteColors[slot] = value.copy() }) {
                                ClickGUIModule.favoriteColors[slot]?.let { value = it.copy() }
                            }
                    }
                }.offset({ PICKER_WIDTH - FAVORITES_WIDTH })
            }
        }.width(PICKER_WIDTH)
    }

    @Composable
    private fun SaturationBrightness(color: Color): UiNode {
        val saturation = animateFloatAsState(color.saturation, MARKER_DURATION)
        val brightness = animateFloatAsState(color.brightness, MARKER_DURATION)
        val pure = remember(color) { color.hsbMax().rgba }
        return Canvas { graphics ->
            graphics.roundedGradient(x, y, right, bottom, Colors.WHITE.rgba, pure, GradientDirection.LEFT_TO_RIGHT, BAR_CORNERS)
            graphics.roundedGradient(x, y, right, bottom, Colors.TRANSPARENT.rgba, Colors.BLACK.rgba, GradientDirection.TOP_TO_BOTTOM, BAR_CORNERS)
            graphics.circle((x + saturation.value * width).roundToInt(), (y + (1f - brightness.value) * height).roundToInt(), MARKER_RADIUS, Colors.WHITE.rgba)
        }.draggable { x, y -> value = Color(value.hue, x, 1f - y, value.alphaFloat) }
    }

    @Composable
    private fun AlphaBar(color: Color) {
        val alpha = animateFloatAsState(color.alphaFloat, MARKER_DURATION)
        val opaque = remember(color) { color.withAlpha(1f).rgba }
        Canvas { graphics ->
            graphics.roundedGradient(x, y, right, bottom, Colors.TRANSPARENT.rgba, opaque, GradientDirection.TOP_TO_BOTTOM, BAR_CORNERS)
            graphics.drawMarker(this, alpha.value)
        }.size(BAR_WIDTH, PICKER_HEIGHT).draggable { _, y -> value = value.withAlpha(y) }
    }

    override fun write(gson: Gson): JsonElement = gson.toJsonTree(value, Color::class.java)

    override fun read(element: JsonElement, gson: Gson) {
        value = gson.fromJson(element, Color::class.java) ?: default.copy()
    }

    private companion object {
        val HUE_GRADIENT: Identifier = Identifier.fromNamespaceAndPath("feet", "textures/huegradient.png")

        const val MARKER_DURATION = 100
        const val GAP = 3

        const val PICKER_WIDTH = 150
        const val PICKER_HEIGHT = 96
        const val BAR_WIDTH = 10
        const val MARKER_RADIUS = 4f
        val BAR_CORNERS = Corners(2f)


        const val HEX_WIDTH = 64
        const val FAVORITE_SLOTS = 4
        const val FAVORITES_WIDTH = FAVORITE_SLOTS * TEXT_FIELD_HEIGHT + (FAVORITE_SLOTS - 1) * GAP

    }
}

private fun UiNode.draggable(onMove: (x: Float, y: Float) -> Unit): UiNode {
    val move: UiNode.(MouseButtonEvent) -> Unit = { event ->
        onMove(((event.x() - x) / width).toFloat().coerceIn(0f, 1f), ((event.y() - y) / height).toFloat().coerceIn(0f, 1f))
    }
    return pointerInput(onDrag = move) { event -> (event.button() == InputConstants.MOUSE_BUTTON_LEFT).also { if (it) move(event) } }
}

private fun GuiGraphicsExtractor.drawMarker(bar: UiNode, progress: Float) {
    val markerY = (bar.y + progress * bar.height).roundToInt()
    roundedRect(bar.x - 1, markerY - 2, bar.right + 1, markerY + 2, Colors.WHITE.rgba, 2f)
}

fun Char.isHex() = isDigit() || this in 'a'..'f' || this in 'A'..'F'
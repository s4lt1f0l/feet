package com.feet.clickgui.ui.kit

import androidx.compose.runtime.*
import com.feet.FeetMod.mc
import com.feet.clickgui.ClickGUI
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.animateProgress
import com.feet.clickgui.ui.window.matchesSearch
import com.feet.clickgui.ui.window.truncate
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.ui.compose.*
import net.minecraft.network.chat.Component
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

/**
 * Standard setting row: label on the left, [trailing] controls right-aligned, full [LocalRowWidth].
 * Label brightens on hover; the setting description shows as a delayed hint.
 */
@Composable
fun RenderableSetting<*>.KitRow(
    height: Int = Tokens.ROW_HEIGHT,
    label: String = name,
    trailing: @Composable () -> Unit = {},
): UiNode {
    val width = LocalRowWidth.current
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    lateinit var row: UiNode
    return Box {
        row = Row(Tokens.S2) { trailing() }
        row.offset({ width - row.width }, { (height - row.height) / 2 })
    }
        .size(width, height)
        .hoverable(interaction)
        .hint(description)
        .drawBehind { graphics ->
            val color = if (matchesSearch()) Tokens.accent else Tokens.mix(Tokens.TEXT_SECONDARY, Tokens.TEXT, hover.value)
            // Label never runs under the trailing controls.
            val space = if (row.width > 0) width - row.width - Tokens.S3 else width
            graphics.guiText(truncate(label, space), x, y + (height - 8) / 2, color, false)
        }
}

/** Delayed hover hint drawn above everything, clamped to the screen. */
@Composable
fun UiNode.hint(text: String): UiNode {
    if (text.isEmpty()) return this
    val interaction = remember { InteractionSource() }
    val rest = animateProgress(HINT_DELAY) { interaction.hovered }
    val lines = remember(text) { GuiFont.split(text, HINT_WIDTH) }
    val boxWidth = remember(lines) { (lines.maxOfOrNull { GuiFont.width(it) } ?: 0) + Tokens.S3 * 2 }
    val boxHeight = remember(lines) { lines.size * 10 - 2 + Tokens.S3 * 2 }
    return hoverable(interaction).drawBehind {
        if (!interaction.hovered || rest.value < 1f) return@drawBehind
        var boxX = right + Tokens.S4
        if (boxX + boxWidth > ClickGUI.virtualWidth) boxX = x - boxWidth - Tokens.S4
        boxX = boxX.coerceIn(0, (ClickGUI.virtualWidth - boxWidth).coerceAtLeast(0))
        val boxY = y.coerceIn(0, (ClickGUI.virtualHeight - boxHeight).coerceAtLeast(0))
        Overlay.defer { overlay ->
            overlay.roundedRect(boxX, boxY, boxX + boxWidth, boxY + boxHeight, Tokens.OVERLAY, Tokens.R_MEDIUM)
            overlay.roundedOutline(boxX, boxY, boxX + boxWidth, boxY + boxHeight, Tokens.LINE, 1f, Tokens.R_MEDIUM)
            lines.forEachIndexed { index, line ->
                overlay.guiText(line, boxX + Tokens.S3, boxY + Tokens.S3 + index * 10, Tokens.TEXT_SECONDARY, false)
            }
        }
    }
}

private const val HINT_DELAY = 500
private const val HINT_WIDTH = 180

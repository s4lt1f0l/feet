package com.feet.clickgui.settings.impl

import androidx.compose.runtime.Composable
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.feet.FeetMod.mc
import com.feet.clickgui.HudManager
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.KitChip
import com.feet.clickgui.ui.kit.KitRow
import com.feet.clickgui.ui.kit.KitSwitch
import com.feet.features.Module
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.ui.compose.*
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.ceil

class HUDSetting(
    name: String,
    hud: HudElement,
    val toggleable: Boolean = false,
    desc: String,
    val module: Module,
    /** The HUD's raw draw block (example flag → drawn size); used for the Click GUI preview. */
    private val draw: (GuiGraphicsExtractor.(example: Boolean) -> Pair<Int, Int>)? = null,
    val content: @Composable (example: Boolean) -> Unit,
) : RenderableSetting<HudElement>(name, desc), Saving {

    override val default: HudElement = hud
    override var value: HudElement = default

    val isEnabled: Boolean get() = module.enabled && value.enabled
    val hud get() = value

    /** Example size from the preview's own last draw. Not [HudElement.width]: the in-game HUD overwrites that each frame (0×0 while hidden). */
    private var previewWidth = 0
    private var previewHeight = 0

    @Composable
    override fun Content() {
        Column {
            KitRow {
                KitChip({ "Move" }).clickable { mc.setScreenAndShow(HudManager) }
                if (toggleable) KitSwitch(hud.enabled) { hud.enabled = !hud.enabled }
            }
            if (draw != null) Preview(draw)
        }
    }

    /**
     * The HUD's example content in a dark frame under the row, sized to show all of it: full height, and content
     * wider than the row scaled down to fit (1x, else 0.5x, else exactly the row width).
     *
     * Drawn through [Overlay] (after the whole menu tree), not inside the nested nodes: deep in the settings pane,
     * the HUD's own pose pushes overflowed Minecraft's 16-deep matrix stack and froze the game. The pane's clip is
     * captured here and re-applied, so the preview still scrolls and clips with the pane.
     */
    @Composable
    private fun Preview(draw: GuiGraphicsExtractor.(example: Boolean) -> Pair<Int, Int>) {
        val rowWidth = LocalRowWidth.current
        val inner = rowWidth - PREVIEW_PAD * 2
        val factor = {
            val w = previewWidth
            when {
                w <= inner -> 1f
                w * 0.5f <= inner -> 0.5f
                else -> inner.toFloat() / w
            }
        }
        Canvas { graphics ->
            graphics.roundedRect(x, y, right, bottom, PREVIEW_BACKDROP, Tokens.R_SMALL)
            graphics.roundedOutline(x, y, right, bottom, Tokens.LINE, 1f, Tokens.R_SMALL)
            val clip = graphics.scissorStack.peek() ?: return@Canvas
            val left = x + PREVIEW_PAD
            val top = y + PREVIEW_PAD
            val scale = factor()
            Overlay.defer { overlay ->
                overlay.scissorStack.push(clip)
                overlay.pose().pushMatrix()
                try {
                    overlay.pose().translate(left.toFloat(), top.toFloat())
                    overlay.pose().scale(scale, scale)
                    val (w, h) = overlay.draw(true)
                    previewWidth = w
                    previewHeight = h
                } finally {
                    overlay.pose().popMatrix()
                    overlay.disableScissor()
                }
            }
        }
            .width(rowWidth)
            .height { ceil(previewHeight * factor()).toInt().coerceAtLeast(PREVIEW_MIN) + PREVIEW_PAD * 2 }
            .clip()
    }

    override fun write(gson: Gson): JsonElement = value.write()

    override fun read(element: JsonElement, gson: Gson) = value.read(element, toggleable)

    private companion object {
        const val PREVIEW_PAD = 4
        const val PREVIEW_MIN = 8
        const val PREVIEW_BACKDROP = 0xFF0B0D10.toInt()
    }
}

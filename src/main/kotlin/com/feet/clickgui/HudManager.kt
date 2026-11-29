package com.feet.clickgui

import com.mojang.blaze3d.platform.InputConstants
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.impl.HUDSetting
import com.feet.clickgui.theme.Tokens
import com.feet.features.ModuleManager
import com.feet.features.ModuleManager.hudSettingsCache
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.ui.compose.UiHost
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

object HudManager : FeetScreen(Component.literal("HUD Manager")) {

    override val ui: UiHost get() = HudLayer.ui

    override fun init() {
        super.init()
        HudLayer.endInteraction()
        HudLayer.settle()
    }

    override fun extractRenderState(guiGraphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        super.extractRenderState(guiGraphics, mouseX, mouseY, deltaTicks)

        HudLayer.render(guiGraphics, example = true, mouseX, mouseY)

        for (setting in hudSettingsCache) if (HudLayer.shown(setting)) setting.hud.clampToScreen()
        if (HudLayer.selected?.let(HudLayer::shown) == false) HudLayer.selected = null

        drawGuides(guiGraphics)
        drawScaleLabel(guiGraphics)
        if (HudLayer.active == null) HudLayer.hovered(mouseX, mouseY)?.let { drawTooltip(guiGraphics, it) }
    }

    private fun drawGuides(graphics: GuiGraphicsExtractor) {
        val color = Tokens.alpha(Tokens.accent, 0.85f)
        HudLayer.guideX?.let { graphics.fill(it, 0, it + 1, height, color) }
        HudLayer.guideY?.let { graphics.fill(0, it, width, it + 1, color) }
    }

    private fun drawScaleLabel(graphics: GuiGraphicsExtractor) {
        val setting = HudLayer.selected ?: return
        val scaling = HudLayer.active === setting && HudLayer.scaling
        if (!scaling && System.currentTimeMillis() - HudLayer.scaleChangedAt > SCALE_LABEL_MS) return
        val hud = setting.hud
        val text = "${(hud.scale * 100).roundToInt()}%"
        val w = GuiFont.width(text) + Tokens.S2 * 2
        val h = font.lineHeight + Tokens.S2
        var x = hud.x + hud.scaledWidth + Tokens.S2
        var y = hud.y + hud.scaledHeight + Tokens.S2
        if (x + w > width) x = hud.x + hud.scaledWidth - w
        if (y + h > height) y = hud.y + hud.scaledHeight - h - Tokens.S2
        graphics.roundedRect(x, y, x + w, y + h, Tokens.OVERLAY, Tokens.R_SMALL)
        graphics.guiText(text, x + Tokens.S2, y + Tokens.S1 + 1, Tokens.TEXT, false)
    }

    private fun drawTooltip(graphics: GuiGraphicsExtractor, setting: HUDSetting) {
        val hud = setting.hud
        val lines = buildList {
            addAll(GuiFont.split(setting.description, LABEL_WIDTH))
        }
        val hint = when {
            setting.toggleable && !hud.enabled -> "Hidden · right-click to show"
            setting.toggleable -> "Right-click to hide"
            else -> null
        }
        val textWidth = maxOf(GuiFont.width(setting.name), lines.maxOfOrNull { GuiFont.width(it) } ?: 0, hint?.let { GuiFont.width(it) } ?: 0)
        val w = textWidth + Tokens.S3 * 2
        val h = Tokens.S3 * 2 + font.lineHeight + lines.size * (font.lineHeight + 1) + (if (hint != null) font.lineHeight + Tokens.S2 else 0)

        var x = hud.x + hud.scaledWidth + LABEL_GAP
        if (x + w > width) x = hud.x - LABEL_GAP - w
        x = x.coerceIn(0, (width - w).coerceAtLeast(0))
        val y = hud.y.coerceIn(0, (height - h).coerceAtLeast(0))

        graphics.roundedRect(x, y, x + w, y + h, Tokens.OVERLAY, Tokens.R_MEDIUM)
        graphics.roundedOutline(x, y, x + w, y + h, Tokens.LINE, 1f, Tokens.R_MEDIUM)
        var lineY = y + Tokens.S3
        graphics.guiText(setting.name, x + Tokens.S3, lineY, Tokens.TEXT, false)
        lineY += font.lineHeight + 1
        for (line in lines) {
            graphics.guiText(line, x + Tokens.S3, lineY, Tokens.TEXT_SECONDARY, false)
            lineY += font.lineHeight + 1
        }
        if (hint != null) graphics.guiText(hint, x + Tokens.S3, lineY + Tokens.S2 - 1, Tokens.TEXT_MUTED, false)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        HudLayer.selected = null
        return false
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        val handled = super.mouseReleased(event)
        HudLayer.endInteraction()
        return handled
    }

    override fun unhandledKey(event: KeyEvent): Boolean {
        if (event.key == InputConstants.KEY_ESCAPE) {
            if (HudLayer.selected != null) HudLayer.selected = null else done()
            return true
        }
        val (mouseX, mouseY) = mousePosition()
        val setting = HudLayer.selected ?: HudLayer.hovered(mouseX, mouseY) ?: return false
        val element = setting.hud
        when (event.key) {
            InputConstants.KEY_EQUALS -> HudLayer.setScale(element, element.scale + KEY_STEP)
            InputConstants.KEY_MINUS -> HudLayer.setScale(element, element.scale - KEY_STEP)
            InputConstants.KEY_RIGHT -> element.x += NUDGE
            InputConstants.KEY_LEFT -> element.x -= NUDGE
            InputConstants.KEY_UP -> element.y -= NUDGE
            InputConstants.KEY_DOWN -> element.y += NUDGE
            else -> return false
        }
        element.clampToScreen()
        return true
    }

    /** Leaves the editor back to the Click GUI. */
    fun done() {
        ui.dismiss()
        HudLayer.endInteraction()
        HudLayer.selected = null
        ModuleManager.saveConfigurations()
        mc.setScreenAndShow(ClickGUI)
    }

    override fun onClose() {
        HudLayer.endInteraction()
        HudLayer.selected = null
        super.onClose()
    }

    fun resetHUDS() {
        for (setting in hudSettingsCache) {
            setting.hud.x = 10
            setting.hud.y = 10
            setting.hud.scale = 1f
        }
    }

    private fun mousePosition(): Pair<Int, Int> {
        val scale = mc.window.guiScale.coerceAtLeast(1)
        return (mc.mouseHandler.xpos() / scale).toInt() to (mc.mouseHandler.ypos() / scale).toInt()
    }

    private const val LABEL_GAP = 8
    private const val LABEL_WIDTH = 150
    private const val KEY_STEP = 0.1f
    private const val NUDGE = 5
    private const val SCALE_LABEL_MS = 900L
}

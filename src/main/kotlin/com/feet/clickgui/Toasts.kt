package com.feet.clickgui

import com.feet.FeetMod.mc
import com.feet.clickgui.theme.Tokens
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.ui.animations.Easing
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.roundToInt

/**
 * Small corner notices drawn on the in-game HUD (top right, stacking down).
 * A new toast with the same [key] replaces the old one instead of stacking.
 */
object Toasts {

    private class Toast(val key: String, val title: String, val detail: String, val color: Int, val start: Long)

    private val toasts = ArrayList<Toast>()

    fun show(key: String, title: String, detail: String, color: Int = Tokens.accent) {
        toasts.removeAll { it.key == key }
        toasts.add(0, Toast(key, title, detail, color, System.nanoTime()))
        while (toasts.size > MAX) toasts.removeLast()
    }

    fun render(graphics: GuiGraphicsExtractor) {
        if (toasts.isEmpty()) return
        val now = System.nanoTime()
        toasts.removeAll { (now - it.start) / 1_000_000 > LIFETIME }

        val screenWidth = mc.window.guiScaledWidth
        var y = MARGIN
        for (toast in toasts) {
            val age = (now - toast.start) / 1_000_000f
            val enter = Easing.EASE_OUT.at((age / Tokens.NORMAL).coerceIn(0f, 1f))
            val exit = ((LIFETIME - age) / FADE).coerceIn(0f, 1f)
            val alpha = minOf(enter, exit)

            val titleWidth = mc.font.width(toast.title)
            val width = PAD * 2 + BAR + PAD + titleWidth + PAD + mc.font.width(toast.detail)
            val slide = ((1f - enter) * (width + MARGIN)).roundToInt()
            val x = screenWidth - MARGIN - width + slide

            graphics.roundedRect(x, y, x + width, y + HEIGHT, Tokens.alpha(Tokens.RAISED, 0.95f * alpha), Tokens.R_MEDIUM)
            graphics.roundedOutline(x, y, x + width, y + HEIGHT, Tokens.alpha(Tokens.LINE, alpha), 1f, Tokens.R_MEDIUM)
            graphics.roundedRect(x + PAD, y + 5, x + PAD + BAR, y + HEIGHT - 5, Tokens.alpha(toast.color, alpha), 1f)
            val textX = x + PAD + BAR + PAD
            val textY = y + (HEIGHT - 8) / 2
            if (alpha > 0.05f) {
                graphics.text(mc.font, toast.title, textX, textY, Tokens.alpha(Tokens.TEXT, alpha), false)
                graphics.text(mc.font, toast.detail, textX + titleWidth + PAD, textY, Tokens.alpha(toast.color, alpha), false)
            }
            y += HEIGHT + GAP
        }
    }

    private const val MAX = 4
    private const val LIFETIME = 1800L
    private const val FADE = 250f
    private const val MARGIN = 8
    private const val HEIGHT = 20
    private const val GAP = 4
    private const val PAD = 6
    private const val BAR = 2
}

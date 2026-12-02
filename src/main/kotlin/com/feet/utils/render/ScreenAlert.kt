package com.feet.utils.render

import com.feet.FeetMod.mc
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
import java.awt.Color as AwtColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Huge, loud center-screen alert. It draws inside a [BOX_WIDTH]x[BOX_HEIGHT] box (local coordinates), so the
 * owner can place and scale it as a HUD element. Each owner keeps its own instance; one alert at a time per
 * instance, a new one replaces the old.
 */
class ScreenAlert {

    companion object {
        const val BOX_WIDTH = 300
        const val BOX_HEIGHT = 100
        private const val FADE_MS = 300f
        private const val PREVIEW_LOOP_MS = 3000L
        private const val SPARKLES = 10
        private val OUTLINE = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, 1 to 1, -1 to 1, 1 to -1)
    }

    enum class Style {
        /** Rainbow per-letter title that pulses, shakes and wobbles, with orbiting sparkles and a flashing band. */
        FLASHY_AD,
        /** Fixed "BIG PROFIT!!!" flashing gold/red, bouncing and zooming; the details go below it. */
        BIG_PROFIT;

        override fun toString() = when (this) {
            FLASHY_AD -> "Flashy Ad"
            BIG_PROFIT -> "Big Profit"
        }
    }

    /** ARGB colors of a [showPanel] panel. */
    data class PanelColors(val title: Int, val border: Int, val background: Int, val subtitle: Int = -1)

    /** [color] set = short callout (see [showCallout]); [panel] set = static panel (see [showPanel]); else an advertisement [style]. */
    private class Active(val style: Style, val title: String, val subtitle: String, val start: Long, val duration: Long, val color: Int? = null, val panel: (() -> PanelColors)? = null)

    private var active: Active? = null

    /** Flashy Ad only: drawn left and right of the title when the GIF file exists. */
    var sideGif: GifTexture? = null

    /** Shows [title] / [subtitle] for [durationMs]. With [sound], three rising level-up dings. */
    fun show(style: Style, title: String, subtitle: String, durationMs: Long = 3000, sound: Boolean = true) {
        active = Active(style, title, subtitle, System.currentTimeMillis(), durationMs)
        if (sound) mc.execute {
            for (i in 0 until 3) mc.soundManager.playDelayed(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1f + i * 0.25f, 1f), i * 4)
        }
    }

    /** Short, punchy one-color callout ("FROZEN!"): pops in, flashes white, shakes a little. Sound is up to the caller. */
    fun showCallout(title: String, subtitle: String, color: Int, durationMs: Long = 1500) {
        active = Active(Style.FLASHY_AD, title, subtitle, System.currentTimeMillis(), durationMs, color and 0xFFFFFF)
    }

    /**
     * Static warning panel: full size on the first frame, no animation, gone instantly after [durationMs].
     * [colors] is read every frame, so setting changes show at once. Sound is up to the caller.
     */
    fun showPanel(title: String, subtitle: String, colors: () -> PanelColors, durationMs: Long = 3000) {
        active = Active(Style.FLASHY_AD, title, subtitle, System.currentTimeMillis(), durationMs, panel = colors)
    }

    /** Panel preview for the HUD editor. */
    fun renderPanelPreview(graphics: GuiGraphicsExtractor, title: String, subtitle: String, colors: PanelColors) =
        drawPanel(graphics, title, subtitle, colors)

    /** Looping callout preview for the HUD editor. */
    fun renderCalloutPreview(graphics: GuiGraphicsExtractor, title: String, subtitle: String, color: Int) {
        val age = System.currentTimeMillis() % 1500
        drawCallout(graphics, title, subtitle, color and 0xFFFFFF, age, 1f, pop(age))
    }

    val isShowing: Boolean get() = active?.let { System.currentTimeMillis() - it.start < it.duration } == true

    /** Draws the running alert in the box at (0, 0). False when nothing is showing. */
    fun render(graphics: GuiGraphicsExtractor): Boolean {
        val alert = active ?: return false
        val age = System.currentTimeMillis() - alert.start
        if (age >= alert.duration) {
            active = null
            return false
        }
        if (alert.panel != null) {
            drawPanel(graphics, alert.title, alert.subtitle, alert.panel())
            return true
        }
        val fade = ((alert.duration - age) / FADE_MS).coerceIn(0f, 1f)
        if (alert.color != null) drawCallout(graphics, alert.title, alert.subtitle, alert.color, age, fade, pop(age))
        else draw(graphics, alert.style, alert.title, alert.subtitle, age, fade)
        return true
    }

    /** Looping preview for the HUD editor. */
    fun renderPreview(graphics: GuiGraphicsExtractor, style: Style, title: String, subtitle: String) {
        draw(graphics, style, title, subtitle, System.currentTimeMillis() % PREVIEW_LOOP_MS, fade = 1f)
    }

    /** Pop in: 0.2 -> 1.25 -> 1 over the first 250ms. */
    private fun pop(age: Long): Float = when {
        age < 150 -> 0.2f + age / 150f * 1.05f
        age < 250 -> 1.25f - (age - 150) / 100f * 0.25f
        else -> 1f
    }

    private fun draw(graphics: GuiGraphicsExtractor, style: Style, title: String, subtitle: String, age: Long, fade: Float) {
        val t = age / 1000f
        val pop = pop(age)
        when (style) {
            Style.FLASHY_AD -> drawFlashy(graphics, title, subtitle, t, fade, pop)
            Style.BIG_PROFIT -> drawBigProfit(graphics, title, subtitle, t, fade, pop)
        }
    }

    // ---------------------------------------------------------------- styles

    private fun drawFlashy(graphics: GuiGraphicsExtractor, title: String, subtitle: String, t: Float, fade: Float, pop: Float) {
        val w = BOX_WIDTH
        val h = BOX_HEIGHT
        val cx = w / 2f
        val cy = h * 0.4f

        // Flashing band behind the title.
        val bandH = (h * 0.55f).toInt()
        val top = (cy - bandH / 2).toInt()
        val band = withAlpha(hsb((t * 2f) % 1f, 0.9f, 0.35f), (0.55f + 0.25f * sin(t * 30f)) * fade)
        graphics.fill(0, top, w, top + bandH, band)
        val stripe = withAlpha(0xFFFFFF, (0.5f + 0.5f * sin(t * 40f)) * 0.6f * fade)
        graphics.fill(0, top, w, top + 2, stripe)
        graphics.fill(0, top + bandH - 2, w, top + bandH, stripe)

        // Sparkles orbiting the title.
        for (i in 0 until SPARKLES) {
            val angle = t * 3f + i * (2 * PI.toFloat() / SPARKLES)
            val sx = cx + cos(angle) * w * 0.46f
            val sy = cy + sin(angle * 1.3f) * bandH * 0.7f
            val color = withAlpha(hsb((t + i * 0.1f) % 1f, 0.8f, 1f), fade)
            drawScaled(graphics, if (i % 2 == 0) "✦" else "★", sx, sy, 1.5f + abs(sin(t * 8f + i)) * 1.2f, color, rotation = t * 6f + i)
        }

        // Side GIFs: flush inside the band (between its stripes, against both ends), at most a quarter of the width
        // each; the title shrinks to fit between them.
        var titleWidth = w * 0.9f
        val gif = sideGif
        val frame = gif?.frame(System.currentTimeMillis())
        if (gif != null && frame != null) {
            val gTop = top + 2
            val gh = (bandH - 4).coerceAtLeast(1)
            val gw = (gh * gif.width / gif.height.coerceAtLeast(1)).coerceAtMost(w / 4)
            val tint = withAlpha(0xFFFFFF, fade)
            graphics.roundedTexture(0, gTop, gw, gTop + gh, frame, tint)
            graphics.roundedTexture(w - gw, gTop, w, gTop + gh, frame, tint)
            titleWidth = (w - 2 * (gw + 6)).toFloat()
        }

        // Title: rainbow per letter, pulsing, shaking, wobbling.
        val scale = fitScale(title, titleWidth, 1.5f, 6f) * pop * (1f + 0.08f * sin(t * 14f))
        val shakeX = sin(t * 71f) * 2f + sin(t * 37f) * 1.2f
        val shakeY = cos(t * 63f) * 1.5f
        drawRainbow(graphics, title, cx + shakeX, cy + shakeY, scale, sin(t * 9f) * 0.07f, t, fade)

        val subScale = fitScale(subtitle, w * 0.7f, 1f, 2f) * pop
        drawScaled(graphics, "§l$subtitle", cx, top + bandH + 6f + 4f * subScale, subScale, withAlpha(0xFFE066, fade))
    }

    private fun drawBigProfit(graphics: GuiGraphicsExtractor, title: String, subtitle: String, t: Float, fade: Float, pop: Float) {
        val w = BOX_WIDTH
        val h = BOX_HEIGHT
        val cx = w / 2f
        val cy = h * 0.32f - abs(sin(t * 10f)) * h * 0.06f

        // Flashing frame.
        val edge = withAlpha(if ((t * 10f).toInt() % 2 == 0) 0xFFD700 else 0xFF2020, 0.6f * fade)
        val e = 3
        graphics.fill(0, 0, w, e, edge)
        graphics.fill(0, h - e, w, h, edge)
        graphics.fill(0, 0, e, h, edge)
        graphics.fill(w - e, 0, w, h, edge)

        val text = "BIG PROFIT!!!"
        val flash = if ((t * 8f).toInt() % 2 == 0) 0xFFD700 else 0xFF3030
        val scale = fitScale(text, w * 0.9f, 1.5f, 6f) * pop * (1f + 0.12f * abs(sin(t * 12f)))
        val tilt = sin(t * 7f) * 0.06f
        for ((ox, oy) in OUTLINE) drawScaled(graphics, "§l$text", cx + ox * scale * 0.5f, cy + oy * scale * 0.5f, scale, withAlpha(0x000000, fade), tilt, shadow = false)
        drawScaled(graphics, "§l$text", cx, cy, scale, withAlpha(flash, fade), tilt)

        val subScale = fitScale(title, w * 0.7f, 1f, 2.5f) * pop
        val lineY = h * 0.32f + 5f * scale + 4f
        drawScaled(graphics, "§l$title", cx, lineY, subScale, withAlpha(0x55FF55, fade))
        drawScaled(graphics, "§l$subtitle", cx, lineY + 11f * subScale, subScale * 0.75f, withAlpha(0xFFFFFF, fade))
    }

    private fun drawCallout(graphics: GuiGraphicsExtractor, title: String, subtitle: String, color: Int, age: Long, fade: Float, pop: Float) {
        val t = age / 1000f
        val cx = BOX_WIDTH / 2f
        val cy = BOX_HEIGHT * 0.4f
        // White flashes for the first 600ms, then the plain color.
        val face = if (age < 600 && (age / 100) % 2 == 0L) 0xFFFFFF else color
        val shake = if (age < 400) sin(t * 80f) * 2f else 0f
        val scale = fitScale(title, BOX_WIDTH * 0.9f, 1.5f, 5f) * pop
        for ((ox, oy) in OUTLINE) drawScaled(graphics, "§l$title", cx + shake + ox * scale * 0.5f, cy + oy * scale * 0.5f, scale, withAlpha(0x000000, fade), shadow = false)
        drawScaled(graphics, "§l$title", cx + shake, cy, scale, withAlpha(face, fade))
        if (subtitle.isNotEmpty()) {
            val subScale = fitScale(subtitle, BOX_WIDTH * 0.6f, 1f, 2f) * pop
            drawScaled(graphics, "§l$subtitle", cx, cy + 5f * scale + 4f + 4f * subScale, subScale, withAlpha(0xFFFFFF, fade))
        }
    }

    private fun drawPanel(graphics: GuiGraphicsExtractor, title: String, subtitle: String, colors: PanelColors) {
        val w = BOX_WIDTH
        val h = BOX_HEIGHT
        val e = 3
        graphics.fill(0, 0, w, h, colors.background)
        val border = colors.border
        graphics.fill(0, 0, w, e, border)
        graphics.fill(0, h - e, w, h, border)
        graphics.fill(0, 0, e, h, border)
        graphics.fill(w - e, 0, w, h, border)
        val cx = w / 2f
        val scale = fitScale(title, w * 0.85f, 1.5f, 4f)
        val subScale = if (subtitle.isEmpty()) 0f else fitScale(subtitle, w * 0.8f, 1f, 1.5f)
        val titleH = 9f * scale
        val subH = if (subtitle.isEmpty()) 0f else 4f + 9f * subScale
        val top = (h - titleH - subH) / 2f
        drawScaled(graphics, "§l$title", cx, top + titleH / 2f, scale, colors.title)
        if (subtitle.isNotEmpty()) drawScaled(graphics, "§l$subtitle", cx, top + titleH + 4f + 9f * subScale / 2f, subScale, colors.subtitle)
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Text centered on (x, y), scaled and rotated around its center. Centers the visible letters: Minecraft's width
     * includes a 1px gap after the last letter, and integer halving rounded the rest, so text sat a little right.
     */
    private fun drawScaled(
        graphics: GuiGraphicsExtractor, text: String, x: Float, y: Float, scale: Float, color: Int,
        rotation: Float = 0f, shadow: Boolean = true,
    ) {
        if ((color ushr 24) < 8) return
        val font = mc.font
        graphics.pose().pushMatrix()
        graphics.pose().translate(x, y)
        if (rotation != 0f) graphics.pose().rotate(rotation)
        graphics.pose().scale(scale, scale)
        graphics.pose().translate(-(font.width(text) - 1) / 2f, (-font.lineHeight / 2).toFloat())
        graphics.text(font, text, 0, 0, color, shadow)
        graphics.pose().popMatrix()
    }

    /** Bold title with each letter its own cycling hue, centered on (x, y). */
    private fun drawRainbow(graphics: GuiGraphicsExtractor, text: String, x: Float, y: Float, scale: Float, rotation: Float, t: Float, fade: Float) {
        val font = mc.font
        graphics.pose().pushMatrix()
        graphics.pose().translate(x, y)
        graphics.pose().rotate(rotation)
        graphics.pose().scale(scale, scale)
        var cursor = -font.width("§l$text") / 2
        text.forEachIndexed { i, ch ->
            val glyph = "§l$ch"
            val hop = sin(t * 12f + i * 0.6f) * 1.2f
            val color = withAlpha(hsb((t * 1.5f + i * 0.07f) % 1f, 0.85f, 1f), fade)
            if ((color ushr 24) >= 8) graphics.text(font, glyph, cursor, (-font.lineHeight / 2 + hop).toInt(), color, true)
            cursor += font.width(glyph)
        }
        graphics.pose().popMatrix()
    }

    private fun fitScale(text: String, maxWidth: Float, min: Float, max: Float): Float {
        val width = mc.font.width("§l$text").coerceAtLeast(1)
        return (maxWidth / width).coerceIn(min, max)
    }

    private fun hsb(hue: Float, saturation: Float, brightness: Float): Int = AwtColor.HSBtoRGB(hue, saturation, brightness) and 0xFFFFFF

    private fun withAlpha(rgb: Int, alpha: Float): Int = ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)

}

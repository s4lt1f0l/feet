package com.feet.utils.render

import com.feet.FeetMod.mc
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
import java.awt.Color as AwtColor
import java.util.Locale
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
        private const val RAIN_DROPS = 22
        private val RAIN_GLYPHS = listOf("$", "✦", "$", "★")
        private const val COUNT_SECONDS = 0.8f
        private val PROFIT_NUMBER = Regex("""\+([\d.]+)""")
        private const val NEON_PINK = 0xFF4FD8
        private const val NEON_CYAN = 0x4FE8FF
    }

    enum class Style {
        /** Rainbow per-letter title that pulses, shakes and wobbles, with orbiting sparkles and a flashing band. */
        FLASHY_AD,
        /** Fixed "BIG PROFIT!!!" flashing gold/red, bouncing and zooming; the details go below it. */
        BIG_PROFIT,
        /** Coins and $ falling, the profit counting up from 0. */
        MONEY_RAIN,
        /** Red/cyan split text, glitch bars and scanlines, bursts of jitter. */
        GLITCH,
        /** Dark panel, glowing neon text that flickers on, then hums. */
        NEON,
        /** A different one of the others each time (see [pick]). */
        RANDOM;

        override fun toString() = when (this) {
            FLASHY_AD -> "Flashy Ad"
            BIG_PROFIT -> "Big Profit"
            MONEY_RAIN -> "Money Rain"
            GLITCH -> "Glitch"
            NEON -> "Neon Sign"
            RANDOM -> "Random"
        }

        /** This style, or for [RANDOM] a random real style other than [last]. */
        fun pick(last: Style?): Style = if (this != RANDOM) this else REAL.filter { it != last }.random()

        /** This style, or for [RANDOM] the real styles in turn, one per preview loop. */
        fun preview(): Style = if (this != RANDOM) this else REAL[((System.currentTimeMillis() / PREVIEW_LOOP_MS) % REAL.size).toInt()]

        companion object {
            val REAL = entries.filter { it != RANDOM }
        }
    }

    /** Sound played with [show]. */
    enum class AlertSound(private val label: String) {
        LEVEL_UP("Level Up"), PLING("Pling"), BELL("Bell"), CHALLENGE("Challenge"), TOTEM("Totem"), EXPLOSION("Explosion");

        override fun toString() = label

        fun play() = mc.execute {
            when (this) {
                LEVEL_UP -> rising(SoundEvents.PLAYER_LEVELUP, 4)
                PLING -> rising(SoundEvents.NOTE_BLOCK_PLING.value(), 3)
                BELL -> rising(SoundEvents.NOTE_BLOCK_BELL.value(), 3)
                CHALLENGE -> mc.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f))
                TOTEM -> mc.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.TOTEM_USE, 1f, 1f))
                EXPLOSION -> mc.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1f))
            }
        }

        /** Three rising notes, [gapTicks] apart. */
        private fun rising(sound: net.minecraft.sounds.SoundEvent, gapTicks: Int) {
            for (i in 0 until 3) mc.soundManager.playDelayed(SimpleSoundInstance.forUI(sound, 1f + i * 0.25f, 1f), i * gapTicks)
        }
    }

    /** ARGB colors of a [showPanel] panel. */
    data class PanelColors(val title: Int, val border: Int, val background: Int, val subtitle: Int = -1)

    /** [color] set = short callout (see [showCallout]); [panel] set = static panel (see [showPanel]); else an advertisement [style]. */
    private class Active(val style: Style, val title: String, val subtitle: String, val start: Long, val duration: Long, val color: Int? = null, val panel: (() -> PanelColors)? = null)

    private var active: Active? = null

    /** Flashy Ad only: drawn left and right of the title when the GIF file exists. */
    var sideGif: GifTexture? = null

    /** Shows [title] / [subtitle] for [durationMs], playing [sound] (null = silent). [style] must not be [Style.RANDOM]: resolve it with [Style.pick]. */
    fun show(style: Style, title: String, subtitle: String, durationMs: Long = 3000, sound: AlertSound? = AlertSound.LEVEL_UP) {
        active = Active(style, title, subtitle, System.currentTimeMillis(), durationMs)
        sound?.play()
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
            Style.MONEY_RAIN -> drawMoneyRain(graphics, title, subtitle, t, fade, pop)
            Style.GLITCH -> drawGlitch(graphics, title, subtitle, t, fade, pop)
            Style.NEON, Style.RANDOM -> drawNeon(graphics, title, subtitle, t, fade, pop)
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

    private fun drawMoneyRain(graphics: GuiGraphicsExtractor, title: String, subtitle: String, t: Float, fade: Float, pop: Float) {
        val w = BOX_WIDTH
        val h = BOX_HEIGHT
        val cx = w / 2f
        val cy = h * 0.4f
        graphics.fill(0, 0, w, h, withAlpha(0x0B2A12, 0.55f * fade))

        // Falling coins: each drop has its own column, speed, size and sway; wraps from bottom to top.
        for (i in 0 until RAIN_DROPS) {
            val speed = 45f + noise(i * 3 + 1) * 60f
            val x = noise(i * 3 + 2) * w + sin(t * 2f + i) * 6f
            val y = (t * speed + noise(i * 3 + 3) * (h + 20f)) % (h + 20f) - 10f
            val color = if (i % 3 == 0) 0x55FF55 else 0xFFD700
            drawScaled(graphics, "§l" + RAIN_GLYPHS[i % RAIN_GLYPHS.size], x, y, 1f + (i % 3) * 0.4f, withAlpha(color, 0.85f * fade), rotation = sin(t * 3f + i) * 0.3f)
        }

        // Title: the profit counts up, then pops once. Sized on the final text so it doesn't grow while counting.
        val bump = if (t in COUNT_SECONDS..COUNT_SECONDS + 0.2f) 1f + 0.15f * sin((t - COUNT_SECONDS) / 0.2f * PI.toFloat()) else 1f
        val scale = fitScale(title, w * 0.9f, 1.5f, 5f) * pop * bump
        val shown = countUp(title, t)
        for ((ox, oy) in OUTLINE) drawScaled(graphics, "§l$shown", cx + ox * scale * 0.5f, cy + oy * scale * 0.5f, scale, withAlpha(0x000000, fade), shadow = false)
        drawScaled(graphics, "§l$shown", cx, cy, scale, withAlpha(0x55FF55, fade))

        val subScale = fitScale(subtitle, w * 0.7f, 1f, 2f) * pop
        drawScaled(graphics, "§l$subtitle", cx, cy + 5f * scale + 4f + 4f * subScale, subScale, withAlpha(0xFFFFFF, fade))
    }

    /** [title] with its "+32.5" number counted up from 0 over [COUNT_SECONDS] (ease-out). No number: unchanged. */
    private fun countUp(title: String, t: Float): String {
        if (t >= COUNT_SECONDS) return title
        val m = PROFIT_NUMBER.find(title) ?: return title
        val number = m.groups[1] ?: return title
        val target = number.value.toDoubleOrNull() ?: return title
        val p = t / COUNT_SECONDS
        val eased = 1 - (1 - p) * (1 - p) * (1 - p)
        val decimals = number.value.substringAfter('.', "").length
        return title.replaceRange(number.range, String.format(Locale.ROOT, "%.${decimals}f", target * eased))
    }

    private fun drawGlitch(graphics: GuiGraphicsExtractor, title: String, subtitle: String, t: Float, fade: Float, pop: Float) {
        val w = BOX_WIDTH
        val h = BOX_HEIGHT
        val cx = w / 2f
        val cy = h * 0.4f
        val bandH = (h * 0.6f).toInt()
        val top = (cy - bandH / 2).toInt()
        graphics.fill(0, top, w, top + bandH, withAlpha(0x0A0A12, 0.85f * fade))
        for (y in top until top + bandH step 3) graphics.fill(0, y, w, y + 1, withAlpha(0x000000, 0.4f * fade))

        // Heavy glitch for the first 0.6s, then a short burst every 0.7s.
        val burst = t < 0.6f || t % 0.7f < 0.12f
        val seed = (t * 20f).toInt() // new random values 20x per second
        val split = if (burst) 3f + noise(seed) * 3f else 1f
        val jx = if (burst) (noise(seed * 7 + 1) - 0.5f) * 8f else 0f
        val jy = if (burst) (noise(seed * 7 + 2) - 0.5f) * 3f else 0f

        // Glitch bars: random thin colored strips across the band.
        if (burst) for (k in 0 until 4) {
            val by = top + (noise(seed * 13 + k) * bandH).toInt()
            val bx = (noise(seed * 17 + k) * w * 0.6f).toInt()
            val bw = (20 + noise(seed * 19 + k) * 120).toInt()
            val color = listOf(0xFF2040, 0x20E0FF, 0xFFFFFF)[k % 3]
            graphics.fill(bx, by, bx + bw, by + 1 + (noise(seed * 23 + k) * 3).toInt(), withAlpha(color, 0.5f * fade))
        }

        val scale = fitScale(title, w * 0.9f, 1.5f, 5f) * pop
        drawScaled(graphics, "§l$title", cx - split + jx, cy + jy, scale, withAlpha(0xFF2040, 0.8f * fade), shadow = false)
        drawScaled(graphics, "§l$title", cx + split + jx, cy - jy, scale, withAlpha(0x20E0FF, 0.8f * fade), shadow = false)
        drawScaled(graphics, "§l$title", cx + jx, cy, scale, withAlpha(0xFFFFFF, fade), shadow = false)

        val subScale = fitScale(subtitle, w * 0.7f, 1f, 2f) * pop
        drawScaled(graphics, "§l$subtitle", cx + jx * 0.5f, top + bandH + 6f + 4f * subScale, subScale, withAlpha(0xDDDDDD, fade))
    }

    private fun drawNeon(graphics: GuiGraphicsExtractor, title: String, subtitle: String, t: Float, fade: Float, pop: Float) {
        val w = BOX_WIDTH
        val h = BOX_HEIGHT
        val cx = w / 2f
        val cy = h * 0.4f
        val lit = neonLit(t, 0)
        val subLit = neonLit(t, 500)

        // Dark panel with a glowing 1px border (plus a fainter one outside it).
        graphics.fill(4, 6, w - 4, h - 6, withAlpha(0x0A0410, 0.85f * fade))
        neonFrame(graphics, 4, 6, w - 4, h - 6, withAlpha(NEON_PINK, (0.4f + 0.6f * lit) * fade))
        neonFrame(graphics, 3, 5, w - 3, h - 5, withAlpha(NEON_PINK, 0.25f * lit * fade))

        val scale = fitScale(title, w * 0.85f, 1.5f, 5f) * pop
        for ((ox, oy) in OUTLINE) drawScaled(graphics, "§l$title", cx + ox * scale * 0.75f, cy + oy * scale * 0.75f, scale, withAlpha(NEON_PINK, 0.18f * lit * fade), shadow = false)
        drawScaled(graphics, "§l$title", cx, cy, scale, withAlpha(NEON_PINK, (0.25f + 0.75f * lit) * fade), shadow = false)

        val subScale = fitScale(subtitle, w * 0.7f, 1f, 2f) * pop
        val subY = cy + 5f * scale + 4f + 4f * subScale
        for ((ox, oy) in OUTLINE) drawScaled(graphics, "§l$subtitle", cx + ox * 0.75f, subY + oy * 0.75f, subScale, withAlpha(NEON_CYAN, 0.15f * subLit * fade), shadow = false)
        drawScaled(graphics, "§l$subtitle", cx, subY, subScale, withAlpha(NEON_CYAN, (0.25f + 0.75f * subLit) * fade), shadow = false)
    }

    /** Neon brightness 0..1: broken-sign flicker for the first 0.5s, then a slow hum with a rare flicker. */
    private fun neonLit(t: Float, salt: Int): Float = when {
        t < 0.5f -> if (noise((t * 25f).toInt() + salt) > 0.45f) 1f else 0.1f
        noise((t * 10f).toInt() + 999 + salt) > 0.96f -> 0.3f
        else -> 0.85f + 0.15f * sin(t * 4f)
    }

    private fun neonFrame(graphics: GuiGraphicsExtractor, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        graphics.fill(x0, y0, x1, y0 + 1, color)
        graphics.fill(x0, y1 - 1, x1, y1, color)
        graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, color)
        graphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, color)
    }

    /** Deterministic 0..1 pseudo-random value for [n] (same input, same output, so animations don't strobe per frame). */
    private fun noise(n: Int): Float {
        var x = n * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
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
        val e = 1
        if (colors.background != 0) graphics.fill(0, 0, w, h, colors.background) // 0 = hidden
        val border = colors.border
        if (border != 0) {
            graphics.fill(0, 0, w, e, border)
            graphics.fill(0, h - e, w, h, border)
            graphics.fill(0, 0, e, h, border)
            graphics.fill(w - e, 0, w, h, border)
        }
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
        graphics.pose().translate(-(textWidth(text) - 1) / 2f, (-font.lineHeight / 2).toFloat())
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
        var cursor = -textWidth("§l$text") / 2
        text.forEachIndexed { i, ch ->
            val glyph = "§l$ch"
            val hop = sin(t * 12f + i * 0.6f) * 1.2f
            val color = withAlpha(hsb((t * 1.5f + i * 0.07f) % 1f, 0.85f, 1f), fade)
            if ((color ushr 24) >= 8) graphics.text(font, glyph, cursor, (-font.lineHeight / 2 + hop).toInt(), color, true)
            cursor += textWidth(glyph)
        }
        graphics.pose().popMatrix()
    }

    private fun fitScale(text: String, maxWidth: Float, min: Float, max: Float): Float {
        val width = textWidth("§l$text").coerceAtLeast(1)
        return (maxWidth / width).coerceIn(min, max)
    }

    /**
     * Drawn width of [text]. Bold is counted by hand (+1 per letter, vanilla's bold offset): in game,
     * mc.font.width("§l…") returned the plain width, so bold titles came out ~17% too wide and shifted right.
     * Assumes bold applies to the whole string, as every text here starts with §l.
     */
    private fun textWidth(text: String): Int {
        val plain = ChatFormatting.stripFormatting(text) ?: text
        return mc.font.width(plain) + if (text.contains("§l")) plain.codePointCount(0, plain.length) else 0
    }

    private fun hsb(hue: Float, saturation: Float, brightness: Float): Int = AwtColor.HSBtoRGB(hue, saturation, brightness) and 0xFFFFFF

    private fun withAlpha(rgb: Int, alpha: Float): Int = ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)

}

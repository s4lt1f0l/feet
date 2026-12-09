package com.feet.features.impl.render

import com.feet.FeetMod.mc
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.events.InputEvent
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.render.getStringWidth
import com.feet.utils.render.text
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.multiplayer.ClientLevel
import java.lang.ref.WeakReference

object CpsCounter : Module(
    name = "CPS Counter",
    description = "Shows left and right clicks per second, with max and average."
) {
    private val color by ColorSetting("Color", Color(255, 255, 255), desc = "Text color.")
    private val showMax by BooleanSetting("Show Max", true, desc = "Show highest CPS since the last reset.")
    private val showAverage by BooleanSetting("Show Average", true, desc = "Average CPS over seconds where you clicked at least once.")
    private val background by BooleanSetting("Background", true, desc = "Dark box behind the text.")
    private val backgroundColor by ColorSetting("Background Color", Color(0, 0, 0, 0.45f), allowAlpha = true, desc = "Color of the box.")
        .withDependency { background }

    /** Click timestamps within the last second, per button. */
    private class Tracker {
        val clicks = ArrayDeque<Long>()
        var max = 0
        // "While clicking" average: per-second buckets that had at least one click.
        var bucketStart = 0L
        var bucketCount = 0
        var activeSeconds = 0L
        var activeClicks = 0L

        fun click(now: Long) {
            clicks.addLast(now)
            prune(now)
            if (clicks.size > max) max = clicks.size
            if (now - bucketStart >= 1000L) {
                flushBucket()
                bucketStart = now
            }
            bucketCount++
        }

        fun prune(now: Long) {
            while (clicks.isNotEmpty() && now - clicks.first() >= 1000L) clicks.removeFirst()
        }

        fun flushBucket() {
            if (bucketCount > 0) {
                activeSeconds++
                activeClicks += bucketCount
            }
            bucketCount = 0
        }

        fun current(now: Long): Int { prune(now); return clicks.size }

        fun average(now: Long): Double {
            // include the running bucket only once its second is over, so the number doesn't jump mid-second
            if (bucketCount > 0 && now - bucketStart >= 1000L) { flushBucket() }
            return if (activeSeconds == 0L) 0.0 else activeClicks.toDouble() / activeSeconds
        }

        fun reset() {
            clicks.clear(); max = 0; bucketStart = 0L; bucketCount = 0; activeSeconds = 0L; activeClicks = 0L
        }
    }

    private val left = Tracker()
    private val right = Tracker()
    private var lastLevel = WeakReference<ClientLevel>(null)

    private val hud by HUD("CPS", "Clicks per second (left | right).") { example ->
        val now = System.currentTimeMillis()
        val lines = buildList {
            if (example) {
                add("CPS: 12 | 8")
                if (showMax) add("Max: 15 | 11")
                if (showAverage) add("Avg: 10.4 | 6.2")
            } else {
                add("CPS: ${left.current(now)} | ${right.current(now)}")
                if (showMax) add("Max: ${left.max} | ${right.max}")
                if (showAverage) add("Avg: ${"%.1f".format(left.average(now))} | ${"%.1f".format(right.average(now))}")
            }
        }
        val lineH = mc.font.lineHeight
        val pad = if (background) 2 else 0
        val w = lines.maxOf { getStringWidth(it) } + pad * 2
        val h = lines.size * (lineH + 1) - 1 + pad * 2
        if (background) fill(0, 0, w, h, backgroundColor.rgba)
        lines.forEachIndexed { i, line -> text(line, pad, pad + i * (lineH + 1), color) }
        w to h
    }

    init {
        // KeyMapping.click only fires with no screen open → in-game clicks only.
        on<InputEvent> {
            if (key.type != InputConstants.Type.MOUSE || mc.gui.screen() != null) return@on
            val now = System.currentTimeMillis()
            when (key.value) {
                // 26.3 mouse buttons are 1-based (left = 1, right = 3), not GLFW's 0/1
                InputConstants.MOUSE_BUTTON_LEFT -> left.click(now)
                InputConstants.MOUSE_BUTTON_RIGHT -> right.click(now)
            }
        }

        on<LevelEvent.Load> { reset() }

        on<TickEvent.End> {
            if (lastLevel.get() !== level) {
                if (lastLevel.get() != null) reset()
                lastLevel = WeakReference(level)
            }
        }
    }

    fun reset() {
        left.reset()
        right.reset()
    }
}

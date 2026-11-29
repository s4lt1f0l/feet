package com.feet.clickgui

import androidx.compose.runtime.*
import com.mojang.blaze3d.platform.InputConstants
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.impl.HUDSetting
import com.feet.clickgui.settings.impl.HudElement
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.ButtonStyle
import com.feet.clickgui.ui.kit.KitButton
import com.feet.clickgui.ui.kit.KitSwitch
import com.feet.clickgui.ui.kit.Padded
import com.feet.features.ModuleManager.hudSettingsCache
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.render.roundedShadow
import com.feet.utils.ui.compose.*
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import com.feet.clickgui.ui.kit.GuiText
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

object HudLayer {
    private var example by mutableStateOf(false)

    /** HUD selected in the editor; shows the scale handle and takes arrow keys. */
    var selected by mutableStateOf<HUDSetting?>(null)

    /** HUD being moved or scaled right now (no tooltip while set). */
    var active: HUDSetting? = null
        private set

    /** True while [active] is being scaled with the corner handle (not moved). */
    var scaling = false
        private set

    /** Snap guide lines of the current drag, in gui pixels. */
    var guideX: Int? = null
        private set
    var guideY: Int? = null
        private set

    /** Last time a scale changed, for the "125%" label. */
    var scaleChangedAt = 0L
        private set

    val ui by lazy {
        UiHost {
            for (setting in hudSettingsCache) key(setting) {
                if (shown(setting)) Hud(setting)
            }
            if (example) Toolbar()
        }
    }

    /** Toggled-off HUDs still appear (faded) in the editor so they can be moved and turned back on. */
    fun shown(setting: HUDSetting): Boolean =
        setting.module.enabled && (setting.hud.enabled || (example && setting.toggleable))

    fun render(graphics: GuiGraphicsExtractor, example: Boolean, mouseX: Int, mouseY: Int) {
        this.example = example
        ui.render(graphics, mc.window.guiScaledWidth, mc.window.guiScaledHeight, mouseX, mouseY)
    }

    fun settle() = ui.settle()

    fun hovered(mouseX: Int, mouseY: Int): HUDSetting? = ui.hitTest(mouseX, mouseY) as? HUDSetting

    fun markScaled() {
        scaleChangedAt = System.currentTimeMillis()
    }

    fun endInteraction() {
        active = null
        scaling = false
        guideX = null
        guideY = null
    }

    @Composable
    private fun Hud(setting: HUDSetting) {
        val hud = setting.hud
        CompositionLocalProvider(LocalTextShadow provides true) {
            Box {
                val content = Box { setting.content(example) }
                content.scale { hud.scale }
                    .offset({ ((hud.scale - 1f) * content.width / 2f).roundToInt() }, { ((hud.scale - 1f) * content.height / 2f).roundToInt() })
                if (example) {
                    Handle(setting)
                    if (selected === setting) ScaleHandle(setting)
                }
            }.offset({ hud.x }, { hud.y })
        }
    }

    @Composable
    private fun Handle(setting: HUDSetting) {
        var grabX by remember { mutableIntStateOf(0) }
        var grabY by remember { mutableIntStateOf(0) }
        val hud = setting.hud
        val interaction = remember { InteractionSource() }

        Canvas(size = { hud.scaledWidth to hud.scaledHeight }) {}
            .tag(setting)
            .hoverable(interaction)
            .pointerInput(
                onDrag = { event ->
                    move(setting, event.x().toInt() - grabX, event.y().toInt() - grabY, snap = ClickGUIModule.hudSnap && !event.hasShiftDown())
                },
                onRelease = { endInteraction() },
            ) { event ->
                when (event.button()) {
                    InputConstants.MOUSE_BUTTON_LEFT -> {
                        selected = setting
                        active = setting
                        grabX = event.x().toInt() - hud.x
                        grabY = event.y().toInt() - hud.y
                    }
                    InputConstants.MOUSE_BUTTON_RIGHT -> {
                        if (!setting.toggleable) return@pointerInput false
                        hud.enabled = !hud.enabled
                    }
                    else -> return@pointerInput false
                }
                true
            }
            .onScroll { amount ->
                setScale(hud, hud.scale + amount.sign.toFloat() * SCROLL_STEP)
                true
            }
            .drawBehind { graphics ->
                if (!hud.enabled) graphics.fill(x, y, right, bottom, GHOST_SCRIM)
                val color = when {
                    selected === setting -> Tokens.accent
                    interaction.hovered -> Tokens.TEXT
                    !hud.enabled -> Tokens.TEXT_MUTED
                    else -> Tokens.alpha(Tokens.TEXT, 0.45f)
                }
                graphics.roundedOutline(x - 1, y - 1, right + 1, bottom + 1, color, if (interaction.hovered || selected === setting) 1.5f else 1f, 3f)
            }
    }

    /** Bottom-right corner handle; dragging it scales the HUD with its top-left corner fixed. */
    @Composable
    private fun ScaleHandle(setting: HUDSetting) {
        var grabX by remember { mutableIntStateOf(0) }
        var grabY by remember { mutableIntStateOf(0) }
        val hud = setting.hud
        val interaction = remember { InteractionSource() }

        Canvas { graphics ->
            val fill = if (interaction.hovered || active === setting) Tokens.accentHover else Tokens.accent
            graphics.roundedRect(x, y, right, bottom, fill, 1.5f)
            graphics.roundedOutline(x, y, right, bottom, Tokens.BASE, 1f, 1.5f)
        }
            .size(SCALE_HANDLE, SCALE_HANDLE)
            .offset({ hud.scaledWidth - SCALE_HANDLE / 2 - 1 }, { hud.scaledHeight - SCALE_HANDLE / 2 - 1 })
            .tag(setting)
            .hoverable(interaction)
            .pointerInput(
                onDrag = { event ->
                    if (hud.width <= 0 || hud.height <= 0) return@pointerInput
                    val byWidth = (event.x() - hud.x + grabX) / hud.width
                    val byHeight = (event.y() - hud.y + grabY) / hud.height
                    val target = (maxOf(byWidth, byHeight) / SCALE_STEP).roundToInt() * SCALE_STEP
                    setScale(hud, target.toFloat(), keepCorner = true)
                },
                onRelease = { endInteraction() },
            ) { event ->
                if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return@pointerInput false
                active = setting
                scaling = true
                grabX = hud.x + hud.scaledWidth - event.x().toInt()
                grabY = hud.y + hud.scaledHeight - event.y().toInt()
                true
            }
    }

    @Composable
    private fun Toolbar() {
        val bar = Padded(Tokens.S2) {
            Row(spacing = Tokens.S3) {
                KitButton("Done", ButtonStyle.PRIMARY) { HudManager.done() }
                GuiText({ "Snap" }, { Tokens.TEXT_SECONDARY }, shadow = false).offset({ 0 }, { (TOOLBAR_ROW - 8) / 2 })
                KitSwitch(ClickGUIModule.hudSnap) { ClickGUIModule.hudSnap = !ClickGUIModule.hudSnap }
                    .offset({ 0 }, { (TOOLBAR_ROW - 12) / 2 })
                GuiText({ "Shift: free move" }, { Tokens.TEXT_MUTED }, shadow = false).offset({ 0 }, { (TOOLBAR_ROW - 8) / 2 })
            }
        }
        bar.offset({ (mc.window.guiScaledWidth - bar.width) / 2 }, { Tokens.S3 })
            .pointerInput { true } // clicks on the bar don't reach HUDs or deselect
            .onScroll { true }
            .drawBehind { graphics ->
                graphics.roundedShadow(x, y, right, bottom, Tokens.SHADOW, 8f, Tokens.MEDIUM)
                graphics.roundedRect(x, y, right, bottom, Tokens.OVERLAY, Tokens.R_MEDIUM)
                graphics.roundedOutline(x, y, right, bottom, Tokens.LINE, 1f, Tokens.R_MEDIUM)
            }
    }

    /** Moves [setting] to x/y, snapping its edges and center to the screen and other HUDs. */
    private fun move(setting: HUDSetting, rawX: Int, rawY: Int, snap: Boolean) {
        val hud = setting.hud
        var x = rawX
        var y = rawY
        guideX = null
        guideY = null
        if (snap) {
            val screenW = mc.window.guiScaledWidth
            val screenH = mc.window.guiScaledHeight
            val targetsX = arrayListOf(0, screenW / 2, screenW)
            val targetsY = arrayListOf(0, screenH / 2, screenH)
            for (other in hudSettingsCache) {
                if (other === setting || !shown(other)) continue
                val o = other.hud
                targetsX += listOf(o.x, o.x + o.scaledWidth / 2, o.x + o.scaledWidth)
                targetsY += listOf(o.y, o.y + o.scaledHeight / 2, o.y + o.scaledHeight)
            }
            snapAxis(x, hud.scaledWidth, targetsX)?.let { (shift, line) -> x += shift; guideX = line.coerceIn(0, screenW - 1) }
            snapAxis(y, hud.scaledHeight, targetsY)?.let { (shift, line) -> y += shift; guideY = line.coerceIn(0, screenH - 1) }
        }
        hud.x = x
        hud.y = y
        hud.clampToScreen()
    }

    /** Best (shift, guide line) bringing start, center or end of a [size] span at [pos] onto a target. */
    private fun snapAxis(pos: Int, size: Int, targets: List<Int>): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        for (edge in intArrayOf(pos, pos + size / 2, pos + size)) {
            for (target in targets) {
                val shift = target - edge
                if (abs(shift) <= SNAP_DISTANCE && (best == null || abs(shift) < abs(best.first))) best = shift to target
            }
        }
        return best
    }

    /** Sets the scale, capped so the HUD still fits on screen from its current top-left corner when [keepCorner]. */
    fun setScale(hud: HudElement, scale: Float, keepCorner: Boolean = false) {
        var max = HudElement.MAX_SCALE
        if (keepCorner && hud.width > 0 && hud.height > 0) {
            max = minOf(max, (mc.window.guiScaledWidth - hud.x).toFloat() / hud.width, (mc.window.guiScaledHeight - hud.y).toFloat() / hud.height)
        }
        val next = scale.coerceIn(HudElement.MIN_SCALE, max.coerceAtLeast(HudElement.MIN_SCALE))
        if (next != hud.scale) markScaled()
        hud.scale = next
        hud.clampToScreen()
    }

    @Composable
    fun DrawnHudContent(hud: HudElement, example: Boolean, block: GuiGraphicsExtractor.(example: Boolean) -> Pair<Int, Int>) {
        Canvas(size = { hud.width.coerceAtLeast(1) to hud.height.coerceAtLeast(1) }) { graphics ->
            graphics.pose().pushMatrix()
            graphics.pose().translate(x.toFloat(), y.toFloat())
            val (width, height) = graphics.block(example)
            graphics.pose().popMatrix()
            hud.onMeasured(width, height)
        }
    }

    private const val SCROLL_STEP = 0.1f
    private const val SCALE_STEP = 0.05
    private const val SCALE_HANDLE = 6
    private const val SNAP_DISTANCE = 4
    private const val TOOLBAR_ROW = 16
    private const val GHOST_SCRIM = 0xA0111317.toInt()
}

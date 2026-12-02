package com.feet.clickgui.ui.kit

import androidx.compose.runtime.*
import com.mojang.blaze3d.platform.InputConstants
import com.feet.FeetMod.mc
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.animateFloatAsState
import com.feet.clickgui.ui.animateProgress
import com.feet.utils.render.*
import com.feet.utils.ui.animations.Easing
import com.feet.utils.ui.compose.*
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.resources.Identifier
import kotlin.math.PI
import kotlin.math.roundToInt
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

/*
 * Feet widget kit. Every control here draws from [Tokens] only and takes its width from
 * the caller, so the same widgets work in any pane width.
 */

private fun textWidth(text: String) = GuiFont.width(text)

/** Compact on/off switch, 22×12. */
@Composable
fun KitSwitch(checked: Boolean, onClick: () -> Unit): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    val on = animateProgress(checked, Tokens.NORMAL, Easing.EASE_OUT)
    return Canvas { graphics ->
        val off = Tokens.mix(Tokens.CONTROL, Tokens.CONTROL_HOVER, hover.value)
        val onColor = Tokens.mix(Tokens.accent, Tokens.accentHover, hover.value)
        graphics.roundedRect(x, y, right, bottom, Tokens.mix(off, onColor, on.value), height / 2f)
        val knob = height / 2f - 2f
        val travel = width - height
        graphics.circle(x + height / 2 + (travel * on.value).roundToInt(), y + height / 2, knob, Tokens.TEXT)
    }.size(SWITCH_WIDTH, SWITCH_HEIGHT).hoverable(interaction).clickable(onClick = onClick)
}

/** Horizontal slider. [value] is 0..1. Width comes from the caller. */
@Composable
fun KitSlider(value: Float, onValueChange: (Float) -> Unit): UiNode {
    val interaction = remember { InteractionSource() }
    var dragging by remember { mutableStateOf(false) }
    val fill = remember { Animatable(value) }
    SideEffect { if (dragging) fill.snapTo(value) else fill.animateTo(value, Tokens.NORMAL, Easing.EASE_OUT) }
    val knob = animateProgress(Tokens.FAST) { dragging || interaction.hovered }

    val seek: UiNode.(MouseButtonEvent) -> Unit = { event ->
        val inner = (width - KNOB_PAD * 2).coerceAtLeast(1)
        onValueChange(((event.x() - x - KNOB_PAD) / inner).toFloat().coerceIn(0f, 1f))
    }

    return Canvas { graphics ->
        val top = y + (height - TRACK) / 2
        val left = x + KNOB_PAD
        val end = right - KNOB_PAD
        graphics.roundedRect(left, top, end, top + TRACK, Tokens.CONTROL, TRACK / 2f)
        val filled = left + ((end - left) * fill.value).roundToInt()
        if (filled > left) graphics.roundedRect(left, top, filled, top + TRACK, Tokens.accent, TRACK / 2f)
        val radius = 3.5f + 1f * knob.value
        graphics.circle(filled, top + TRACK / 2, radius + 1f, Tokens.alpha(Tokens.accent, 0.35f * knob.value))
        graphics.circle(filled, top + TRACK / 2, radius, Tokens.TEXT)
    }
        .height(SLIDER_HEIGHT)
        .hoverable(interaction)
        .pointerInput(
            onDrag = { dragging = true; seek(it) },
            onRelease = { dragging = false },
        ) { event -> (event.button() == InputConstants.MOUSE_BUTTON_LEFT).also { if (it) seek(event) } }
        .onFocusChanged { if (!it) dragging = false }
}

/**
 * Value shown as plain text that becomes editable on click. [onCommit] runs on Enter or when focus leaves.
 */
@Composable
fun KitValueField(text: () -> String, onCommit: (String) -> Unit, maxLength: Int = 12, filter: (String) -> String = { it }): UiNode {
    val host = LocalHost.current
    var focused by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val shown = text()
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered || focused }

    return Box {
        TextInput(
            shown, { draft = it }, maxLength, centered = true, filter = filter,
            onFocusChanged = {
                if (it) draft = shown else if (draft.isNotEmpty() && draft != shown) onCommit(draft)
                focused = it
            },
        ).width { (mc.font.width(if (focused) draft else shown) + Tokens.S3 * 2).coerceAtLeast(VALUE_MIN_WIDTH) } // EditBox draws in Minecraft's font
            .height(Tokens.CONTROL_HEIGHT)
    }
        .hoverable(interaction)
        .onKey { event ->
            if (event.key != InputConstants.KEY_RETURN && event.key != InputConstants.KEY_ESCAPE) return@onKey false
            if (event.key == InputConstants.KEY_ESCAPE) draft = shown
            host.focus(FocusRequester())
            true
        }
        .drawBehind { graphics ->
            val fill = Tokens.mix(Tokens.alpha(Tokens.CONTROL, 0f), Tokens.CONTROL, hover.value)
            graphics.roundedRect(x, y, right, bottom, fill, Tokens.R_SMALL)
            if (focused) graphics.roundedOutline(x, y, right, bottom, Tokens.accent, 1f, Tokens.R_SMALL)
        }
}

/** Single-line text field filling the width it is given. */
@Composable
fun KitTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    maxLength: Int = 32,
    focusRequester: FocusRequester? = null,
): UiNode {
    var focused by remember { mutableStateOf(false) }
    return TextInput(value, onValueChange, maxLength, focusRequester = focusRequester, onFocusChanged = { focused = it })
        .height(TEXT_FIELD_HEIGHT)
        .drawBehind { graphics ->
            graphics.roundedRect(x, y, right, bottom, Tokens.CONTROL, Tokens.R_SMALL)
            graphics.roundedOutline(x, y, right, bottom, if (focused) Tokens.accent else Tokens.LINE, 1f, Tokens.R_SMALL)
            if (value.isEmpty() && !focused && placeholder.isNotEmpty())
                graphics.guiText(placeholder, x + 4, y + (height - 8) / 2, Tokens.TEXT_MUTED, false)
        }
}

/** Segmented control; the selection highlight slides between segments. */
@Composable
fun KitSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit): UiNode {
    val widths = remember(options) { options.map { textWidth(it) + Tokens.S3 * 2 } }
    val starts = remember(widths) { widths.runningFold(0) { acc, w -> acc + w } }
    val slideX = animateFloatAsState(starts[selected].toFloat(), Tokens.NORMAL, Easing.EASE_OUT)
    val slideW = animateFloatAsState(widths[selected].toFloat(), Tokens.NORMAL, Easing.EASE_OUT)

    return Canvas { graphics ->
        graphics.roundedRect(x, y, right, bottom, Tokens.CONTROL, Tokens.R_SMALL)
        val left = x + 1 + slideX.value.roundToInt()
        graphics.roundedRect(left, y + 1, left + slideW.value.roundToInt() - 2, bottom - 1, Tokens.accent, Tokens.R_SMALL - 1f)
        options.forEachIndexed { index, option ->
            val sx = x + 1 + starts[index]
            val color = if (index == selected) Tokens.TEXT else Tokens.TEXT_SECONDARY
            graphics.guiText(option, sx + (widths[index] - textWidth(option)) / 2, y + (height - 8) / 2, color, false)
        }
    }
        .size(starts.last() + 2, Tokens.CONTROL_HEIGHT)
        .pointerInput { event ->
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return@pointerInput false
            val local = (event.x() - x - 1).toInt()
            val index = starts.indexOfLast { it <= local }.coerceIn(0, options.lastIndex)
            onSelect(index)
            true
        }
}

/** Small rounded chip with text. Used for keybinds and dropdown triggers. */
@Composable
fun KitChip(text: () -> String, active: () -> Boolean = { false }, color: () -> Int = { Tokens.TEXT }): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    return Canvas(size = { (textWidth(text()) + Tokens.S3 * 2).coerceAtLeast(CHIP_MIN_WIDTH) to Tokens.CONTROL_HEIGHT }) { graphics ->
        val fill = Tokens.mix(Tokens.CONTROL, Tokens.CONTROL_HOVER, hover.value)
        graphics.roundedRect(x, y, right, bottom, fill, Tokens.R_SMALL)
        if (active()) graphics.roundedOutline(x, y, right, bottom, Tokens.accent, 1f, Tokens.R_SMALL)
        val value = text()
        graphics.guiText(value, x + (width - textWidth(value)) / 2, y + (height - 8) / 2, color(), false)
    }.hoverable(interaction)
}

enum class ButtonStyle { GHOST, PRIMARY }

/** Button sized to its label unless [fixedWidth] is given. */
@Composable
fun KitButton(text: String, style: ButtonStyle = ButtonStyle.GHOST, fixedWidth: Int? = null, onClick: () -> Unit): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    val w = fixedWidth ?: (textWidth(text) + Tokens.S4 * 2)
    return Canvas { graphics ->
        when (style) {
            ButtonStyle.GHOST -> {
                graphics.roundedRect(x, y, right, bottom, Tokens.mix(Tokens.CONTROL, Tokens.CONTROL_HOVER, hover.value), Tokens.R_SMALL)
                graphics.roundedOutline(x, y, right, bottom, Tokens.LINE, 1f, Tokens.R_SMALL)
            }
            ButtonStyle.PRIMARY -> graphics.roundedRect(x, y, right, bottom, Tokens.mix(Tokens.accent, Tokens.accentHover, hover.value), Tokens.R_SMALL)
        }
        graphics.guiText(text, x + (width - textWidth(text)) / 2, y + (height - 8) / 2, Tokens.TEXT, false)
    }.size(w, BUTTON_HEIGHT).hoverable(interaction).clickable(onClick = onClick)
}

/** Color swatch with a hairline border. */
@Composable
fun KitSwatch(color: () -> Int, onClick: () -> Unit): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    return Canvas { graphics ->
        graphics.roundedRect(x, y, right, bottom, color(), Tokens.R_SMALL)
        graphics.roundedOutline(x, y, right, bottom, Tokens.mix(Tokens.LINE, Tokens.TEXT_SECONDARY, hover.value), 1f, Tokens.R_SMALL)
    }.size(SWATCH_WIDTH, Tokens.CONTROL_HEIGHT).hoverable(interaction).clickable(onClick = onClick)
}

/** Tiny label pill, e.g. location badge "Kuudra". */
@Composable
fun KitBadge(text: String, color: Int = Tokens.TEXT_SECONDARY): UiNode =
    Canvas { graphics ->
        graphics.roundedRect(x, y, right, bottom, Tokens.alpha(color, 0.14f), Tokens.R_SMALL)
        graphics.guiText(text, x + Tokens.S2, y + (height - 8) / 2 + 1, color, false)
    }.size(textWidth(text) + Tokens.S2 * 2, BADGE_HEIGHT)

/** Collapsible section header: muted caps title, chevron, hairline. Width comes from the caller. */
@Composable
fun KitSectionHeader(title: String, expanded: Boolean, onToggle: () -> Unit): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    val turn = animateProgress(expanded, Tokens.NORMAL, Easing.EASE_OUT)
    val caps = remember(title) { title.uppercase() }
    return Box {
        Icon(CHEVRON, CHEVRON_SIZE, hovered = { interaction.hovered }, rotation = { turn.value * QUARTER_TURN })
            .offset({ 0 }, { (SECTION_HEIGHT - CHEVRON_SIZE) / 2 })
    }
        .height(SECTION_HEIGHT)
        .hoverable(interaction)
        .clickable(onClick = onToggle)
        .drawBehind { graphics ->
            val color = Tokens.mix(Tokens.TEXT_MUTED, Tokens.TEXT_SECONDARY, hover.value)
            val textX = x + CHEVRON_SIZE + Tokens.S2
            graphics.guiText(caps, textX, y + (height - 8) / 2, color, false)
            val lineX = textX + textWidth(caps) + Tokens.S3
            if (lineX < right) graphics.fill(lineX, y + height / 2, right, y + height / 2 + 1, Tokens.LINE)
        }
}

/** 1px horizontal hairline. Width comes from the caller. */
@Composable
fun KitDivider(): UiNode = Canvas { graphics -> graphics.fill(x, y, right, y + 1, Tokens.LINE) }.height(1)

/** Texture icon that grows slightly on hover; [rotation] in radians. */
@Composable
fun Icon(
    texture: Identifier,
    size: Int,
    hovered: (() -> Boolean)? = null,
    rotation: () -> Float = { 0f },
    onClick: (() -> Unit)? = null,
): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress { hovered?.invoke() ?: interaction.hovered }
    return Canvas { graphics ->
        graphics.pose().pushMatrix()
        graphics.pose().translate(x + size / 2f, y + size / 2f)
        graphics.pose().scale(1f + 0.15f * hover.value)
        graphics.pose().rotate(rotation())
        graphics.pose().translate(-size / 2f, -size / 2f)
        graphics.roundedTexture(0, 0, size, size, texture)
        graphics.pose().popMatrix()
    }.clickable(onClick = onClick).size(size).hoverable(interaction)
}

const val SWITCH_WIDTH = 22
const val SWITCH_HEIGHT = 12
const val SLIDER_HEIGHT = 12
const val BUTTON_HEIGHT = 16
const val BADGE_HEIGHT = 10
const val SECTION_HEIGHT = 16
const val TEXT_FIELD_HEIGHT = 16
const val SWATCH_WIDTH = 22
private const val TRACK = 4
private const val KNOB_PAD = 5
private const val VALUE_MIN_WIDTH = 24
private const val CHIP_MIN_WIDTH = 24
private const val CHEVRON_SIZE = 10
private const val QUARTER_TURN = (PI / 2).toFloat()
private val CHEVRON: Identifier = Identifier.fromNamespaceAndPath("feet", "textures/chevron.png")

/** Single line of menu text in the menu font (see [GuiFont]). */
@Composable
fun GuiText(text: () -> String, color: () -> Int = { Tokens.TEXT }, shadow: Boolean = false): UiNode =
    Canvas(size = { GuiFont.width(text()) to Tokens.TEXT_HEIGHT }) { graphics -> graphics.guiText(text(), x, y, color(), shadow) }

package com.feet.clickgui.settings.impl

import androidx.compose.runtime.*
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.AnimatedVisibility
import com.feet.clickgui.ui.animateProgress
import com.feet.clickgui.ui.kit.KitChip
import com.feet.clickgui.ui.kit.KitRow
import com.feet.clickgui.ui.kit.KitSegmented
import com.feet.clickgui.ui.kit.Popover
import com.feet.utils.capitalizeFirst
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.ui.compose.*
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

val Enum<*>.label: String
    get() = toString().takeIf { it != name }
        ?: name.split('_').joinToString(" ") { it.lowercase().capitalizeFirst() }

/**
 * Enum picker. Few short options → segmented control (inline, or on its own line);
 * otherwise a chip that opens an option list. Right-click the chip cycles.
 */
class SelectorSetting<E : Enum<E>>(
    name: String,
    override val default: E,
    desc: String,
    val options: List<E> = default.declaringJavaClass.enumConstants.asList()
) : RenderableSetting<E>(name, desc), Saving {

    override var value: E by mutableStateOf(default)

    fun cycle() {
        value = options[(options.indexOf(value) + 1) % options.size]
    }

    private val labels by lazy { options.map { it.label } }
    private val segmentedWidth by lazy { labels.sumOf { GuiFont.width(it) + Tokens.S3 * 2 } + 2 }

    @Composable
    override fun Content() {
        val width = LocalRowWidth.current
        val labelSpace = width - GuiFont.width(name) - Tokens.S3
        when {
            options.size <= 4 && segmentedWidth <= labelSpace ->
                KitRow { KitSegmented(labels, options.indexOf(value)) { value = options[it] } }
            options.size <= 4 && segmentedWidth <= width -> Column {
                KitRow(height = 16)
                KitSegmented(labels, options.indexOf(value)) { value = options[it] }
                Box().height(Tokens.S2)
            }
            else -> ListPicker()
        }
    }

    @Composable
    private fun ListPicker() {
        KitRow {
            lateinit var chip: UiNode
            chip = KitChip({ "${value.label}  ▾" }, active = { Popover.isOpenFor(this@SelectorSetting) })
                .clickable(onRightClick = ::cycle) { Popover.toggle(chip, this@SelectorSetting) { OptionList() } }
        }
    }

    @Composable
    private fun OptionList() {
        val width = remember { (labels.maxOf { GuiFont.width(it) } + Tokens.S3 * 3 + GuiFont.width("✔")).coerceAtLeast(80) }
        Column {
            options.forEach { option ->
                Option(option, width) {
                    value = option
                    Popover.close()
                }
            }
        }
    }

    @Composable
    private fun Option(option: E, width: Int, onClick: () -> Unit) {
        val interaction = remember { InteractionSource() }
        val hover = animateProgress(Tokens.FAST) { interaction.hovered }
        Canvas { graphics ->
            if (hover.value > 0f) graphics.roundedRect(x + 2, y + 1, right - 2, bottom - 1, Tokens.alpha(Tokens.CONTROL_HOVER, hover.value), Tokens.R_SMALL)
            val selected = option == value
            graphics.guiText(option.label, x + Tokens.S3, y + (height - 8) / 2, if (selected) Tokens.accent else Tokens.TEXT_SECONDARY, false)
            if (selected) graphics.guiText("✔", right - Tokens.S3 - GuiFont.width("✔"), y + (height - 8) / 2, Tokens.accent, false)
        }.size(width, OPTION_HEIGHT).hoverable(interaction).clickable(onClick = onClick)
    }

    override fun write(gson: Gson): JsonElement = JsonPrimitive(value.name)

    override fun read(element: JsonElement, gson: Gson) {
        val saved = element.asString ?: return
        value = options.firstOrNull { it.name == saved }
            ?: options.firstOrNull { it.label.equals(saved, ignoreCase = true) }
            ?: return
    }

    private companion object {
        const val OPTION_HEIGHT = 16
    }
}

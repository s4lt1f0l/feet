package com.feet.clickgui.settings.impl

import androidx.compose.runtime.*
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.mojang.blaze3d.platform.InputConstants
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.utils.ui.compose.*
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.KitRow
import com.feet.clickgui.ui.kit.KitSlider
import com.feet.clickgui.ui.kit.KitValueField
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Setting that lets you pick a number between a range.
 * @author Stivais, Aton
 */
@Suppress("UNCHECKED_CAST")
class NumberSetting<E>(
    name: String,
    override val default: E = 1.0 as E,
    range: ClosedFloatingPointRange<Double>,
    increment: Number = 1,
    desc: String,
    private val unit: String = "",
    /** Extra text shown after the value in brackets, e.g. the value actually applied; null = none. */
    private val note: () -> String? = { null },
) : RenderableSetting<E>(name, desc), Saving where E : Number, E : Comparable<E> {

    constructor(
        name: String,
        default: E,
        range: IntRange,
        increment: Number = 1,
        desc: String,
        unit: String = ""
    ) : this(name, default, range.first.toDouble()..range.last.toDouble(), increment, desc, unit)

    private fun Double.asE(): E = when (default) {
        is Int -> roundToInt()
        is Long -> roundToLong()
        is Float -> toFloat()
        else -> this
    } as E

    private val step = increment.toDouble()
    private val minimum = range.start
    private val maximum = range.endInclusive

    private var current by mutableStateOf(default)

    override var value: E
        get() = current
        set(value) {
            current = (round(value.toDouble() / step) * step).coerceIn(minimum, maximum).asE()
            display = format(current)
        }

    var display: String = format(default)
        private set

    init {
        value = default
    }

    var percent: Float
        get() = ((value.toDouble() - minimum) / (maximum - minimum)).toFloat()
        set(percent) {
            value = (minimum + percent.coerceIn(0f, 1f) * (maximum - minimum)).asE()
        }

    private fun format(value: E): String {
        val current = value.toDouble()
        return if (current % 1.0 == 0.0) "${current.toInt()}$unit"
        else "${(current * 100).roundToInt() / 100.0}$unit"
    }

    fun nudge(steps: Int) {
        value = (value.toDouble() + steps * step).coerceIn(minimum, maximum).asE()
    }

    @Composable
    override fun Content() {
        Column {
            KitRow(height = 18) {
                KitValueField({ note()?.let { "$display ($it)" } ?: display }, onCommit = { typed ->
                    typed.substringBefore('(').replace(unit, "").trim().replace(',', '.').toDoubleOrNull()?.let { value = it.asE() }
                }, filter = { text -> text.filter { it.isDigit() || it == '.' || it == ',' || it == '-' } })
            }
            KitSlider(percent) { percent = it }.width(LocalRowWidth.current)
            Box().height(Tokens.S2)
        }
            .onKey { event ->
                val steps = when (event.key) {
                    InputConstants.KEY_RIGHT, InputConstants.KEY_EQUALS -> 1
                    InputConstants.KEY_LEFT, InputConstants.KEY_MINUS -> -1
                    else -> return@onKey false
                }
                nudge(steps)
                true
            }
    }

    override fun write(gson: Gson): JsonElement = JsonPrimitive(value)

    override fun read(element: JsonElement, gson: Gson) {
        element.asNumber?.let { value = it.toDouble().asE() }
    }
}

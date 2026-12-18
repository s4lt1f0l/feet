package com.feet.features.rift.timecharm

import com.feet.FeetMod.mc
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import java.util.Optional

/** Clickable checklist of all charms and the steps of the opened one, drawn into the rectangle given to [draw]. */
class TimecharmList {
    /** A charm ([step] = null) or one of its steps. */
    private class Row(val charm: Charm, val step: Step?)

    private var open: Charm? = TimecharmGuide.current()?.first
    private var scroll = TimecharmGuide.current()?.second.let { step -> rows().indexOfFirst { it.step === step } - 5 } // clamped in draw

    private var x = 0
    private var y = 0
    private var w = 0
    private var h = 0
    private val visible get() = ((h - PAD * 2) / LINE - 1).coerceAtLeast(1) // last line = help

    private fun rows(): List<Row> = TimecharmData.charms.flatMap { charm ->
        listOf(Row(charm, null)) + if (charm === open) charm.steps.map { Row(charm, it) } else emptyList()
    }

    private fun inside(mouseX: Int, mouseY: Int) = mouseX in x until x + w && mouseY in y until y + h

    /** Height that fits every row. */
    fun height(): Int = (rows().size + 1) * LINE + PAD * 2

    private fun rowAt(rows: List<Row>, mouseX: Int, mouseY: Int): Row? {
        if (!inside(mouseX, mouseY) || mouseY < y + PAD) return null
        val line = (mouseY - y - PAD) / LINE
        return if (line < visible) rows.getOrNull(scroll + line) else null
    }

    fun draw(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int) {
        this.x = x
        this.y = y
        this.w = w
        this.h = h
        val rows = rows()
        scroll = scroll.coerceIn(0, (rows.size - visible).coerceAtLeast(0))
        g.fill(x, y, x + w, y + h, BACKGROUND)

        val current = TimecharmGuide.current()?.second
        val hovered = rowAt(rows, mouseX, mouseY)
        for (i in 0 until minOf(visible, rows.size - scroll)) {
            val row = rows[scroll + i]
            val ly = y + PAD + i * LINE
            if (row === hovered) g.fill(x, ly - 1, x + w, ly + LINE - 1, HOVER)
            g.text(mc.font, mc.font.plainSubstrByWidth(text(row, current), w - PAD * 2), x + PAD, ly, -1)
        }
        val help = mc.font.plainSubstrByWidth("§8Left-click: go there · Right-click: mark done", w - PAD * 2)
        g.text(mc.font, help, x + PAD, y + h - PAD - LINE + 2, -1)
    }

    /** Full title and tip of the hovered step (long titles are cut off in the list). Call before the screen draws. */
    fun queueTooltip(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val step = rowAt(rows(), mouseX, mouseY)?.step ?: return
        val lines = TimecharmGuide.wrap(step.title, "§e") + step.tip?.split("\n").orEmpty().flatMap { TimecharmGuide.wrap(it, "§7") }
        g.setTooltipForNextFrame(mc.font, lines.map { Component.literal(it) }, Optional.empty(), mouseX, mouseY)
    }

    private fun text(row: Row, current: Step?): String {
        val step = row.step
        if (step == null) {
            val number = TimecharmData.charms.indexOf(row.charm) + 1
            if (TimecharmGuide.isSecured(row.charm)) return "§a✔ $number. ${row.charm.name}"
            return "§b$number. ${row.charm.name} §7${row.charm.steps.count { TimecharmGuide.isDone(it) }}/${row.charm.steps.size}"
        }
        return when {
            TimecharmGuide.isDone(step) -> "   §a✔ §7${step.title}"
            step === current -> "   §e> ${step.title}"
            else -> "   §f${step.title}"
        }
    }

    /** True when the click was inside the list. */
    fun click(mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (!inside(mouseX, mouseY)) return false
        val row = rowAt(rows(), mouseX, mouseY) ?: return true
        when (button) {
            InputConstants.MOUSE_BUTTON_LEFT -> if (row.step != null) TimecharmGuide.goTo(row.step) else open = row.charm.takeIf { it !== open }
            InputConstants.MOUSE_BUTTON_RIGHT -> if (row.step != null) TimecharmGuide.toggle(row.step) else TimecharmGuide.toggleSecured(row.charm)
        }
        return true
    }

    /** True when the mouse was over the list. */
    fun scroll(mouseX: Int, mouseY: Int, amount: Double): Boolean {
        if (!inside(mouseX, mouseY)) return false
        if (amount != 0.0) scroll += if (amount < 0) 3 else -3 // clamped in draw
        return true
    }

    private companion object {
        const val LINE = 11
        const val PAD = 6
        val BACKGROUND = 0xE0101018.toInt()
        const val HOVER = 0x30FFFFFF
    }
}

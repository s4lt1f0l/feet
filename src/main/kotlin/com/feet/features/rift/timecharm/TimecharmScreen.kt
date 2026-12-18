package com.feet.features.rift.timecharm

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/** /feet timecharm: the [TimecharmList] on its own. */
class TimecharmScreen : Screen(Component.literal("Timecharm Guide")) {
    private val list = TimecharmList()

    override fun isPauseScreen() = false

    override fun extractRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        list.queueTooltip(g, mouseX, mouseY)
        super.extractRenderState(g, mouseX, mouseY, partialTick)
        val w = minOf(360, width - 20)
        val h = minOf(320, height - 20)
        list.draw(g, (width - w) / 2, (height - h) / 2, w, h, mouseX, mouseY)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean =
        list.click(event.x().toInt(), event.y().toInt(), event.button()) || super.mouseClicked(event, doubleClick)

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean =
        list.scroll(mouseX.toInt(), mouseY.toInt(), scrollY)
}

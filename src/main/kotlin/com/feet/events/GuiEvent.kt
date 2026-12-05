package com.feet.events

import com.feet.events.core.CancellableEvent
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.world.inventory.Slot

abstract class GuiEvent(val screen: Screen) : CancellableEvent() {

    class Render(screen: Screen, val guiGraphics: GuiGraphicsExtractor, val mouseX: Int, val mouseY: Int) : GuiEvent(screen)

    class SlotClick(screen: Screen, val slotIndex: Int, val button: Int) : GuiEvent(screen)

    class RenderSlot(screen: Screen, val guiGraphics: GuiGraphicsExtractor, val slot: Slot) : GuiEvent(screen)

    /** After the slot's item is drawn (same coordinates as [RenderSlot]); drawing here covers the item. */
    class RenderSlotPost(screen: Screen, val guiGraphics: GuiGraphicsExtractor, val slot: Slot) : GuiEvent(screen)

    class DrawTooltip(screen: Screen, val guiGraphics: GuiGraphicsExtractor, val mouseX: Int, val mouseY: Int) : GuiEvent(screen)
}
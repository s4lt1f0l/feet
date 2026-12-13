package com.feet.features.impl.render

import com.feet.FeetMod.mc
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.render.text
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

object ArmorHud : Module(
    name = "Armor HUD",
    description = "Shows your worn armor pieces with their names."
) {
    private val layout by SelectorSetting("Layout", Layout.VERTICAL, "Stack pieces top to bottom or in a row.")
    private val align by SelectorSetting("Align", Align.RIGHT, "Vertical layout: icons in a column on the left (names after) or on the right (names before).")
        .withDependency { layout == Layout.VERTICAL }
    private val showNames by BooleanSetting("Show Names", true, desc = "Item name next to each icon.")
    private val background by BooleanSetting("Background", false, desc = "Dark box behind the HUD.")
    private val backgroundColor by ColorSetting("Background Color", Color(0, 0, 0, 0.45f), allowAlpha = true, desc = "Color of the box.")
        .withDependency { background }

    @Suppress("unused")
    private enum class Layout(private val label: String) {
        VERTICAL("Vertical"), HORIZONTAL("Horizontal");
        override fun toString() = label
    }

    @Suppress("unused")
    private enum class Align(private val label: String) {
        LEFT("Left"), RIGHT("Right");
        override fun toString() = label
    }

    private val SLOTS = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
    // Lazy: ItemStacks can't be built while modules load (item components not bound yet → crash on startup).
    private val EXAMPLE by lazy { listOf(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS)
        .map { ItemStack(it) } }

    private const val ICON = 16
    private const val GAP = 2

    private val hud by HUD("Armor", "Your helmet, chestplate, leggings and boots.") { example ->
        val player = mc.player
        // Empty slots stay as EMPTY so they keep their gap.
        val stacks = if (example || player == null) EXAMPLE else SLOTS.map { player.getItemBySlot(it) }
        val names = stacks.map { if (showNames && !it.isEmpty) it.hoverName.visualOrderText else null }
        val cellW = stacks.indices.map { ICON + (names[it]?.let { n -> GAP + mc.font.width(n) } ?: 0) }
        val pad = if (background) 2 else 0
        val vertical = layout == Layout.VERTICAL

        val w = (if (vertical) cellW.max() else cellW.sum() + GAP * 2 * (stacks.size - 1)) + pad * 2
        val h = (if (vertical) stacks.size * ICON + (stacks.size - 1) * GAP else ICON) + pad * 2
        if (background) fill(0, 0, w, h, backgroundColor.rgba)

        var x = pad
        var y = pad
        stacks.forEachIndexed { i, stack ->
            val textY = y + (ICON - mc.font.lineHeight) / 2 + 1
            if (vertical) { // icons in one column; Right: names right-aligned to their left, Left: names after them
                val right = align == Align.RIGHT
                val iconX = if (right) w - pad - ICON else pad
                if (!stack.isEmpty) item(stack, iconX, y)
                names[i]?.let { text(it, if (right) iconX - GAP - mc.font.width(it) else iconX + ICON + GAP, textY) }
                y += ICON + GAP
            } else {
                if (!stack.isEmpty) item(stack, x, y)
                names[i]?.let { text(it, x + ICON + GAP, textY) }
                x += cellW[i] + GAP * 2
            }
        }
        w to h
    }
}

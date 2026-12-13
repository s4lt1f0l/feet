package com.feet.utils.itemlist

import com.feet.FeetMod.mc
import com.feet.features.impl.skyblock.ItemList
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import com.mojang.blaze3d.platform.InputConstants
import java.util.Locale

/**
 * Shows recipes for an item ([usages] = false) or recipes using it (true), one per page.
 * Left-click an item for its recipes, right-click for its usages; Esc/Backspace goes back.
 */
class RecipeScreen private constructor(
    private val parent: Screen?,
    private val itemId: String,
    private val usages: Boolean,
    private val recipes: List<NeuRecipe>,
) : Screen(Component.literal("Recipes")) {

    private var page = 0
    private val slots = ArrayList<Slot>()
    private class Slot(val x: Int, val y: Int, val ing: Ingredient, val note: String? = null)

    private val boxW = 200
    private val boxH = 150
    private val left get() = (width - boxW) / 2
    private val top get() = (height - boxH) / 2

    override fun isPauseScreen() = false

    override fun extractRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.extractRenderState(g, mouseX, mouseY, partialTick)
        g.fill(left, top, left + boxW, top + boxH, 0xE0101018.toInt())
        g.fill(left, top, left + boxW, top + 1, 0xFF5A5AFF.toInt())

        val itemName = NeuRepo.items[itemId]?.let { ItemSearch.cleanName(it) } ?: itemId
        g.text(font, (if (usages) "§eUsages: §f" else "§eRecipe: §f") + itemName, left + 6, top + 5, -1)
        val recipe = recipes.getOrNull(page) ?: return
        g.text(font, "§7${label(recipe)}", left + 6, top + 17, -1)
        if (recipes.size > 1) {
            val nav = "§7< §f${page + 1}/${recipes.size} §7>"
            g.text(font, nav, left + boxW - 6 - font.width(nav), top + 5, -1)
        }

        slots.clear()
        layout(recipe, left + 10, top + 32, g)

        var hovered: Slot? = null
        for (s in slots) {
            g.fill(s.x - 1, s.y - 1, s.x + 17, s.y + 17, 0xFF2A2A36.toInt())
            val stack = NeuStacks.stack(s.ing.id)
            g.item(stack, s.x, s.y)
            val count = s.ing.count
            if (count != 1.0) g.itemDecorations(font, stack, s.x, s.y, formatCount(count))
            if (mouseX in s.x until s.x + 16 && mouseY in s.y until s.y + 16) hovered = s
        }
        hovered?.let { s ->
            g.fill(s.x, s.y, s.x + 16, s.y + 16, 0x80FFFFFF.toInt())
            g.setTooltipForNextFrame(font, ItemList.tooltipLines(s.ing.id, s.ing.count, s.note), java.util.Optional.empty(), mouseX, mouseY)
        }
        g.text(font, "§8Left: recipe · Right: usages · Esc: back", left + 6, top + boxH - 11, -1)
    }

    private fun label(r: NeuRecipe): String = when (r) {
        is NeuRecipe.Crafting -> "Crafting"
        is NeuRecipe.Forge -> "Forge · ${duration(r.durationSeconds)}"
        is NeuRecipe.NpcShop -> "NPC Shop · " + (NeuRepo.items[r.npcId]?.let { ItemSearch.cleanName(it) } ?: r.npcId)
        is NeuRecipe.Trade -> "Trade"
        is NeuRecipe.Drops -> "Drops · " + r.mobName.replace(Regex("§."), "")
        is NeuRecipe.KatUpgrade -> "Kat Upgrade · ${duration(r.seconds)} · ${formatCount(r.coins.toDouble())} coins"
        is NeuRecipe.Anvil -> "Anvil"
    }

    private fun layout(r: NeuRecipe, x: Int, y: Int, g: GuiGraphicsExtractor) {
        val arrowX = x + 70
        fun arrow(ay: Int) = g.text(font, "§f→", arrowX, ay + 4, -1)
        when (r) {
            is NeuRecipe.Crafting -> {
                r.grid.forEachIndexed { i, ing -> if (ing != null) slots += Slot(x + (i % 3) * 18, y + (i / 3) * 18, ing) }
                arrow(y + 18); slots += Slot(arrowX + 20, y + 18, r.output)
            }
            is NeuRecipe.Forge -> {
                r.inputs.forEachIndexed { i, ing -> slots += Slot(x + (i % 3) * 18, y + (i / 3) * 18, ing) }
                arrow(y + 18); slots += Slot(arrowX + 20, y + 18, r.output)
            }
            is NeuRecipe.NpcShop -> {
                r.cost.forEachIndexed { i, ing -> slots += Slot(x + (i % 3) * 18, y + (i / 3) * 18, ing) }
                arrow(y + 18); slots += Slot(arrowX + 20, y + 18, r.result)
                slots += Slot(arrowX + 60, y + 18, Ingredient(r.npcId, 1.0), "§7Sold by this NPC")
            }
            is NeuRecipe.Trade -> {
                slots += Slot(x, y + 18, r.cost); arrow(y + 18); slots += Slot(arrowX + 20, y + 18, r.result)
            }
            is NeuRecipe.KatUpgrade -> {
                slots += Slot(x, y, r.input)
                r.items.forEachIndexed { i, ing -> slots += Slot(x + (i % 3) * 18, y + 18 + (i / 3) * 18, ing) }
                arrow(y + 18); slots += Slot(arrowX + 20, y + 18, r.output)
            }
            is NeuRecipe.Drops -> {
                slots += Slot(x, y, Ingredient(r.mobId, 1.0), r.extra.joinToString("\n"))
                r.drops.forEachIndexed { i, (ing, chance) ->
                    slots += Slot(x + 24 + (i % 8) * 18, y + (i / 8) * 18, ing, if (chance.isNotEmpty()) "§7Chance: §e$chance" else null)
                }
            }
            is NeuRecipe.Anvil -> {
                r.inputs.forEachIndexed { i, ing -> slots += Slot(x + (i % 3) * 18, y + 18 + (i / 3) * 18, ing) }
                arrow(y + 18); slots += Slot(arrowX + 20, y + 18, r.output)
            }
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val mx = event.x().toInt()
        val my = event.y().toInt()
        if (recipes.size > 1 && my in top + 3..top + 14 && mx in left + boxW / 2..left + boxW) {
            page = if (mx < left + boxW - 30) (page - 1 + recipes.size) % recipes.size else (page + 1) % recipes.size
            return true
        }
        val s = slots.firstOrNull { mx in it.x until it.x + 16 && my in it.y until it.y + 16 } ?: return super.mouseClicked(event, doubleClick)
        open(s.ing.id, usages = event.button() == InputConstants.MOUSE_BUTTON_RIGHT, parent = this)
        return true
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (recipes.size > 1 && scrollY != 0.0) page = Math.floorMod(page + if (scrollY < 0) 1 else -1, recipes.size)
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        when (event.key()) {
            InputConstants.KEY_BACKSPACE, InputConstants.KEY_ESCAPE -> { onClose(); return true }
            InputConstants.KEY_LEFT -> if (recipes.isNotEmpty()) page = Math.floorMod(page - 1, recipes.size)
            InputConstants.KEY_RIGHT -> if (recipes.isNotEmpty()) page = Math.floorMod(page + 1, recipes.size)
            else -> return super.keyPressed(event)
        }
        return true
    }

    override fun onClose() {
        mc.gui.setScreen(parent)
    }

    companion object {
        /** Opens recipes/usages for [id]; tells you in chat when there are none. */
        fun open(id: String, usages: Boolean, parent: Screen? = mc.gui.screen()) {
            val list = (if (usages) NeuRepo.usagesOf[id] else NeuRepo.recipesFor[id]).orEmpty()
            if (list.isEmpty()) {
                com.feet.utils.modMessage("§7No ${if (usages) "usages" else "recipes"} for §f${NeuRepo.items[id]?.let { ItemSearch.cleanName(it) } ?: id}§7.")
                return
            }
            mc.gui.setScreen(RecipeScreen(parent, id, usages, list))
        }

        private fun duration(seconds: Int): String = when {
            seconds >= 3600 -> "${seconds / 3600}h" + (if (seconds % 3600 >= 60) " ${seconds % 3600 / 60}m" else "")
            seconds >= 60 -> "${seconds / 60}m"
            else -> "${seconds}s"
        }

        fun formatCount(n: Double): String = when {
            n >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", n / 1e9)
            n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1e6)
            n >= 10_000 -> String.format(Locale.US, "%.0fk", n / 1e3)
            n == Math.floor(n) -> n.toLong().toString()
            else -> String.format(Locale.US, "%.1f", n)
        }
    }
}

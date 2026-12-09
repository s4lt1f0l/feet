package com.feet.features.impl.skyblock

import com.feet.clickgui.settings.impl.ActionSetting
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.utils.loreString
import com.feet.clickgui.ClickGUI
import com.feet.events.GuiEvent
import com.feet.events.ScreenEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.features.ModuleManager
import com.feet.utils.ItemPrices
import com.feet.utils.customData
import com.feet.utils.itemId
import com.feet.utils.itemlist.Calculator
import com.feet.utils.itemlist.ItemSearch
import com.feet.utils.itemlist.NeuItem
import com.feet.utils.itemlist.NeuRepo
import com.feet.utils.itemlist.NeuStacks
import com.feet.utils.itemlist.RecipeScreen
import com.feet.utils.modMessage
import com.feet.utils.setClipboardContent
import com.google.gson.JsonParser
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.ChatFormatting
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import com.mojang.blaze3d.platform.InputConstants
import java.util.Locale
import java.util.Optional

/**
 * SkyBlock item list beside inventories and chests (data: NEU-REPO). REI-style search bar under it.
 * Hover an item (in the list or your inventory) and press R for its recipe, U for its usages.
 */
object ItemList : Module(
    name = "Item List",
    description = "SkyBlock item list next to inventories with REI-style search, recipes (R) and usages (U). Data from NEU-REPO."
) {
    private val showInChests by BooleanSetting("Show In Chests", true, desc = "Also shows the list next to chests and other menus, not only your inventory.")
    private val columns by NumberSetting("Columns", 0, 0..30, 1, desc = "Items per row. 0 = fill the free space. Reopen the inventory to resize the search bar.")
    private var searchInventory by BooleanSetting("Search Inventory", true, desc = "While searching, dims items in your inventory / the open chest that don't match. Double-click the search bar to toggle (yellow border = on).")
    private val priceOnHover by BooleanSetting("Price On Hover", true, desc = "Adds bazaar buy order / sell order prices (or auction lowest BIN) to item tooltips in the list and recipe screens.")
    private val petPrices by BooleanSetting("Pet Prices", true, desc = "Adds Lvl 1 and Lvl 100 auction lowest BIN (same pet + rarity) to every pet tooltip: inventories, AH, menus and the list.")
    // Lore Info (merged in 0.28.31; ported from SkyOcean's DungeonQualityLoreModifier / DyeHexLoreModifier, MIT)
    private val dungeonQuality by BooleanSetting("Dungeon Quality", true, desc = "Dungeon drops: 'Item Quality: N/50' and 'Tier: N/10' tooltip lines. Red when maxed.")
    private val dyeHex by BooleanSetting("Dye Hex", true, desc = "Dyed armor: 'Color: #RRGGBB' tooltip line with a color square.")
    private val recipeKey by KeybindSetting("Recipe Key", InputConstants.KEY_R, desc = "While hovering an item: show its recipe.")
    private val usageKey by KeybindSetting("Usage Key", InputConstants.KEY_U, desc = "While hovering an item: show recipes that use it.")
    private val reload by ActionSetting("Reload Repo", desc = "Checks GitHub for a newer NEU-REPO and reloads it.") {
        if (NeuRepo.isLoading) modMessage("§7NEU-REPO is already loading (${NeuRepo.status}).")
        else {
            NeuRepo.ensureLoaded(force = true)
            modMessage("§7Reloading NEU-REPO…")
        }
    }

    private const val CELL = 18
    private const val MARGIN = 6

    private var query = ""
    private var parsed = ItemSearch.parse("")
    private var results: List<NeuItem> = emptyList()
    private var resultsFor: Any? = null
    private var page = 0

    private var box: EditBox? = null
    private var boxScreen: Screen? = null
    private var lastBoxClick = 0L

    /** Result when the search text is math (item filtering is skipped then); [calcRect] = drawn result, click copies it. */
    private var calc: Double? = null
    private var calcRect: IntArray? = null

    private class Layout(val x0: Int, val y0: Int, val cols: Int, val rows: Int) {
        val perPage get() = cols * rows
        val gridY get() = y0 + 12
    }

    private val petIdRegex = Regex("^([A-Z0-9_]+);([0-5])$") // NEU pet id: TYPE;rarity index
    private val PET_TIERS = listOf("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC")

    init {
        ItemTooltipCallback.EVENT.register { stack, _, _, lines ->
            if (enabled) loreInfo(stack, lines)
        }
        ItemTooltipCallback.EVENT.register { stack, _, _, lines ->
            if (!enabled || !petPrices || stack.itemId != "PET") return@register
            val info = stack.customData.getString("petInfo").orElse(null) ?: return@register
            val obj = runCatching { JsonParser.parseString(info).asJsonObject }.getOrNull() ?: return@register
            val type = obj.get("type")?.asString ?: return@register
            val tier = obj.get("tier")?.asString ?: return@register
            lines += petLines(type, tier)
        }
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (!supported(screen)) return@register
            NeuRepo.ensureLoaded()
            addSearchBox(screen)
            // Tooltips must be queued before the screen draws (it shows the queued one at the end of its frame).
            ScreenEvents.beforeExtract(screen).register { s, g, mx, my, _ -> if (enabled) queueTooltip(s, g, mx, my) }
            // Panel right after the dark background, so the container and every tooltip draw on top of it.
            ScreenEvents.afterBackground(screen).register { s, g, mx, my, _ -> if (enabled) render(s, g, mx, my) }
            // Gear after the widgets (the search bar would cover it otherwise).
            ScreenEvents.afterExtract(screen).register { s, g, mx, my, _ -> if (enabled) renderGear(s, g, mx, my) }
            ScreenMouseEvents.allowMouseScroll(screen).register { s, mx, my, _, vy ->
                val l = layout(s) ?: return@register true
                if (!enabled || !inGrid(l, mx.toInt(), my.toInt()) || vy == 0.0) return@register true
                val pages = pageCount(l)
                page = Math.floorMod(page + if (vy < 0) 1 else -1, pages)
                false
            }
        }

        on<ScreenEvent.MouseClick> {
            val l = layout(screen) ?: return@on
            val mx = click.x().toInt()
            val my = click.y().toInt()
            val c = calc
            val cr = calcRect
            if (c != null && cr != null && boxScreen === screen && mx >= cr[0] && mx < cr[2] && my >= cr[1] && my < cr[3] &&
                click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                setClipboardContent(Calculator.plain(c))
                modMessage("§7Copied §f${Calculator.plain(c)}")
                cancel()
                return@on
            }
            val b = box
            if (b != null && boxScreen === screen && b.isMouseOver(click.x(), click.y()) && !inGear(screen, mx, my) &&
                click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                val now = System.currentTimeMillis()
                if (now - lastBoxClick < 250) {
                    searchInventory = !searchInventory
                    ModuleManager.saveConfigurations()
                    lastBoxClick = 0L
                } else lastBoxClick = now
            }
            if (inGear(screen, mx, my)) {
                ClickGUI.selectModule(this@ItemList)
                ClickGUI.returnTo = screen
                mc.setScreenAndShow(ClickGUI)
                cancel()
                return@on
            }
            // page arrows in the header
            if (my in l.y0 until l.y0 + 10 && mx in l.x0 until l.x0 + l.cols * CELL) {
                val pages = pageCount(l)
                page = if (mx < l.x0 + l.cols * CELL / 2) Math.floorMod(page - 1, pages) else Math.floorMod(page + 1, pages)
                cancel()
                return@on
            }
            if (!inGrid(l, mx, my)) return@on
            val item = itemAt(l, mx, my)
            if (item != null) RecipeScreen.open(item.id, usages = click.button() == InputConstants.MOUSE_BUTTON_RIGHT)
            cancel()
        }

        on<GuiEvent.RenderSlotPost> { dimSlot(screen, guiGraphics, slot) }

        on<ScreenEvent.KeyPress> {
            if (!supported(screen)) return@on
            val b = box
            if (b != null && boxScreen === screen && b.isFocused) {
                // Keep typed letters (E, numbers, Q) away from the inventory.
                if (input.key() == InputConstants.KEY_ESCAPE || input.key() == InputConstants.KEY_RETURN) b.isFocused = false
                else b.keyPressed(input)
                cancel()
                return@on
            }
            // Another text field (anvil rename, …) is typing: leave R/U alone.
            if (screen.focused is EditBox) return@on
            val recipe = input.key() == recipeKey.value
            val usage = input.key() == usageKey.value
            if (!recipe && !usage) return@on
            val id = hoveredId(screen) ?: return@on
            RecipeScreen.open(id, usages = usage)
            cancel()
        }
    }

    private fun supported(screen: Screen?): Boolean =
        enabled && screen is AbstractContainerScreen<*> && screen !is CreativeModeInventoryScreen &&
            (showInChests || screen is net.minecraft.client.gui.screens.inventory.InventoryScreen)

    private fun addSearchBox(screen: Screen) {
        val l = layout(screen) ?: return
        val w = l.cols * CELL
        val b = EditBox(mc.font, l.x0, screen.height - 22, w, 16, Component.literal("Search"))
        b.setMaxLength(256)
        b.setHint(Component.literal("§8Search… (\"phrase\", #lore, @type, -not, a|b)"))
        b.value = query
        b.setResponder { text ->
            query = text
            calc = Calculator.evaluate(text)
            parsed = ItemSearch.parse(if (calc != null) "" else text)
            page = 0
        }
        Screens.getWidgets(screen).add(b)
        box = b
        boxScreen = screen
    }

    private fun layout(screen: Screen?): Layout? {
        if (!supported(screen)) return null
        val s = screen as AbstractContainerScreen<*>
        // Free space between the container and the screen's right edge; the panel hugs the right edge.
        val freeLeft = s.leftPos + s.imageWidth + MARGIN
        val cols = ((s.width - MARGIN - freeLeft) / CELL).let { if (columns > 0) minOf(it, columns) else it }
        val rows = (s.height - 28 - MARGIN - 12) / CELL
        if (cols < 3 || rows < 2) return null
        return Layout(s.width - MARGIN - cols * CELL, MARGIN, cols, rows)
    }

    private fun inGrid(l: Layout, mx: Int, my: Int) =
        mx >= l.x0 && mx < l.x0 + l.cols * CELL && my >= l.gridY && my < l.gridY + l.rows * CELL

    private fun currentResults(): List<NeuItem> {
        val key = NeuRepo.sorted to query
        if (resultsFor != key) {
            resultsFor = key
            results = if (parsed.isEmpty) NeuRepo.sorted
            else NeuRepo.sorted.filter { ItemSearch.matches(it, parsed) }.sortedBy { ItemSearch.rank(it, parsed) }
        }
        return results
    }

    private fun pageCount(l: Layout) = maxOf(1, (currentResults().size + l.perPage - 1) / l.perPage)

    private fun itemAt(l: Layout, mx: Int, my: Int): NeuItem? {
        val index = page * l.perPage + (my - l.gridY) / CELL * l.cols + (mx - l.x0) / CELL
        return currentResults().getOrNull(index)
    }

    private fun hoveredId(screen: Screen): String? {
        val l = layout(screen)
        val mx = (mc.mouseHandler.xpos() * screen.width / mc.window.screenWidth).toInt()
        val my = (mc.mouseHandler.ypos() * screen.height / mc.window.screenHeight).toInt()
        if (l != null && inGrid(l, mx, my)) return itemAt(l, mx, my)?.id
        val stack = (screen as? AbstractContainerScreen<*>)?.hoveredSlot?.item ?: return null
        return stack.itemId.takeIf { it.isNotEmpty() }
    }

    private fun render(screen: Screen, g: GuiGraphicsExtractor, mx: Int, my: Int) {
        val l = layout(screen) ?: return
        val items = currentResults()
        val pages = pageCount(l)
        if (page >= pages) page = pages - 1
        val font = mc.font
        if (NeuRepo.items.isEmpty()) {
            g.text(font, "§7Item list: ${NeuRepo.status}", l.x0, l.y0, -1)
            return
        }
        val header = "§7< §f${page + 1}/$pages §7>  §8${items.size} items"
        g.text(font, header, l.x0, l.y0, -1)

        val start = page * l.perPage
        for (i in 0 until l.perPage) {
            val item = items.getOrNull(start + i) ?: break
            val x = l.x0 + (i % l.cols) * CELL
            val y = l.gridY + (i / l.cols) * CELL
            g.item(NeuStacks.stack(item.id), x + 1, y + 1)
            if (mx in x until x + CELL && my in y until y + CELL) {
                g.fill(x + 1, y + 1, x + 17, y + 17, 0x80FFFFFF.toInt())
            }
        }
        if (items.isEmpty()) g.text(font, "§cNo matches", l.x0, l.gridY + 4, -1)
    }

    /** Gear inside the right end of the search bar. */
    private fun gearRect(screen: Screen): IntArray? {
        val b = box?.takeIf { boxScreen === screen } ?: return null
        return intArrayOf(b.x + b.width - 14, b.y, b.x + b.width, b.y + b.height)
    }

    private fun inGear(screen: Screen, mx: Int, my: Int) =
        gearRect(screen)?.let { mx >= it[0] && mx < it[2] && my >= it[1] && my < it[3] } == true

    private fun renderGear(screen: Screen, g: GuiGraphicsExtractor, mx: Int, my: Int) {
        val r = gearRect(screen) ?: return
        if (searchInventory) {
            val b = box!!
            g.outline(b.x - 1, b.y - 1, b.width + 2, b.height + 2, 0xFFFFFF55.toInt())
        }
        val hover = inGear(screen, mx, my)
        g.text(mc.font, if (hover) "§f⚙" else "§7⚙", r[0] + 3, r[1] + 4, -1)
        renderCalc(g, mx, my)
    }

    /** "= result" after the typed text; above the bar if it doesn't fit before the gear. */
    private fun renderCalc(g: GuiGraphicsExtractor, mx: Int, my: Int) {
        calcRect = null
        val c = calc ?: return
        val b = box ?: return
        val font = mc.font
        val label = "= ${Calculator.format(c)}"
        val w = font.width(label)
        var x = b.x + 4 + font.width(b.value) + 4
        var y = b.y + 4
        if (x + w > b.x + b.width - 16) {
            x = b.x
            y = b.y - 11
            g.fill(x - 1, y - 1, x + w + 1, y + 9, 0xC0000000.toInt())
        }
        calcRect = intArrayOf(x, y - 1, x + w, y + 9)
        val hover = mx >= x && mx < x + w && my >= y - 1 && my < y + 9
        g.text(font, if (hover) "§a$label" else "§7$label", x, y, -1)
    }

    private fun queueTooltip(screen: Screen, g: GuiGraphicsExtractor, mx: Int, my: Int) {
        if (inGear(screen, mx, my)) {
            g.setTooltipForNextFrame(Component.literal("Item List settings"), mx, my)
            return
        }
        val l = layout(screen) ?: return
        if (!inGrid(l, mx, my)) return
        val item = itemAt(l, mx, my) ?: return
        g.setTooltipForNextFrame(mc.font, tooltipLines(item.id, 1.0, null), Optional.empty(), mx, my)
    }

    /** Darkens a slot whose item doesn't match the search (ItemList's container search). Drawn over the item, under tooltips. */
    private fun dimSlot(screen: Screen, g: GuiGraphicsExtractor, slot: Slot) {
        if (!searchInventory || parsed.isEmpty || !supported(screen)) return
        val stack = slot.item
        val match = !stack.isEmpty && ItemSearch.matchesStack(stack.hoverName.string, stack.loreString + qualityLines(stack), stack.itemId, parsed)
        if (!match) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xC0000000.toInt())
    }

    private const val MAX_QUALITY = 50
    private const val MAX_TIER = 10

    /** Lore Info tooltip lines: dungeon quality + tier, hex of a dye Hypixel hides. */
    private fun loreInfo(stack: ItemStack, lines: MutableList<Component>) {
        if (dungeonQuality) {
            val data = stack.customData
            val quality = data.getInt("baseStatBoostPercentage").orElse(null)
            if (quality != null) {
                lines += fraction("Item Quality: ", quality, MAX_QUALITY)
                lines += fraction("Tier: ", data.getInt("item_tier").orElse(0), MAX_TIER)
            }
        }
        if (dyeHex) {
            val dye = stack.get(DataComponents.DYED_COLOR)
            // Only when Hypixel hides vanilla's own "Dyed" line.
            if (dye != null && stack.get(DataComponents.TOOLTIP_DISPLAY)?.shows(DataComponents.DYED_COLOR) == false) {
                lines += Component.empty()
                    .append(Component.literal("█").withStyle { it.withColor(dye.rgb) })
                    .append(Component.literal(" Color: " + String.format("#%06X", dye.rgb and 0xFFFFFF)).withStyle(ChatFormatting.DARK_GRAY))
            }
        }
    }

    private fun fraction(label: String, value: Int, max: Int): Component {
        val color = if (value >= max) ChatFormatting.RED else ChatFormatting.LIGHT_PURPLE
        return Component.literal(label).withStyle(ChatFormatting.GRAY)
            .append(Component.literal(value.toString()).withStyle(color))
            .append(Component.literal("/").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(max.toString()).withStyle(color))
    }

    /** Dungeon quality / tier as searchable lore (same text as the Dungeon Quality tooltip lines, works with that setting off). */
    private fun qualityLines(stack: ItemStack): List<String> {
        val data = stack.customData
        val quality = data.getInt("baseStatBoostPercentage").orElse(null) ?: return emptyList()
        return listOf("Item Quality: $quality/$MAX_QUALITY", "Tier: ${data.getInt("item_tier").orElse(0)}/$MAX_TIER")
    }

    /** Name + lore (+ price, note, id) for an item id. Shared with [RecipeScreen]. */
    fun tooltipLines(id: String, count: Double, note: String?): List<Component> {
        val item = NeuRepo.items[id]
        val lines = ArrayList<Component>()
        val countText = if (count != 1.0) "§7${RecipeScreen.formatCount(count)}x " else ""
        lines += Component.literal(countText + (item?.displayName ?: if (id == "SKYBLOCK_COIN") "§6Coins" else id))
        item?.lore?.forEach { lines += Component.literal(it) }
        note?.split("\n")?.filter { it.isNotBlank() }?.forEach { lines += Component.literal(it) }
        val pet = petIdRegex.matchEntire(id)
        if (pet != null && petPrices && item != null) lines += petLines(pet.groupValues[1], PET_TIERS[pet.groupValues[2].toInt()])
        else if (priceOnHover && item != null) {
            ItemPrices.refreshIfStale()
            val orders = ItemPrices.bazaarOrders(id)
            if (orders != null) {
                lines += priceLine("Buy Order", orders.first, count)
                lines += priceLine("Sell Order", orders.second, count)
            } else ItemPrices.price(id)?.let { lines += priceLine("Lowest BIN", it, count) }
        }
        lines += Component.literal("§8$id")
        return lines
    }

    /** Lvl 1 / Lvl 100 lowest BIN lines for pet [type] at rarity [tier]. "?" while loading or none listed. */
    private fun petLines(type: String, tier: String): List<Component> = listOf(1, 100).map { lvl ->
        val p = ItemPrices.petPrice(type, tier, lvl)
        Component.literal("§6Lvl $lvl BIN: " + if (p == null) "§7?" else "§e${coins(p)}")
    }

    private fun priceLine(kind: String, price: Double, count: Double): Component =
        if (price <= 0) Component.literal("§6$kind: §7none")
        else Component.literal("§6$kind: §e${coins(price)}" + if (count > 1.0) " §7(${coins(price * count)} total)" else "")

    private fun coins(v: Double) = String.format(Locale.US, "%,.0f", v)
}

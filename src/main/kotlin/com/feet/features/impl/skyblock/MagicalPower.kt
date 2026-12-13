package com.feet.features.impl.skyblock

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.events.ScreenEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.ItemPrices
import com.feet.utils.customData
import com.feet.utils.itemId
import com.feet.utils.itemlist.NeuRecipe
import com.feet.utils.itemlist.NeuRepo
import com.feet.utils.itemlist.RecipeScreen
import com.feet.utils.loreString
import com.feet.utils.noControlCodes
import com.feet.utils.render.text
import com.feet.utils.skyblock.SkyblockProfile
import com.feet.utils.tracker.FeetItemTracker.Companion.shortFormat
import com.google.gson.Gson
import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import java.io.File
import java.net.URI
import java.util.Optional

/**
 * Cheapest Magical Power: while the Accessory Bag is open, a panel left of it ranks missing accessories,
 * accessory upgrades and Recombobulator uses by coins per MP gained.
 * - Owned accessories are read from each bag page you open, saved per SkyBlock profile ([SkyblockProfile]) in config/feet/accessory-bag.json.
 * - Cost = min(bazaar insta-buy / lowest BIN, recursive craft / forge / NPC cost). One owned lower tier of the same
 *   family used in the recipe is free (it gets consumed); extra copies are priced.
 * - Accessories with no price get a "Not buyable" section with Hypixel's obtainment text.
 */
object MagicalPower : Module(
    name = "Magical Power",
    description = "Ranks the cheapest Magical Power to buy or craft next, shown left of the Accessory Bag. Open every bag page once."
) {
    private val showRecomb by BooleanSetting("Recombobulator", true, desc = "Include recombobulating an owned accessory (one rarity up).")
    private val showUnbuyable by BooleanSetting("Not Buyable", true, desc = "List accessories with no price (drops, quests, soulbound) with how to get them.")

    private const val RECOMB = "RECOMBOBULATOR_3000"
    private const val MAX_DEPTH = 6
    private const val PAD = 4
    private const val LINE = 10
    private const val BACKGROUND = 0xC0101216.toInt()
    private const val HOVER = 0x30FFFFFF

    /** Accessories never worth suggesting: Rift Prism is consumed for its MP, so it never stays in the bag. */
    private val EXCLUDED = setOf("RIFT_PRISM")

    private val RARITIES = listOf("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE")
    private val MP = mapOf("COMMON" to 3, "UNCOMMON" to 5, "RARE" to 8, "EPIC" to 12, "LEGENDARY" to 16, "MYTHIC" to 22, "SPECIAL" to 0, "VERY_SPECIAL" to 0)
    private val COLORS = mapOf(
        "COMMON" to "§f", "UNCOMMON" to "§a", "RARE" to "§9", "EPIC" to "§5", "LEGENDARY" to "§6", "MYTHIC" to "§d",
        "DIVINE" to "§b", "SPECIAL" to "§c", "VERY_SPECIAL" to "§c",
    )
    /** Anchored at the end only: Hypixel's resource pack puts private-use glyphs (GUI background) into titles. */
    /** Hypixel writes "(1/6) Accessory Bag"; older / other formats "Accessory Bag (1/6)" or plain "Accessory Bag". */
    private val titleRegex = Regex("^(?:\\((\\d+)/(\\d+)\\) )?Accessory Bag(?: \\((\\d+)/(\\d+)\\))?$")
    private val rarityRegex = Regex("\\b(VERY SPECIAL|SPECIAL|DIVINE|MYTHIC|LEGENDARY|EPIC|RARE|UNCOMMON|COMMON)\\b.*ACCESSORY")
    private val powerRegex = Regex("Accessory Power: \\+([\\d,]+)")
    private val totalRegex = Regex("(?:Magical|Accessory) Power:? \\+?([\\d,]+)")
    private val markupRegex = Regex("\\{(\\w+):([^}|]+)(?:\\|([^}]*))?}")

    // ---- Owned accessories, per profile ----

    /** mp = "Accessory Power: +N" read from the item's lore (includes bonuses like the Abicase's contacts); -1 = not read. */
    private class Owned(val id: String = "", val tier: String = "COMMON", val recombed: Boolean = false, val mp: Int = -1)
    /** Page 0 = accessories moved into the bag while it was open, until the page they landed on is scanned. */
    private class Bag(val pageCount: Int = 0, val pages: MutableMap<Int, List<Owned>> = mutableMapOf())
    /** totals = Hypixel's own Magical Power per profile, read from the bag menu's stats item. */
    private class Saved(val bags: MutableMap<String, Bag> = mutableMapOf(), val totals: MutableMap<String, Int> = mutableMapOf())

    private val file = File(FeetMod.configFile, "accessory-bag.json")
    private val gson = Gson()
    private val saved: Saved by lazy { runCatching { gson.fromJson(file.readText(), Saved::class.java) }.getOrNull() ?: Saved() }
    private val bag: Bag get() = saved.bags[SkyblockProfile.name] ?: Bag()

    private fun save() = runCatching { file.writeText(gson.toJson(saved)) }

    // ---- Ranking ----

    private class Part(val id: String, val count: Double, val price: Price)
    private class Price(val coins: Double, val source: String, val parts: List<Part> = emptyList())
    private class Row(val id: String, val name: String, val gain: Int, val price: Price?, val replaces: String?, val recomb: Boolean = false)

    private var rows: List<Row> = emptyList()
    private var unbuyable: List<Row> = emptyList()
    private var totalMp = 0
    private var rankKey: Any? = null
    private var scroll = 0
    private var frames = 0
    /** Accessories in your inventory (+ cursor) at the last update while the bag was open: id → (count, stack info). */
    private var lastInv: Map<String, Pair<Int, Owned>>? = null

    /** Panel position from the last frame (screen coordinates); null = not drawn. */
    private class Box(val screen: Screen, val x: Int, val y: Int, val w: Int, val h: Int, val listY: Int, val visible: Int)
    private var box: Box? = null

    init {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen is AbstractContainerScreen<*> && "Accessory" in screen.title.string)
                FeetMod.logger.info("Magical Power: title '${screen.title.string}' -> ${bagPage(screen)}")
            if (bagPage(screen) == null) return@register
            ItemPrices.refreshIfOlderThan(60_000)
            NeuRepo.ensureLoaded()
            scroll = 0
            frames = 0
            lastInv = null
            // Tooltips must be queued before the screen draws; panel right after the background (under the container).
            ScreenEvents.beforeExtract(screen).register { s, g, mx, my, _ -> if (enabled) { update(s); queueTooltip(s, g, mx, my) } }
            ScreenEvents.afterBackground(screen).register { s, g, mx, my, _ -> if (enabled) render(s, g, mx, my) }
            ScreenMouseEvents.allowMouseScroll(screen).register { s, mx, my, _, vy ->
                val b = box?.takeIf { it.screen === s } ?: return@register true
                if (!enabled || !inBox(b, mx.toInt(), my.toInt()) || vy == 0.0) return@register true
                scroll = (scroll + if (vy < 0) 3 else -3).coerceIn(0, (lineCount() - b.visible).coerceAtLeast(0))
                false
            }
        }

        on<ScreenEvent.MouseClick> {
            val b = box?.takeIf { it.screen === screen } ?: return@on
            val mx = click.x().toInt()
            val my = click.y().toInt()
            if (!inBox(b, mx, my)) return@on
            cancel()
            val row = rowAt(b, my) ?: return@on
            when (click.button()) {
                InputConstants.MOUSE_BUTTON_LEFT -> RecipeScreen.open(if (row.recomb) RECOMB else row.id, usages = false)
                InputConstants.MOUSE_BUTTON_RIGHT -> ConfirmLinkScreen.confirmLinkNow(screen, URI(wikiUrl(row.id)))
            }
        }
    }

    /** (page, page count) of an Accessory Bag screen, null for any other screen. */
    private fun bagPage(screen: Screen?): Pair<Int, Int>? {
        if (screen !is AbstractContainerScreen<*>) return null
        val title = screen.title.string.noControlCodes.filter { it !in '\uE000'..'\uF8FF' && !it.isSurrogate() }.trim()
        val m = titleRegex.find(title) ?: return null
        val g = m.groupValues
        val page = g[1].toIntOrNull() ?: g[3].toIntOrNull()
        val count = g[2].toIntOrNull() ?: g[4].toIntOrNull()
        return if (page == null || count == null) 0 to 0 else page to count
    }

    /** No page in the title: only trusted as a 1-page bag when no bigger bag was saved (else it could wipe saved pages). */
    private fun scanPage(screen: Screen): Pair<Int, Int>? {
        val (page, count) = bagPage(screen) ?: return null
        if (page > 0) return page to count
        return if (bag.pageCount <= 1) 1 to 1 else null
    }

    private fun update(screen: Screen) {
        if (++frames % 10 != 1) return
        scan(screen)
        readTotal(screen)
        trackMoves(screen)
        val key = listOf(bag.pages.hashCode(), SkyblockProfile.name, ItemPrices.lastUpdate, NeuRepo.items, ItemPrices.accessories, showRecomb, showUnbuyable)
        if (key != rankKey && ItemPrices.accessories.isNotEmpty() && NeuRepo.items.isNotEmpty()) {
            rankKey = key
            rank()
        }
    }

    /** Reads this bag page's accessories; saves when they changed. Empty pages (still loading) are ignored. */
    private fun scan(screen: Screen) {
        val (page, count) = scanPage(screen) ?: return
        val container = screen as AbstractContainerScreen<*>
        val slots = container.menu.slots
        val acc = ItemPrices.accessories
        if (acc.isEmpty()) return
        val found = (0 until (slots.size - 36).coerceAtLeast(0)).mapNotNull { i ->
            owned(slots[i].item)
        }
        if (found.isEmpty()) return
        val old = bag
        val ids = found.mapTo(HashSet()) { it.id }
        val pending = old.pages[0].orEmpty()
        if (old.pageCount == count && pending.none { it.id in ids } &&
            old.pages[page]?.map { listOf(it.id, it.tier, it.recombed, it.mp) } == found.map { listOf(it.id, it.tier, it.recombed, it.mp) }) return
        // A different page count means the bag was upgraded: keep pages that still exist.
        val pages = old.pages.filterKeys { it <= count }.toMutableMap()
        pages[page] = found
        // Moved-in accessories found on a real page now live there.
        pending.filterNot { it.id in ids }.let { if (it.isEmpty()) pages.remove(0) else pages[0] = it }
        saved.bags[SkyblockProfile.name] = Bag(count, pages)
        save()
    }

    /** Hypixel's total from the bag menu's stats item (largest "Magical/Accessory Power" number on a non-accessory). */
    private fun readTotal(screen: Screen) {
        val slots = (screen as AbstractContainerScreen<*>).menu.slots
        val total = (0 until (slots.size - 36).coerceAtLeast(0)).maxOfOrNull { i ->
            val stack = slots[i].item
            if (stack.isEmpty || stack.itemId in ItemPrices.accessories) return@maxOfOrNull 0
            stack.loreString.maxOfOrNull { totalRegex.find(it.noControlCodes)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0 } ?: 0
        } ?: 0
        if (total <= 0 || saved.totals[SkyblockProfile.name] == total) return
        saved.totals[SkyblockProfile.name] = total
        save()
    }

    private fun owned(stack: ItemStack): Owned? {
        val info = ItemPrices.accessories[stack.itemId] ?: return null
        val recombed = stack.customData.getInt("rarity_upgrades").orElse(0) > 0
        val tier = stack.loreString.asReversed().firstNotNullOfOrNull { rarityRegex.find(it.noControlCodes)?.groupValues?.get(1) }
            ?.replace(' ', '_') ?: info.tier.let { if (recombed) nextTier(it) ?: it else it }
        val mp = stack.loreString.firstNotNullOfOrNull { powerRegex.find(it.noControlCodes)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() } ?: -1
        return Owned(info.id, tier, recombed, mp)
    }

    /**
     * Hypixel can put an accessory you add on any page. One that leaves your inventory while the bag is open counts as
     * owned right away (page 0) until its page is scanned; one that comes back to your inventory is dropped from page 0.
     */
    private fun trackMoves(screen: Screen) {
        val inv = mc.player?.inventory ?: return
        if (ItemPrices.accessories.isEmpty()) return
        val now = HashMap<String, Pair<Int, Owned>>()
        val stacks = (0 until inv.containerSize).map { inv.getItem(it) } + (screen as AbstractContainerScreen<*>).menu.carried
        for (stack in stacks) {
            val o = owned(stack) ?: continue
            now[o.id] = ((now[o.id]?.first ?: 0) + stack.count) to o
        }
        val last = lastInv
        lastInv = now
        if (last == null) return
        val b = saved.bags[SkyblockProfile.name] ?: return
        val pending = b.pages[0].orEmpty().associateByTo(LinkedHashMap()) { it.id }
        for ((id, p) in last) if ((now[id]?.first ?: 0) < p.first) pending[id] = p.second
        for ((id, p) in now) if (p.first > (last[id]?.first ?: 0)) pending.remove(id)
        if (pending.values.toList() == b.pages[0].orEmpty()) return
        if (pending.isEmpty()) b.pages.remove(0) else b.pages[0] = pending.values.toList()
        save()
    }

    private fun nextTier(tier: String): String? = when (tier) {
        "SPECIAL" -> "VERY_SPECIAL"
        "VERY_SPECIAL" -> null
        else -> RARITIES.getOrNull(RARITIES.indexOf(tier) + 1)?.takeIf { it in MP }
    }

    private fun mpOf(id: String, tier: String): Int = (MP[tier] ?: 0) * if (id == "HEGEMONY_ARTIFACT") 2 else 1

    /** Owned accessory: its lore value when read, else rarity math. */
    private fun mpOf(o: Owned): Int = if (o.mp >= 0) o.mp else mpOf(o.id, o.tier)

    private fun rank() {
        val acc = ItemPrices.accessories
        val ups = NeuRepo.talismanUpgrades
        val ignored = NeuRepo.ignoredTalismans
        val owned = HashMap<String, Owned>()
        for (o in bag.pages.values.flatten()) if (owned[o.id].let { it == null || mpOf(o) > mpOf(it) }) owned[o.id] = o

        // Families: every accessory linked by talisman_upgrades shares one root; only the best owned one counts.
        val parent = HashMap<String, String>()
        fun root(id: String): String { var r = id; while (true) { val p = parent[r] ?: return r; r = p } }
        for ((low, highs) in ups) for (h in highs) { val a = root(low); val b = root(h); if (a != b) parent[a] = b }
        // NEU's talisman_upgrades misses some families (Haste Talisman → Haste Ring, Fish Affinity, Crux, Wolf Ring → Artifact):
        // an accessory whose recipe uses another accessory is its upgrade.
        for (id in acc.keys) for (recipe in NeuRepo.recipesFor[id].orEmpty()) {
            if (recipe is NeuRecipe.Trade) continue
            for (input in recipe.inputs) if (input.id != id && input.id in acc) { val a = root(input.id); val b = root(id); if (a != b) parent[a] = b }
        }
        val best = HashMap<String, Owned>()
        for (o in owned.values) {
            if (o.id in ignored) continue
            val r = root(o.id)
            if (best[r].let { it == null || mpOf(o) > mpOf(it) }) best[r] = o
        }
        totalMp = best.values.sumOf { mpOf(it) }

        val sharedMemo = HashMap<String, Price?>()
        val priced = ArrayList<Row>()
        val unpriced = ArrayList<Row>()
        for (info in acc.values) {
            val id = info.id
            if (id in owned || id in ignored || id in EXCLUDED) continue
            if (id !in NeuRepo.items) continue // unknown to NEU = unreleased placeholder (e.g. Argofay Trinket)
            if (ups[id].orEmpty().any { h -> h in owned && mpOf(h, acc[h]?.tier ?: "") >= mpOf(id, info.tier) }) continue // a higher tier is owned
            val r = root(id)
            val have = best[r]
            val gain = mpOf(id, info.tier) - (have?.let { mpOf(it) } ?: 0)
            if (gain <= 0) continue
            val free = owned.keys.filterTo(HashSet()) { root(it) == r }
            val price = cost(id, free, if (free.isEmpty()) sharedMemo else HashMap(), 0, HashSet())
            val row = Row(id, COLORS[info.tier].orEmpty() + info.name, gain, price, have?.let { acc[it.id]?.name ?: it.id })
            if (price != null) priced += row else unpriced += row
        }
        if (showRecomb) {
            val recomb = ItemPrices.price(RECOMB)?.let { Price(it, "Bazaar") }
            for (o in best.values) {
                val info = acc[o.id] ?: continue
                if (o.recombed || !info.canRecomb) continue
                val next = nextTier(o.tier) ?: continue
                val gain = mpOf(o.id, next) - mpOf(o.id, o.tier)
                if (gain > 0 && recomb != null) priced += Row(o.id, "§7Recomb ${COLORS[o.tier].orEmpty()}${info.name}", gain, recomb, null, recomb = true)
            }
        }
        rows = priced.sortedBy { it.price!!.coins / it.gain }
        unbuyable = if (showUnbuyable) unpriced.sortedByDescending { it.gain } else emptyList()
        scroll = scroll.coerceIn(0, lineCount().coerceAtLeast(0))
    }

    /** Cheapest of market price and every craft / forge / NPC / trade recipe (each ingredient priced the same way). */
    private fun cost(id: String, free: Set<String>, memo: HashMap<String, Price?>, depth: Int, visiting: HashSet<String>): Price? {
        if (id == "SKYBLOCK_COIN") return Price(1.0, "Coins")
        if (id in memo) return memo[id]
        val pid = id.replace('-', ':')
        var bestPrice: Price? =
            if (ItemPrices.isBazaarItem(pid)) ItemPrices.price(pid)?.let { Price(it, "Bazaar") }
            else ItemPrices.lowestBin(pid)?.let { Price(it, "AH") }
        val market = bestPrice
        if (depth < MAX_DEPTH && visiting.add(id)) {
            for (recipe in NeuRepo.recipesFor[id].orEmpty()) {
                // NEU "trade" costs (emeralds) are gated or outdated: Ender / Wither Artifact = 312 Enchanted Emeralds
                // vs 100M+ on AH. Only used when the item has no market price at all.
                if (recipe is NeuRecipe.Trade && market != null) continue
                val (source, outCount) = when (recipe) {
                    is NeuRecipe.Crafting -> "Craft" to recipe.output.count
                    is NeuRecipe.Forge -> "Forge" to recipe.output.count
                    is NeuRecipe.Anvil -> "Anvil" to recipe.output.count
                    is NeuRecipe.NpcShop -> "NPC" to recipe.result.count
                    is NeuRecipe.Trade -> "Trade" to recipe.result.count
                    else -> continue
                }
                val parts = recipe.inputs.groupBy { it.id }.map { (iid, list) ->
                    val count = list.sumOf { it.count }
                    if (iid in free) {
                        // Only the one copy you own is free (it gets consumed); extra copies are bought or crafted.
                        if (count <= 1.0) return@map Part(iid, count, Price(0.0, "Owned"))
                        val unit = cost(iid, emptySet(), HashMap(), depth + 1, visiting) ?: return@map null
                        return@map Part(iid, count, Price(unit.coins * (count - 1) / count, "1 owned + ${unit.source}"))
                    }
                    Part(iid, count, cost(iid, free, memo, depth + 1, visiting) ?: return@map null)
                }
                if (parts.any { it == null }) continue
                @Suppress("UNCHECKED_CAST") parts as List<Part>
                val total = parts.sumOf { it.count * it.price.coins } / outCount.coerceAtLeast(1.0)
                if (bestPrice == null || total < bestPrice.coins) bestPrice = Price(total, source, parts)
            }
            visiting.remove(id)
            memo[id] = bestPrice // only memoize fully explored results
        }
        return bestPrice
    }

    // ---- Panel ----

    private fun header(): List<String> = buildList {
        add("§d§lMagical Power §7· §f${saved.totals[SkyblockProfile.name] ?: totalMp} MP")
        val b = bag
        val missing = (1..b.pageCount).filter { it !in b.pages }
        if (missing.isNotEmpty()) add("§cOpen bag page ${missing.joinToString(", ")}")
        when {
            ItemPrices.accessories.isEmpty() || NeuRepo.items.isEmpty() -> add("§7Loading prices / NEU repo…")
            else -> add("§8Prices ${(System.currentTimeMillis() - ItemPrices.lastUpdate) / 1000}s old · profile ${SkyblockProfile.name}")
        }
    }

    /** List lines: priced rows, then (if any) a "Not buyable" label and those rows. */
    private fun lineCount() = rows.size + if (unbuyable.isEmpty()) 0 else unbuyable.size + 1

    private fun rowAtLine(i: Int): Row? = when {
        i < rows.size -> rows[i]
        i == rows.size -> null
        else -> unbuyable.getOrNull(i - rows.size - 1)
    }

    private fun inBox(b: Box, mx: Int, my: Int) = mx >= b.x && mx < b.x + b.w && my >= b.y && my < b.y + b.h

    private fun rowAt(b: Box, my: Int): Row? {
        if (my < b.listY) return null
        val i = (my - b.listY) / LINE
        if (i >= b.visible) return null
        return rowAtLine(scroll + i)
    }

    private fun render(screen: Screen, g: GuiGraphicsExtractor, mx: Int, my: Int) {
        val s = screen as? AbstractContainerScreen<*> ?: return
        val font = mc.font
        val w = minOf(s.leftPos - 8, 230)
        if (w < 140) { box = null; return }
        val x = 4
        val y = 4
        val head = header()
        val listY = y + PAD + head.size * LINE + 2
        val visible = ((s.height - 4 - PAD - listY) / LINE).coerceAtLeast(1)
        val shown = minOf(visible, (lineCount() - scroll).coerceAtLeast(0))
        val h = listY - y + shown * LINE + PAD
        val b = Box(screen, x, y, w, h, listY, visible)
        box = b
        g.fill(x, y, x + w, y + h, BACKGROUND)
        head.forEachIndexed { i, line -> g.text(font.plainSubstrByWidth(line, w - PAD * 2), x + PAD, y + PAD + i * LINE) }
        val hovered = if (inBox(b, mx, my)) (my - listY).takeIf { it >= 0 }?.div(LINE) else null
        for (i in 0 until shown) {
            val ly = listY + i * LINE
            val line = scroll + i
            val row = rowAtLine(line)
            if (row == null) { g.text("§c§lNot buyable §7(${unbuyable.size})", x + PAD, ly); continue }
            if (hovered == i) g.fill(x, ly - 1, x + w, ly + LINE - 1, HOVER)
            val right = row.price?.let { "§6${shortFormat(it.coins)} §8${shortFormat(it.coins / row.gain)}/MP" } ?: ""
            val rightW = font.width(right)
            val left = font.plainSubstrByWidth("§a+${row.gain} ${row.name}", w - PAD * 3 - rightW)
            g.text(left, x + PAD, ly)
            if (right.isNotEmpty()) g.text(right, x + w - PAD - rightW, ly)
        }
    }

    private fun queueTooltip(screen: Screen, g: GuiGraphicsExtractor, mx: Int, my: Int) {
        val b = box?.takeIf { it.screen === screen } ?: return
        if (!inBox(b, mx, my)) return
        val row = rowAt(b, my) ?: return
        val acc = ItemPrices.accessories
        val lines = ArrayList<Component>()
        fun add(s: String) { lines += Component.literal(s) }
        add(row.name)
        add("§7Gain: §a+${row.gain} MP" + (row.replaces?.let { " §8(replaces $it)" } ?: ""))
        val price = row.price
        if (price != null) {
            add("§7Cost: §6${shortFormat(price.coins)} §8(${price.source}) §7· §6${shortFormat(price.coins / row.gain)}§7/MP")
            for (p in price.parts.take(12))
                add(" §8- §7${RecipeScreen.formatCount(p.count)}x §f${nameOf(p.id)} §6${shortFormat(p.count * p.price.coins)} §8(${p.price.source})")
            if (price.parts.size > 12) add(" §8…")
        }
        if (!row.recomb) {
            val obtain = acc[row.id]?.obtainment?.let(::cleanObtainment).orEmpty()
            if (obtain.isNotEmpty()) wrap(obtain, 220).forEach { add("§7$it") }
        }
        add("§eLeft-click: recipe §7· §eRight-click: wiki")
        g.setTooltipForNextFrame(mc.font, lines, Optional.empty(), mx, my)
    }

    private fun nameOf(id: String): String =
        ItemPrices.accessories[id]?.name ?: NeuRepo.items[id]?.displayName?.noControlCodes ?: if (id == "SKYBLOCK_COIN") "Coins" else id

    /** Hypixel obtainment markup → plain text: "%%gold%%" color tags dropped, "{npc:adventurer}" → "Adventurer". */
    private fun cleanObtainment(text: String): String =
        markupRegex.replace(text.replace(Regex("%%[a-z_]+%%"), "")) { m ->
            val value = m.groupValues[2]
            val name = NeuRepo.items[value]?.displayName?.noControlCodes
                ?: value.lowercase().split('_').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            name + m.groupValues[3]
        }

    private fun wrap(text: String, width: Int): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (word in text.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (mc.font.width(next) > width && line.isNotEmpty()) { out += line; line = word } else line = next
        }
        if (line.isNotEmpty()) out += line
        return out
    }

    private fun wikiUrl(id: String): String =
        NeuRepo.items[id]?.wikiUrl ?: ("https://wiki.hypixel.net/" + nameOf(id).replace(' ', '_'))

    override fun onDisable() {
        super.onDisable()
        box = null
    }
}

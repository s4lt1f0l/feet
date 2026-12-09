package com.feet.features.impl.skyblock

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.drawAtHud
import com.feet.events.GuiEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.ItemPrices
import com.feet.utils.itemId
import com.feet.utils.itemlist.ItemSearch
import com.feet.utils.itemlist.NeuRepo
import com.feet.utils.itemlist.NeuItem
import com.feet.utils.loreString
import com.feet.utils.noControlCodes
import com.feet.utils.render.text
import com.feet.utils.skyblock.SkyblockProfile
import com.feet.utils.tracker.FeetItemTracker.Companion.shortFormat
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import com.google.gson.Gson
import java.io.File
import java.util.Locale

/**
 * Value of a sack's contents at bazaar instant-sell price (highest buy order), shown while a sack menu is open.
 * Bazaar prices are re-fetched each time a sack opens (unless the last fetch is under 20s old).
 * All Sacks: every sack you open is remembered per profile (config/feet/sack-cache.json) and repriced live.
 * Hypixel stores one count per item shared by every sack type, so the grand total counts each item once.
 */
object SackValue : Module(
    name = "Sack Value",
    description = "Shows the instant-sell value of a sack's contents when you open it. Prices are re-fetched on every open."
) {
    private val showAll by BooleanSetting("All Sacks", true, desc = "Also show the total of every sack you've opened (remembered per profile) and each sack's value.")
    private val showTooltip by BooleanSetting("Tooltip Value", true, desc = "Adds the stored amount's instant-sell value to each item tooltip in a sack.")

    private val listHud by HUD(
        "Sack Value", "Sack value list, shown while a sack menu is open.",
        toggleable = false, x = UNPLACED, y = UNPLACED,
    ) { example ->
        placeIfUnplaced()
        if (!example) return@HUD 0 to 0 // real list is drawn above the sack GUI by the DrawTooltip handler
        drawLines(this, EXAMPLE_LINES)
    }

    private const val UNPLACED = -10000
    private const val MIN_FETCH_AGE_MS = 20_000L
    private const val REBUILD_FRAMES = 10
    private const val MAX_ROWS = 15
    private const val PAD = 4
    private const val LINE = 10
    private const val BACKGROUND = 0xC0101216.toInt()

    private val EXAMPLE_LINES = listOf(
        "§e§lSack Value §7· Large Mining Sack",
        "§7Total: §61.24M §8(instant sell)",
        " §72,560x §fEnchanted Coal§7: §6820K",
        " §71,204x §fEnchanted Iron§7: §6420K",
        "§8Prices 4s old",
        "§e§lAll Sacks §7· §65.80M §8(6 sacks, 84 items)",
        " §fLarge Mining Sack§7: §61.24M",
    )

    /** "Stored: 1,234/20.1k" → 1,234. */
    private val storedRegex = Regex("^Stored: ([\\d,.]+)([kKmMbB]?)/")

    private class Entry(val name: String, val amount: Long, val unitPrice: Double?, val id: String? = null) {
        val value: Double get() = (unitPrice ?: 0.0) * amount
    }

    // ---- All Sacks cache: profile -> sack title -> stored items ----

    private class Stored(val name: String = "", val id: String? = null, val amount: Long = 0)
    private const val MAX_SACK_ROWS = 10
    private val cacheFile = File(FeetMod.configFile, "sack-cache.json")
    private val gson = Gson()
    private val cache: MutableMap<String, MutableMap<String, List<Stored>>> by lazy {
        @Suppress("UNCHECKED_CAST")
        runCatching {
            gson.fromJson<MutableMap<String, MutableMap<String, List<Stored>>>>(
                cacheFile.readText(), object : com.google.gson.reflect.TypeToken<MutableMap<String, MutableMap<String, List<Stored>>>>() {}.type,
            )
        }.getOrNull() ?: mutableMapOf()
    }

    private fun profileSacks(): MutableMap<String, List<Stored>> = cache.getOrPut(SkyblockProfile.name) { mutableMapOf() }

    /** Remembers this sack's contents; saves only when they changed. */
    private fun remember(title: String, list: List<Entry>) {
        val stored = list.map { Stored(it.name, it.id, it.amount) }
        val sacks = profileSacks()
        val old = sacks[title]
        if (old != null && old.map { Triple(it.name, it.id, it.amount) } == stored.map { Triple(it.name, it.id, it.amount) }) return
        sacks[title] = stored
        runCatching { cacheFile.writeText(gson.toJson(cache)) }
    }

    private fun storedValue(s: Stored): Double = (s.id?.let(::instantSellPrice) ?: 0.0) * s.amount

    private var entries: List<Entry> = emptyList()
    private var title = ""
    private var screen: AbstractContainerScreen<*>? = null
    private var frames = 0

    init {
        on<GuiEvent.DrawTooltip> {
            val container = sackScreen(screen) ?: return@on
            if (container !== this@SackValue.screen) {
                this@SackValue.screen = container
                frames = REBUILD_FRAMES // rebuild now
                ItemPrices.refreshIfOlderThan(MIN_FETCH_AGE_MS)
                NeuRepo.ensureLoaded()
            }
            if (++frames >= REBUILD_FRAMES) {
                frames = 0
                title = container.title.string.noControlCodes.trim()
                entries = read(container)
                if (entries.isNotEmpty()) remember(title, entries)
            }
            if (entries.isNotEmpty()) {
                placeIfUnplaced()
                guiGraphics.drawAtHud(listHud) { drawLines(this, lines()) }
            }
        }

        ItemTooltipCallback.EVENT.register { stack, _, _, lines ->
            if (!enabled || !showTooltip || sackScreen(mc.gui.screen()) == null) return@register
            val entry = entryOf(stack) ?: return@register
            lines += Component.literal(
                if (entry.unitPrice == null) "§7Sack Value: §c?"
                else "§7Sack Value: §6${shortFormat(entry.value)} §8(${"%,d".format(entry.amount)} × ${shortFormat(entry.unitPrice)})"
            )
        }
    }

    private fun sackScreen(screen: Screen?): AbstractContainerScreen<*>? =
        (screen as? AbstractContainerScreen<*>)?.takeIf { it.title.string.noControlCodes.contains("Sack") }

    private fun read(container: AbstractContainerScreen<*>): List<Entry> {
        val slots = container.menu.slots
        return (0 until (slots.size - 36).coerceAtLeast(0)).mapNotNull { entryOf(slots[it].item) }.filter { it.amount > 0 }
    }

    private fun entryOf(stack: ItemStack): Entry? {
        if (stack.isEmpty) return null
        val amount = stack.loreString.firstNotNullOfOrNull { storedAmount(it.noControlCodes.trim()) } ?: return null
        val name = stack.hoverName.string.noControlCodes.trim()
        val id = idOf(stack, name)
        return Entry(name, amount, id?.let(::instantSellPrice), id)
    }

    private fun storedAmount(line: String): Long? {
        val m = storedRegex.find(line) ?: return null
        val n = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val mult = when (m.groupValues[2].lowercase()) { "k" -> 1e3; "m" -> 1e6; "b" -> 1e9; else -> 1.0 }
        return (n * mult).toLong()
    }

    /** Highest bazaar buy order (instant sell); not on the bazaar: Coflnet lowest BIN. */
    private fun instantSellPrice(id: String): Double? {
        val orders = ItemPrices.bazaarOrders(id) ?: return ItemPrices.price(id)
        return orders.first.takeIf { it > 0 }
    }

    /** SkyBlock id: item data, else NEU-REPO display name, else a guess from the name. */
    private fun idOf(stack: ItemStack, name: String): String? {
        stack.itemId.takeIf { it.isNotEmpty() }?.let { return it }
        idsByName()[name.lowercase(Locale.ROOT)]?.let { return it }
        val guess = name.uppercase(Locale.ROOT).replace("'", "").replace(" ", "_")
        return guess.takeIf { ItemPrices.exists(it) }
    }

    private var nameSource: Map<String, NeuItem>? = null
    private var nameMap: Map<String, String> = emptyMap()

    /** Lowercase clean name → price id (NEU "INK_SACK-4" → bazaar "INK_SACK:4"); bazaar products win name clashes. */
    private fun idsByName(): Map<String, String> {
        val items = NeuRepo.items
        if (items !== nameSource) {
            nameSource = items
            val map = HashMap<String, String>(items.size * 2)
            for (item in items.values) {
                val id = item.id.replace('-', ':')
                val key = ItemSearch.cleanName(item).lowercase(Locale.ROOT)
                if (key !in map || (ItemPrices.isBazaarItem(id) && !ItemPrices.isBazaarItem(map[key]!!))) map[key] = id
            }
            nameMap = map
        }
        return nameMap
    }

    private fun lines(): List<String> = buildList {
        add("§e§lSack Value §7· $title")
        add("§7Total: §6${shortFormat(entries.sumOf { it.value })} §8(instant sell)")
        val sorted = entries.sortedByDescending { it.value }
        for (e in sorted.take(MAX_ROWS))
            add(" §7${"%,d".format(e.amount)}x §f${e.name}§7: ${if (e.unitPrice == null) "§c?" else "§6" + shortFormat(e.value)}")
        if (sorted.size > MAX_ROWS) add(" §8+${sorted.size - MAX_ROWS} more: ${shortFormat(sorted.drop(MAX_ROWS).sumOf { it.value })}")
        if (!ItemPrices.loaded) add("§cPrices not loaded yet.")
        else add("§8Prices ${(System.currentTimeMillis() - ItemPrices.lastUpdate) / 1000}s old")
        if (entries.any { it.unitPrice == null }) add("§c? §7= no price, counted as 0")
        if (showAll) addAll(allSacksLines())
    }

    private fun allSacksLines(): List<String> {
        val sacks = profileSacks()
        if (sacks.isEmpty()) return emptyList()
        // One count per item across sack types: keep the item's latest seen amount once.
        val unique = HashMap<String, Stored>()
        for (list in sacks.values) for (s in list) unique[s.id ?: s.name] = s
        val total = unique.values.sumOf(::storedValue)
        val perSack = sacks.mapValues { (_, list) -> list.sumOf(::storedValue) }.entries.sortedByDescending { it.value }
        return buildList {
            add("§e§lAll Sacks §7· §6${shortFormat(total)} §8(${sacks.size} sacks, ${unique.size} items)")
            for ((t, v) in perSack.take(MAX_SACK_ROWS)) add(" §f$t§7: §6${shortFormat(v)}")
            if (perSack.size > MAX_SACK_ROWS) add(" §8+${perSack.size - MAX_SACK_ROWS} more")
            add("§8Open a sack to update it · profile ${SkyblockProfile.name}")
        }
    }

    private fun placeIfUnplaced() {
        if (listHud.x > UNPLACED / 2) return
        listHud.x = mc.window.guiScaledWidth / 2 + 94
        listHud.y = (mc.window.guiScaledHeight / 2 - 110).coerceAtLeast(2)
    }

    private fun drawLines(graphics: GuiGraphicsExtractor, lines: List<String>): Pair<Int, Int> {
        val font = mc.font
        val width = lines.maxOf { font.width(it) } + PAD * 2
        val height = lines.size * LINE + PAD * 2 - 2
        graphics.fill(0, 0, width, height, BACKGROUND)
        lines.forEachIndexed { i, line -> graphics.text(line, PAD, PAD + i * LINE) }
        return width to height
    }

    override fun onDisable() {
        super.onDisable()
        screen = null
        entries = emptyList()
    }
}

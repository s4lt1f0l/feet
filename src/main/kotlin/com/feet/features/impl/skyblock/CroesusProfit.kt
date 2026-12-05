package com.feet.features.impl.skyblock

import kotlin.math.roundToLong
import com.feet.FeetMod
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.ActionSetting
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.utils.render.GifTexture
import com.feet.utils.render.ScreenAlert
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.impl.drawAtHud
import com.feet.utils.romanToInt
import com.feet.events.GuiEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.ItemPrices
import com.feet.utils.loreString
import com.feet.utils.noControlCodes
import com.feet.utils.render.text
import com.feet.utils.skyblock.ChestReward
import com.feet.utils.skyblock.ChestRewards
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.KuudraPetLookup
import com.feet.utils.tracker.FeetItemTracker.Companion.shortFormat
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import java.io.File
import java.io.FileWriter

/**
 * Per-chest profit preview (value of the contents minus the chest's cost), so you can pick which chest to open:
 * - Croesus run menu ("Catacombs - Floor VII"): every chest, read from its "Contents"/"Cost" lore, sorted by profit.
 * - An open reward chest GUI (dungeon Wood..Bedrock, end-of-run or via Croesus; Kuudra Free/Paid Chest): its items,
 *   cost and profit.
 * The best chest (Croesus menu) or the open button (chest GUI) is highlighted.
 */
object CroesusProfit : Module(
    name = "Croesus Profit",
    description = "Shows the profit of each dungeon / Kuudra reward chest (contents value minus cost) before you open it."
) {

    override val areas = setOf(Island.Dungeon, Island.DungeonHub, Island.Kuudra, Island.CrimsonIsle)
    private val previewSection by SectionSetting("Preview")
    private val showList by BooleanSetting("Show List", true, desc = "Profit list while a Croesus run menu or reward chest GUI is open: each chest (or item) with its value, cost and profit. Move it in the HUD editor (\"Profit List\").")
    private val highlightBest by BooleanSetting("Highlight Best", true, desc = "Outline the most profitable chest in the Croesus menu, and the open button in a chest GUI (green = profit, red = loss).")
    private val profitColor by ColorSetting("Profit Color", Color(60, 220, 110, 0.55f), allowAlpha = true, desc = "Slot highlight color for a profitable chest.")
    private val lossColor by ColorSetting("Loss Color", Color(230, 70, 70, 0.45f), allowAlpha = true, desc = "Slot highlight color for a chest that costs more than it gives.")
    private val keyCost by BooleanSetting("Count Key Cost", true, desc = "Subtract the Dungeon Chest Key / Kuudra Key price when the chest needs one.")
    private val defaultKuudraKey by SelectorSetting("Default Kuudra Key", KuudraKey.INFERNAL, desc = "Kuudra Paid Chest key when neither the open button nor the GUI's info item names the tier (e.g. already opened chests).")
    private val essenceSection by SectionSetting("Crimson Essence Bonus")
    private val petFallback by SelectorSetting("Kuudra Pet", KuudraPetRarity.EPIC, desc = "Used when your profile can't be read. The best Kuudra pet in your pet menu is looked up once per session (first Kuudra chest). Rare +15%, Epic / Legendary +20% Crimson Essence from Kuudra chests.")
    private val lavaLeechLevel by NumberSetting("Lava Leech Level", 10.0, 0.0..10.0, 1.0, desc = "Lava Leech shard level: +1% Crimson Essence from Kuudra chests per level.")
    private val alertSection by SectionSetting("Big Profit Alert")
    private val alertEnabled by BooleanSetting("Big Profit Alert", true, desc = "Huge flashing title in the middle of the screen when an unopened chest is worth more than the threshold.")
    private val alertThreshold by NumberSetting("Alert Threshold", 20.0, 1.0..500.0, 1.0, desc = "Minimum profit (millions of coins) of one chest to trigger the alert.", unit = "M")
    private val alertStyle by SelectorSetting("Alert Style", ScreenAlert.Style.FLASHY_AD, desc = "Flashy Ad: rainbow item + profit (put a GIF at config/feet/profit.gif to show it on both sides). Big Profit: flashing 'BIG PROFIT!!!' with the item below. Money Rain: falling coins, profit counts up. Glitch: red/cyan glitching text. Neon Sign: flickering neon. Random: a different one each time.")
    private val alertSound by BooleanSetting("Alert Sound", true, desc = "Plays a sound with the alert.")
    private val alertSoundType by SelectorSetting("Alert Sound Type", ScreenAlert.AlertSound.LEVEL_UP, desc = "Level Up / Pling / Bell: three rising notes. Challenge, Totem, Explosion: played once.").withDependency { alertSound }
    private var lastStyle: ScreenAlert.Style? = null
    private val alert = ScreenAlert().apply { sideGif = GifTexture(File(FeetMod.configFile, "profit.gif"), "profit") }
    private val testAlert by ActionSetting("Test Alert", desc = "Shows the alert once with example values.") {
        val style = alertStyle.pick(lastStyle).also { lastStyle = it }
        alert.show(style, exampleTitle(style), EXAMPLE_SUBTITLE, sound = alertSoundOrNull())
    }

    /** The alert as a HUD: move/scale it in the HUD editor. Starts centered on screen. */
    private val alertHud by HUD(
        "Big Profit Alert", "Huge flashing title when an unopened chest is worth more than the alert threshold.",
        toggleable = false, x = UNPLACED, y = UNPLACED,
    ) { example ->
        centerIfUnplaced()
        when {
            example -> alertStyle.preview().let { alert.renderPreview(this, it, exampleTitle(it), EXAMPLE_SUBTITLE) }
            mc.gui.screen() is AbstractContainerScreen<*> -> Unit // drawn above the GUI by the DrawTooltip handler
            !alert.render(this) -> return@HUD 0 to 0
        }
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    /** The profit list as a HUD: move/scale it in the HUD editor. Starts right of screen center (beside a chest GUI). */
    private val listHud by HUD(
        "Profit List", "Chest profit list, shown while a Croesus run menu or reward chest GUI is open.",
        toggleable = false, x = UNPLACED, y = UNPLACED,
    ) { example ->
        placeListIfUnplaced()
        if (!example) return@HUD 0 to 0 // real list is drawn above the chest GUI by the DrawTooltip handler
        drawLines(this, EXAMPLE_LINES)
    }

    private fun placeListIfUnplaced() {
        if (listHud.x > UNPLACED / 2) return
        listHud.x = mc.window.guiScaledWidth / 2 + 94
        listHud.y = (mc.window.guiScaledHeight / 2 - 110).coerceAtLeast(2)
    }

    private val EXAMPLE_LINES = listOf(
        "§e§lChest Profit §7· Master Catacombs - Floor VII",
        "§a★ §fBedrock §a+32.5M §8(36.8M - 4.3M key)",
        "  §fObsidian §a+1.2M §8(3.1M - 1.9M key)",
        "  §fWood §a+120K",
    )

    private fun exampleTitle(style: ScreenAlert.Style) = alertTitle(style, "Necron's Handle", "32.5M")

    /** Title text per style: Flashy Ad shouts, Neon Sign is all caps, the rest as is. */
    private fun alertTitle(style: ScreenAlert.Style, name: String, profit: String) = when (style) {
        ScreenAlert.Style.FLASHY_AD -> "${name.uppercase()} +$profit!!!"
        ScreenAlert.Style.NEON -> "${name.uppercase()} +$profit"
        else -> "$name +$profit"
    }

    private fun alertSoundOrNull() = if (alertSound) alertSoundType else null

    private fun centerIfUnplaced() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = ((mc.window.guiScaledHeight - ScreenAlert.BOX_HEIGHT * alertHud.scale) / 2).toInt().coerceAtLeast(0)
    }

    private const val UNPLACED = -10000
    private const val EXAMPLE_SUBTITLE = "M7 · Bedrock Chest"
    private val dataSection by SectionSetting("Data")
    private val record by BooleanSetting("Record", true, desc = "Logs chest GUI lore (and the Croesus main menu) to config/feet/croesus-chest-log.jsonl, once per GUI, for debugging.")
    private val refreshPrices by ActionSetting("Refresh Prices", desc = "Fetch bazaar prices now and re-fetch auction (Coflnet lowest BIN) prices on next use.") { ItemPrices.refresh(announce = true) }

    // ---------------------------------------------------------------- model

    /** One chest: what's inside, what it costs, and where it is in the GUI. */
    private class ChestPreview(
        val name: String,
        val slot: Slot?,
        val items: List<ChestReward>,
        val unknown: List<String>,
        val coinCost: Long,
        val keyId: String?,
        val opened: Boolean,
        val kuudra: Boolean = false,
    ) {
        val value: Double = items.sumOf { (unitPrice(it) ?: 0.0) * amountOf(it, kuudra) }
        val keyPrice: Double = if (keyCost && keyId != null) keyPriceOf(keyId) ?: 0.0 else 0.0
        val cost: Double = coinCost + keyPrice
        val profit: Double = value - cost
    }

    private enum class View { CROESUS, CHEST }

    private class Snapshot(val view: View, val title: String, val chests: List<ChestPreview>) {
        /** Croesus menu: best unopened chest. Chest GUI: the one chest. */
        val best: ChestPreview? = chests.filter { !it.opened }.maxByOrNull { it.profit }
    }

    private const val DUNGEON_KEY_ID = "DUNGEON_CHEST_KEY"
    private const val REFRESH_FRAMES = 10

    private val dungeonChestRegex = Regex("^(Wood|Iron|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?$")
    private const val CROESUS_MENU_TITLE = "Croesus"
    private val croesusRunRegex = Regex("^(Master )?(?:The )?Catacombs - (Entrance|Floor [IVX]+)$")
    private val kuudraChestRegex = Regex("^(Free|Paid) Chest$")

    /**
     * Kuudra keys are Co-op Soulbound (no bazaar / BIN), so they are priced at shop cost: coins + faction material
     * (Enchanted Mycelium) + 2 Corrupted Nether Star, at bazaar prices. Infernal coins are user-given (2,328,000);
     * the other tiers are IQ's base coins (160K/320K/600K/1.2M) scaled by the same discount (x0.97), materials 2/4/16/40/80.
     */
    enum class KuudraKey(val keyName: String, val id: String, val tierWord: String, val coins: Double, val material: Int) {
        BASIC("Kuudra Key", "KUUDRA_TIER_KEY", "Basic", 160_000 * 0.97, 2),
        HOT("Hot Kuudra Key", "KUUDRA_HOT_TIER_KEY", "Hot", 320_000 * 0.97, 4),
        BURNING("Burning Kuudra Key", "KUUDRA_BURNING_TIER_KEY", "Burning", 600_000 * 0.97, 16),
        FIERY("Fiery Kuudra Key", "KUUDRA_FIERY_TIER_KEY", "Fiery", 1_200_000 * 0.97, 40),
        INFERNAL("Infernal Kuudra Key", "KUUDRA_INFERNAL_TIER_KEY", "Infernal", 2_328_000.0, 80);

        val price: Double?
            get() {
                val mat = ItemPrices.price("ENCHANTED_MYCELIUM") ?: return null
                val star = ItemPrices.price("CORRUPTED_NETHER_STAR") ?: return null
                return coins + material * mat + 2 * star
            }
    }

    /** Shop cost for Kuudra keys, market price otherwise. Null when unknown / prices not loaded. */
    private fun keyPriceOf(id: String): Double? =
        KuudraKey.entries.firstOrNull { it.id == id }?.let { return it.price } ?: ItemPrices.price(id)

    private var snapshot: Snapshot? = null
    private var snapshotScreen: AbstractContainerScreen<*>? = null
    private var frames = 0
    private var loggedScreen: AbstractContainerScreen<*>? = null
    private var priceTicks = 0

    init {
        on<GuiEvent.RenderSlot> {
            if (!highlightBest) return@on
            val snap = current(screen) ?: return@on
            val best = snap.best ?: return@on
            if (slot !== best.slot) return@on
            val color = if (best.profit >= 0) profitColor.rgba else lossColor.rgba
            guiGraphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color)
        }

        on<GuiEvent.DrawTooltip> {
            val container = screen as? AbstractContainerScreen<*> ?: return@on
            val snap = current(container)
            if (showList && snap != null) drawList(guiGraphics, snap)
            if (alert.isShowing) {
                centerIfUnplaced()
                guiGraphics.drawAtHud(alertHud) { alert.render(this) } // above the GUI and the list
            }
        }

        on<TickEvent.End> {
            if (++priceTicks >= 400) {
                priceTicks = 0
                if (enabled) ItemPrices.refreshIfStale()
            }
        }
    }

    /** Snapshot for [screen], rebuilt every few frames (contents arrive after the GUI opens). */
    private fun current(screen: net.minecraft.client.gui.screens.Screen): Snapshot? {
        val container = screen as? AbstractContainerScreen<*> ?: return null
        if (container !== snapshotScreen || ++frames >= REFRESH_FRAMES) {
            frames = 0
            snapshotScreen = container
            snapshot = build(container)
            snapshot?.let {
                if (loggedScreen !== container && it.chests.isNotEmpty() && it.chests.any { c -> c.items.isNotEmpty() || c.unknown.isNotEmpty() }) log(container, it)
                checkAlert(container, it)
            }
            if (snapshot == null && loggedScreen !== container && container.title.string.noControlCodes.trim() == CROESUS_MENU_TITLE) logCroesusMenu(container)
        }
        return snapshot
    }

    private fun build(container: AbstractContainerScreen<*>): Snapshot? {
        val title = container.title.string.noControlCodes.trim()
        return when {
            croesusRunRegex.matches(title) -> Snapshot(View.CROESUS, title, croesusChests(container))
            dungeonChestRegex.matches(title) -> openChest(container, title, kuudra = false)?.let { Snapshot(View.CHEST, title, listOf(it)) }
            kuudraChestRegex.matches(title) -> run { KuudraPetLookup.fetchOnce(); openChest(container, title, kuudra = true) }?.let { Snapshot(View.CHEST, title, listOf(it)) }
            // Any other run menu (e.g. Kuudra's run at Croesus): chest items whose lore lists "Contents".
            else -> croesusChests(container).takeIf { it.isNotEmpty() }?.let { chests ->
                if (chests.any { it.kuudra }) KuudraPetLookup.fetchOnce()
                Snapshot(View.CROESUS, title, chests)
            }
        }
    }

    // ---------------------------------------------------------------- alert

    private var alertScreen: AbstractContainerScreen<*>? = null
    private val alertedInScreen = HashSet<String>()

    /** Chest name -> time it last alerted, so clicking into the chest right after the Croesus alert doesn't alert again. */
    private val recentAlerts = HashMap<String, Long>()

    /** Alerts once per chest per opened GUI for unopened chests at or above the threshold (the biggest one is shown). */
    private fun checkAlert(container: AbstractContainerScreen<*>, snap: Snapshot) {
        if (!alertEnabled || !ItemPrices.loaded) return
        if (alertScreen !== container) {
            alertScreen = container
            alertedInScreen.clear()
        }
        val threshold = alertThreshold * 1_000_000
        val fresh = snap.chests.filter { !it.opened && it.profit >= threshold && it.name !in alertedInScreen }
        val big = fresh.maxByOrNull { it.profit } ?: return
        fresh.forEach { alertedInScreen += it.name }

        val chestName = big.name.removeSuffix(" Chest")
        val now = System.currentTimeMillis()
        if (snap.view == View.CHEST && now - (recentAlerts[chestName] ?: 0L) < RECENT_MS) return
        recentAlerts[chestName] = now

        val profit = shortFormat(big.profit)
        val where = when {
            snap.view != View.CROESUS -> "Chest"
            snap.chests.any { it.kuudra } -> "Kuudra"
            else -> runLabel(snap.title)
        }
        // Name the chest's most valuable item (same order as the profit list); no priced item: the chest.
        val topItem = big.items.filter { unitPrice(it) != null }
            .maxByOrNull { unitPrice(it)!! * amountOf(it, big.kuudra) }?.name?.noControlCodes
        val style = alertStyle.pick(lastStyle).also { lastStyle = it }
        alert.show(style, alertTitle(style, topItem ?: chestName, profit), "$where · $chestName Chest", sound = alertSoundOrNull())
    }

    /** "Master Catacombs - Floor VII" -> "M7", "Catacombs - Floor III" -> "F3", Entrance -> "Entrance". */
    private fun runLabel(title: String): String {
        val m = croesusRunRegex.find(title) ?: return title
        val floor = m.groupValues[2]
        if (floor == "Entrance") return "Entrance"
        return (if (m.groupValues[1].isNotEmpty()) "M" else "F") + romanToInt(floor.removePrefix("Floor "))
    }

    private const val RECENT_MS = 30_000L

    // ---------------------------------------------------------------- reading

    /** Chests in a Croesus run menu (dungeon Wood..Bedrock or Kuudra Free/Paid), read from each chest item's lore. */
    private fun croesusChests(container: AbstractContainerScreen<*>): List<ChestPreview> {
        val out = ArrayList<ChestPreview>()
        val slots = container.menu.slots
        for (i in 0 until (slots.size - 36).coerceAtLeast(0)) {
            val slot = slots[i]
            val stack = slot.item
            if (stack.isEmpty) continue
            val name = stack.hoverName.string.noControlCodes.trim()
            val kuudra = kuudraChestRegex.matches(name)
            if (!kuudra && !dungeonChestRegex.matches(name)) continue
            val lore = stack.loreString.map { it.noControlCodes.trim() }
            val contentsAt = lore.indexOfFirst { it.equals("Contents", ignoreCase = true) }
            if (contentsAt < 0) continue

            val items = ArrayList<ChestReward>()
            val unknown = ArrayList<String>()
            for (line in lore.drop(contentsAt + 1)) {
                if (line.isEmpty() || line.equals("Cost", ignoreCase = true)) break
                ChestRewards.parseLine(line)?.let(items::add) ?: unknown.add(line)
            }
            val costLore = lore.dropWhile { !it.equals("Cost", ignoreCase = true) }
            val opened = lore.any { it.contains("already opened", ignoreCase = true) || it.contains("No more chests", ignoreCase = true) }
            val keyId = when {
                kuudra -> KuudraKey.entries.reversed().firstOrNull { k -> costLore.any { it.equals(k.keyName, ignoreCase = true) } }?.id
                    ?: if (name == "Paid Chest") (infoItemTier(container) ?: defaultKuudraKey).id else null
                costLore.any { it == "Dungeon Chest Key" } -> DUNGEON_KEY_ID
                else -> null
            }
            out += ChestPreview(name.removeSuffix(" Chest"), slot, items, unknown, ChestRewards.coinCost(costLore), keyId, opened, kuudra = kuudra)
        }
        return out
    }

    /** The one chest of an open reward chest GUI: rewards in the slots, cost from the open button. */
    private fun openChest(container: AbstractContainerScreen<*>, title: String, kuudra: Boolean): ChestPreview? {
        val slots = container.menu.slots
        val buttonSlot = (0 until (slots.size - 36).coerceAtLeast(0)).map { slots[it] }.firstOrNull { isOpenButton(it.item) }
        val button = buttonSlot?.item ?: ItemStack.EMPTY
        val unknown = ArrayList<String>()
        val items = ChestRewards.readRewards(container, button, unknown)
        if (items.isEmpty() && unknown.isEmpty()) return null // contents not received yet

        val lore = if (button.isEmpty) emptyList() else ChestRewards.costLore(button)
        var keyId = when {
            kuudra -> KuudraKey.entries.reversed().firstOrNull { k -> lore.any { it.equals(k.keyName, ignoreCase = true) } }?.id
            lore.any { it == "Dungeon Chest Key" } -> DUNGEON_KEY_ID
            else -> null
        }
        // Opened Paid Chests drop the "Cost" lines: tier from the GUI's info item (IQ: slot 49), else the setting.
        if (kuudra && title == "Paid Chest" && keyId == null) keyId = (infoItemTier(container) ?: defaultKuudraKey).id
        return ChestPreview(title, buttonSlot, items, unknown, ChestRewards.coinCost(lore), keyId, opened = lore.any { it.contains("already opened", ignoreCase = true) }, kuudra = kuudra)
    }

    private val tierWordRegex = Regex("""\b(Infernal|Fiery|Burning|Hot|Basic)\b""", RegexOption.IGNORE_CASE)

    /** GUI slot 49 (info item) first, then other non-reward slots (18+): a lore line with "Kuudra" + a tier word. */
    private fun infoItemTier(container: AbstractContainerScreen<*>): KuudraKey? {
        val slots = container.menu.slots
        val top = (slots.size - 36).coerceAtLeast(0)
        val order = listOf(49).filter { it < top } + (18 until top).filter { it != 49 }
        for (i in order) {
            val stack = slots[i].item
            if (stack.isEmpty || isOpenButton(stack)) continue
            for (line in stack.loreString) {
                val plain = line.noControlCodes
                if (!plain.contains("Kuudra", ignoreCase = true)) continue
                val word = tierWordRegex.find(plain)?.groupValues?.get(1) ?: continue
                return KuudraKey.entries.first { it.tierWord.equals(word, ignoreCase = true) }
            }
        }
        return null
    }

    /** Info item (slot 49) lore, for the log. */
    private fun infoLore(container: AbstractContainerScreen<*>): List<String> {
        val slots = container.menu.slots
        if (49 >= (slots.size - 36)) return emptyList()
        val stack = slots[49].item
        return if (stack.isEmpty) emptyList() else listOf(stack.hoverName.string.noControlCodes) + stack.loreString.map { it.noControlCodes }
    }

    private fun isOpenButton(stack: ItemStack): Boolean =
        !stack.isEmpty && (stack.item == Items.CHEST || stack.hoverName.string.noControlCodes.contains("Open Reward Chest", ignoreCase = true))

    // ---------------------------------------------------------------- drawing

    private fun drawList(graphics: GuiGraphicsExtractor, snap: Snapshot) {
        val lines = when (snap.view) {
            View.CROESUS -> croesusLines(snap)
            View.CHEST -> chestLines(snap.chests.first())
        }
        if (lines.isEmpty()) return
        placeListIfUnplaced()
        graphics.drawAtHud(listHud) { drawLines(this, lines) }
    }

    /** Draws [lines] on a dark box at 0,0; returns its size. */
    private fun drawLines(graphics: GuiGraphicsExtractor, lines: List<String>): Pair<Int, Int> {
        val font = FeetMod.mc.font
        val width = lines.maxOf { font.width(it) } + PAD * 2
        val height = lines.size * LINE + PAD * 2 - 2
        graphics.fill(0, 0, width, height, BACKGROUND)
        lines.forEachIndexed { i, line -> graphics.text(line, PAD, PAD + i * LINE) }
        return width to height
    }

    private fun croesusLines(snap: Snapshot): List<String> {
        if (snap.chests.isEmpty()) return emptyList()
        return buildList {
            add("§e§lChest Profit §7· ${snap.title}")
            for (chest in snap.chests.sortedWith(compareBy<ChestPreview> { it.opened }.thenByDescending { it.profit })) {
                if (chest.opened) {
                    add("§8${chest.name}  opened")
                    continue
                }
                val star = if (chest === snap.best) "§a★ " else "  "
                val cost = if (chest.cost > 0) " §8(${shortFormat(chest.value)} - ${shortFormat(chest.cost)}${if (chest.keyId != null) " key" else ""})" else ""
                add("$star§f${chest.name} ${profitText(chest.profit)}${unknownMark(chest)}$cost")
            }
            addPriceNotes(this, snap.chests)
        }
    }

    private fun chestLines(chest: ChestPreview): List<String> = buildList {
        add("§e§l${chest.name} §7· Profit")
        for (item in chest.items.sortedByDescending { (unitPrice(it) ?: 0.0) * amountOf(it, chest.kuudra) }) {
            val price = unitPrice(item)
            val total = amountOf(item, chest.kuudra)
            val boosted = total != item.amount.toDouble()
            val amount = if (total > 1) "§7${if (boosted) "%,d".format(total.roundToLong()) else item.amount}x " else ""
            val bonus = if (boosted) " §d(+${essenceBonusPercent()}%)" else ""
            add(" $amount§f${item.name}$bonus§7: ${if (price == null) "§c?" else "§6" + shortFormat(price * total)}")
        }
        for (name in chest.unknown) add(" §f$name§7: §c?")
        if (chest.kuudra && chest.items.any { it.id == "ESSENCE_CRIMSON" }) {
            val pet = profilePet()
            val source = when {
                pet != null -> "profile"
                KuudraPetLookup.failed -> "setting, lookup failed"
                else -> "setting"
            }
            val petName = (pet ?: petFallback).name.lowercase().replaceFirstChar { it.uppercase() }
            add("§7Essence bonus: §d+${essenceBonusPercent()}% §8($petName pet: $source, Lava Leech ${lavaLeechLevel.toInt()})")
        }
        if (chest.coinCost > 0) add("§7Cost: §c-${shortFormat(chest.coinCost.toDouble())}")
        if (chest.keyId != null && keyCost) add("§7Key: §c-${shortFormat(chest.keyPrice)}${if (keyPriceOf(chest.keyId) == null) " §c(no price)" else ""}")
        add("§eProfit: ${profitText(chest.profit)}${unknownMark(chest)}")
        addPriceNotes(this, listOf(chest))
    }

    private fun addPriceNotes(lines: MutableList<String>, chests: List<ChestPreview>) {
        if (!ItemPrices.loaded) lines.add("§cPrices not loaded yet.")
        else if (chests.any { c -> !c.opened && (c.unknown.isNotEmpty() || c.items.any { unitPrice(it) == null }) }) lines.add("§c? §7= no price, counted as 0")
    }

    /** Price of one unit: bazaar, else Coflnet lowest BIN of the SkyBlock id (upgrade stars ignored). */
    private fun unitPrice(item: ChestReward): Double? = ItemPrices.price(item.id)

    // ---------------------------------------------------------------- crimson essence bonus

    /** Kuudra pet rarities that boost Crimson Essence from Kuudra chests. */
    enum class KuudraPetRarity(val percent: Int) {
        NONE(0), RARE(15), EPIC(20), LEGENDARY(20);
    }

    /** Best Kuudra pet from the profile lookup (SkyCrypt data via Odin's Hypixel proxy); null = unknown → setting. */
    private fun profilePet(): KuudraPetRarity? = when (KuudraPetLookup.bestTier) {
        null -> null
        "RARE" -> KuudraPetRarity.RARE
        "EPIC" -> KuudraPetRarity.EPIC
        "LEGENDARY", "MYTHIC" -> KuudraPetRarity.LEGENDARY
        else -> KuudraPetRarity.NONE // none owned, or Common / Uncommon (no essence perk)
    }

    private fun essenceBonusPercent(): Int = (profilePet() ?: petFallback).percent + lavaLeechLevel.toInt()

    /** Amount actually received: Kuudra chest Crimson Essence gets pet + Lava Leech bonus (chest shows the base). */
    private fun amountOf(item: ChestReward, kuudra: Boolean): Double =
        if (kuudra && item.id == "ESSENCE_CRIMSON") item.amount * (1 + essenceBonusPercent() / 100.0) else item.amount.toDouble()

    private fun profitText(profit: Double): String = if (profit >= 0) "§a+${shortFormat(profit)}" else "§c${shortFormat(profit)}"

    private fun unknownMark(chest: ChestPreview): String =
        if (chest.unknown.isNotEmpty() || chest.items.any { unitPrice(it) == null }) " §c?" else ""

    private const val PAD = 4
    private const val LINE = 10
    private const val GAP = 6
    private const val BACKGROUND = 0xC0101216.toInt()

    // ---------------------------------------------------------------- lifecycle / log

    override fun onEnable() {
        super.onEnable()
        ItemPrices.refreshIfStale()
    }

    override fun onDisable() {
        super.onDisable()
        snapshot = null
        snapshotScreen = null
    }

    /** Croesus main menu (all runs): logs each item's name + lore once, to learn whether chest contents show there. */
    private fun logCroesusMenu(container: AbstractContainerScreen<*>) {
        val slots = container.menu.slots
        val items = JsonArray()
        for (i in 0 until (slots.size - 36).coerceAtLeast(0)) {
            val stack = slots[i].item
            if (stack.isEmpty) continue
            val id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.item).path
            if (id.endsWith("glass_pane")) continue
            items.add(JsonObject().apply {
                addProperty("slot", i)
                addProperty("item", id)
                addProperty("name", stack.hoverName.string.noControlCodes)
                add("lore", JsonArray().apply { stack.loreString.forEach { add(it.noControlCodes) } })
            })
        }
        if (items.isEmpty) return // contents not received yet
        loggedScreen = container
        if (!record) return
        val obj = JsonObject().apply {
            addProperty("type", "croesus_menu")
            addProperty("t", System.currentTimeMillis())
            add("items", items)
        }
        runCatching { FileWriter(logFile, true).use { it.write(obj.toString() + "\n") } }
    }

    private val logFile by lazy { File(FeetMod.configFile, "croesus-chest-log.jsonl") }

    private fun log(container: AbstractContainerScreen<*>, snap: Snapshot) {
        loggedScreen = container
        if (!record) return
        val obj = JsonObject().apply {
            addProperty("type", snap.view.name.lowercase())
            addProperty("t", System.currentTimeMillis())
            addProperty("title", snap.title)
            addProperty("sidebarArea", com.feet.utils.navigation.IslandGraphs.scoreboardArea())
            add("info49", JsonArray().apply { infoLore(container).forEach { add(it) } })
            add("chests", JsonArray().apply {
                for (c in snap.chests) add(JsonObject().apply {
                    addProperty("name", c.name)
                    addProperty("opened", c.opened)
                    addProperty("coinCost", c.coinCost)
                    addProperty("key", c.keyId)
                    addProperty("value", c.value)
                    addProperty("profit", c.profit)
                    add("items", JsonArray().apply { c.items.forEach { r -> add(JsonObject().apply { addProperty("id", r.id); addProperty("amount", r.amount); addProperty("name", r.name) }) } })
                    add("unknown", JsonArray().apply { c.unknown.forEach { add(it) } })
                    c.slot?.item?.let { stack -> add("lore", JsonArray().apply { stack.loreString.forEach { add(it.noControlCodes) } }) }
                })
            })
        }
        runCatching { FileWriter(logFile, true).use { it.write(obj.toString() + "\n") } }
    }
}

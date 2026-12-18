package com.feet.utils.skyblock

import com.feet.utils.skyblock.ItemPrices
import com.feet.utils.skyblock.customData
import com.feet.utils.skyblock.itemId
import com.feet.utils.skyblock.loreString
import com.feet.utils.noControlCodes
import com.feet.utils.romanToInt
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import java.util.Locale

/** One parsed reward: price id (bazaar / SkyBlock id), amount, display name. */
data class ChestReward(val id: String, val amount: Int, val name: String)

/**
 * Shared reading of SkyBlock reward chest GUIs (dungeon chests, Kuudra paid chest): reward items,
 * the "Open Reward Chest" cost lore, and failure chat replies.
 */
object ChestRewards {

    private val chestCostRegex = Regex("^([\\d,]+) Coins$")
    private val essenceRegex = Regex("^(\\w+) Essence x([\\d,]+)$")
    private val shardRegex = Regex("^([A-Za-z' ]+) Shard(?: x(\\d+))?$")
    private val failRegex = Regex("don't have enough|do not have enough|need a|you can't|you cannot|already|not enough|missing", RegexOption.IGNORE_CASE)

    /** True for a server reply that means the claim/reroll didn't happen. Player chat ("Name: text") never counts. */
    fun isFailMessage(message: String): Boolean = !message.contains(": ") && failRegex.containsMatchIn(message)

    /** Clean cost lore lines of the open button. */
    fun costLore(button: ItemStack): List<String> = button.loreString.map { it.noControlCodes.trim() }

    /** Number of reward lines in the "Contents" section of an open button's / chest item's lore (0 if none). */
    fun contentsCount(lore: List<String>): Int {
        val start = lore.indexOfFirst { it.equals("Contents", ignoreCase = true) }
        if (start < 0) return 0
        return lore.drop(start + 1).takeWhile { it.isNotEmpty() && !it.equals("Cost", ignoreCase = true) }.size
    }

    fun coinCost(lore: List<String>): Long =
        lore.firstNotNullOfOrNull { chestCostRegex.find(it)?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() } ?: 0L

    /** Reroll buttons: dungeon Kismet Feather reroll, Kuudra "Reroll Shard" (WHEEL_OF_FATE). Not rewards. */
    fun isReroll(stack: ItemStack): Boolean {
        val name = stack.hoverName.string.noControlCodes.trim()
        return name.startsWith("Reroll", ignoreCase = true) ||
            (name.contains("Reroll", ignoreCase = true) && stack.loreString.any { it.noControlCodes.contains("Kismet Feather") })
    }

    /** Rewards in the container part of [container], skipping [button] and GUI filler. Unrecognised names go to [unknown]. */
    fun readRewards(container: AbstractContainerScreen<*>, button: ItemStack, unknown: MutableList<String>? = null): List<ChestReward> {
        val slots = container.menu.slots
        val size = (slots.size - 36).coerceAtLeast(0)
        val out = ArrayList<ChestReward>()
        // The open button's "Contents" lore names books properly ("Enchanted Book (Strong Vitality V)");
        // the book item's own lore may only say "Combinable in Anvil".
        val bookLines = ArrayDeque(if (button.isEmpty) emptyList() else costLore(button).filter { bookLineRegex.matches(it) })
        for (i in 0 until size) {
            val stack = slots[i].item
            if (stack.isEmpty || stack === button || isGuiFiller(stack) || isReroll(stack)) continue
            var parsed = parse(stack)
            if (parsed != null && stack.item == Items.ENCHANTED_BOOK && parsed.id.startsWith("ENCHANTMENT_"))
                bookLines.removeFirstOrNull()?.let { parsed = parsed!!.copy(name = "§9$it") }
            if (parsed != null) out.add(parsed!!) else unknown?.add(stack.hoverName.string)
        }
        return out
    }

    fun isGuiFiller(stack: ItemStack): Boolean {
        val id = BuiltInRegistries.ITEM.getKey(stack.item).path
        return id.endsWith("glass_pane") || stack.item == Items.BARRIER || stack.item == Items.ARROW || stack.item == Items.CHEST
    }

    fun parse(stack: ItemStack): ChestReward? {
        val displayName = stack.hoverName.string
        val plainName = displayName.noControlCodes.trim()

        essenceRegex.find(plainName)?.let { m ->
            val type = m.groupValues[1]
            return ChestReward("ESSENCE_${type.uppercase(Locale.US)}", m.groupValues[2].replace(",", "").toInt(), "§d$type Essence")
        }

        if (stack.item == Items.ENCHANTED_BOOK) {
            val enchants = stack.customData.getCompoundOrEmpty("enchantments")
            val key = enchants.keySet().singleOrNull()
            if (key != null) {
                val level = enchants.getIntOr(key, 1)
                return ChestReward("ENCHANTMENT_${key.uppercase(Locale.US)}_$level", stack.count, bookName(stack, key, level))
            }
        }

        val id = stack.itemId
        if (id.isNotEmpty()) return ChestReward(id, stack.count, stripStars(displayName))

        shardRegex.find(plainName)?.let { m ->
            val shard = m.groupValues[1].uppercase(Locale.US).replace("'S", "").replace("'", "").replace(" ", "_")
            return ChestReward("SHARD_$shard", m.groupValues[2].toIntOrNull() ?: stack.count, displayName)
        }

        itemReplacements[plainName]?.let { return ChestReward(it, stack.count, displayName) }
        val guess = plainName.uppercase(Locale.US).replace("'", "").replace(" -", "").replace(" ", "_")
        return if (ItemPrices.exists(guess)) ChestReward(guess, stack.count, displayName) else null
    }

    private val starsRegex = Regex("""\s*[✪➊➋➌➍➎]+""")

    /** Removes upgrade stars ("✪✪✪✪✪", master stars "➊".."➎"): prices are per SkyBlock id, stars ignored. */
    fun stripStars(name: String): String = name.replace(starsRegex, "").trimEnd()

    private val bookLineRegex = Regex("^Enchanted Book \\((.+) ([IVXLC]+)\\)$")
    private val amountSuffixRegex = Regex("^(.+?) x([\\d,]+)$")

    /**
     * Parses one plain reward line from a chest item's "Contents" lore (Croesus run menu), e.g.
     * "Wither Essence x20", "Enchanted Book (Ultimate Wise I)", "Recombobulator 3000". Null if unpriceable.
     */
    fun parseLine(line: String): ChestReward? {
        val plain = line.noControlCodes.trim()
        if (plain.isEmpty()) return null

        essenceRegex.find(plain)?.let { m ->
            val type = m.groupValues[1]
            return ChestReward("ESSENCE_${type.uppercase(Locale.US)}", m.groupValues[2].replace(",", "").toInt(), "§d$type Essence")
        }

        bookLineRegex.find(plain)?.let { m ->
            val name = m.groupValues[1].uppercase(Locale.US).replace("'", "").replace("-", "_").replace(" ", "_")
            val key = enchantRenames[name] ?: name
            val level = romanToInt(m.groupValues[2])
            val id = listOf("ENCHANTMENT_${key}_$level", "ENCHANTMENT_ULTIMATE_${key}_$level").firstOrNull { ItemPrices.exists(it) }
                ?: return null
            return ChestReward(id, 1, "§9Enchanted Book (${m.groupValues[1]} ${m.groupValues[2]})")
        }

        shardRegex.find(plain)?.let { m ->
            val shard = m.groupValues[1].uppercase(Locale.US).replace("'S", "").replace("'", "").replace(" ", "_")
            return ChestReward("SHARD_$shard", m.groupValues[2].toIntOrNull() ?: 1, plain)
        }

        val (name, amount) = amountSuffixRegex.find(stripStars(plain))?.let { it.groupValues[1] to (it.groupValues[2].replace(",", "").toIntOrNull() ?: 1) } ?: (stripStars(plain) to 1)
        itemReplacements[name]?.let { return ChestReward(it, amount, name) }
        val guess = name.uppercase(Locale.US).replace("'", "").replace(" -", "").replace(" ", "_")
        return if (ItemPrices.exists(guess)) ChestReward(guess, amount, name) else null
    }

    private val enchantLineRegex = Regex("^(.+) ([IVXLC]+)$")

    /** "Enchanted Book (Ultimate Wise I)": enchant from the lore line with a roman level, else from the enchant key. */
    private fun bookName(stack: ItemStack, key: String, level: Int): String {
        val fromLore = stack.loreString.asSequence()
            .map { it.noControlCodes.trim() }
            .firstOrNull { enchantLineRegex.matches(it) && !it.contains("Combinable", true) && !it.contains("Applicable", true) }
        val enchant = fromLore ?: (key.split('_')
            .joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.US) } } + " " + intToRoman(level))
        return "§9Enchanted Book ($enchant)"
    }

    private fun intToRoman(n: Int): String {
        var x = n
        val sb = StringBuilder()
        for ((v, r) in listOf(10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")) while (x >= v) { sb.append(r); x -= v }
        return sb.toString()
    }

    private val itemReplacements = mapOf(
        "Shiny Wither Chestplate" to "WITHER_CHESTPLATE",
        "Shiny Wither Leggings" to "WITHER_LEGGINGS",
        "Shiny Necron's Handle" to "NECRON_HANDLE",
        "Necron's Handle" to "NECRON_HANDLE",
        "Shiny Wither Helmet" to "WITHER_HELMET",
        "Shiny Wither Boots" to "WITHER_BOOTS",
        "Wither Shield" to "WITHER_SHIELD_SCROLL",
        "Implosion" to "IMPLOSION_SCROLL",
        "Shadow Warp" to "SHADOW_WARP_SCROLL",
        "Necron Dye" to "DYE_NECRON",
        "Livid Dye" to "DYE_LIVID",
        "Giant's Sword" to "GIANTS_SWORD",
        "Dusty Travel Scroll to the Kuudra Skull" to "NETHER_FORTRESS_BOSS_TRAVEL_SCROLL",
    )

    /** Enchants renamed in game whose bazaar ids kept the old name (Kuudra "Vitality" books = old "Mana" enchants). */
    private val enchantRenames = mapOf(
        "VAMPIRIC_VITALITY" to "MANA_VAMPIRE",
        "STRONG_VITALITY" to "STRONG_MANA",
        "HARDENED_VITALITY" to "HARDENED_MANA",
        "VIVACIOUS_VITALITY" to "FEROCIOUS_MANA",
    )
}

package com.feet.features.rift

// Ported from SkyHanni CruxTalismanDisplay (LGPL-2.1, see licenses/).
import com.feet.ui.settings.BooleanSetting
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.skyblock.itemId
import com.feet.utils.skyblock.loreString
import com.feet.utils.noControlCodes
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import java.util.Locale

/** HUD with Crux Talisman progress (kills per crux) read from the talisman in your inventory. */
object CruxTalisman : Module(
    name = "Crux Talisman",
    description = "HUD with your Crux Talisman progress, read from the talisman in your inventory."
) {
    override val areas = setOf(Island.Rift)

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }

    private val compactWhenMaxed by BooleanSetting("Compact When Maxed", false, desc = "Shows one MAXED line instead of every crux once all are maxed.")
    private val showBonuses by BooleanSetting("Show Bonuses", true, desc = "Shows the talisman's Total Bonuses lines.")

    private val hud by HUD("Crux Talisman", "Crux Talisman progress.") { example ->
        val lines = if (example) listOf("§7Crux Talisman Progress: §a62.5%", "  §21 §2Shy§7: §e88§7/§a100 §7kills", "  §82 §8Shadow§7: §a§lMAXED") else lines
        if (lines.isEmpty() || (!example && !inRift())) return@HUD 0 to 0
        var w = 0
        lines.forEachIndexed { i, line -> w = maxOf(w, textDim(line, 0, i * 10).first) }
        w to lines.size * 10
    }

    // " 3 Shy: 88/100 kills", " - Volt: 6/10 kills", " 4 Puff: MAXED" (lore without color codes)
    private val progressRegex = Regex("""^\s*(?<tier>[IV1-4-]+)\s+(?<name>\w+):\s*(?<progress>MAXED|\d+/\d+)""")
    private data class Crux(val name: String, val tier: String, val kills: Int, val needed: Int, val maxed: Boolean)

    private var lines = emptyList<String>()
    private var tick = 0

    init {
        on<TickEvent.End> {
            if (++tick % 40 != 0 || !inRift()) return@on
            update()
        }
    }

    private fun inRift() = LocationUtils.isCurrentArea(Island.Rift) && RiftUtils.scoreboardArea()?.contains("Mirrorverse") != true

    private fun update() {
        val inventory = mc.player?.inventory ?: return
        val cruxes = ArrayList<Crux>()
        val bonuses = ArrayList<String>()
        for (i in 0 until inventory.containerSize) {
            val stack = inventory.getItem(i)
            if (!stack.itemId.startsWith("CRUX_TALISMAN")) continue
            var inBonuses = false
            for (raw in stack.loreString) {
                val line = raw.noControlCodes
                progressRegex.find(line)?.let { m ->
                    val progress = m.groups["progress"]!!.value
                    val (kills, needed) = if (progress == "MAXED") 100 to 100 else progress.split("/").map { it.toInt() }.let { it[0] to it[1] }
                    cruxes += Crux(m.groups["name"]!!.value, m.groups["tier"]!!.value.replace("-", "0"), kills, needed, progress == "MAXED")
                }
                if (line.startsWith("Total Bonuses")) { inBonuses = true; continue }
                if (inBonuses) {
                    if (line.isBlank()) inBonuses = false else bonuses += "  §7${line.trim()}"
                }
            }
        }
        lines = buildList {
            if (cruxes.isNotEmpty()) {
                val allMaxed = cruxes.all { it.maxed }
                // SkyHanni sums kill counts and treats each crux as 100 (its own quirk, kept for matching numbers)
                val percent = cruxes.sumOf { if (it.maxed) 100 else it.kills } * 100.0 / (cruxes.size * 100)
                if (allMaxed && compactWhenMaxed) add("§7Crux Talisman Progress: §a§lMAXED!")
                else {
                    add("§7Crux Talisman Progress: §a${String.format(Locale.US, "%.1f", percent)}%")
                    for (c in cruxes) add("  §e${c.tier} §f${c.name}§7: " + if (c.maxed) "§a§lMAXED" else "§e${c.kills}§7/§a${c.needed} §7kills")
                }
            }
            if (showBonuses && bonuses.isNotEmpty()) {
                add("§7Bonuses:")
                addAll(bonuses)
            }
        }
    }
}

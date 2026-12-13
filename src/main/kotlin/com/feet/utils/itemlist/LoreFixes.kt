package com.feet.utils.itemlist

/**
 * Corrects NEU-REPO lore that is still stale after SkyBlock 0.27.3 (Magic Find rework).
 * Each fix only runs while its stale text is still in the lore, so it turns itself off once NEU updates.
 */
object LoreFixes {
    private const val MF = ""

    private class Fix(val ids: Regex, val stale: String, val edit: (id: String, lore: MutableList<String>) -> Unit)

    private val fixes = listOf(
        // Legion: Magic Find removed, Combat stats 0.35% -> 0.5% at V (lower levels assumed linear)
        Fix(Regex("ULTIMATE_LEGION;[1-5]"), "Magic Find §7by") { id, l ->
            val pct = "0.${id.last()}"
            replaceRange(l, "Increases all", "players.", listOf(
                "§7Increases all §cCombat §7stats by §e$pct%",
                "§7per player within §b30 §7blocks of you,",
                "§7up to §c20 §7players.",
            ))
        },
        // Magic Find Potions: now flat Magic Find (I is already fixed in NEU)
        Fix(Regex("POTION_MAGIC_FIND;[2-4]"), "chance to find rare items") { id, l ->
            val mf = when (id.last()) { '2' -> "5"; '3' -> "7.5"; else -> "10" }
            replaceRange(l, "chance to find rare items", "monsters and bosses", listOf("§7Gain §b+$mf$MF Magic Find§7."))
        },
        // Entropy Suppressor: Magic Find stat and Wisp Pet requirement removed
        Fix(Regex("ENTROPY_SUPPRESSOR"), "Wisp Pet") { _, l ->
            l.removeAll { "Wisp Pet is active" in it || (it.startsWith(" ") && it.endsWith("Magic Find")) }
        },
        // Megalodon: no base Magic Find; Blood Scent now Magic Find on Sharks
        Fix(Regex("MEGALODON;[34]"), "missing health") { _, l ->
            l.removeAll { it.startsWith("§7Magic Find:") }
            replaceRange(l, "Deal up to", "missing health", listOf("§7Grants §b+0.1-10$MF Magic Find §7on §9Sharks§7."))
        },
        // Grandma Wolf: combo Magic Find replaced with Combat Wisdom (new amounts not in patch notes)
        Fix(Regex("GRANDMA_WOLF;[0-5]"), "$MF Magic Find") { _, l ->
            l.replaceAll { if ("$MF Magic Find" in it) "  §3+?☯ Combat Wisdom" else it }
        },
        // Chance / Luck: merged into Looting
        Fix(Regex("(CHANCE|LUCK);[1-7]"), "§9") { _, l ->
            val title = l.indexOfFirst { it.startsWith("§9Chance") || it.startsWith("§9Luck") }
            if (title >= 0) l.add(title + 1, "§cRemoved in 0.27.3: merged into Looting.")
        },
    )

    fun apply(id: String, lore: List<String>): List<String> {
        val fix = fixes.firstOrNull { it.ids.matches(id) } ?: return lore
        if (lore.none { fix.stale in it }) return lore
        return lore.toMutableList().also { fix.edit(id, it) }
    }

    /** Replaces the lines from the first one containing [start] through the next one containing [end]. */
    private fun replaceRange(l: MutableList<String>, start: String, end: String, with: List<String>) {
        val a = l.indexOfFirst { start in it }.takeIf { it >= 0 } ?: return
        val b = (a until l.size).firstOrNull { end in l[it] } ?: return
        repeat(b - a + 1) { l.removeAt(a) }
        l.addAll(a, with)
    }
}

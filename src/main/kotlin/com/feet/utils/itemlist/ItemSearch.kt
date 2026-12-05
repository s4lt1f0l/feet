package com.feet.utils.itemlist

// Search grammar adapted from Roughly Enough Items (shedaniel, MIT License), me.shedaniel.rei.impl.client.search.argument.
import com.feet.utils.noControlCodes
import java.util.Locale

/**
 * REI-style search:
 * - `a | b` → a OR b; spaces separate terms that must ALL match; `"two words"` is one term (exact phrase).
 * - plain term → name or lore contains it.
 * - `#term` lore only, `@term` rarity/type line (e.g. `@legendary`, `@sword`), `*term` SkyBlock id, `r/regex/` regex on the name.
 * - `-` in front of any term (or after the prefix: `#-x`) excludes matches. Prefixes go inside quotes: `"#cubism vi"`.
 */
object ItemSearch {
    private val SPLIT = Regex("""(?:"([^"]*)")|(\S+)""")

    internal enum class Field { TEXT, LORE, TYPE, ID, REGEX }
    internal class Term(val field: Field, val text: String, val inverted: Boolean, val regex: Regex? = null)

    /** Precomputed lowercase search fields per item id. */
    private class Fields(val name: String, val lore: String, val type: String, val id: String)
    private val fieldCache = HashMap<NeuItem, Fields>()

    fun cleanName(item: NeuItem): String {
        val name = item.displayName.noControlCodes
        // NEU names every book "Enchanted Book"; the enchant ("Cubism VI") is a lore line.
        if (name == "Enchanted Book" && ';' in item.id) {
            item.lore.map { it.noControlCodes.trim() }.firstOrNull { it.isNotEmpty() && it != "Combinable in Anvil" }?.let { return it }
        }
        return name
    }

    private fun fields(item: NeuItem) = fieldCache.getOrPut(item) {
        val lore = item.lore.map { it.noControlCodes }
        Fields(
            cleanName(item).lowercase(Locale.ROOT),
            lore.joinToString("\n").lowercase(Locale.ROOT),
            lore.lastOrNull { it.isNotBlank() }.orEmpty().lowercase(Locale.ROOT),
            item.id.lowercase(Locale.ROOT),
        )
    }

    /** Parsed query: OR groups of AND terms. */
    class Query internal constructor(internal val groups: List<List<Term>>) {
        val isEmpty get() = groups.all { it.isEmpty() }
    }

    fun parse(query: String): Query = Query(query.split('|').map { part ->
        SPLIT.findAll(part).map { m -> term(m.groups[1]?.value ?: m.groups[2]!!.value) }.filterNotNull().toList()
    })

    private fun term(raw: String): Term? {
        var s = raw
        var inverted = false
        if (s.startsWith("-")) { inverted = true; s = s.substring(1) }
        // r/regex/ (case-sensitive, like REI)
        if (s.length >= 3 && s.startsWith("r/") && s.endsWith("/")) {
            val regex = runCatching { Regex(s.substring(2, s.length - 1)) }.getOrNull() ?: return null
            return Term(Field.REGEX, "", inverted, regex)
        }
        val field = when (s.firstOrNull()) {
            '#' -> Field.LORE
            '@' -> Field.TYPE
            '*' -> Field.ID
            else -> Field.TEXT
        }
        if (field != Field.TEXT) {
            s = s.substring(1)
            if (s.startsWith("-")) { inverted = true; s = s.substring(1) }
        }
        if (s.isEmpty()) return null
        return Term(field, s.lowercase(Locale.ROOT), inverted)
    }

    /** Same rules for a real item (inventory / chest slot). Not cached: call only for visible slots. */
    private const val LINE = "\n"

    fun matchesStack(name: String, lore: List<String>, id: String, query: Query): Boolean {
        if (query.isEmpty) return true
        val cleanLore = lore.map { it.noControlCodes }
        val cleanName = name.noControlCodes
        val f = Fields(
            cleanName.lowercase(Locale.ROOT), cleanLore.joinToString(LINE).lowercase(Locale.ROOT),
            cleanLore.lastOrNull { it.isNotBlank() }.orEmpty().lowercase(Locale.ROOT), id.lowercase(Locale.ROOT),
        )
        return query.groups.any { group -> group.all { termMatches(it, f, cleanName) } }
    }

    fun matches(item: NeuItem, query: Query): Boolean {
        if (query.isEmpty) return true
        val f = fields(item)
        return query.groups.any { group -> group.all { termMatches(it, f, cleanName(item)) } }
    }

    private fun termMatches(t: Term, f: Fields, name: String): Boolean {
        val hit = when (t.field) {
            Field.TEXT -> t.text in f.name || t.text in f.lore
            Field.LORE -> t.text in f.lore
            Field.TYPE -> t.text in f.type
            Field.ID -> t.text in f.id
            Field.REGEX -> t.regex!!.containsMatchIn(name)
        }
        return hit != t.inverted
    }

    /** Sort key: names starting with a plain term first, then containing it. */
    fun rank(item: NeuItem, query: Query): Int {
        val name = fields(item).name
        val terms = query.groups.flatten().filter { it.field == Field.TEXT && !it.inverted }
        if (terms.isEmpty()) return 0
        return terms.minOf { when { name.startsWith(it.text) -> 0; it.text in name -> 1; else -> 2 } }
    }

    fun clearCache() = fieldCache.clear()
}

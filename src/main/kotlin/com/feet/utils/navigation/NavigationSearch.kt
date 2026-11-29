// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.utils.navigation

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.utils.modMessage
import com.feet.utils.navigation.IslandGraphs.pathFind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.util.Locale

/** /feetnav [search]: lists named locations of the island by walking distance; click one to navigate. */
object NavigationSearch {

    var allowInstant = true

    private const val PAGE_SIZE = 10
    private const val LIST_KEY = "navigation-search"

    private var results: List<Pair<String, GraphNode>> = emptyList()
    private var distances: Map<GraphNode, Double> = emptyMap()
    private var title = ""

    fun search(term: String, instant: Boolean = true) {
        val graph = IslandGraphs.currentIslandGraph ?: return noGraph()
        val closest = IslandGraphs.closestNode ?: graph.getNearestNode(GraphUtils.playerPosition) ?: return noGraph()
        val query = term.lowercase(Locale.ROOT).replace(Regex("§."), "").trim()
        FeetMod.scope.launch(Dispatchers.Default) {
            val shortest = GraphUtils.dijkstra(closest).distances
            val found = HashMap<GraphNode, Double>()
            for (node in graph) {
                if (!node.enabled) continue
                val name = node.cleanName ?: continue
                if (node.tags.none { it in GraphNodeTag.singleNavigation }) continue
                if (name.lowercase(Locale.ROOT).contains(query)) found[node] = shortest[node] ?: 0.0
            }
            val names = LinkedHashMap<String, GraphNode>()
            for (node in found.entries.sortedBy { it.value }.map { it.key }) {
                if (node.name == IslandAreas.NO_AREA || node.name == IslandAreas.currentArea) continue
                val tag = node.tags.first { it in GraphNodeTag.singleNavigation }
                names.putIfAbsent("${node.cleanName} §7(${tag.displayName}§7)", node)
            }
            mc.execute { show(query, names.toList(), found, instant) }
        }
    }

    private fun noGraph() {
        val island = com.feet.utils.skyblock.LocationUtils.currentArea
        modMessage(
            when {
                IslandGraphs.loading -> "§eNavigation data for ${island.displayName} is still loading, try again in a moment."
                IslandGraphs.loadedGraphName == null -> "§cNo navigation data for ${island.displayName} (island not detected or no SkyHanni map for it)."
                else -> "§cNavigation data for ${island.displayName} failed to load: §f${IslandGraphs.loadError ?: "unknown"}§c. Try Redownload Graphs in the Navigation settings."
            }
        )
    }

    private fun show(query: String, list: List<Pair<String, GraphNode>>, found: Map<GraphNode, Double>, instant: Boolean) {
        results = list
        distances = found
        title = if (query.isBlank()) "Feet Navigation Locations" else "Feet Navigation Locations Matching: \"$query\""

        if (instant && allowInstant) {
            val exact = list.firstOrNull { (name, _) -> name.substringBefore(" §7(").equals(query, ignoreCase = true) }
            val target = exact ?: list.singleOrNull()
            if (target != null) {
                val (name, node) = target
                node.pathFind(name, allowRerouting = true)
                navigatingMessage(if (exact != null) "§7Exact match found, navigating to §r$name" else "§7Only one location found, navigating to §r$name", query)
                return
            }
        }
        showPage(0, query)
    }

    private fun showPage(page: Int, query: String) {
        val pages = ((results.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
        val p = page.coerceIn(0, pages - 1)
        val msg = Component.empty().append(Component.literal("§e§l$title §7(page ${p + 1}/$pages)"))
        if (results.isEmpty()) msg.append("\n§cNo locations found.")
        for ((name, node) in results.drop(p * PAGE_SIZE).take(PAGE_SIZE)) {
            val distance = Math.round((distances[node] ?: 0.0) * 10) / 10.0
            val tag = node.tags.first { it in GraphNodeTag.singleNavigation }
            msg.append("\n ")
            msg.append(ChatActions.clickable("$name §e$distance", "Name: $name\n§7Type: §r${tag.displayName}\n§7Distance: §e$distance blocks\n§eClick to start navigating!") {
                node.pathFind(name, allowRerouting = true)
                navigatingMessage("§7Started navigating to §r$name§7. ", query)
            })
        }
        if (pages > 1) {
            msg.append("\n ")
            msg.append(if (p > 0) ChatActions.clickable("§e[« Prev]", "§ePage $p") { showPage(p - 1, query) } else Component.literal("§8[« Prev]"))
            msg.append(" ")
            msg.append(if (p < pages - 1) ChatActions.clickable("§e[Next »]", "§ePage ${p + 2}") { showPage(p + 1, query) } else Component.literal("§8[Next »]"))
        }
        ChatActions.replaceable(LIST_KEY, msg)
    }

    private fun navigatingMessage(text: String, query: String) {
        val line: MutableComponent = ChatActions.clickable(text, "§eClick to stop navigating and return to the search") {
            IslandGraphs.stopNavigation()
            search(query, instant = false)
        }
        ChatActions.replaceable(LIST_KEY, line)
    }

    /** Names for command suggestions. */
    fun names(): List<String> =
        IslandGraphs.currentIslandGraph?.filterByActive { node ->
            node.name != null && node.name != IslandAreas.NO_AREA && node.name != IslandAreas.currentArea &&
                node.tags.any { it in GraphNodeTag.singleNavigation }
        }?.mapNotNull { it.cleanName }?.distinct().orEmpty()
}

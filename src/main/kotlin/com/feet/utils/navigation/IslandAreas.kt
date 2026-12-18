// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.utils.navigation

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.events.RenderExtractEvent
import com.feet.utils.render.Color
import com.feet.utils.navigation.IslandGraphs.pathFind
import com.feet.utils.render.drawText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.network.chat.Component

/**
 * Island areas from the graph (nodes tagged area / small area): the area you're in (closest by path),
 * nearby areas sorted by walking distance, names drawn in the world, and a title when entering an area.
 */
object IslandAreas {

    const val NO_AREA = "no_area"

    class AreaNode(val node: GraphNode, val name: String, val tag: GraphNodeTag, val distance: Double) {
        val coloredName: String get() = tag.chatColor + name
        val isNoArea: Boolean get() = name == NO_AREA
        val isInside: Boolean get() = name == currentArea
        val isVisible: Boolean get() = tag == GraphNodeTag.AREA || includeSmallAreas
    }

    // settings (set by the module)
    var includeSmallAreas = false
    var showInWorld = false
    var enterTitle = false
    var listEnabled = false
    var pathColor = Color(85, 255, 85)

    @Volatile var areaNodes: List<AreaNode> = emptyList()
        private set
    var currentArea = ""
        private set
    private var updating = false
    private var visibleInWorld = listOf<AreaNode>()
    private var lastTitle = 0L
    private var tick = 0

    fun onWorldChange() {
        areaNodes = emptyList()
        visibleInWorld = emptyList()
        currentArea = NO_AREA
    }

    fun onGraphReload() {
        nodeMoved()
    }

    /** Closest graph node changed: recompute area distances off-thread. */
    fun nodeMoved() {
        if (updating) return
        val closest = IslandGraphs.closestNode ?: return
        updating = true
        FeetMod.scope.launch(Dispatchers.Default) {
            val distances = runCatching { GraphUtils.dijkstra(closest).distances }.getOrNull()
            mc.execute {
                updating = false
                distances ?: return@execute
                val seen = HashSet<String>()
                areaNodes = distances.entries.sortedBy { it.value }.mapNotNull { (node, distance) ->
                    val tag = node.tags.firstOrNull { it == GraphNodeTag.AREA || it == GraphNodeTag.SMALL_AREA } ?: return@mapNotNull null
                    val name = node.name?.takeIf { seen.add(it) } ?: return@mapNotNull null
                    AreaNode(node, name, tag, distance)
                }
                updateCurrent()
            }
        }
    }

    private fun updateCurrent() {
        val first = areaNodes.firstOrNull() ?: return
        if (first.name == currentArea) return
        currentArea = first.name
        if (first.isNoArea || !first.isVisible || !enterTitle) return
        val now = System.currentTimeMillis()
        if (now - lastTitle < 2000) return
        lastTitle = now
        mc.gui.hud.setTimes(0, 30, 10)
        mc.gui.hud.setTitle(Component.literal("§aEntered ${first.name}!"))
    }

    fun onTick() {
        if (++tick % 5 != 0) return
        if (!showInWorld) return
        visibleInWorld = areaNodes.filter { !it.isInside && !it.isNoArea && it.isVisible && PathRenderer.canBeSeen(it.node.position, 40.0) }
    }

    fun onRender(event: RenderExtractEvent) {
        if (!showInWorld) return
        for (area in visibleInWorld) event.drawText(area.coloredName, area.node.position.add(0.5, 1.5, 0.5), 1.5f, depth = false)
    }

    fun isNavigationTarget(area: AreaNode): Boolean = area.name == IslandGraphs.currentTargetNode?.name

    /** Click on an area in the list: navigate there, or stop if it already is the target. */
    fun toggleTarget(area: AreaNode) {
        if (isNavigationTarget(area)) {
            IslandGraphs.manualCancel()
            return
        }
        area.node.pathFind(area.coloredName, pathColor, allowRerouting = true, condition = { listEnabled })
    }
}

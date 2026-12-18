// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.utils.navigation

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.events.RenderExtractEvent
import com.feet.utils.render.Color
import com.feet.utils.modMessage
import com.feet.utils.navigation.IslandGraphs.pathFind
import com.feet.utils.render.drawText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * Navigates through a list of nodes one after another (/feetnav all <type>, /feetnav clipboard).
 * The route is fixed once calculated; skip / undo only move the index.
 */
object NavigateAll {

    sealed interface Continue {
        /** Go to the next node as soon as this one is reached. */
        data object None : Continue
        /** Stay until the waypoint is left-clicked. */
        data object Manual : Continue
    }

    private const val NAVIGATE_AGAIN_DISTANCE = 5.0
    private const val NODE_REACHED_DISTANCE = 3.0
    private const val CLICK_RANGE = 5.0
    private const val UNREACHABLE_DELAY_MS = 10_000L

    val currentlyNavigating get() = targetName != null
    private val currentTarget get() = route.getOrNull(index)

    private var navigationId = 0
    private var route: List<GraphNode> = emptyList()
    private var index = 0
    private var targetName: String? = null
    private var color = Color(255, 255, 255)
    private var waiting = false
    private var optimize = true
    private var renderNumber = false
    private var warnUnreachable = false
    private var unreachableSent = false
    private var nodeReachedAt: Long? = null
    private var targetLocation: (GraphNode) -> Vec3 = { it.position }
    private var onFinish: () -> Unit = {}
    private var continueCondition: Continue = Continue.None
    private var secondTicks = 0

    fun navigateAll(
        nodes: List<GraphNode>,
        name: String,
        color: Color,
        onFinish: () -> Unit,
        continueCondition: Continue = Continue.None,
        optimizeRoute: Boolean = true,
        renderNumber: Boolean = false,
        warnWhenUnreachable: Boolean = false,
        targetLocation: (GraphNode) -> Vec3 = { it.position },
        usageHint: String = "§aUse §e/feetnav skip §ato skip a target.",
    ) {
        val graph = IslandGraphs.currentIslandGraph ?: return
        targetName = name
        this.color = color
        this.onFinish = onFinish
        this.continueCondition = continueCondition
        this.optimize = optimizeRoute
        this.renderNumber = renderNumber
        this.warnUnreachable = warnWhenUnreachable
        this.targetLocation = targetLocation
        route = emptyList()
        index = 0
        val id = ++navigationId
        FeetMod.scope.launch(Dispatchers.Default) {
            val newRoute = if (optimizeRoute) GraphUtils.route(graph, nodes) else nodes
            mc.execute {
                if (id != navigationId) return@execute
                route = newRoute
                modMessage("§aNavigating to ${route.size} $name§a.")
                modMessage(usageHint)
                navigateToCurrent()
            }
        }
    }

    fun handleSkip() {
        if (!currentlyNavigating) return modMessage("§cNo current navigation to skip. §eUse /feetnav all <type> to start one.")
        modMessage("§eSkipping a $targetName§e.")
        val id = ++navigationId
        if (!optimize) return advance()
        val graph = IslandGraphs.currentIslandGraph ?: return
        val visited = route.take(index + 1)
        val remaining = route.drop(index + 1)
        FeetMod.scope.launch(Dispatchers.Default) {
            val newRemaining = GraphUtils.route(graph, remaining)
            mc.execute {
                if (id != navigationId) return@execute
                route = visited + newRemaining
                advance()
            }
        }
    }

    fun handleUndo() {
        if (!currentlyNavigating) return modMessage("§cNo current navigation to go back in.")
        if (index == 0) return modMessage("§cAlready at the first $targetName§c.")
        index--
        modMessage("§eGoing back to $targetName ${index + 1}/${route.size}§e.")
        navigateToCurrent()
    }

    fun handleStop() {
        if (!currentlyNavigating) return
        reset()
        IslandGraphs.stopNavigation()
    }

    private fun advance() {
        index++
        navigateToCurrent()
    }

    private fun navigateToCurrent() {
        waiting = false
        val target = currentTarget ?: run {
            val finish = onFinish
            reset()
            finish()
            return
        }
        unreachableSent = false
        nodeReachedAt = null
        IslandGraphs.pathFind(
            targetLocation(target),
            "$targetName ${index + 1}/${route.size}",
            color = color,
            onFound = {
                when (continueCondition) {
                    Continue.None -> advance()
                    Continue.Manual -> waiting = true
                }
            },
            condition = { currentlyNavigating },
        )
    }

    /** Called every tick by the module. */
    fun onTick() {
        if (++secondTicks < 20) return
        secondTicks = 0
        if (!waiting) return checkUnreachable()
        val target = currentTarget ?: return
        if (currentlyNavigating && targetLocation(target).distanceTo(GraphUtils.playerPosition) > NAVIGATE_AGAIN_DISTANCE) navigateToCurrent()
    }

    private fun checkUnreachable() {
        if (!warnUnreachable || unreachableSent || !currentlyNavigating) return
        val target = currentTarget ?: return
        val reachedAt = nodeReachedAt ?: run {
            if (target.position.distanceTo(GraphUtils.playerPosition) > NODE_REACHED_DISTANCE) return
            System.currentTimeMillis().also { nodeReachedAt = it }
        }
        if (System.currentTimeMillis() - reachedAt < UNREACHABLE_DELAY_MS) return
        unreachableSent = true
        val at = index
        mc.gui.hud.chat.addClientSystemMessage(
            ChatActions.clickable("§3Feet §8»§r §eCould not get to $targetName ${at + 1}/${route.size}§e. Click to skip it.", "§eClick to skip this waypoint!", oneTime = true) {
                if (index == at) handleSkip()
            }
        )
    }

    /** Left click while waiting on a Manual waypoint: true if the click marked it done. */
    fun onLeftClick(): Boolean {
        if (continueCondition != Continue.Manual || !currentlyNavigating) return false
        val target = currentTarget ?: return false
        val player = mc.player ?: return false
        val loc = targetLocation(target)
        val box = AABB(loc.x, loc.y, loc.z, loc.x + 1, loc.y + 1, loc.z + 1)
        if (box.center.distanceTo(player.eyePosition) > CLICK_RANGE) return false
        val eye = player.eyePosition
        if (box.clip(eye, eye.add(player.lookAngle.scale(CLICK_RANGE + 2))).isEmpty && !box.contains(eye)) return false
        advance()
        return true
    }

    fun onRender(event: RenderExtractEvent) {
        if (!renderNumber || !currentlyNavigating) return
        val target = currentTarget ?: return
        event.drawText("§e${index + 1}", targetLocation(target).add(0.5, 1.5, 0.5), 2f, depth = false)
    }

    fun reset() {
        navigationId++
        route = emptyList()
        index = 0
        targetName = null
        color = Color(255, 255, 255)
        waiting = false
        optimize = true
        renderNumber = false
        warnUnreachable = false
        unreachableSent = false
        nodeReachedAt = null
        targetLocation = { it.position }
        onFinish = {}
        continueCondition = Continue.None
    }

    // ---------------------------------------------------------------- /feetnav all <type>

    fun validTags(): Set<GraphNodeTag> =
        IslandGraphs.currentIslandGraph?.getActiveNodeTags()?.filter { it in GraphNodeTag.multiNavigation }?.toSet().orEmpty()

    fun startTag(tag: GraphNodeTag) {
        if (tag !in validTags()) return modMessage("${tag.displayName} §cis invalid for navigation on this island!")
        val graph = IslandGraphs.currentIslandGraph ?: return
        val nodes = graph.getNodesWithTags(tag)
        navigateAll(nodes, tag.displayName, Color(tag.rgb or 0xFF000000.toInt()), onFinish = { modMessage("§eReached all ${nodes.size} ${tag.displayName}§e.") })
    }

    // ---------------------------------------------------------------- /feetnav clipboard

    private const val MAX_SNAP_DISTANCE = 20.0
    private val numberRegex = Regex("-?\\d+(?:\\.\\d+)?")

    fun startClipboard(optimized: Boolean) {
        val graph = IslandGraphs.currentIslandGraph
        if (graph == null || graph.none { it.enabled }) return modMessage("§cThere is no path finder network on this island.")
        val clipboard = runCatching { mc.keyboardHandler.clipboard }.getOrNull().orEmpty()
        if (clipboard.isBlank()) return modMessage("§cYour clipboard is empty. Copy one §ex:y:z §clocation per line first.")

        val lines = clipboard.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val locations = lines.mapNotNull(::parseLocation)
        if (locations.isEmpty()) return modMessage("§cCould not read any location from your clipboard. Expected one §ex:y:z §cper line.")

        val snapped = LinkedHashMap<GraphNode, Vec3>()
        var tooFar = 0
        var merged = 0
        for (loc in locations) {
            val node = graph.getNearestNode(loc) ?: continue
            if (node.position.distanceTo(loc) > MAX_SNAP_DISTANCE) { tooFar++; continue }
            if (snapped.putIfAbsent(node, loc) != null) merged++
        }
        if (snapped.isEmpty()) return modMessage("§cNo location is within ${MAX_SNAP_DISTANCE.toInt()} blocks of the path finder network on this island.")

        val notes = buildList {
            val unreadable = lines.size - locations.size
            if (unreadable > 0) add("$unreadable unreadable")
            if (tooFar > 0) add("$tooFar too far away")
            if (merged > 0) add("$merged mapped to the same node")
        }
        modMessage("§eRead ${snapped.size} location(s) from the clipboard.${if (notes.isEmpty()) "" else " §7(${notes.joinToString(", ")})"}")
        navigateAll(
            snapped.keys.toList(), "Clipboard Waypoint", Color(85, 255, 255),
            onFinish = { modMessage("§eReached all ${snapped.size} Clipboard Waypoints.") },
            continueCondition = Continue.Manual,
            optimizeRoute = optimized,
            renderNumber = true,
            warnWhenUnreachable = true,
            targetLocation = { snapped[it] ?: it.position },
            usageHint = "§aLeft click a waypoint to mark it as done, §e/feetnav skip §ato skip it, §e/feetnav undo §ato go back.",
        )
    }

    /** "x:y:z", "x y z", "x, y, z" or "x: 1, y: 2, z: 3" (first three numbers). */
    private fun parseLocation(line: String): Vec3? {
        val numbers = numberRegex.findAll(line).map { it.value.toDouble() }.toList()
        if (numbers.size != 3) return null
        return Vec3(numbers[0], numbers[1], numbers[2])
    }
}

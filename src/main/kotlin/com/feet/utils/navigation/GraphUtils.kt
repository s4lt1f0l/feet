// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.utils.navigation

import com.feet.FeetMod.mc
import net.minecraft.world.phys.Vec3
import java.util.PriorityQueue
import kotlin.math.floor

object GraphUtils {

    /** Player eye position rounded down to the block, updated every tick by [IslandGraphs]. */
    var playerPosition: Vec3 = Vec3.ZERO
        private set

    fun updatePlayerPosition() {
        val eye = mc.player?.eyePosition ?: return
        playerPosition = Vec3(floor(eye.x), floor(eye.y), floor(eye.z))
    }

    fun GraphNode.distanceToPlayer(): Double = position.distanceTo(playerPosition)
    fun GraphNode.distanceSqToPlayer(): Double = position.distanceToSqr(playerPosition)
    fun distanceSqToPlayer(location: Vec3): Double = location.distanceToSqr(playerPosition)

    /** Dijkstra from [start]; stops early on the first node matching [bailout]. Disabled nodes are skipped. */
    fun dijkstra(start: GraphNode, bailout: (GraphNode) -> Boolean = { false }): DijkstraTree {
        val distances = HashMap<GraphNode, Double>()
        val previous = HashMap<GraphNode, GraphNode>()
        val visited = HashSet<GraphNode>()
        val queue = PriorityQueue<Pair<GraphNode, Double>>(compareBy { it.second })
        var last = start

        distances[start] = 0.0
        queue.add(start to 0.0)
        while (queue.isNotEmpty()) {
            val (current, dist) = queue.poll()
            if (current in visited || dist > (distances[current] ?: Double.MAX_VALUE)) continue
            visited.add(current)
            if (!current.enabled) continue
            last = current
            if (bailout(current)) break
            for ((neighbor, weight) in current.neighbors) {
                if (neighbor in visited) continue
                val next = dist + weight
                if (next < (distances[neighbor] ?: Double.MAX_VALUE)) {
                    distances[neighbor] = next
                    previous[neighbor] = current
                    queue.add(neighbor to next)
                }
            }
        }
        return DijkstraTree(start, distances, previous, last)
    }

    fun shortestPath(start: GraphNode, end: GraphNode): Pair<Graph, Double> = dijkstra(start) { it == end }.pathTo(end)

    /**
     * Visiting order for [nodes] starting at the node closest to the player: greedy nearest neighbour,
     * then directed 2-opt (same as SkyHanni's NavigationUtils.getRoute).
     */
    fun route(graph: Graph, nodes: List<GraphNode>, maxIterations: Int = 300, neighborhood: Int = 50): List<GraphNode> {
        if (nodes.isEmpty()) return emptyList()
        val start = graph.getNearestNode(playerPosition) ?: return nodes
        val distanceMap = HashMap<GraphNode, Map<GraphNode, Double>>()
        for (node in nodes + start) {
            val d = dijkstra(node).distances
            distanceMap[node] = nodes.associateWith { d[it] ?: Double.POSITIVE_INFINITY }
        }
        fun edge(a: GraphNode, b: GraphNode) = distanceMap[a]?.get(b) ?: Double.POSITIVE_INFINITY

        // greedy
        val route = mutableListOf(start)
        val visited = hashSetOf(start)
        var current = start
        while (visited.size < distanceMap.size) {
            val next = distanceMap[current]?.filterKeys { it !in visited }?.minByOrNull { it.value }?.key ?: break
            route += next
            visited += next
            current = next
        }

        // 2-opt
        var improved = true
        var iteration = 0
        while (improved && iteration < maxIterations) {
            improved = false
            loop@ for (i in 1 until route.size - 2) {
                val maxJ = minOf(route.size - 2, i + neighborhood)
                for (j in i + 1..maxJ) {
                    val old = edge(route[i - 1], route[i]) + edge(route[j], route[j + 1])
                    val new = edge(route[i - 1], route[j]) + edge(route[i], route[j + 1])
                    if (new < old) {
                        route.subList(i, j + 1).reverse()
                        improved = true
                        break@loop
                    }
                }
            }
            iteration++
        }
        val startIsTarget = nodes.any { it == start }
        return if (startIsTarget) route else route.drop(1)
    }
}

// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
// Graph data format: SkyHanni-REPO constants/island_graphs (MIT).
package com.feet.utils.navigation

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import net.minecraft.world.phys.Vec3
import java.io.Reader

/** One graph node: a walkable spot, optionally named and tagged (NPC, area, fairy soul...). */
class GraphNode(
    val id: Int,
    val position: Vec3,
    val name: String? = null,
    val tagNames: List<String> = emptyList(),
    val extraWeight: Int = 0,
) {
    val cleanName: String? get() = name?.replace(COLOR_REGEX, "")

    val tags: List<GraphNodeTag> by lazy { tagNames.mapNotNull { GraphNodeTag.byId(it) } }

    var enabled = true

    /** Neighbor -> edge weight (distance). */
    var neighbors: Map<GraphNode, Double> = emptyMap()

    fun hasTag(tag: GraphNodeTag): Boolean = tag in tags

    fun sameNameAndTags(other: GraphNode): Boolean = name == other.name && singleTags == other.singleTags

    private val singleTags get() = tags.filter { it in GraphNodeTag.singleNavigation }

    override fun equals(other: Any?): Boolean = this === other || (other is GraphNode && other.id == id)
    override fun hashCode() = id

    private companion object {
        val COLOR_REGEX = Regex("§.")
    }
}

/** An island graph or a path through one (ordered nodes). */
class Graph(val nodes: List<GraphNode>) : List<GraphNode> by nodes {

    fun getNodesWithTags(vararg tag: GraphNodeTag): List<GraphNode> = nodes.filter { node -> tag.all { node.hasTag(it) } }
    fun getNodesWithNameAndTags(name: String, tag: GraphNodeTag): List<GraphNode> = getNodesWithTags(tag).filter { it.name == name }
    fun getActiveNodeTags(): Set<GraphNodeTag> = nodes.flatMap { it.tags }.toSet()
    fun minByActive(selector: (GraphNode) -> Double): GraphNode? = nodes.filter { it.enabled }.minByOrNull(selector)
    fun filterByActive(predicate: (GraphNode) -> Boolean): List<GraphNode> = nodes.filter { it.enabled && predicate(it) }

    fun getNearestNode(location: Vec3, condition: (GraphNode) -> Boolean = { true }): GraphNode? =
        nodes.asSequence().filter { it.enabled && condition(it) }.minByOrNull { it.position.distanceToSqr(location) }

    companion object {
        /** Reads the SkyHanni-REPO island graph JSON ({"id": {"Position": "x:y:z", "Name", "Tags", "Neighbours"}}). */
        fun read(source: Reader): Graph {
            val reader = JsonReader(source)
            val nodes = ArrayList<GraphNode>()
            val edges = HashMap<GraphNode, List<Pair<Int, Double>>>()
            reader.beginObject()
            while (reader.hasNext()) {
                val id = reader.nextName().toIntOrNull()
                if (id == null || reader.peek() != JsonToken.BEGIN_OBJECT) {
                    reader.skipValue()
                    continue
                }
                var position: Vec3? = null
                var name: String? = null
                var tags: List<String> = emptyList()
                var extraWeight = 0
                val neighbors = ArrayList<Pair<Int, Double>>()
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "Position" -> position = reader.nextString().split(":").let { Vec3(it[0].toDouble(), it[1].toDouble(), it[2].toDouble()) }
                        "Name" -> name = reader.nextString()
                        "Tags" -> tags = buildList {
                            reader.beginArray()
                            while (reader.hasNext()) add(reader.nextString())
                            reader.endArray()
                        }
                        "ExtraWeight" -> extraWeight = reader.nextInt()
                        "Neighbours" -> {
                            reader.beginObject()
                            while (reader.hasNext()) neighbors.add(reader.nextName().toInt() to reader.nextDouble())
                            reader.endObject()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                val pos = position ?: continue
                val node = GraphNode(id, pos, name, tags, extraWeight)
                nodes.add(node)
                edges[node] = neighbors
            }
            reader.endObject()

            val byId = nodes.associateBy { it.id }
            for ((node, list) in edges) {
                node.neighbors = list.mapNotNull { (id, weight) -> byId[id]?.let { it to weight } }.toMap()
            }
            return Graph(nodes)
        }
    }
}

/** Dijkstra result from [origin]: distances and the parent of each node towards the origin. */
class DijkstraTree(
    val origin: GraphNode,
    val distances: Map<GraphNode, Double>,
    val towardsOrigin: Map<GraphNode, GraphNode>,
    /** Furthest node visited, or the node the search stopped on because it matched the bailout. */
    val lastVisitedNode: GraphNode,
) {
    fun pathTo(end: GraphNode): Pair<Graph, Double> {
        val reverse = ArrayList<GraphNode>()
        var current = end
        while (true) {
            reverse.add(current)
            if (current == origin) break
            current = towardsOrigin[current] ?: return Graph(emptyList()) to 0.0
        }
        return Graph(reverse.reversed()) to (distances[end] ?: 0.0)
    }
}

/** Node types from the graph data. `color` is a § color code. */
enum class GraphNodeTag(val internalName: String, val color: Char, val cleanName: String) {
    DEV("dev", 'f', "Dev"),
    NPC("npc", 'e', "NPC"),
    AREA("area", '2', "Area"),
    SMALL_AREA("small_area", 'a', "Small Area"),
    POI("poi", 'f', "Point of Interest"),
    TELEPORT("teleport", '9', "Teleport"),
    WARP("warp", '9', "Teleport Destination"),
    JUMP_PAD("jump_pad", '9', "Teleport To Other Island"),
    TELEPORT_PAD("teleport_pad", '9', "Teleport To Same Island"),
    ROMEO("romeo", 'f', "Romeo & Juliette Quest"),
    RACE("race", 'f', "Race Start/Stop"),
    SLAYER("slayer", 'c', "Slayer"),
    HOPPITY("hoppity", 'b', "Hoppity Egg"),
    GRIND_MOBS("grind_mobs", 'c', "Mob Spawn Area"),
    GRIND_ORES("grind_ores", '3', "Ore Vein"),
    GRIND_CROPS("grind_crops", '2', "Crop Area"),
    RIFT_ENIGMA("rift_enigma", '5', "Enigma Soul"),
    RIFT_BUTTONS_QUEST("rift_buttons_quest", 'd', "Wooden Buttons"),
    RIFT_EYE("rift_eye", '4', "Rift Eye"),
    RIFT_MONTEZUMA("rift_montezuma", '7', "Montezuma Soul Piece"),
    RIFT_EFFIGY("rift_effigy", 'c', "Blood Effigies"),
    SPIDER_RELIC("SPIDER_RELIC", '5', "Spider's Relic"),
    MINES_EMISSARY("mines_emissary", '6', "Mines Emissary"),
    CRIMSON_MINIBOSS("crimson_miniboss", 'c', "Crimson Miniboss"),
    END_GOLEM("end_golem", 'c', "Golem Spawn"),
    HALLOWEEN_BASKET("event_basket", 'd', "Basket"),
    FISHING_HOTSPOT("fishing_hotspot", 'b', "Fishing Hotspot"),
    FISHING_WORMHOLE("fishing_wormhole", 'd', "Fishing Wormhole"),
    FAIRY_SOUL("fairy_soul", '5', "Fairy Soul"),
    HIDEONLEAF("hideonleaf", 'e', "Hideonleaf"),
    TREE_PROTECTION_ORDER("tree_protection_order", 'c', "Tree Protection Order"),
    HIDEONSUN("hideonsun", 'e', "Hideonsun"),
    HONEYHIVE("honeyhive", '6', "Honeyhive"),
    PANGOLIN("pangolin_area", '9', "Pangolin"),
    SANGER("sanger_area", 'a', "Sanger"),
    SAFARI_BELL("safari_bell", '6', "Safari Bell"),
    HIDEYHO_LOCATION("hideyho", 'd', "Hideyho Location"),
    FLOOR_DROPS("floor_drops", 'a', "Floor Drops"),
    ;

    val chatColor: String get() = "§$color"
    val displayName: String get() = chatColor + cleanName

    /** Packed RGB of [color], for path lines. */
    val rgb: Int get() = COLOR_RGB[color] ?: 0xFFFFFF

    companion object {
        fun byId(internalName: String?): GraphNodeTag? = entries.firstOrNull { it.internalName == internalName }

        /** Tags /feetnav search lists (one location each). */
        val singleNavigation = setOf(NPC, AREA, SMALL_AREA, POI, SLAYER, GRIND_MOBS, GRIND_ORES, GRIND_CROPS, CRIMSON_MINIBOSS)

        /** Tags /feetnav all can route through (every node of the type). */
        val multiNavigation = setOf(
            HOPPITY, RIFT_EFFIGY, RIFT_MONTEZUMA, CRIMSON_MINIBOSS, SPIDER_RELIC, END_GOLEM, FISHING_HOTSPOT,
            FISHING_WORMHOLE, FAIRY_SOUL, HIDEONLEAF, HIDEONSUN, TREE_PROTECTION_ORDER, HONEYHIVE, SAFARI_BELL,
            HIDEYHO_LOCATION, PANGOLIN, SANGER, FLOOR_DROPS,
        )

        private val COLOR_RGB = mapOf(
            '0' to 0x000000, '1' to 0x0000AA, '2' to 0x00AA00, '3' to 0x00AAAA, '4' to 0xAA0000, '5' to 0xAA00AA,
            '6' to 0xFFAA00, '7' to 0xAAAAAA, '8' to 0x555555, '9' to 0x5555FF, 'a' to 0x55FF55, 'b' to 0x55FFFF,
            'c' to 0xFF5555, 'd' to 0xFF55FF, 'e' to 0xFFFF55, 'f' to 0xFFFFFF,
        )
    }
}

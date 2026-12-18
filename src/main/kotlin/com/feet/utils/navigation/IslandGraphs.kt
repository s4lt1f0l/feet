// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
// Island graph data: SkyHanni-REPO constants/island_graphs (MIT), downloaded and cached in config/feet/graphs.
package com.feet.utils.navigation

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.events.RenderExtractEvent
import com.feet.utils.render.Color
import com.feet.utils.modMessage
import com.feet.utils.navigation.GraphUtils.distanceSqToPlayer
import com.feet.utils.navigation.GraphUtils.distanceToPlayer
import com.feet.utils.noControlCodes
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.Vec3
import java.io.File
import java.io.StringReader
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Locale

/**
 * Island graph loading and the single active navigation (path finding to a node or location).
 * Driven by the Navigation module, which forwards tick / render / world-change events here.
 */
object IslandGraphs {

    // ---------------------------------------------------------------- settings (set by the module)

    var feedbackMode = FeedbackMode.GUI
    var chatUpdateMs = 100L
    var startFromEye = true

    enum class FeedbackMode { NONE, CHAT, GUI;
        override fun toString() = when (this) { NONE -> "None"; CHAT -> "Chat"; GUI -> "GUI Element" }
    }

    // ---------------------------------------------------------------- loading

    private const val REPO_URL = "https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/island_graphs/"
    private const val CACHE_MAX_AGE_MS = 24 * 60 * 60 * 1000L

    private val cacheDir by lazy { File(FeetMod.configFile, "graphs").apply { mkdirs() } }
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    var currentIslandGraph: Graph? = null
        private set
    var loadedGraphName: String? = null
        private set
    private var loadId = 0

    /** Graph file for the island, or null if SkyHanni has none. */
    private fun graphName(island: Island, scoreboardArea: String?): String? = when (island) {
        Island.Hub -> "HUB"
        Island.SpiderDen -> "SPIDER_DEN"
        Island.CrimsonIsle -> "CRIMSON_ISLE"
        Island.TheEnd -> "THE_END"
        Island.GoldMine -> "GOLD_MINES"
        Island.DeepCaverns -> "DEEP_CAVERNS"
        Island.DwarvenMines -> if (scoreboardArea != null && GLACITE_AREA.matches(scoreboardArea)) "GLACITE_TUNNELS" else "DWARVEN_MINES"
        Island.CrystalHollows -> "CRYSTAL_HOLLOWS"
        Island.FarmingIsland -> "THE_FARMING_ISLANDS"
        Island.ThePark -> "THE_PARK"
        Island.DungeonHub -> "DUNGEON_HUB"
        Island.JerryWorkshop -> "WINTER"
        Island.Rift -> "THE_RIFT"
        Island.BackwaterBayou -> "BACKWATER_BAYOU"
        Island.LotusAtoll -> "LOTUS_ATOLL"
        Island.TorrhusCanyon -> "TORRHUS_CANYON"
        Island.Safari -> "SAFARI"
        Island.Galatea -> "GALATEA"
        else -> null
    }

    private val GLACITE_AREA = Regex("Glacite Tunnels|Dwarven Base Camp|Great Glacite Lake|Fossil Research Center")

    /** Loads the graph for the current island if it changed (also Dwarven Mines <-> Glacite Tunnels). */
    fun checkIsland() {
        val name = graphName(LocationUtils.currentArea, scoreboardArea())
        if (name == loadedGraphName) return
        loadedGraphName = name
        if (name == null) {
            currentIslandGraph = null
            return
        }
        load(name)
    }

    /** Why the current island has no graph (shown by /feetnav), or null while loading / loaded. */
    var loadError: String? = null
        private set
    var loading = false
        private set

    private fun load(name: String) {
        val id = ++loadId
        loading = true
        loadError = null
        FeetMod.scope.launch(Dispatchers.IO) {
            val file = File(cacheDir, "$name.json")
            val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < CACHE_MAX_AGE_MS
            var error: String? = null
            var graph: Graph? = null
            if (!fresh) {
                graph = runCatching { download(name, file) }.onFailure {
                    error = "download failed: ${it.message ?: it::class.simpleName}"
                    FeetMod.logger.warn("Feet navigation: could not download graph $name", it)
                }.getOrNull()
            }
            if (graph == null && file.exists()) {
                graph = runCatching { file.reader(Charsets.UTF_8).use { Graph.read(it) } }.onFailure {
                    error = "cached file unreadable: ${it.message ?: it::class.simpleName}"
                    FeetMod.logger.warn("Feet navigation: could not read cached graph $name", it)
                }.getOrNull()
            }
            mc.execute {
                if (id != loadId) return@execute
                loading = false
                if (graph == null) {
                    currentIslandGraph = null
                    loadError = error ?: "no data"
                    return@execute
                }
                loadError = null
                setNewGraph(graph)
            }
        }
    }

    /** Downloads, parses (validation) and caches one island graph. */
    private fun download(name: String, file: File): Graph {
        val request = HttpRequest.newBuilder(URI(REPO_URL + name + ".json")).timeout(Duration.ofSeconds(30)).header("User-Agent", "Feet").GET().build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
        val body = response.body()
        val graph = Graph.read(StringReader(body))
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(body, Charsets.UTF_8)
        runCatching { Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
            .onFailure { FeetMod.logger.warn("Feet navigation: could not cache graph $name", it) }
        return graph
    }

    /** Deletes the cache and reloads the current island from the web. */
    fun forceRedownload() {
        cacheDir.listFiles()?.forEach { it.delete() }
        loadedGraphName = null
        checkIsland()
    }

    private fun setNewGraph(graph: Graph) {
        currentIslandGraph = graph
        closestNode = null
        cachedNearby = emptyList()
        lastCacheUpdate = 0
        processNavigation()
        IslandAreas.onGraphReload()
    }

    /** Sidebar line with the "⏣" area marker, e.g. "Dwarven Base Camp". */
    fun scoreboardArea(): String? {
        val teams = mc.level?.scoreboard?.playerTeams ?: return null
        for (team in teams) {
            val text = (team.playerPrefix.string + team.playerSuffix.string).noControlCodes.trim()
            val i = text.indexOfFirst { it == '⏣' || it == 'ф' }
            if (i >= 0) return text.substring(i + 1).trim().ifEmpty { null }
        }
        return null
    }

    fun onWorldChange() {
        currentIslandGraph = null
        loadedGraphName = null
        loadId++
        if (currentTarget != null) sendFeedback("§e[Feet] Navigation stopped because of world switch!", force = true)
        NavigateAll.reset()
        resetNavigation()
        IslandAreas.onWorldChange()
    }

    // ---------------------------------------------------------------- navigation state

    private const val TARGET_REACHED_DISTANCE_SQ = 9.0
    private const val ON_PATH_MAX_DISTANCE_SQ = 49.0
    private const val NEARBY_CACHE_SIZE = 20
    private const val CLOSEST_CACHE_TTL = 1000L
    private const val FAST_MOVE_SQ = 20.0 * 20.0

    var closestNode: GraphNode? = null
        private set
    private var cachedNearby = listOf<GraphNode>()
    private var lastCacheUpdate = 0L

    private var currentTarget: Vec3? = null
    var currentTargetNode: GraphNode? = null
        private set
    private var navigationLabel = ""
    private var lastDisplayedDistance = 0.0
    private var totalDistance = 0.0
    private var pathColor = Color(255, 255, 255)
    private var allowRerouting = false
    private var onFound: () -> Unit = {}
    private var onManualCancel: () -> Unit = {}
    private var activeCondition: () -> Boolean = { true }
    private var goal: GraphNode? = null
    private var pathRenderer: PathRenderer? = null
    private var lastPlayerPos: Vec3? = null
    private var tick = 0

    val isNavigating: Boolean get() = currentTarget != null

    fun onTick() {
        GraphUtils.updatePlayerPosition()
        val player = mc.player ?: return
        lastPlayerPos?.let { if (it.distanceToSqr(player.position()) > FAST_MOVE_SQ) lastCacheUpdate = 0 }
        lastPlayerPos = player.position()
        if (currentIslandGraph == null) return
        if (++tick % 2 == 0) {
            processNavigation()
            pathRenderer?.updateNearSegment()
        }
        updateNavigationProgress()
    }

    fun onRender(event: RenderExtractEvent) {
        if (currentIslandGraph == null) return
        pathRenderer?.render(event)
    }

    private fun processNavigation() {
        val graph = currentIslandGraph ?: return
        GraphUtils.updatePlayerPosition()
        currentTarget?.let {
            if (distanceSqToPlayer(it) < TARGET_REACHED_DISTANCE_SQ) {
                sendFeedback("§e[Feet] Navigation reached §r$navigationLabel§e!", force = true)
                val found = onFound
                resetNavigation()
                found()
                return@let
            }
            if (!activeCondition()) {
                sendFeedback("§e[Feet] Navigation stopped!", force = true)
                resetNavigation()
            }
        }

        val now = System.currentTimeMillis()
        if (now - lastCacheUpdate > CLOSEST_CACHE_TTL) {
            cachedNearby = graph.filter { it.enabled }.sortedBy { it.distanceSqToPlayer() }.take(NEARBY_CACHE_SIZE)
            lastCacheUpdate = now
        }
        val newClosest = cachedNearby.minByOrNull { it.distanceSqToPlayer() } ?: return
        if (closestNode == newClosest) return
        val offPath = !onCurrentPath()
        closestNode = newClosest
        IslandAreas.nodeMoved()
        if (allowRerouting) tryRerouting()
        if (offPath) findNewPath()
    }

    private fun onCurrentPath(): Boolean = (pathRenderer?.nearestPathDistanceSq() ?: return false) <= ON_PATH_MAX_DISTANCE_SQ

    private fun findNewPath() {
        val goal = goal ?: return
        val closest = closestNode ?: return
        val (path, _) = GraphUtils.shortestPath(closest, goal)
        if (path.isEmpty()) return
        val first = path.first()
        val second = path.getOrNull(1)
        // Skip the first node when walking straight to the second is shorter.
        val nodes = if (second != null && second.distanceToPlayer() < first.distanceToPlayer() + (first.neighbors[second] ?: 0.0)) path.drop(1) else path
        setPath(nodes)
    }

    private fun setPath(nodes: List<GraphNode>) {
        val target = currentTarget ?: return
        pathRenderer = PathRenderer(Graph(nodes), pathColor, target) { startFromEye }.also { it.updateNearSegment() }
        updateNavigationProgress()
    }

    private fun tryRerouting() {
        val target = currentTargetNode ?: return
        val closest = closestNode ?: return
        val newTarget = GraphUtils.dijkstra(closest).distances
            .filter { it.key.sameNameAndTags(target) }
            .minByOrNull { it.value }?.key ?: return
        if (newTarget != target) newTarget.pathFind(navigationLabel, pathColor, onFound, allowRerouting = true, condition = activeCondition)
    }

    private fun resetNavigation() {
        stopNavigation()
        closestNode = null
        cachedNearby = emptyList()
        lastCacheUpdate = 0
    }

    /** Resets navigation silently. */
    fun stopNavigation() {
        currentTarget = null
        goal = null
        pathRenderer = null
        currentTargetNode = null
        navigationLabel = ""
        totalDistance = 0.0
        lastDisplayedDistance = 0.0
        feedbackActive = false
    }

    /** /feetnav stop or clicking the progress line. */
    fun manualCancel() {
        val hadTarget = currentTarget != null
        if (!hadTarget && !NavigateAll.currentlyNavigating) {
            modMessage("§cNo navigation is currently active.")
            return
        }
        sendFeedback("§e[Feet] Navigation stopped!", force = true)
        val cancel = onManualCancel
        stopNavigation()
        NavigateAll.handleStop()
        if (hadTarget) cancel()
    }

    /** Navigates to this node. [allowRerouting]: switch to a closer node with the same name and tags. */
    fun GraphNode.pathFind(
        label: String,
        color: Color = Color(255, 255, 255),
        onFound: () -> Unit = {},
        allowRerouting: Boolean = false,
        onManualCancel: () -> Unit = {},
        condition: () -> Boolean = { true },
    ) {
        if (isActive(position, label)) return
        resetNavigation()
        currentTargetNode = this
        IslandGraphs.allowRerouting = allowRerouting
        initNavigation(position, label, color, onFound, onManualCancel, condition)
    }

    /** Navigates to a location on the current island. */
    fun pathFind(
        location: Vec3,
        label: String,
        color: Color = Color(255, 255, 255),
        onFound: () -> Unit = {},
        onManualCancel: () -> Unit = {},
        condition: () -> Boolean = { true },
    ) {
        if (isActive(location, label)) return
        resetNavigation()
        allowRerouting = false
        initNavigation(location, label, color, onFound, onManualCancel, condition)
    }

    private fun initNavigation(location: Vec3, label: String, color: Color, onFound: () -> Unit, onManualCancel: () -> Unit, condition: () -> Boolean) {
        val graph = currentIslandGraph ?: return
        currentTarget = location
        navigationLabel = label
        pathColor = color
        this.onFound = onFound
        this.onManualCancel = onManualCancel
        activeCondition = condition
        goal = graph.minByActive { it.position.distanceTo(location) }
        processNavigation()
        findNewPath()
        updateNavigationProgress()
    }

    fun isActive(target: Vec3, label: String): Boolean = target == currentTarget && label == navigationLabel

    private fun updateNavigationProgress() {
        if (navigationLabel.isEmpty()) return
        val distance = Math.round((pathRenderer?.remainingDistance ?: return) * 10) / 10.0
        if (distance == lastDisplayedDistance) return
        lastDisplayedDistance = distance
        if (distance == 0.0) return
        if (totalDistance == 0.0 || distance > totalDistance) totalDistance = distance
        val percent = (1 - distance / totalDistance) * 100
        sendFeedback("§e[Feet] Navigating to §r$navigationLabel §f[§e$distance§f] §f(§c${String.format(Locale.ROOT, "%.1f", percent)}%§f)")
    }

    // ---------------------------------------------------------------- feedback

    /** Text of the GUI feedback HUD (without the "[Feet] " prefix), shown while active and 3s after. */
    var feedbackText: String? = null
        private set
    private var feedbackActive = false
    private var feedbackLastActive = 0L
    private var lastChatFeedback = 0L

    val feedbackVisible: Boolean get() = feedbackText != null && (feedbackActive || System.currentTimeMillis() - feedbackLastActive < 3000)

    fun sendFeedback(text: String, force: Boolean = false) {
        feedbackActive = true
        feedbackLastActive = System.currentTimeMillis()
        when (feedbackMode) {
            FeedbackMode.NONE -> Unit
            FeedbackMode.GUI -> feedbackText = text.replace("§e[Feet] ", "§e")
            FeedbackMode.CHAT -> {
                val now = System.currentTimeMillis()
                if (!force && now - lastChatFeedback < chatUpdateMs) return
                lastChatFeedback = now
                val line = if (isNavigating) ChatActions.clickable(text, "§eClick to stop navigating!", oneTime = true) { manualCancel() }
                else Component.literal(text)
                ChatActions.replaceable("navigation-progress", line)
            }
        }
    }

    fun findClosestNode(location: Vec3, radius: Double = 100.0, condition: (GraphNode) -> Boolean = { true }): GraphNode? =
        currentIslandGraph?.getNearestNode(location, condition)?.takeIf { it.position.distanceTo(location) < radius }
}

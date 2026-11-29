package com.feet.features.impl.dungeon

import com.feet.utils.skyblock.Island
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.events.BlockUpdateEvent
import com.feet.events.LevelEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.RoomEnterEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.Colors
import com.feet.utils.EtherwarpSim
import com.feet.utils.customData
import com.feet.utils.etherwarpData
import com.feet.utils.itemId
import com.feet.utils.render.Corners
import com.feet.utils.render.RoundedRectRenderer
import com.feet.utils.render.drawWireFrameBox
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonRoom
import com.feet.utils.skyblock.dungeon.DungeonState
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.feet.utils.skyblock.dungeon.OdinWaypointReader
import com.feet.utils.skyblock.dungeon.WorldScan
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Vector4f
import kotlin.math.sqrt

/**
 * Shows where to look so Etherwarp lands on Odin's dungeon waypoints.
 *
 * Visual only: never rotates the camera or sends input.
 *
 * Performance:
 * - Solving happens on ticks (never per frame), only when the eye, room, nearby blocks, waypoints or settings change.
 * - When you move, each face first re-checks its previous answer (1-7 rays) before any full search.
 * - Test rays stop just past the target instead of walking the full Etherwarp range.
 * - At most [RAY_BUDGET] rays per tick; leftover targets keep their previous points and finish on later ticks.
 * - Dungeon tracking only runs while this module is enabled.
 */
object EtherwarpAim : Module(
    name = "Etherwarp Aim",
    description = "Shows where to look to Etherwarp onto Odin's dungeon waypoints. Visual only."
) {

    override val areas = setOf(Island.Dungeon)
    enum class WaypointFilter(val types: Set<String?>?) {
        ETHERWARP(setOf("ETHERWARP")),
        ETHERWARP_AND_NORMAL(setOf("ETHERWARP", "NORMAL")),
        ALL(null);

        fun accepts(type: String?): Boolean = types == null || type in types
    }

    private val aimSection by SectionSetting("Aim")
    private val waypointFilter by SelectorSetting("Waypoint Types", WaypointFilter.ETHERWARP, desc = "Which Odin waypoint types get an aim marker.")
    private val readyColor by ColorSetting("Ready Color", Colors.MINECRAFT_GREEN, true, desc = "Color when your current aim lands on the waypoint.")
    private val aimColor by ColorSetting("Aim Color", Colors.MINECRAFT_YELLOW, true, desc = "Color of the aim point to look at.")
    private val failColor by ColorSetting("Unreachable Color", Colors.MINECRAFT_RED, true, desc = "Outline color of waypoints you can't Etherwarp onto from here.")
    private val dotSize by NumberSetting("Dot Size", 4.0, 1.0..12.0, 0.5, desc = "Diameter of the aim dot, in GUI pixels. The dot is drawn on the HUD, so it's always on top.", unit = " px")
    private val targetSection by SectionSetting("Target Outline")
    private val showTarget by BooleanSetting("Show Target Outline", false, desc = "Also outlines the waypoint block (Odin already draws its own waypoint boxes).")
    private val throughWalls by BooleanSetting("Through Walls", true, desc = "Renders reachable target outlines through blocks. Unreachable outlines are always depth-tested.").withDependency { showTarget }
    private val topFaceOnly by BooleanSetting("Top Face Only", false, desc = "Only aim at the top face of the waypoint block. Faster, but finds fewer shots.")
    private val maxTargets by NumberSetting("Max Targets", 5, 1..10, 1, desc = "Only solve the nearest N waypoints.")
    private val routeStepOnly by BooleanSetting("Route Step Only", true, desc = "While Route Guide is enabled, only show the dot for its current step (unless that step is a Secret).")


    /** Best aim point found on one face. [isCenter]: it's the exact face center (can't get better). */
    private class FaceAim(val face: Direction, val point: Vec3, val isCenter: Boolean)

    private class Target(val pos: BlockPos, var faces: List<FaceAim>) {
        val box = AABB(pos)
        var solved = false
        var refined = false
    }

    private var targets: List<Target> = emptyList()

    /** Aim dots for this frame: shot direction (from the solved eye) + color. Filled by world render, drawn by the HUD. */
    private val frameDirections = ArrayList<Vec3>()
    private val frameColors = ArrayList<Color>()
    private val projection = Matrix4f()
    private val clip = Vector4f()

    // Held item cache: reading custom data copies the item's whole NBT, so only do it when the stack changes.
    private var cachedStack: ItemStack? = null
    private var heldDistance: Double? = null
    private var heldConduit = false

    // Plan cache key: when any of these change, the target list is rebuilt.
    private var solvedEye: Vec3? = null
    private var solvedRoom: DungeonRoom? = null
    private var solvedVersion = -1
    private var solvedDistance = 0.0
    private var solvedFilter: WaypointFilter? = null
    private var solvedTopOnly = false
    private var solvedMaxTargets = 0
    private var solvedRouteState = -1 // RouteGuide.stateVersion when following the route, else -1
    /** Box around eye + targets; only block changes inside it can affect any solved ray. */
    private var solveBounds: AABB? = null
    private var dirty = true

    private var raysLeft = 0

    // Per-frame ready-check cache.
    private var lastCheckEye: Vec3? = null
    private var lastCheckLookX = Double.NaN
    private var lastCheckLookY = Double.NaN
    private var lastCheckLookZ = Double.NaN
    private var lastCheckDistance = 0.0
    private var lastCheck: EtherwarpSim.Result? = null

    // Timing (exponential moving averages, nanoseconds), shown in /feet ewdebug.
    private var avgTickNanos = 0.0
    private var avgFrameNanos = 0.0
    private var raysLastTick = 0

    private const val EYE_MOVE_THRESHOLD_SQ = 0.05 * 0.05
    private const val RAY_BUDGET = 300
    private const val GRID = 5
    private const val GRID_FINE = 9
    private const val EDGE_INSET = 0.1
    private const val FINE_EDGE_INSET = 0.04
    private const val FACE_NUDGE = 0.001
    private const val CENTER_REFINE_STEPS = 6
    /** A ray through a point on the target's face reaches the target within this much past that point (block diagonal). */
    private const val RAY_OVERSHOOT = 1.8
    private const val EMA = 0.05

    /** Face-local (u, v) sample offsets for each grid size, ordered by distance from the face center. */
    private val centerOrderedGrid = HashMap<Pair<Int, Double>, List<Pair<Double, Double>>>()

    private fun gridOffsets(grid: Int, inset: Double): List<Pair<Double, Double>> = centerOrderedGrid.getOrPut(grid to inset) {
        val step = (1 - 2 * inset) / (grid - 1)
        (0 until grid).flatMap { i -> (0 until grid).map { j -> (inset + step * i) to (inset + step * j) } }
            .sortedBy { (u, v) -> (u - 0.5) * (u - 0.5) + (v - 0.5) * (v - 0.5) }
    }

    init {
        on<TickEvent.End> {
            val start = System.nanoTime()
            update()
            avgTickNanos += (System.nanoTime() - start - avgTickNanos) * EMA
        }

        on<BlockUpdateEvent> {
            val bounds = solveBounds ?: return@on
            if (bounds.contains(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)) {
                dirty = true
                lastCheck = null
            }
        }

        on<RoomEnterEvent> { dirty = true }
        on<LevelEvent.Load> { reset() }

        on<RenderExtractEvent> {
            val start = System.nanoTime()
            render()
            avgFrameNanos += (System.nanoTime() - start - avgFrameNanos) * EMA
        }

        // Before the crosshair, so the crosshair stays visible over the dot when aligned.
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Identifier.fromNamespaceAndPath("feet", "etherwarp_aim_dot")) { graphics, _ ->
            if (enabled) drawDots(graphics)
        }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this)
    }

    override fun onDisable() {
        reset()
        DungeonTracking.release(this)
        super.onDisable()
    }

    private fun reset() {
        targets = emptyList()
        frameDirections.clear()
        frameColors.clear()
        cachedStack = null
        heldDistance = null
        solvedEye = null
        solvedRoom = null
        solveBounds = null
        lastCheck = null
        dirty = true
    }

    /**
     * Eye position Hypixel will use: the last position sent to the server (not the client position,
     * which runs up to a tick ahead while moving), at sneaking eye height unless using a Conduit while standing.
     */
    private fun solveEye(player: LocalPlayer): Vec3 {
        val height = if (heldConduit && !player.isShiftKeyDown) EtherwarpSim.STAND_EYE_HEIGHT else EtherwarpSim.SNEAK_EYE_HEIGHT
        return Vec3(player.xLast, player.yLast + height, player.zLast)
    }

    /** Updates [heldDistance]/[heldConduit] from the held item; re-reads NBT only when the stack object changes. */
    private fun refreshHeldItem(player: LocalPlayer) {
        val stack = player.mainHandItem
        if (stack === cachedStack) return
        cachedStack = stack
        val data = stack.etherwarpData()
        heldDistance = data?.let(EtherwarpSim::distance)
        heldConduit = data != null && EtherwarpSim.isConduit(data)
    }

    private fun update() {
        raysLastTick = 0
        val player = mc.player ?: return reset()
        refreshHeldItem(player)
        val distance = heldDistance
        if (distance == null || !DungeonState.inDungeons || DungeonState.inBoss) {
            targets = emptyList()
            solvedRoom = null
            solveBounds = null
            return
        }

        val room = WorldScan.currentRoom
        if (room == null) {
            targets = emptyList()
            solvedRoom = null
            solveBounds = null
            return
        }

        val eye = solveEye(player)
        val moved = solvedEye?.let { it.distanceToSqr(eye) > EYE_MOVE_THRESHOLD_SQ } ?: true
        val keyChanged = dirty || moved || room !== solvedRoom || solvedVersion != OdinWaypointReader.version ||
            solvedDistance != distance || solvedFilter != waypointFilter || solvedTopOnly != topFaceOnly || solvedMaxTargets != maxTargets ||
            solvedRouteState != routeState()

        raysLeft = RAY_BUDGET
        if (keyChanged) plan(room, eye, distance)

        val activeEye = solvedEye ?: return
        // Nearest first, until the budget runs out. Each face re-checks its previous answer before searching.
        for (target in targets) {
            if (raysLeft <= 0) break
            if (target.solved) continue
            target.faces = solveFaces(target, activeEye, distance, GRID, EDGE_INSET)
            target.solved = true
            target.refined = false
        }
        // Standing still with budget left: one-time fine pass for targets the coarse grid found no shot for.
        if (!moved) for (target in targets) {
            if (raysLeft <= 0) break
            if (target.refined || target.faces.isNotEmpty()) continue
            target.faces = solveFaces(target, activeEye, distance, GRID_FINE, FINE_EDGE_INSET)
            target.refined = true
        }
        raysLastTick = RAY_BUDGET - raysLeft
    }

    /** RouteGuide's state version while "Route Step Only" applies, else -1. */
    // Only while the route has a current step: when it's complete (or the room has no route), fall back to normal.
    private fun routeState(): Int = if (routeStepOnly && RouteGuide.enabled && RouteGuide.hasActiveStep()) RouteGuide.stateVersion else -1

    /** Rebuilds the target list. Existing targets keep their old faces as a starting point. */
    private fun plan(room: DungeonRoom, eye: Vec3, distance: Double) {
        dirty = false
        solvedRoom = room
        solvedEye = eye
        solvedDistance = distance
        solvedVersion = OdinWaypointReader.version
        solvedFilter = waypointFilter
        solvedTopOnly = topFaceOnly
        solvedMaxTargets = maxTargets
        solvedRouteState = routeState()

        val previous = targets.associateBy { it.pos }
        val maxSq = (distance + 1) * (distance + 1)

        val positions: Sequence<BlockPos> = if (solvedRouteState != -1) {
            // Following Route Guide: only its current step, unless that step is a Secret.
            listOfNotNull(RouteGuide.currentEtherwarpPos()).asSequence()
        } else {
            val relative = room.name?.let { OdinWaypointReader.waypoints[it] }.orEmpty()
            val filter = waypointFilter
            relative.asSequence().filter { filter.accepts(it.type) }.mapNotNull { room.getRealCoords(it.pos) }
        }

        targets = positions
            .distinct()
            .map { it to Vec3.atCenterOf(it).distanceToSqr(eye) }
            .filter { it.second <= maxSq }
            .sortedBy { it.second }
            .take(maxTargets)
            .map { (pos, _) -> Target(pos, previous[pos]?.faces.orEmpty()) }
            .toList()

        // Every solved ray runs from the eye to a target (+ the 2 blocks above it), so it stays in this box.
        solveBounds = if (targets.isEmpty()) null else {
            var minX = eye.x; var minY = eye.y; var minZ = eye.z
            var maxX = eye.x; var maxY = eye.y; var maxZ = eye.z
            for (t in targets) {
                minX = minOf(minX, t.pos.x.toDouble()); minY = minOf(minY, t.pos.y.toDouble()); minZ = minOf(minZ, t.pos.z.toDouble())
                maxX = maxOf(maxX, t.pos.x + 1.0); maxY = maxOf(maxY, t.pos.y + 3.0); maxZ = maxOf(maxZ, t.pos.z + 1.0)
            }
            AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(1.0)
        }
    }

    /** One aim per visible face, each as close to that face's center as a working shot allows. */
    private fun solveFaces(target: Target, eye: Vec3, distance: Double, grid: Int, inset: Double): List<FaceAim> {
        val pos = target.pos
        val cx = pos.x + 0.5
        val cy = pos.y + 0.5
        val cz = pos.z + 0.5
        val result = ArrayList<FaceAim>(3)
        for (face in Direction.entries) {
            if (topFaceOnly && face != Direction.UP) continue
            // Visible: eye is on the outer side of the face plane.
            val visible = (eye.x - (cx + face.stepX * 0.5)) * face.stepX +
                (eye.y - (cy + face.stepY * 0.5)) * face.stepY +
                (eye.z - (cz + face.stepZ * 0.5)) * face.stepZ > 0
            if (!visible) continue
            val previous = target.faces.firstOrNull { it.face == face }
            val aim = previous?.let { recheck(pos, it, eye, distance) } ?: centeredAimPoint(pos, face, eye, distance, grid, inset)
            if (aim != null) result.add(aim)
        }
        return result
    }

    /**
     * Cheap re-validation after a small move: center still works (1 ray), or the previous point still works and
     * gets re-centered (1 + 6 rays). Returns null if neither works, so the caller does a full search.
     */
    private fun recheck(pos: BlockPos, previous: FaceAim, eye: Vec3, distance: Double): FaceAim? {
        val center = facePoint(pos, previous.face, 0.5, 0.5)
        if (lands(eye, center, pos, distance)) return FaceAim(previous.face, center, true)
        if (previous.isCenter || !lands(eye, previous.point, pos, distance)) return null
        return FaceAim(previous.face, refineTowardCenter(previous.point, center, pos, eye, distance), false)
    }

    /**
     * The working point on [face] closest to its center. The center is tried first (usually 1 ray);
     * otherwise grid points are tried nearest-center first, and the first hit is pulled back toward
     * the center with a short binary search.
     */
    private fun centeredAimPoint(pos: BlockPos, face: Direction, eye: Vec3, distance: Double, grid: Int, inset: Double): FaceAim? {
        val faceCenter = facePoint(pos, face, 0.5, 0.5)
        if (lands(eye, faceCenter, pos, distance)) return FaceAim(face, faceCenter, true)

        for ((u, v) in gridOffsets(grid, inset)) {
            val point = facePoint(pos, face, u, v)
            if (lands(eye, point, pos, distance)) return FaceAim(face, refineTowardCenter(point, faceCenter, pos, eye, distance), false)
        }
        return null
    }

    /** [hit] works, [center] doesn't: binary-search the working point closest to the center along that line. */
    private fun refineTowardCenter(hit: Vec3, center: Vec3, pos: BlockPos, eye: Vec3, distance: Double): Vec3 {
        var lo = 0.0
        var hi = 1.0
        repeat(CENTER_REFINE_STEPS) {
            val mid = (lo + hi) / 2
            if (lands(eye, lerp(hit, center, mid), pos, distance)) lo = mid else hi = mid
        }
        return lerp(hit, center, lo)
    }

    private fun lerp(a: Vec3, b: Vec3, t: Double): Vec3 = Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)

    private fun lands(eye: Vec3, point: Vec3, target: BlockPos, distance: Double): Boolean {
        raysLeft--
        val direction = point.subtract(eye)
        // Stop the walk just past the target: anything further can't be the target block.
        val result = EtherwarpSim.simulate(eye, direction, distance, direction.length() + RAY_OVERSHOOT)
        return result.succeeded && result.pos == target
    }

    /** Point at face-local (u, v) on one face of [pos], nudged slightly inside the block. */
    private fun facePoint(pos: BlockPos, face: Direction, u: Double, v: Double): Vec3 {
        val plane = if (face.axisDirection == Direction.AxisDirection.POSITIVE) 1 - FACE_NUDGE else FACE_NUDGE
        return when (face.axis) {
            Direction.Axis.X -> Vec3(pos.x + plane, pos.y + u, pos.z + v)
            Direction.Axis.Y -> Vec3(pos.x + u, pos.y + plane, pos.z + v)
            Direction.Axis.Z -> Vec3(pos.x + u, pos.y + v, pos.z + plane)
        }
    }

    /** Snapshot of every pipeline stage, for `/feet ewdebug`. */
    fun debugLines(): List<String> {
        val player = mc.player
        val data = player?.mainHandItem?.etherwarpData()
        val room = WorldScan.currentRoom
        val roomWaypoints = room?.name?.let { OdinWaypointReader.waypoints[it] }
        val tileX = player?.let { (it.blockX + 201) shr 5 }
        val tileZ = player?.let { (it.blockZ + 201) shr 5 }
        val tileRoom = if (tileX != null && tileZ != null && tileX in 0..5 && tileZ in 0..5) WorldScan.tiles[tileX + tileZ * 6].room else null
        val byType = roomWaypoints?.groupingBy { it.type ?: "NONE" }?.eachCount()?.entries?.joinToString { "${it.key}=${it.value}" }

        return buildList {
            add("§71. Module enabled: §f$enabled §7tracking: §f${DungeonTracking.isActive} §7filter: §f$waypointFilter")
            add("§72. Area: §f${LocationUtils.currentArea} §7inDungeons: §f${DungeonState.inDungeons} §7floor: §f${DungeonState.floor} §7inBoss: §f${DungeonState.inBoss}")
            add("§73. Rooms entered: §f${WorldScan.rooms.size} §7(${WorldScan.rooms.joinToString { "${it.name}:${it.tiles.size}/${it.data?.shape?.tileAmount}${if (it.rotation == null) "?" else ""}" }})")
            add("§7   Tile §f$tileX,$tileZ §7-> room: §f${tileRoom?.name} §7rot: §f${tileRoom?.rotation} §7clay: §f${tileRoom?.clayPos} §7highest: §f${tileRoom?.highestBlock}")
            add("§7   Current room: §f${room?.name} §7rot: §f${room?.rotation} §7clay: §f${room?.clayPos}")
            add("§74. Odin waypoints loaded: §f${OdinWaypointReader.waypoints.values.sumOf { it.size }} §7in §f${OdinWaypointReader.waypoints.size} §7rooms, packs: §f${OdinWaypointReader.loadedPacks} §7(v${OdinWaypointReader.version})")
            add("§7   For this room: §f${roomWaypoints?.size ?: 0} §7by type: §f${byType ?: "-"}" + (roomWaypoints?.firstOrNull()?.let { " §7e.g. rel ${it.pos} -> world ${room.getRealCoords(it.pos)}" } ?: ""))
            add("§75. Held item etherwarp: §f${data != null}" + (data?.let { " §7range: §f${EtherwarpSim.distance(it)} §7conduit: §f${EtherwarpSim.isConduit(it)}" } ?: " §7(id: ${player?.mainHandItem?.customData?.itemId})"))
            add("§76. Targets: §f${targets.size}")
            targets.forEach { t ->
                val faces = t.faces.joinToString { "${it.face.name.lowercase()}${if (it.isCenter) "*" else ""}" }.ifEmpty { "none" }
                add("§7   ${t.pos.toShortString()} §7faces: §f$faces §7solved: §f${t.solved} §7fine: §f${t.refined} §7dist: §f${"%.1f".format(player?.let { p -> Vec3.atCenterOf(t.pos).distanceTo(p.position()) } ?: 0.0)}")
            }
            add("§77. Cost: §f${"%.1f".format(avgTickNanos / 1000)}µs§7/tick avg, §f${"%.1f".format(avgFrameNanos / 1000)}µs§7/frame avg, last tick rays: §f$raysLastTick §7(* = exact center)")
        }
    }

    /** Ray along the current look direction; re-cast only when the eye or look changed since last frame. */
    private fun currentShot(eye: Vec3, lookX: Double, lookY: Double, lookZ: Double, distance: Double): EtherwarpSim.Result {
        val cached = lastCheck
        if (cached != null && eye == lastCheckEye && lookX == lastCheckLookX && lookY == lastCheckLookY && lookZ == lastCheckLookZ &&
            distance == lastCheckDistance
        ) return cached
        return EtherwarpSim.simulate(eye, Vec3(lookX, lookY, lookZ), distance).also {
            lastCheck = it
            lastCheckEye = eye
            lastCheckLookX = lookX
            lastCheckLookY = lookY
            lastCheckLookZ = lookZ
            lastCheckDistance = distance
        }
    }

    private fun RenderExtractEvent.render() {
        frameDirections.clear()
        frameColors.clear()
        if (targets.isEmpty() || mc.gui.screen() != null) return
        val player = mc.player ?: return
        val distance = heldDistance ?: return

        val eye = solveEye(player)
        val look = player.lookAngle
        val current = currentShot(eye, look.x, look.y, look.z, distance)
        val depth = !throughWalls

        for (target in targets) {
            val ready = current.succeeded && current.pos == target.pos

            // The face whose aim point is nearest the crosshair (largest cosine to the look direction).
            var best: FaceAim? = null
            var bestCos = -2.0
            for (aim in target.faces) {
                val dx = aim.point.x - eye.x
                val dy = aim.point.y - eye.y
                val dz = aim.point.z - eye.z
                val len = sqrt(dx * dx + dy * dy + dz * dz)
                if (len < 1e-9) continue
                val cos = (dx * look.x + dy * look.y + dz * look.z) / len
                if (cos > bestCos) {
                    bestCos = cos
                    best = aim
                }
            }

            if (best == null) {
                if (showTarget) drawWireFrameBox(target.box, failColor, depth = true)
                continue
            }
            val color = if (ready) readyColor else aimColor
            if (showTarget) drawWireFrameBox(target.box, color, depth = depth)
            frameDirections.add(best.point.subtract(eye))
            frameColors.add(color)
        }
    }

    /**
     * Draws each aim dot on the HUD (always on top of world rendering).
     *
     * The dot is placed at the shot *direction* (aim point - solved eye) projected through the camera's rotation,
     * so lining the crosshair up with it gives exactly that direction, whether standing, sneaking or mid-crouch.
     */
    private fun drawDots(graphics: GuiGraphicsExtractor) {
        if (frameDirections.isEmpty() || mc.gui.screen() != null || !mc.options.cameraType.isFirstPerson) return

        mc.gameRenderer.mainCamera().getViewRotationProjectionMatrix(projection)
        val width = mc.window.guiScaledWidth.toFloat()
        val height = mc.window.guiScaledHeight.toFloat()
        val radius = (dotSize / 2).toFloat()
        val corners = Corners(radius)

        for (i in frameDirections.indices) {
            val direction = frameDirections[i]
            clip.set(direction.x.toFloat(), direction.y.toFloat(), direction.z.toFloat(), 1f).mul(projection)
            if (clip.w <= 1e-4f) continue // behind the camera
            val x = (clip.x / clip.w + 1f) * 0.5f * width
            val y = (1f - clip.y / clip.w) * 0.5f * height
            if (x < -radius || y < -radius || x > width + radius || y > height + radius) continue

            val rgba = frameColors[i].rgba
            RoundedRectRenderer.submit(graphics, x - radius, y - radius, x + radius, y + radius, rgba, rgba, rgba, rgba, corners, 0f)
        }
    }
}

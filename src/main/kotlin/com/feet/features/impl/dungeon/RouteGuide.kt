package com.feet.features.impl.dungeon

import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.EtherwarpLandEvent
import com.feet.events.LevelEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.RoomEnterEvent
import com.feet.events.SecretPickupEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.Colors
import com.feet.utils.modMessage
import com.feet.utils.render.drawLine
import com.feet.utils.render.drawWireFrameBox
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonRoom
import com.feet.utils.skyblock.dungeon.DungeonState
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.feet.utils.skyblock.dungeon.OdinWaypointReader
import com.feet.utils.skyblock.dungeon.WorldScan
import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.core.BlockPos
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4f
import org.joml.Vector4f
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Guides you through the current room's Odin waypoints (Etherwarp + Secret) in the order you placed them.
 *
 * A step is done when you land an Etherwarp on it or collect its secret (Odin's detection rules).
 * Completing a later step only marks that step; the guide stays on the earliest unfinished one.
 * Progress lasts for the run and resets on world change. Visual only.
 */
object RouteGuide : Module(
    name = "Route Guide",
    description = "Guides you through each room's Odin Etherwarp and Secret waypoints in placement order."
) {
    private val showHighlight by BooleanSetting("Highlight Steps", true, desc = "Outlines the current step brightly and the next steps dimmed.")
    private val previewCount by NumberSetting("Preview Steps", 2, 0..5, 1, desc = "How many upcoming steps to preview.").withDependency { showHighlight || showPath }
    private val currentColor by ColorSetting("Current Color", Colors.MINECRAFT_AQUA, true, desc = "Color of the current step.").withDependency { showHighlight }
    private val previewColor by ColorSetting("Preview Color", Color(85, 255, 255, 0.35f), true, desc = "Color of upcoming steps.").withDependency { showHighlight }
    private val showPath by BooleanSetting("Path Line", true, desc = "Draws a line from you through the current and upcoming steps.")
    private val pathColor by ColorSetting("Path Color", Color(85, 255, 255, 0.8f), true, desc = "Color of the path line.").withDependency { showPath }
    private val throughWalls by BooleanSetting("Through Walls", true, desc = "Renders highlights and the path through blocks.")
    private val showArrow by BooleanSetting("Off-screen Arrow", true, desc = "Arrow at the screen edge pointing to the current step when it's out of view.")
    private val arrowColor by ColorSetting("Arrow Color", Colors.MINECRAFT_AQUA, true, desc = "Color of the off-screen arrow.").withDependency { showArrow }
    private val previousStep by KeybindSetting("Previous Step", InputConstants.UNKNOWN, "Un-marks the last completed step.").onPress { back() }

    private val showHud by BooleanSetting("Step HUD", true, desc = "Shows the current step, e.g. 'Step 3/7 · Etherwarp · 12m'. Move it with /feet edithud.")
    private val showStatus by BooleanSetting("Show Status", true, desc = "When there's no route, the HUD says why (not in a dungeon, room not detected, no waypoints...).").withDependency { showHud }

    // Not toggleable: Feet's toggleable HUDs start disabled. Visibility is controlled by "Step HUD" instead.
    private val hud by HUD("Route Step", "Current route step. Move it with /feet edithud.", toggleable = false) { example ->
        val text = when {
            example -> "§bStep 3/7 §8· §fEtherwarp §8· §712m"
            !showHud -> return@HUD 0 to 0
            else -> hudText() ?: return@HUD 0 to 0
        }
        textDim(text, 0, 0)
    }

    enum class StepType(val label: String) { ETHERWARP("Etherwarp"), SECRET("Secret") }

    class Step(val number: Int, val pos: BlockPos, val type: StepType) {
        val box = AABB(pos)
        /** Where you stand after landing on it / a nice point to aim lines at. */
        val top = Vec3(pos.x + 0.5, pos.y + 1.0, pos.z + 0.5)
    }

    /** Bumped whenever the route or progress changes (EtherwarpAim watches it). */
    var stateVersion = 0
        private set

    private var routeRoom: DungeonRoom? = null
    private var routeVersion = -1
    private var steps: List<Step> = emptyList()

    /** Completed steps (world positions) for this run, and the order they were completed in (for Previous Step). */
    private val done = HashSet<BlockPos>()
    private val history = ArrayDeque<BlockPos>()

    // Derived from steps + done; recomputed only when stateVersion changes.
    private var derivedVersion = -1
    private var derivedPreviewCount = -1
    private var current: Step? = null
    private var previews: List<Step> = emptyList()

    private val projection = Matrix4f()
    private val clip = Vector4f()
    private val pathPoints = ArrayList<Vec3>(8)

    private var avgFrameNanos = 0.0

    private const val ITEM_RADIUS_SQ = 3.0
    private const val BAT_RADIUS_SQ = 5.0
    private const val LAND_RADIUS = 2.0
    private const val ARROW_MARGIN = 24f
    private const val ARROW_SIZE = 7f

    init {
        on<LevelEvent.Load> {
            done.clear()
            history.clear()
            routeRoom = null
            steps = emptyList()
            stateVersion++
        }

        on<RoomEnterEvent> { refreshRoute() }
        on<TickEvent.End> { refreshRoute() } // two reference compares when nothing changed

        on<SecretPickupEvent.Interact> {
            steps.firstOrNull { it.type == StepType.SECRET && it.pos == blockPos && it.pos !in done }?.let(::mark)
        }
        on<SecretPickupEvent.Item> { markNearestSecret(Vec3.atCenterOf(entity.blockPosition()), ITEM_RADIUS_SQ) }
        on<SecretPickupEvent.Bat> { markNearestSecret(pos, BAT_RADIUS_SQ) }

        on<EtherwarpLandEvent> {
            val candidates = steps.filter { it.type == StepType.ETHERWARP && it.pos !in done && it.top.distanceTo(position) <= LAND_RADIUS }
            // Prefer the current step if it qualifies, otherwise the closest one.
            val step = candidates.firstOrNull { it === currentStep() } ?: candidates.minByOrNull { it.top.distanceToSqr(position) }
            step?.let(::mark)
        }

        on<RenderExtractEvent> {
            val start = System.nanoTime()
            renderWorld()
            avgFrameNanos += (System.nanoTime() - start - avgFrameNanos) * 0.05
        }

        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Identifier.fromNamespaceAndPath("feet", "route_guide_arrow")) { graphics, _ ->
            if (enabled && showArrow) drawArrow(graphics)
        }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this)
        stateVersion++
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
        stateVersion++
    }

    /** The current step's position if it's an Etherwarp step (for EtherwarpAim's "Route Step Only"). */
    fun currentEtherwarpPos(): BlockPos? = currentStep()?.takeIf { it.type == StepType.ETHERWARP }?.pos

    private fun refreshRoute() {
        val room = WorldScan.currentRoom
        if (room === routeRoom && routeVersion == OdinWaypointReader.version) return
        routeRoom = room
        routeVersion = OdinWaypointReader.version
        steps = room?.name?.let { OdinWaypointReader.waypoints[it] }.orEmpty().asSequence()
            .mapNotNull { wp ->
                val type = when (wp.type) {
                    "ETHERWARP" -> StepType.ETHERWARP
                    "SECRET" -> StepType.SECRET
                    else -> return@mapNotNull null
                }
                room?.getRealCoords(wp.pos)?.let { it to type }
            }
            .distinctBy { it.first }
            .mapIndexed { i, (pos, type) -> Step(i + 1, pos, type) }
            .toList()
        stateVersion++
    }

    private fun markNearestSecret(at: Vec3, radiusSq: Double) {
        steps.asSequence()
            .filter { it.type == StepType.SECRET && it.pos !in done }
            .map { it to Vec3.atCenterOf(it.pos).distanceToSqr(at) }
            .filter { it.second <= radiusSq }
            .minByOrNull { it.second }
            ?.first?.let(::mark)
    }

    private fun mark(step: Step) {
        if (!done.add(step.pos)) return
        history.addLast(step.pos)
        stateVersion++
        if (steps.isNotEmpty() && steps.all { it.pos in done }) modMessage("§aRoute complete for §f${routeRoom?.name ?: "room"}§a.")
    }

    private fun back() {
        if (!enabled) return
        val pos = history.removeLastOrNull() ?: return modMessage("§eNo completed step to go back to.")
        done.remove(pos)
        stateVersion++
        steps.firstOrNull { it.pos == pos }?.let { modMessage("§bBack to step ${it.number}/${steps.size} (${it.type.label}).") }
    }

    private fun derive() {
        if (derivedVersion == stateVersion && derivedPreviewCount == previewCount) return
        derivedVersion = stateVersion
        derivedPreviewCount = previewCount
        val remaining = steps.filter { it.pos !in done }
        current = remaining.firstOrNull()
        previews = remaining.drop(1).take(previewCount)
    }

    private fun currentStep(): Step? {
        derive()
        return current
    }

    private fun hudText(): String? {
        if (steps.isEmpty()) return if (showStatus) statusText() else null
        val step = currentStep() ?: return "§aRoute complete §8(§f${steps.size}§8)"
        val player = mc.player ?: return null
        val distance = step.top.distanceTo(player.position()).roundToInt()
        return "§bStep ${step.number}/${steps.size} §8· §f${step.type.label} §8· §7${distance}m"
    }

    /** Why there's no route right now, checked stage by stage (same order as /feet ewdebug). */
    private fun statusText(): String {
        val prefix = "§7Route: §c"
        if (!DungeonState.inDungeons) return "${prefix}not in a dungeon §8(area: ${LocationUtils.currentArea})"
        if (DungeonState.inBoss) return "${prefix}boss room"
        val room = WorldScan.currentRoom ?: return "${prefix}room not detected yet"
        val name = room.name ?: return "${prefix}unknown room"
        val waypoints = OdinWaypointReader.waypoints[name]
        if (OdinWaypointReader.waypoints.isEmpty()) return "${prefix}no Odin waypoints loaded §8(/feet reloadwaypoints)"
        if (waypoints.isNullOrEmpty()) return "${prefix}no waypoints in §f$name"
        val types = waypoints.groupingBy { it.type ?: "NONE" }.eachCount().entries.joinToString { "${it.key}=${it.value}" }
        return "${prefix}no Etherwarp/Secret waypoints in §f$name §8($types)"
    }

    private fun RenderExtractEvent.renderWorld() {
        val step = currentStep() ?: return
        val depth = !throughWalls

        if (showHighlight) {
            drawWireFrameBox(step.box, currentColor, depth = depth)
            for (preview in previews) drawWireFrameBox(preview.box, previewColor, depth = depth)
        }

        if (showPath) {
            val player = mc.player ?: return
            pathPoints.clear()
            pathPoints.add(player.getPosition(mc.deltaTracker.getGameTimeDeltaPartialTick(false)).add(0.0, 0.1, 0.0))
            pathPoints.add(step.top)
            for (preview in previews) pathPoints.add(preview.top)
            drawLine(pathPoints, pathColor, depth, 2f)
        }
    }

    /** Chevron at the screen edge pointing toward the current step, only when it's out of view. */
    private fun drawArrow(graphics: GuiGraphicsExtractor) {
        if (mc.gui.screen() != null || !mc.options.cameraType.isFirstPerson) return
        val step = currentStep() ?: return
        val camera = mc.gameRenderer.mainCamera()
        val cam = camera.position()
        camera.getViewRotationProjectionMatrix(projection)
        clip.set((step.top.x - cam.x).toFloat(), (step.top.y - cam.y).toFloat(), (step.top.z - cam.z).toFloat(), 1f).mul(projection)

        val width = mc.window.guiScaledWidth.toFloat()
        val height = mc.window.guiScaledHeight.toFloat()
        val inFront = clip.w > 1e-4f
        if (inFront) {
            val nx = clip.x / clip.w
            val ny = clip.y / clip.w
            if (abs(nx) <= 1f && abs(ny) <= 1f) return // on screen: no arrow needed
        }

        // Screen-space direction from the center (flip when behind the camera).
        val sign = if (inFront) 1f else -1f
        var dx = clip.x * sign
        var dy = -clip.y * sign
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-6f) { dx = 0f; dy = 1f } else { dx /= len; dy /= len }

        val halfW = width / 2 - ARROW_MARGIN
        val halfH = height / 2 - ARROW_MARGIN
        val scale = min(if (abs(dx) > 1e-6f) halfW / abs(dx) else Float.MAX_VALUE, if (abs(dy) > 1e-6f) halfH / abs(dy) else Float.MAX_VALUE)
        val tipX = width / 2 + dx * scale
        val tipY = height / 2 + dy * scale

        val angle = atan2(dy, dx)
        val wing = 2.5f // radians from the pointing direction
        for (side in floatArrayOf(-1f, 1f)) {
            val a = angle + side * wing
            graphics.drawLine(tipX, tipY, tipX + cos(a) * ARROW_SIZE * 1.6f, tipY + sin(a) * ARROW_SIZE * 1.6f, arrowColor, 2f)
        }
    }

    fun debugLines(): List<String> {
        val step = currentStep()
        return listOf(
            "§78. Route: §f${steps.size} §7steps, done §f${steps.count { it.pos in done }}§7, current: §f${step?.let { "${it.number} ${it.type.label} ${it.pos.toShortString()}" } ?: "-"} §7(${"%.1f".format(avgFrameNanos / 1000)}µs/frame)"
        )
    }
}

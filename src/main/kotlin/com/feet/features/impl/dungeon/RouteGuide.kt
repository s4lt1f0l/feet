package com.feet.features.impl.dungeon

import com.feet.utils.skyblock.Island
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.SectionSetting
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
 * Guides you through the current room's Odin waypoints as a secret route.
 *
 * Route building, following the conventions route packs use:
 * - **Start**: an unnumbered red waypoint. With several (one per entrance), the one closest to you when you first
 *   enter is used (locked for the run); the other unnumbered reds are left out.
 * - **Numbered titles** set the order: `"3"`, `"3 bat"`, `"#3 ..."`. `"6 / 11"` is visited at steps 6 and 11.
 *   Fractions used as a series (`"1/5"`, `"2/5"`, ... at least two sharing a denominator) form a sub-route done after
 *   the main numbers.
 * - **Unnumbered** waypoints are inserted where they add the least walking (cheapest insertion), except `exit`/`end`/
 *   `done` ones, which go last. Without a start or any numbers, plain file order is used.
 * - Skipped: light blue (prince), hidden (alpha 0) and conditional (`"if 8 locked"`) waypoints.
 * - Yellow waypoints are normal teleports (AOTV), so Etherwarp Aim doesn't target them.
 *
 * A step is done when you etherwarp onto it, collect its secret, or walk/teleport onto it. Only the current step and
 * the next few count; reaching a later one also completes the ones you skipped. Previous/Next Step keys undo/skip.
 * Progress lasts for the run (per step, so revisited spots work) and resets on world change. Visual only.
 */
object RouteGuide : Module(
    name = "Route Guide",
    description = "Guides you through each room's Odin waypoints as a route: red start, then numbered titles."
) {

    override val areas = setOf(Island.Dungeon)
    private val highlightSection by SectionSetting("Highlight")
    private val showHighlight by BooleanSetting("Highlight Steps", true, desc = "Outlines the current step brightly and the next steps dimmed.")
    private val previewCount by NumberSetting("Preview Steps", 2, 0..5, 1, desc = "How many upcoming steps to preview.").withDependency { showHighlight || showPath }
    private val currentColor by ColorSetting("Current Color", Colors.MINECRAFT_AQUA, true, desc = "Color of the current step.").withDependency { showHighlight }
    private val previewColor by ColorSetting("Preview Color", Color(85, 255, 255, 0.35f), true, desc = "Color of upcoming steps.").withDependency { showHighlight }
    private val pathSection by SectionSetting("Path")
    private val showPath by BooleanSetting("Path Line", true, desc = "Draws a line from you through the current and upcoming steps.")
    private val pathColor by ColorSetting("Path Color", Color(85, 255, 255, 0.8f), true, desc = "Color of the path line.").withDependency { showPath }
    private val pathThickness by NumberSetting("Path Thickness", 2.0, 0.5..10.0, 0.5, desc = "Width of the path line.").withDependency { showPath }
    private val throughWalls by BooleanSetting("Through Walls", true, desc = "Renders highlights and the path through blocks.")
    private val arrowSection by SectionSetting("Arrow")
    private val showArrow by BooleanSetting("Off-screen Arrow", true, desc = "Arrow at the screen edge pointing to the current step when it's out of view.")
    private val arrowColor by ColorSetting("Arrow Color", Colors.MINECRAFT_AQUA, true, desc = "Color of the off-screen arrow.").withDependency { showArrow }
    private val stepsSection by SectionSetting("Steps")
    private val lookahead by NumberSetting("Skip Ahead", 2, 0..5, 1, desc = "Reaching one of the next N steps also completes the ones before it. 0 = strict order.")
    private val previousStep by KeybindSetting("Previous Step", InputConstants.UNKNOWN, "Undoes the last completion.").onPress { back() }
    private val nextStep by KeybindSetting("Next Step", InputConstants.UNKNOWN, "Marks the current step done and moves on to the next one.").onPress { skip() }

    private val hudSection by SectionSetting("HUD")
    private val showHud by BooleanSetting("Step HUD", true, desc = "Shows the current step, e.g. 'Step 3/7 · Etherwarp · bat · 12m'. Move it with /feet edithud.")
    private val showStatus by BooleanSetting("Show Status", true, desc = "When there's no route, the HUD says why (boss room, room not detected, no waypoints...). Only shown in dungeons.").withDependency { showHud }

    // Not toggleable: Feet's toggleable HUDs start disabled. Visibility is controlled by "Step HUD" instead.
    private val hud by HUD("Route Step", "Current route step. Move it with /feet edithud.", toggleable = false) { example ->
        val text = when {
            example -> "§bStep 3/7 §8· §fEtherwarp §8· §ebat §8· §712m"
            !showHud || !enabled || !DungeonState.inDungeons -> return@HUD 0 to 0
            else -> hudText() ?: return@HUD 0 to 0
        }
        textDim(text, 0, 0)
    }

    enum class StepType(val label: String) { ETHERWARP("Etherwarp"), SECRET("Secret"), TELEPORT("Teleport"), WALK("Waypoint") }

    /** [id] is unique per visit (a revisited spot has one step per visit), stable while the room's waypoints don't change. */
    class Step(val index: Int, val pos: BlockPos, val type: StepType, val hint: String?, val id: String) {
        val number get() = index + 1
        val box = AABB(pos)
        /** Where you stand after landing on it / a nice point to aim lines at. */
        val top = Vec3(pos.x + 0.5, pos.y + 1.0, pos.z + 0.5)
        val center: Vec3 = Vec3.atCenterOf(pos)
    }

    /** A placed waypoint during route building. */
    private class Entry(val pos: BlockPos, val wp: OdinWaypointReader.Waypoint, val fileIndex: Int, val numbers: List<Int>, val hint: String?) {
        val center: Vec3 = Vec3.atCenterOf(pos)
    }

    /** Bumped whenever the route or progress changes (EtherwarpAim watches it). */
    var stateVersion = 0
        private set

    private var routeRoom: DungeonRoom? = null
    private var routeVersion = -1
    /** Room name -> chosen start (world pos of the red waypoint), kept for the run so re-entering doesn't reshuffle. */
    private val startByRoom = HashMap<String, BlockPos>()
    private var steps: List<Step> = emptyList()

    /** Completed step ids for this run, and the groups they were completed in (for Previous Step). */
    private val done = HashSet<String>()
    private val history = ArrayDeque<List<String>>()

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
    private const val WALK_RADIUS_SQ = 1.5 * 1.5
    private const val TELEPORT_RADIUS_SQ = 2.5 * 2.5
    private const val PATH_START_AHEAD = 0.5
    private const val ARROW_MARGIN = 24f
    private const val ARROW_SIZE = 7f

    /** First number group in a title: "3", "6 / 11", "1/5". */
    private val NUMBERS = Regex("""(\d+)((?:\s*/\s*\d+)*)""")
    private val FINAL_WORDS = Regex("""\b(exit|end|done|finish)\b""", RegexOption.IGNORE_CASE)
    private val CONDITIONAL = Regex("""^\s*if\b""", RegexOption.IGNORE_CASE)

    init {
        on<LevelEvent.Load> {
            done.clear()
            history.clear()
            startByRoom.clear()
            routeRoom = null
            steps = emptyList()
            stateVersion++
        }

        on<RoomEnterEvent> { refreshRoute() }
        on<TickEvent.End> {
            refreshRoute() // a few compares when nothing changed
            markWalked()
        }

        on<SecretPickupEvent.Interact> {
            window().firstOrNull { it.type != StepType.ETHERWARP && it.pos == blockPos }?.let(::complete)
        }
        on<SecretPickupEvent.Item> { completeNearest(Vec3.atCenterOf(entity.blockPosition()), ITEM_RADIUS_SQ) }
        on<SecretPickupEvent.Bat> { completeNearest(pos, BAT_RADIUS_SQ) }

        on<EtherwarpLandEvent> {
            // Earliest step in the window you landed on.
            window().firstOrNull { it.type != StepType.SECRET && it.top.distanceTo(position) <= LAND_RADIUS }?.let(::complete)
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

    /**
     * The current step's position if you'd etherwarp to it (for EtherwarpAim's "Route Step Only"): Etherwarp steps and
     * untyped/Normal ones (route packs leave their warp spots untyped). Secrets are clicked, teleports use AOTV.
     */
    fun currentEtherwarpPos(): BlockPos? = currentStep()?.takeIf { it.type == StepType.ETHERWARP || it.type == StepType.WALK }?.pos

    /** True while the current room has an unfinished route step (EtherwarpAim follows the route only then). */
    fun hasActiveStep(): Boolean = currentStep() != null

    // ---------------------------------------------------------------- route building

    private fun refreshRoute() {
        val room = WorldScan.currentRoom
        if (room === routeRoom && routeVersion == OdinWaypointReader.version) return
        routeRoom = room
        routeVersion = OdinWaypointReader.version
        steps = room?.let(::buildRoute).orEmpty()
        stateVersion++
    }

    private fun buildRoute(room: DungeonRoom): List<Step> {
        val raw = room.name?.let { OdinWaypointReader.waypoints[it] }.orEmpty()
        val entries = raw.asSequence()
            .withIndex()
            .filter { (_, wp) -> wp.alpha > 0 && !isLightBlue(wp.color) && wp.title?.let(CONDITIONAL::containsMatchIn) != true }
            .distinctBy { (_, wp) -> wp.pos to wp.title } // packs selected together often overlap
            .mapNotNull { (i, wp) ->
                val pos = room.getRealCoords(wp.pos) ?: return@mapNotNull null
                val title = wp.title.orEmpty()
                val match = NUMBERS.find(title)
                val numbers = match?.value?.split('/')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
                val hint = (if (match != null) title.removeRange(match.range) else title)
                    .trim { it.isWhitespace() || it in "|#+-:,." }.ifEmpty { null }
                Entry(pos, wp, i, numbers, hint)
            }
            .toList()
        if (entries.isEmpty()) return emptyList()

        // Start: an unnumbered red. The others (other entrances) are dropped.
        val startCandidates = entries.filter { it.numbers.isEmpty() && isRed(it.wp.color) }
        val start = pickStart(room.name, startCandidates)

        // "a/b" pairs that share b with another pair are a series ("1/5".."5/5"); the rest list visits ("6 / 11").
        val seriesDenominators = entries.filter { it.numbers.size == 2 && it.numbers[0] <= it.numbers[1] }
            .groupingBy { it.numbers[1] }.eachCount().filterValues { it >= 2 }.keys

        // (group, number): group 0 = main numbers, then each series by denominator.
        val keyed = ArrayList<Pair<Pair<Int, Int>, Entry>>()
        for (e in entries) {
            when {
                e.numbers.isEmpty() -> {}
                e.numbers.size == 2 && e.numbers[1] in seriesDenominators -> keyed += (e.numbers[1] to e.numbers[0]) to e
                else -> e.numbers.distinct().forEach { keyed += (0 to it) to e }
            }
        }
        keyed.sortWith(compareBy<Pair<Pair<Int, Int>, Entry>>({ it.first.first }, { it.first.second }, { it.second.fileIndex }))

        val route = ArrayList<Entry>()
        start?.let(route::add)
        keyed.mapTo(route) { it.second }

        val loose = entries.filter { it.numbers.isEmpty() && it !in startCandidates }
        val (finals, extras) = loose.partition { it.hint?.let(FINAL_WORDS::containsMatchIn) == true }
        if (route.isEmpty()) route += extras // nothing to anchor on: file order
        else for (e in extras) insertCheapest(route, e, minIndex = if (start != null) 1 else 0)
        route += finals

        val visits = HashMap<BlockPos, Int>()
        return route.mapIndexed { i, e ->
            val type = when {
                e.wp.type == "ETHERWARP" -> StepType.ETHERWARP
                e.wp.type == "SECRET" -> StepType.SECRET
                isYellow(e.wp.color) -> StepType.TELEPORT
                else -> StepType.WALK
            }
            val visit = visits.merge(e.pos, 1, Int::plus)!!
            Step(i, e.pos, type, e.hint, "${e.pos.asLong()}#$visit")
        }
    }

    /** Inserts [e] where it adds the least path length (never before [minIndex]). */
    private fun insertCheapest(route: MutableList<Entry>, e: Entry, minIndex: Int) {
        var bestIndex = route.size
        var bestCost = route.last().center.distanceTo(e.center)
        for (i in maxOf(minIndex, 0) until route.size) {
            val next = route[i].center
            val cost = if (i == 0) e.center.distanceTo(next)
            else route[i - 1].center.let { prev -> prev.distanceTo(e.center) + e.center.distanceTo(next) - prev.distanceTo(next) }
            if (cost < bestCost) { bestCost = cost; bestIndex = i }
        }
        route.add(bestIndex, e)
    }

    /**
     * The red waypoint the route starts at: the one picked earlier this run for this room if it's still there,
     * otherwise the one closest to you. Null if the room has none.
     */
    private fun pickStart(roomName: String?, reds: List<Entry>): Entry? {
        if (reds.isEmpty()) return null
        roomName?.let { startByRoom[it] }?.let { locked -> reds.firstOrNull { it.pos == locked }?.let { return it } }
        val player = mc.player?.position()
        val start = if (player == null) reds.first() else reds.minBy { it.center.distanceToSqr(player) }
        if (roomName != null) startByRoom[roomName] = start.pos
        return start
    }

    /** Hue in degrees [0, 360), saturation and value in [0, 1]. */
    private fun hsv(rgb: Int): FloatArray {
        val r = (rgb shr 16 and 0xFF) / 255f
        val g = (rgb shr 8 and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val d = max - minOf(r, g, b)
        val h = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        return floatArrayOf((h + 360f) % 360f, if (max == 0f) 0f else d / max, max)
    }

    /** Any reddish color (Odin red #FF5555, dark red #AA0000, ...). */
    private fun isRed(rgb: Int?): Boolean = rgb != null && hsv(rgb).let { (h, s, v) -> (h <= 20f || h >= 340f) && s >= 0.35f && v >= 0.35f }

    /** Any light blue / cyan color (#55A7CE, Odin aqua #55FFFF, ...). Not dark blue. */
    private fun isLightBlue(rgb: Int?): Boolean = rgb != null && hsv(rgb).let { (h, s, v) -> h in 170f..215f && s >= 0.2f && v >= 0.5f }

    /** Yellow (#FFF255, Odin yellow #FFFF55, ...): "just tp" spots. */
    private fun isYellow(rgb: Int?): Boolean = rgb != null && hsv(rgb).let { (h, s, v) -> h in 45f..70f && s >= 0.35f && v >= 0.6f }

    // ---------------------------------------------------------------- progress

    /** The current step and the next [lookahead] unfinished ones, in route order. */
    private fun window(): List<Step> {
        currentStep() ?: return emptyList()
        return steps.asSequence().filter { it.id !in done }.take(1 + lookahead).toList()
    }

    /** Untyped steps complete when your feet or head get onto (or right next to) them. */
    private fun markWalked() {
        val player = mc.player ?: return
        val feet = player.position()
        val eyes = player.eyePosition
        val step = window().firstOrNull { step ->
            val radiusSq = when (step.type) {
                StepType.WALK -> WALK_RADIUS_SQ
                StepType.TELEPORT -> TELEPORT_RADIUS_SQ
                else -> return@firstOrNull false
            }
            step.top.distanceToSqr(feet) <= radiusSq || step.center.distanceToSqr(feet) <= radiusSq ||
                step.top.distanceToSqr(eyes) <= radiusSq || step.center.distanceToSqr(eyes) <= radiusSq
        }
        step?.let(::complete)
    }

    private fun completeNearest(at: Vec3, radiusSq: Double) {
        window().asSequence()
            .filter { it.type != StepType.ETHERWARP }
            .map { it to it.center.distanceToSqr(at) }
            .filter { it.second <= radiusSq }
            .minByOrNull { it.second }
            ?.first?.let(::complete)
    }

    /** Completes [step] and every unfinished step before it (you skipped them), as one undo group. */
    private fun complete(step: Step) {
        if (step.id in done) return
        val group = steps.subList(0, step.index + 1).filter { it.id !in done }.map { it.id }
        done += group
        history.addLast(group)
        stateVersion++
        if (steps.all { it.id in done }) modMessage("§aRoute complete for §f${routeRoom?.name ?: "room"} §8(§f${steps.size} §7steps§8)§a.")
    }

    private fun back() {
        if (!enabled) return
        val group = history.removeLastOrNull() ?: return modMessage("§eNo completed step to go back to.")
        done -= group.toSet()
        stateVersion++
        currentStep()?.let { modMessage("§bBack to step ${it.number}/${steps.size} (${it.type.label}).") }
    }

    /** Marks the current step done by hand (undo with Previous Step). */
    private fun skip() {
        if (!enabled) return
        val step = currentStep() ?: return modMessage("§eNo step to skip.")
        modMessage("§bSkipped step ${step.number}/${steps.size} (${step.type.label}).")
        complete(step)
    }

    private fun derive() {
        if (derivedVersion == stateVersion && derivedPreviewCount == previewCount) return
        derivedVersion = stateVersion
        derivedPreviewCount = previewCount
        val remaining = steps.filter { it.id !in done }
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
        val hint = step.hint?.let { " §8· §e$it" }.orEmpty()
        return "§bStep ${step.number}/${steps.size} §8· §f${step.type.label}$hint §8· §7${distance}m"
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
        return "${prefix}no route waypoints in §f$name §8(only prince/hidden/conditional)"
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
            // Start just in front of the eyes along the view direction, so the line comes out of the crosshair.
            val partialTick = mc.deltaTracker.getGameTimeDeltaPartialTick(false)
            pathPoints.add(player.getEyePosition(partialTick).add(player.getViewVector(partialTick).scale(PATH_START_AHEAD)))
            pathPoints.add(step.top)
            for (preview in previews) pathPoints.add(preview.top)
            drawLine(pathPoints, pathColor, depth, pathThickness.toFloat())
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
        val start = routeRoom?.name?.let(startByRoom::get)
        return listOf(
            "§78. Route: §f${steps.size} §7steps in §f${routeRoom?.name ?: "-"} §7(start: §f${if (start != null && steps.firstOrNull()?.pos == start) "red" else "first number/file"}§7), done §f${steps.count { it.id in done }}§7, current: §f${step?.let { "${it.number} ${it.type.label}${it.hint?.let { h -> " '$h'" }.orEmpty()} ${it.pos.toShortString()}" } ?: "-"} §7(${"%.1f".format(avgFrameNanos / 1000)}µs/frame)"
        )
    }
}

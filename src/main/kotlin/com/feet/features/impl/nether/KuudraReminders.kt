package com.feet.features.impl.nether

import com.feet.FeetMod
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.itemId
import com.feet.utils.modMessage
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import com.feet.utils.render.BoxStyle
import com.feet.utils.render.drawBeaconBeam
import com.feet.utils.render.drawStyledBox
import com.feet.utils.render.drawText
import com.feet.utils.render.drawTracer
import com.feet.utils.render.drawWireFrameBox
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.decoration.ArmorStand
import com.google.gson.JsonObject
import java.io.File
import java.io.FileWriter
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * Kuudra reminders. Visual only: never swaps armor, moves you or sends anything.
 * - Hollow Armor: when the 6th supply is placed ("<player> recovered one of Elle's supplies! (6/6)", IQ's
 *   SUPPLY_PLACE_PATTERN; the build phase starts ~6s later), reminds you to put on 4-piece Hollow armor, unless all
 *   4 armor slots already hold Hollow pieces. Fallback: the build-start line (Elle: "OMG! Great work collecting my
 *   supplies!"). Once per run.
 * - 2nd Supply Line: draws a tracer to IQ's safespot waypoint for your 2nd supply until you get close (Hide Distance),
 *   supplies end, or Max Duration passes. Your 2nd comes from (latest wins):
 *   1. a missing-pre party call ("No Equals!", "Missing Shop") + your pre spot, mapped like IQ's Crate Priority defaults.
 *      Latest call wins, except a call for your own pre ("No Equals!" at Equals), which locks;
 *   2. only if nobody called a missing pile: your own IQ Second Supply Alert party message ("[IQ] Shop x: …, y: 75, z: …").
 *      Others' IQ messages are ignored.
 *   Pre spots, the priority table and waypoint coordinates are from IQ (https://github.com/iqaddons/IQ, Apache-2.0:
 *   PreSpot.java, CratePriorityFeature.java, NoPreMessageParser.java, new_etherwarp_waypoints.json).
 * - Build Piles: before the build only, from the 6th supply placed until build start (6.2s later, IQ's build-start
 *   countdown), a waypoint on your starting pile at IQ's pile spot (PileConfigLoader). Pile per pre from the user's
 *   build map (each pre builds its nearest pile). No pre known → nothing. Drawn like IQ: box + beam + label, hidden
 *   behind walls.
 * - Record Build: from the 6th supply placed, logs your position, Elle lines and every named armor stand near the
 *   ballista (pile PROGRESS stands) to config/feet/kuudra-build-log.jsonl, to measure the real pile spots.
 */
object KuudraReminders : Module(
    name = "Kuudra Reminders",
    description = "Kuudra helpers: swap-to-Hollow reminder when supplies are done, and a line to the 2nd supply safespot IQ announces."
) {
    override val areas = setOf(Island.Kuudra)

    private val hollowReminder by BooleanSetting("Hollow Armor", true, desc = "Reminds you to swap to 4-piece Hollow armor when the 6th supply is placed (build starts a few seconds later). Skipped if you already wear all 4 pieces.")
    private val hollowTitleColor by ColorSetting("Hollow Title Color", Color(255, 170, 0), desc = "Color of the \"SWAP TO HOLLOW!\" text.").withDependency { hollowReminder }
    private val hollowShowBorder by BooleanSetting("Hollow Show Border", true, desc = "Draws the reminder panel's border.").withDependency { hollowReminder }
    private val hollowBorderColor by ColorSetting("Hollow Border Color", Color(255, 170, 0), desc = "Color of the reminder panel's border.").withDependency { hollowReminder && hollowShowBorder }
    private val hollowShowBackground by BooleanSetting("Hollow Show Background", true, desc = "Draws the reminder panel's background.").withDependency { hollowReminder }
    private val hollowBackgroundColor by ColorSetting("Hollow Background", Color(16, 16, 16, 0.8f), allowAlpha = true, desc = "Color and opacity of the reminder panel's background.").withDependency { hollowReminder && hollowShowBackground }
    private val alertSound by BooleanSetting("Alert Sound", true, desc = "Play a sound with each reminder.")
    private val secondSupplyLine by BooleanSetting("2nd Supply Line", true, desc = "Draws a line (through walls) to IQ's safespot for your 2nd supply, from a missing-pre party call (\"No Equals!\"; a call for your own pre beats later calls) or, if nobody called, your own IQ Second Supply message.")
    private val lineColor by ColorSetting("Line Color", Color(255, 85, 255), desc = "Color of the 2nd supply line and box.").withDependency { secondSupplyLine }
    private val arriveDist by NumberSetting("Hide Distance", 3.0, 1.0..10.0, 0.5, desc = "The line disappears once you are this close to the spot (horizontal).", unit = " blocks").withDependency { secondSupplyLine }
    private val lineDuration by NumberSetting("Max Duration", 60.0, 5.0..120.0, 5.0, desc = "The line disappears after this long, even if you never reach the spot.", unit = "s").withDependency { secondSupplyLine }
    private val secondSupplyDebug by BooleanSetting("Debug 2nd Supply", false, desc = "Prints your pre, the missing call and the destination in chat (only you see it) when the 2nd supply line is set.").withDependency { secondSupplyLine }
    private val buildPiles by BooleanSetting("Build Pile Waypoints", true, desc = "From the 6th supply placed until the build starts (6.2s), a waypoint (hidden behind walls) on your starting pile from your pre. No pre known: nothing.")
    private val startPileColor by ColorSetting("Start Pile Color", Color(85, 255, 85), desc = "Color of your starting pile.").withDependency { buildPiles }
    private val recordBuild by BooleanSetting("Record Build", true, desc = "From the 6th supply placed, logs your position, Elle lines and the pile armor stands near the ballista to config/feet/kuudra-build-log.jsonl.")

    private const val BUILD_START = "Great work collecting my supplies"
    /** IQ: build starts 6200 ms after the 6th supply is placed. */
    private const val PRE_BUILD_MS = 6200L
    /** IQ's build pile spots (PileConfigLoader), a hexagon around the ballista at (-102.5, -106.5). */
    private enum class BuildSpot(val label: String, val x: Double, val z: Double) {
        SHOP("Shop", -98.5, -113.5), TRIANGLE("Triangle", -94.5, -106.5), EQUALS("Equals", -106.5, -99.5),
        SLASH("Slash", -98.5, -99.5), X_CANNON("X Cannon", -110.5, -106.5), X("X", -106.5, -113.5),
    }
    /** IQ pile spot height. */
    private const val PILE_Y = 78.4
    /** 6th supply placed (IQ SUPPLY_PLACE_PATTERN, count fixed to 6). */
    private val SUPPLIES_DONE = Regex("""recovered.*?\(6/6\)""")
    private const val UNPLACED = -10000
    private val ARMOR = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)

    private const val SUPPLY_START = "Head over to the main platform"

    /** IQ safespot waypoints (top-center of the target block) per 2nd-supply destination. */
    private val SAFESPOTS = mapOf(
        "SHOP" to ("Shop Safe" to Vec3(-87.5, 78.0, -127.5)),
        "X CANNON" to ("X Cannon" to Vec3(-129.5, 78.0, -114.5)),
        "SQUARE" to ("Square" to Vec3(-139.5, 78.0, -90.5)),
    )
    private val PARTY_MSG = Regex("""^Party > (?:\[[^\]]+] )?(\w+): (.*)$""")
    private val IQ_SECOND_SUPPLY = Regex("""^\[IQ] (Shop|X Cannon|Square) x: """)

    /** Pre spots: center + detection radius (IQ PreSpot). */
    private enum class Pre(val center: Vec3, val radius: Double) {
        TRIANGLE(Vec3(-67.5, 77.0, -122.5), 15.0),
        X(Vec3(-142.5, 77.0, -151.0), 30.0),
        EQUALS(Vec3(-65.5, 76.0, -87.5), 15.0),
        SLASH(Vec3(-113.5, 77.0, -68.5), 15.0),
    }

    /** Supply piles a party member can call missing. */
    private enum class Pile { X, X_CANNON, SQUARE, SLASH, EQUALS, TRIANGLE, SHOP }

    /** "no|missing <alias>" on the lowercased message with non-alphanumerics as spaces; longer aliases first (IQ NoPreMessageParser). */
    private val NO_PRE_RULES = listOf(
        "x cannon" to Pile.X_CANNON, "xcannon" to Pile.X_CANNON, "triangle" to Pile.TRIANGLE, "equals" to Pile.EQUALS,
        "square" to Pile.SQUARE, "slash" to Pile.SLASH, "shop" to Pile.SHOP, "tri" to Pile.TRIANGLE, "eq" to Pile.EQUALS,
        "xc" to Pile.X_CANNON, "x" to Pile.X,
    ).map { (alias, pile) -> Regex("""\b(?:no|missing)\s+${Regex.escape(alias)}\b""") to pile }

    /** The pile a pre spot supplies (its own "No <pre>!" call). */
    private fun ownPile(p: Pre) = when (p) { Pre.TRIANGLE -> Pile.TRIANGLE; Pre.X -> Pile.X; Pre.EQUALS -> Pile.EQUALS; Pre.SLASH -> Pile.SLASH }

    private fun parseMissing(text: String): Pile? {
        val normalized = text.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
        return NO_PRE_RULES.firstOrNull { it.first.containsMatchIn(normalized) }?.second
    }

    /** IQ Crate Priority default table: your pre + the missing pile → where your 2nd goes. */
    private fun destination(pre: Pre, missing: Pile): String = when (pre) {
        Pre.X -> when (missing) { Pile.X -> "SHOP"; Pile.X_CANNON -> "SQUARE"; else -> "X CANNON" }
        Pre.SLASH -> when (missing) { Pile.SLASH -> "SHOP"; Pile.SQUARE -> "X CANNON"; else -> "SQUARE" }
        Pre.EQUALS -> when (missing) { Pile.EQUALS, Pile.SQUARE, Pile.X_CANNON -> "SHOP"; else -> "SQUARE" }
        Pre.TRIANGLE -> when (missing) {
            Pile.TRIANGLE, Pile.SQUARE, Pile.X_CANNON -> "SHOP"
            Pile.X, Pile.SHOP -> "X CANNON"
            else -> "SQUARE"
        }
    }

    private val alert = ScreenAlert()

    /** Movable callout. Starts centered, a bit above the crosshair. */
    private val alertHud by HUD(
        "Kuudra Reminder Alerts", "Big reminder callouts during Kuudra.",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) alert.renderPanelPreview(this, "SWAP TO HOLLOW!", "", hollowColors())
        else if (!alert.render(this)) return@HUD 0 to 0
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    private fun centerAlertHud() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = (mc.window.guiScaledHeight * 0.22f).toInt()
    }

    private var remindedThisRun = false
    private var target: Pair<String, Vec3>? = null
    private var targetSince = 0L
    private var inSupplies = false
    private var pre: Pre? = null
    private var missing: Pile? = null
    /** Every pile called missing this supplies phase. */
    private val calledPiles = mutableSetOf<Pile>()
    private var dispatched: Pile? = null

    /** Your pre, captured at the 6th supply. */
    private var buildPre: Pre? = null
    /** Pre-build window end (ms), 0 = no window. */
    private var preBuildUntil = 0L

    // User's build map (12-05): each pre builds its nearest pile (map left = east, top = south). IQ pile names differ.
    private fun startPile(p: Pre) = when (p) {
        Pre.EQUALS -> BuildSpot.SLASH; Pre.TRIANGLE -> BuildSpot.SHOP; Pre.SLASH -> BuildSpot.EQUALS; Pre.X -> BuildSpot.X
    }

    private val buildLog = File(FeetMod.configFile, "kuudra-build-log.jsonl")
    /** Build log window end (ms), 0 = off. */
    private var buildLogUntil = 0L
    /** Last logged "name|x|y|z" per armor stand id. */
    private val loggedStands = mutableMapOf<Int, String>()
    /** Ballista center (IQ). Stands within this horizontal range are logged. */
    private val BALLISTA = Vec3(-102.5, 78.0, -106.5)
    private const val STAND_RANGE = 20.0
    private const val BUILD_LOG_MS = 180_000L

    private fun startBuildLog(trigger: String) {
        if (!recordBuild || buildLogUntil != 0L) return
        buildLogUntil = System.currentTimeMillis() + BUILD_LOG_MS
        loggedStands.clear()
        val pos = mc.player?.position()
        logBuild("start") {
            addProperty("trigger", trigger); addProperty("pre", (buildPre ?: pre)?.name)
            addProperty("pile", (buildPre ?: pre)?.let { startPile(it).label })
            if (pos != null) { addProperty("x", r(pos.x)); addProperty("y", r(pos.y)); addProperty("z", r(pos.z)) }
        }
    }

    private fun logStands() {
        val level = mc.level ?: return
        val seen = mutableSetOf<Int>()
        for (e in level.entitiesForRendering()) {
            if (e !is ArmorStand) continue
            val name = e.customName?.string ?: continue
            if (Math.hypot(e.x - BALLISTA.x, e.z - BALLISTA.z) > STAND_RANGE) continue
            seen += e.id
            val key = "$name|${r1(e.x)}|${r1(e.y)}|${r1(e.z)}"
            if (loggedStands.put(e.id, key) == key) continue
            val nearest = BuildSpot.entries.minBy { Math.hypot(e.x - it.x, e.z - it.z) }
            logBuild("stand") {
                addProperty("id", e.id); addProperty("name", name)
                addProperty("x", r(e.x)); addProperty("y", r(e.y)); addProperty("z", r(e.z))
                addProperty("iqPile", nearest.label); addProperty("iqDist", r(Math.hypot(e.x - nearest.x, e.z - nearest.z)))
            }
        }
        val gone = loggedStands.keys - seen
        for (id in gone) { loggedStands.remove(id); logBuild("stand_gone") { addProperty("id", id) } }
    }

    private inline fun logBuild(type: String, build: JsonObject.() -> Unit) {
        val obj = JsonObject().apply { addProperty("type", type); addProperty("t", System.currentTimeMillis()); build() }
        runCatching { FileWriter(buildLog, Charsets.UTF_8, true).use { it.write(obj.toString() + "\n") } }
    }

    private fun r(d: Double) = Math.round(d * 1000) / 1000.0
    private fun r1(d: Double) = Math.round(d * 10) / 10.0

    private fun resetSupplies() {
        inSupplies = false; pre = null; missing = null; dispatched = null; target = null; calledPiles.clear()
    }

    private fun setTarget(dest: String) {
        if (!secondSupplyLine) return
        target = SAFESPOTS[dest] ?: return
        targetSince = System.currentTimeMillis()
    }

    init {
        on<LevelEvent.Load> {
            remindedThisRun = false; resetSupplies()
            buildPre = null; preBuildUntil = 0L
            buildLogUntil = 0L; loggedStands.clear()
        }

        on<MessageEvent.Chat> {
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) return@on
            PARTY_MSG.find(message)?.let { m ->
                if (!inSupplies) return@on
                val (sender, body) = m.destructured
                val iq = IQ_SECOND_SUPPLY.find(body)
                if (iq != null) {
                    if (calledPiles.isEmpty() && sender.equals(mc.player?.name?.string, ignoreCase = true)) {
                        val dest = iq.groupValues[1].uppercase()
                        setTarget(dest)
                        if (secondSupplyDebug) modMessage("§d2nd supply: §fyour IQ message §7→ §d$dest")
                    }
                } else parseMissing(body)?.let { missing = it; calledPiles += it }
                return@on
            }
            if (SUPPLIES_DONE.containsMatchIn(message)) {
                buildPre = pre; preBuildUntil = System.currentTimeMillis() + PRE_BUILD_MS
                startBuildLog("6/6")
                remindHollow(); return@on
            }
            if (!message.startsWith("[NPC] Elle")) return@on
            if (message.contains(BUILD_START)) startBuildLog("elle")
            if (System.currentTimeMillis() < buildLogUntil) logBuild("elle") { addProperty("msg", message) }
            if (message.contains(SUPPLY_START)) { resetSupplies(); inSupplies = true; return@on }
            if (!message.contains(BUILD_START)) return@on
            resetSupplies() // supplies are done
            remindHollow() // fallback if the 6/6 line was missed
        }

        on<TickEvent.End> {
            val player = mc.player ?: return@on
            if (System.currentTimeMillis() < buildLogUntil) logStands()
            if (inSupplies) {
                // first pre spot you stand in locks (like IQ)
                if (pre == null) pre = Pre.entries.firstOrNull { player.position().distanceToSqr(it.center) < it.radius * it.radius }
                val p = pre
                // a call for your own pre locks; otherwise the latest call wins
                val miss = if (p != null && ownPile(p) in calledPiles) ownPile(p) else missing
                if (p != null && miss != null && miss != dispatched) {
                    dispatched = miss
                    val dest = destination(p, miss)
                    setTarget(dest)
                    if (secondSupplyDebug) modMessage("§d2nd supply: §fpre $p, missing $miss §7→ §d$dest")
                }
            }
            val t = target ?: return@on
            val arrived = Math.hypot(player.x - t.second.x, player.z - t.second.z) <= arriveDist
            if (arrived || System.currentTimeMillis() - targetSince > lineDuration * 1000) target = null
        }

        on<RenderExtractEvent> {
            if (!buildPiles || System.currentTimeMillis() >= preBuildUntil) return@on
            val spot = startPile(buildPre ?: return@on)
            val pos = BlockPos.containing(spot.x, PILE_Y, spot.z)
            drawStyledBox(AABB(pos), startPileColor, BoxStyle.FILLED_OUTLINE, depth = true)
            drawBeaconBeam(pos, startPileColor)
            drawText("§lBuild Here", Vec3(spot.x, PILE_Y + 2.0, spot.z), 2f, true)
        }

        on<RenderExtractEvent> {
            if (!secondSupplyLine) return@on
            val (name, pos) = target ?: return@on
            drawTracer(pos, lineColor, depth = false)
            drawWireFrameBox(AABB(pos.x - 0.5, pos.y - 1.0, pos.z - 0.5, pos.x + 0.5, pos.y, pos.z + 0.5), lineColor, depth = false)
            drawText("§d$name", pos.add(0.0, 1.0, 0.0), 1f, false)
        }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }

    private fun hollowColors() = ScreenAlert.PanelColors(
        hollowTitleColor.rgba,
        if (hollowShowBorder) hollowBorderColor.rgba else 0,
        if (hollowShowBackground) hollowBackgroundColor.rgba else 0,
    )

    private fun remindHollow() {
        if (!hollowReminder || remindedThisRun) return
        remindedThisRun = true
        if (missingHollowPieces() == 0) return
        alert.showPanel("SWAP TO HOLLOW!", "", ::hollowColors, 3000)
        if (alertSound) playSoundAtPlayer(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.2f)
    }

    /** Number of armor slots not holding a Hollow piece (SkyBlock ids contain "HOLLOW_", e.g. HOLLOW_HELMET, INFERNAL_HOLLOW_HELMET). */
    private fun missingHollowPieces(): Int {
        val player = mc.player ?: return 4
        return ARMOR.count { !player.getItemBySlot(it).itemId.contains("HOLLOW_") }
    }
}

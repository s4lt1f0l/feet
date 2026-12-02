package com.feet.features.impl.nether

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
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import com.feet.utils.render.drawText
import com.feet.utils.render.drawTracer
import com.feet.utils.render.drawWireFrameBox
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.EquipmentSlot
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
 *   1. a missing-pre party call ("No Equals!", "Missing Shop") + your pre spot, mapped like IQ's Crate Priority defaults;
 *   2. your own IQ Second Supply Alert party message ("[IQ] Shop x: …, y: 75, z: …"). Others' IQ messages are ignored.
 *   Pre spots, the priority table and waypoint coordinates are from IQ (https://github.com/iqaddons/IQ, Apache-2.0:
 *   PreSpot.java, CratePriorityFeature.java, NoPreMessageParser.java, new_etherwarp_waypoints.json).
 */
object KuudraReminders : Module(
    name = "Kuudra Reminders",
    description = "Kuudra helpers: swap-to-Hollow reminder when supplies are done, and a line to the 2nd supply safespot IQ announces."
) {
    override val areas = setOf(Island.Kuudra)

    private val hollowReminder by BooleanSetting("Hollow Armor", true, desc = "Reminds you to swap to 4-piece Hollow armor when the 6th supply is placed (build starts a few seconds later). Skipped if you already wear all 4 pieces.")
    private val hollowTitleColor by ColorSetting("Hollow Title Color", Color(255, 170, 0), desc = "Color of the \"SWAP TO HOLLOW!\" text.").withDependency { hollowReminder }
    private val hollowBorderColor by ColorSetting("Hollow Border Color", Color(255, 170, 0), desc = "Color of the reminder panel's border.").withDependency { hollowReminder }
    private val hollowBackgroundColor by ColorSetting("Hollow Background", Color(16, 16, 16, 0.8f), allowAlpha = true, desc = "Color and opacity of the reminder panel's background.").withDependency { hollowReminder }
    private val alertSound by BooleanSetting("Alert Sound", true, desc = "Play a sound with each reminder.")
    private val secondSupplyLine by BooleanSetting("2nd Supply Line", true, desc = "Draws a line (through walls) to IQ's safespot for your 2nd supply, from a missing-pre party call (\"No Equals!\") or your own IQ Second Supply message.")
    private val lineColor by ColorSetting("Line Color", Color(255, 85, 255), desc = "Color of the 2nd supply line and box.").withDependency { secondSupplyLine }
    private val arriveDist by NumberSetting("Hide Distance", 3.0, 1.0..10.0, 0.5, desc = "The line disappears once you are this close to the spot (horizontal).", unit = " blocks").withDependency { secondSupplyLine }
    private val lineDuration by NumberSetting("Max Duration", 60.0, 5.0..120.0, 5.0, desc = "The line disappears after this long, even if you never reach the spot.", unit = "s").withDependency { secondSupplyLine }

    private const val BUILD_START = "Great work collecting my supplies"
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
    private var dispatched: Pile? = null

    private fun resetSupplies() {
        inSupplies = false; pre = null; missing = null; dispatched = null; target = null
    }

    private fun setTarget(dest: String) {
        if (!secondSupplyLine) return
        target = SAFESPOTS[dest] ?: return
        targetSince = System.currentTimeMillis()
    }

    init {
        on<LevelEvent.Load> { remindedThisRun = false; resetSupplies() }

        on<MessageEvent.Chat> {
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) return@on
            PARTY_MSG.find(message)?.let { m ->
                if (!inSupplies) return@on
                val (sender, body) = m.destructured
                val iq = IQ_SECOND_SUPPLY.find(body)
                if (iq != null) {
                    if (sender.equals(mc.player?.name?.string, ignoreCase = true)) setTarget(iq.groupValues[1].uppercase())
                } else parseMissing(body)?.let { missing = it }
                return@on
            }
            if (SUPPLIES_DONE.containsMatchIn(message)) { remindHollow(); return@on }
            if (!message.startsWith("[NPC] Elle")) return@on
            if (message.contains(SUPPLY_START)) { resetSupplies(); inSupplies = true; return@on }
            if (!message.contains(BUILD_START)) return@on
            resetSupplies() // supplies are done
            remindHollow() // fallback if the 6/6 line was missed
        }

        on<TickEvent.End> {
            val player = mc.player ?: return@on
            if (inSupplies) {
                // first pre spot you stand in locks (like IQ)
                if (pre == null) pre = Pre.entries.firstOrNull { player.position().distanceToSqr(it.center) < it.radius * it.radius }
                val p = pre; val miss = missing
                if (p != null && miss != null && miss != dispatched) { dispatched = miss; setTarget(destination(p, miss)) }
            }
            val t = target ?: return@on
            val arrived = Math.hypot(player.x - t.second.x, player.z - t.second.z) <= arriveDist
            if (arrived || System.currentTimeMillis() - targetSince > lineDuration * 1000) target = null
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
        hollowTitleColor.rgba, hollowBorderColor.rgba, hollowBackgroundColor.rgba,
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

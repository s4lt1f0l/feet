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
 * - Hollow Armor: when the build phase starts (Elle: "OMG! Great work collecting my supplies!"), reminds you to
 *   put on 4-piece Hollow armor, unless all 4 armor slots already hold Hollow pieces.
 * - 2nd Supply Line: when IQ's Second Supply Alert is posted in party chat ("[IQ] Shop x: …, y: 75, z: …"), draws a
 *   tracer to IQ's safespot waypoint for that supply until you get close (Hide Distance), supplies end, or Max Duration passes.
 *   Waypoint coordinates are from IQ (https://github.com/iqaddons/IQ, Apache-2.0, new_etherwarp_waypoints.json).
 */
object KuudraReminders : Module(
    name = "Kuudra Reminders",
    description = "Kuudra helpers: swap-to-Hollow reminder at build start, and a line to the 2nd supply safespot IQ announces."
) {
    override val areas = setOf(Island.Kuudra)

    private val hollowReminder by BooleanSetting("Hollow Armor", true, desc = "Reminds you to swap to 4-piece Hollow armor when the build phase starts. Skipped if you already wear all 4 pieces.")
    private val alertSound by BooleanSetting("Alert Sound", true, desc = "Play a sound with each reminder.")
    private val secondSupplyLine by BooleanSetting("2nd Supply Line", true, desc = "When IQ's Second Supply Alert is posted in party chat, draws a line (through walls) to IQ's safespot waypoint for that supply.")
    private val lineColor by ColorSetting("Line Color", Color(255, 85, 255), desc = "Color of the 2nd supply line and box.").withDependency { secondSupplyLine }
    private val arriveDist by NumberSetting("Hide Distance", 3.0, 1.0..10.0, 0.5, desc = "The line disappears once you are this close to the spot (horizontal).", unit = " blocks").withDependency { secondSupplyLine }
    private val lineDuration by NumberSetting("Max Duration", 60.0, 5.0..120.0, 5.0, desc = "The line disappears after this long, even if you never reach the spot.", unit = "s").withDependency { secondSupplyLine }

    private const val BUILD_START = "Great work collecting my supplies"
    private const val HOLLOW_COLOR = 0xFFAA00
    private const val UNPLACED = -10000
    private val ARMOR = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)

    /** IQ safespot waypoints (top-center of the target block) for each name IQ's Second Supply Alert can announce. */
    private val SAFESPOTS = mapOf(
        "Shop" to ("Shop Safe" to Vec3(-87.5, 78.0, -127.5)),
        "X Cannon" to ("X Cannon" to Vec3(-129.5, 78.0, -114.5)),
        "Square" to ("Square" to Vec3(-139.5, 78.0, -90.5)),
    )
    private val IQ_SECOND_SUPPLY = Regex("""^Party > .+?: \[IQ] (Shop|X Cannon|Square) x: """)

    private val alert = ScreenAlert()

    /** Movable callout. Starts centered, a bit above the crosshair. */
    private val alertHud by HUD(
        "Kuudra Reminder Alerts", "Big reminder callouts during Kuudra.",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) alert.renderCalloutPreview(this, "SWAP TO HOLLOW!", "Build phase started", HOLLOW_COLOR)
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

    init {
        on<LevelEvent.Load> { remindedThisRun = false; target = null }

        on<MessageEvent.Chat> {
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) return@on
            IQ_SECOND_SUPPLY.find(message)?.let {
                if (secondSupplyLine) { target = SAFESPOTS[it.groupValues[1]]; targetSince = System.currentTimeMillis() }
                return@on
            }
            if (!message.startsWith("[NPC] Elle") || !message.contains(BUILD_START)) return@on
            target = null // supplies are done
            if (!hollowReminder || remindedThisRun) return@on
            remindedThisRun = true
            val missing = missingHollowPieces()
            if (missing == 0) return@on
            alert.showCallout("SWAP TO HOLLOW!", "Build phase started · $missing/4 not Hollow", HOLLOW_COLOR, 3000)
            if (alertSound) playSoundAtPlayer(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.2f)
        }

        on<TickEvent.End> {
            val t = target ?: return@on
            val player = mc.player ?: return@on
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

    /** Number of armor slots not holding a Hollow piece (SkyBlock ids contain "HOLLOW_", e.g. HOLLOW_HELMET, INFERNAL_HOLLOW_HELMET). */
    private fun missingHollowPieces(): Int {
        val player = mc.player ?: return 4
        return ARMOR.count { !player.getItemBySlot(it).itemId.contains("HOLLOW_") }
    }
}

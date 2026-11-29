package com.feet.features.impl.nether

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.events.core.onSend
import com.feet.features.Module
import com.feet.utils.ServerUtils
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import net.minecraft.sounds.SoundEvents
import com.feet.utils.itemId
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ServerboundPunchPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.cubemob.MagmaCube
import net.minecraft.world.phys.Vec3
import java.io.File
import java.io.FileWriter
import java.util.Locale

/**
 * Own-hit indicators for Kuudra. Hypixel sends no debuff info for Kuudra (no effects, no nametag glyph,
 * no damage packets), so both are inferred client-side and timed locally:
 *
 * - Ice Spray (5s freeze): your Ice Spray Wand click counts as a cast unless a failure chat line follows
 *   (cooldown / blocks in the way / mystical force). Hit = Kuudra's hitbox intersects the spray cone:
 *   30° half-angle from your feet, 7.5 blocks long (Ice Spray log: hits ≤30.12°, misses ≥30.34°; stationary
 *   hits ≤7.28, misses ≥7.62 blocks).
 * - Twilight Arrow Poison (20s): an arrow spawned right after your bow shot, next to you, that vanishes
 *   within 3 blocks of Kuudra's hitbox = hit (hits log: 297 arrows ≤2.61, then a gap, misses ≥4.46).
 *   Only counts if Twilight Arrow Poison was in your inventory when you fired.
 * Durations and detection are fixed from those logs; timers start half your ping after the click.
 */
object KuudraHitIndicator : Module(
    name = "Kuudra Hit Indicator",
    description = "HUD timers for your own Ice Spray freeze (5s) and Twilight Arrow Poison (20s) hits on Kuudra."
) {

    override val areas = setOf(Island.Kuudra)
    private val hitAlert by BooleanSetting("Hit Alert", true, desc = "Big \"FROZEN!\" / \"POISONED!\" title when your Ice Spray or Twilight arrow lands, and \"SPRAY FAILED\" if a cast didn't go off.")
    private val endingWarning by BooleanSetting("Ending Warning", true, desc = "Big title when the freeze has 1s left or the poison 3s left, so you can recast.")
    private val alertSound by BooleanSetting("Alert Sound", true, desc = "Play a sound with each title.")
    private val onlyInKuudra by BooleanSetting("Only In Kuudra", true, desc = "Hide the HUD outside Kuudra.")
    private val record by BooleanSetting("Record", true, desc = "Logs casts/shots and hit decisions to config/feet/kuudra-hits-log.jsonl for tuning.")

    private val hud by HUD("Kuudra Hits", "Ice Spray freeze and Twilight timers on Kuudra.") { example ->
        if (example) {
            val (w1, h1) = textDim("§bFreeze §f3.2s §a✔", 0, 0)
            val (w2, _) = textDim("§5Twilight §f14.1s", 0, h1 + 1)
            return@HUD maxOf(w1, w2) to (h1 * 2 + 1)
        }
        if (onlyInKuudra && !LocationUtils.isCurrentArea(Island.Kuudra)) return@HUD 0 to 0
        val now = System.currentTimeMillis()
        val l1 = line("§bFreeze", freezeEnd, now) + flash(sprayFlash, now)
        val l2 = line("§5Twilight", twilightEnd, now) + flash(arrowFlash, now)
        val (w1, h1) = textDim(l1, 0, 0)
        val (w2, _) = textDim(l2, 0, h1 + 1)
        maxOf(w1, w2) to (h1 * 2 + 1)
    }

    // ---- Alerts ----
    private val alert = ScreenAlert()

    /** Movable title for hit / ending alerts. Starts centered, a bit above the crosshair. */
    private val alertHud by HUD(
        "Kuudra Hit Alerts", "Big titles for your Ice Spray / Twilight hits and when they are about to run out.",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) alert.renderCalloutPreview(this, "FROZEN!", "Ice Spray · 5s", FREEZE_COLOR)
        else if (!alert.render(this)) return@HUD 0 to 0
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    private fun centerAlertHud() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = (mc.window.guiScaledHeight * 0.22f).toInt()
    }

    private const val UNPLACED = -10000
    private const val FREEZE_COLOR = 0x55FFFF
    private const val POISON_COLOR = 0xAA00FF
    private const val WARN_COLOR = 0xFFAA00
    private const val FAIL_COLOR = 0xFF5555
    private const val FREEZE_WARN_MS = 1_000L
    private const val TWILIGHT_WARN_MS = 3_000L

    /** End time the ending warning already fired for (so each timer warns once). */
    private var warnedFreezeEnd = 0L
    private var warnedTwilightEnd = 0L

    private fun callout(title: String, subtitle: String, color: Int, sound: net.minecraft.sounds.SoundEvent, pitch: Float = 1f) {
        alert.showCallout(title, subtitle, color)
        if (alertSound) playSoundAtPlayer(sound, 1f, pitch)
    }

    private fun checkEndingWarnings() {
        if (!endingWarning) return
        val now = System.currentTimeMillis()
        val freezeLeft = freezeEnd - now
        if (freezeLeft in 1..FREEZE_WARN_MS && warnedFreezeEnd != freezeEnd) {
            warnedFreezeEnd = freezeEnd
            callout("FREEZE ENDING", "1s left · recast Ice Spray", WARN_COLOR, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f)
        }
        val poisonLeft = twilightEnd - now
        if (poisonLeft in 1..TWILIGHT_WARN_MS && warnedTwilightEnd != twilightEnd) {
            warnedTwilightEnd = twilightEnd
            callout("POISON ENDING", "3s left · shoot Twilight again", WARN_COLOR, SoundEvents.NOTE_BLOCK_PLING.value(), 1.2f)
        }
    }

    private const val FREEZE_MS = 5_000L
    private const val TWILIGHT_MS = 20_000L
    private const val SPRAY_RANGE = 7.5
    private const val SPRAY_ANGLE = 30f
    private const val ARROW_MARGIN = 3.0

    private const val POISON_ID = "TWILIGHT_ARROW_POISON"
    private const val SPRAY_ID = "ICE_SPRAY_WAND"
    private val sprayFailRegex = Regex("mystical force|blocks in the way|on cooldown|enough mana", RegexOption.IGNORE_CASE)

    private val logFile = File(FeetMod.configFile, "kuudra-hits-log.jsonl")

    private var kuudra: MagmaCube? = null
    private var clientTick = 0L

    @Volatile private var freezeEnd = 0L
    @Volatile private var twilightEnd = 0L
    /** short-lived "✔ / ✘ / no poison" note after a cast or arrow result: text to expiry ms. */
    private var sprayFlash: Pair<String, Long>? = null
    private var arrowFlash: Pair<String, Long>? = null

    // ---- Ice Spray ----
    private class Cast(val ms: Long, val tick: Long, val hit: Boolean, val prevFreezeEnd: Long)
    private var lastCast: Cast? = null

    // ---- Twilight ----
    private class Shot(val tick: Long, val ms: Long, val poison: Boolean, var arrows: Int = 0)
    private var lastShot: Shot? = null
    private class Tracked(val shot: Shot, var pos: Vec3)
    private val arrows = HashMap<Int, Tracked>()

    init {
        on<LevelEvent.Load> {
            kuudra = null; arrows.clear(); lastShot = null; lastCast = null
            freezeEnd = 0; twilightEnd = 0; sprayFlash = null; arrowFlash = null
        }

        on<TickEvent.End> {
            clientTick++
            checkEndingWarnings()
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) { kuudra = null; return@on }
            val level = mc.level ?: return@on
            if (kuudra?.isRemoved != false) kuudra = level.entitiesForRendering().firstOrNull {
                it is MagmaCube && it.size == 30 && it.getAttributeBaseValue(Attributes.MAX_HEALTH) == 100000.0
            } as MagmaCube?
            val it = arrows.entries.iterator()
            while (it.hasNext()) {
                val (id, t) = it.next()
                val e = level.getEntity(id)
                if (e != null) t.pos = e.position()
                if (clientTick - t.shot.tick > 100) it.remove() // 5s: lost arrow
            }
        }

        onSend<ServerboundUseItemPacket> {
            val hand = hand
            mc.execute { onClick(hand) }
        }
        onSend<ServerboundPunchPacket> {
            mc.execute { onClick(null) } // shortbows also fire on left click
        }

        on<MessageEvent.Chat> {
            val c = lastCast ?: return@on
            if (clientTick - c.tick > 6 || !sprayFailRegex.containsMatchIn(message)) return@on
            // the click right before this failure didn't cast: undo it
            freezeEnd = c.prevFreezeEnd
            sprayFlash = "§7 (failed)" to System.currentTimeMillis() + 1000
            if (hitAlert && c.hit) callout("SPRAY FAILED", message.trim(), FAIL_COLOR, SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f)
            log("spray_failed") { addProperty("message", message) }
            lastCast = null
        }

        onReceive<ClientboundAddEntityPacket> {
            val id = getId()
            val type = BuiltInRegistries.ENTITY_TYPE.getKey(getType()).path
            if (!type.contains("arrow")) return@onReceive
            val pos = Vec3(getX(), getY(), getZ())
            mc.execute {
                val shot = lastShot ?: return@execute
                val player = mc.player ?: return@execute
                if (clientTick - shot.tick !in 0..4) return@execute
                if (pos.distanceToSqr(player.eyePosition) > 4.0 * 4.0) return@execute
                shot.arrows++
                arrows[id] = Tracked(shot, pos)
            }
        }

        onReceive<ClientboundRemoveEntitiesPacket> {
            val ids = entityIds().toIntArray()
            mc.execute {
                for (id in ids) {
                    val t = arrows.remove(id) ?: continue
                    val k = kuudra ?: continue
                    val dist = distToBox(k, t.pos)
                    val hit = dist <= ARROW_MARGIN
                    log("arrow_end") {
                        addProperty("poison", t.shot.poison); addProperty("hit", hit)
                        addProperty("distToKuudra", r(dist)); addProperty("flightTicks", clientTick - t.shot.tick)
                    }
                    if (!hit) continue
                    if (t.shot.poison) {
                        twilightEnd = t.shot.ms + comp() + TWILIGHT_MS
                        arrowFlash = "§a ✔" to System.currentTimeMillis() + 800
                        if (hitAlert) callout("POISONED!", "Twilight · 20s", POISON_COLOR, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f)
                    } else arrowFlash = "§c (no poison)" to System.currentTimeMillis() + 1500
                }
            }
        }
    }

    private fun onClick(hand: InteractionHand?) {
        if (!LocationUtils.isCurrentArea(Island.Kuudra)) return
        val player = mc.player ?: return
        val stack = if (hand == null) player.mainHandItem else player.getItemInHand(hand)
        val id = stack.itemId
        val now = System.currentTimeMillis()

        if (id == SPRAY_ID && hand != null) {
            // second click inside the cooldown = no cast (spam clicks come in pairs ~3 ticks apart)
            val prev = lastCast
            if (prev != null && now - prev.ms < 4500) return
            val k = kuudra
            val hit = k != null && sprayHits(k)
            val c = Cast(now, clientTick, hit, freezeEnd)
            lastCast = c
            if (hit) {
                freezeEnd = now + comp() + FREEZE_MS
                if (hitAlert) callout("FROZEN!", "Ice Spray · 5s", FREEZE_COLOR, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f)
            }
            sprayFlash = (if (hit) "§a ✔" else "§c ✘") to now + 1000
            log("spray_cast") {
                addProperty("hit", hit)
                addProperty("yaw", player.yRot); addProperty("pitch", player.xRot)
                add("eye", vec(player.eyePosition))
                k?.let { addProperty("distToKuudra", r(distToBox(it, player.eyePosition))); addProperty("angleToKuudraCenter", r(angleTo(player.eyePosition, player.lookAngle, it.boundingBox.center))) }
                add("feet", vec(player.position()))
            }
            return
        }

        if (id.contains("BOW")) {
            if (hand == null && lastShot?.let { clientTick - it.tick <= 1 } == true) return // use+punch same shot
            val poison = player.inventory.let { inv -> (0 until inv.containerSize).any { inv.getItem(it).itemId == POISON_ID } }
            lastShot = Shot(clientTick, now, poison)
            log("bow_shot") { addProperty("item", id); addProperty("poison", poison); addProperty("click", if (hand == null) "left" else "right") }
        }
    }

    /** Rays across the cone from the feet; any ray reaching Kuudra's hitbox within range = hit. */
    private fun sprayHits(k: MagmaCube): Boolean {
        val player = mc.player ?: return false
        val origin = player.position()
        val box = k.boundingBox
        if (box.contains(origin) || box.contains(player.eyePosition)) return true
        val steps = 4
        for (i in -steps..steps) for (j in -steps..steps) {
            val dir = Vec3.directionFromRotation(player.xRot + SPRAY_ANGLE * j / steps, player.yRot + SPRAY_ANGLE * i / steps)
            if (box.clip(origin, origin.add(dir.scale(SPRAY_RANGE))).isPresent) return true
        }
        return false
    }

    private fun comp(): Long = ServerUtils.averagePing / 2L

    private fun line(label: String, end: Long, now: Long): String {
        val left = end - now
        return if (left > 0) "$label §f${String.format(Locale.ROOT, "%.1f", left / 1000.0)}s" else "$label §7—"
    }

    private fun flash(f: Pair<String, Long>?, now: Long) = if (f != null && f.second > now) f.first else ""

    private fun distToBox(k: MagmaCube, p: Vec3): Double = Math.sqrt(k.boundingBox.distanceToSqr(p))

    private fun angleTo(eye: Vec3, look: Vec3, target: Vec3): Double {
        val d = target.subtract(eye).normalize()
        return Math.toDegrees(Math.acos(d.dot(look.normalize()).coerceIn(-1.0, 1.0)))
    }

    private inline fun log(type: String, build: JsonObject.() -> Unit) {
        if (!record) return
        val obj = JsonObject().apply {
            addProperty("type", type); addProperty("t", System.currentTimeMillis()); addProperty("tick", clientTick)
            addProperty("ping", ServerUtils.averagePing)
            build()
        }
        runCatching { FileWriter(logFile, Charsets.UTF_8, true).use { it.write(obj.toString() + "\n") } }
    }

    private fun vec(v: Vec3) = JsonArray().apply { add(r(v.x)); add(r(v.y)); add(r(v.z)) }
    private fun r(d: Double) = Math.round(d * 1000) / 1000.0
}

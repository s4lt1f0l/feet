package com.feet.features.impl.nether

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.events.core.onSend
import com.feet.features.Module
import com.feet.utils.itemId
import com.feet.utils.modMessage
import com.feet.utils.sendCommand
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.google.gson.JsonObject
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBossEventPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.network.protocol.game.ServerboundPunchPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import net.minecraft.world.BossEvent
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.cubemob.MagmaCube
import net.minecraft.world.phys.Vec3
import java.io.File
import java.io.FileWriter
import java.util.UUID

/**
 * Client-side chat line (only you see it, nothing is sent to the server) when your Last Breath arrow
 * hits Kuudra (misses are ignored). Hypixel sends no hit info, so a hit is guessed like Twilight in
 * [KuudraHitIndicator]: your arrow vanishing within 3 blocks of Kuudra's hitbox.
 *
 * "Record" logs everything around a Last Breath shot to config/feet/last-breath-log.jsonl to improve detection.
 */
object LastBreathAlert : Module(
    name = "Last Breath Alert",
    description = "Local chat message when your Last Breath arrow hits Kuudra (x1, x2, ...). Misses are ignored. Hit = guessed, only you see it."
) {
    private val resetAfter by NumberSetting("Reset After", 10, 1..60, 1, desc = "Hit counter goes back to 0 after this many seconds without a hit.", unit = "s")
    private val partyChat by BooleanSetting("Party Chat", false, desc = "Also sends each hit to party chat automatically. Auto-sending chat on events is against Hypixel rules: ban risk, your choice. Max 1 message per second.")
    private val record by BooleanSetting("Record", true, desc = "Logs packets, arrows, sounds, damage stands, boss bar and chat around your Last Breath shots in Kuudra to config/feet/last-breath-log.jsonl.")

    private const val ARROW_MARGIN = 3.0
    private const val LOST_TICKS = 100 // 5s: arrow never removed near us = miss

    private var clientTick = 0L
    private var kuudra: MagmaCube? = null
    private var lastShotTick = -100L
    private var hits = 0
    private var lastHitMs = 0L
    private var lastPartyMs = 0L

    private class Tracked(val tick: Long, var pos: Vec3, var vel: Vec3 = Vec3.ZERO)
    private val arrows = HashMap<Int, Tracked>()

    // ---- log state ----
    private val logFile = File(FeetMod.configFile, "last-breath-log.jsonl")
    /** Log window end tick: open from a shot until 20 ticks after its arrow is gone. */
    private var logUntil = -1L
    /** Tick of the last Last Breath use/release/punch packet (any of them), for logging arrow candidates. */
    private var lastPacketTick = -100L
    /** Arrows logged as candidates (not used for detection): id to tracked state. */
    private val logArrows = HashMap<Int, Tracked>()
    private val loggedStands = HashMap<Int, String>()
    private val barNames = HashMap<UUID, String>()

    private val logging get() = record && clientTick <= logUntil

    init {
        on<LevelEvent.Load> {
            kuudra = null; arrows.clear(); lastShotTick = -100L; hits = 0
            logArrows.clear(); loggedStands.clear(); barNames.clear(); logUntil = -1L; lastPacketTick = -100L
        }

        on<TickEvent.End> {
            clientTick++
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) { kuudra = null; arrows.clear(); logArrows.clear(); return@on }
            val level = mc.level ?: return@on
            if (kuudra?.isRemoved != false) kuudra = level.entitiesForRendering().firstOrNull {
                it is MagmaCube && it.size == 30 && it.getAttributeBaseValue(Attributes.MAX_HEALTH) == 100000.0
            } as MagmaCube?
            for ((id, t) in logArrows) level.getEntity(id)?.let { e -> t.pos = e.position(); t.vel = e.deltaMovement }
            val it = arrows.entries.iterator()
            while (it.hasNext()) {
                val (id, t) = it.next()
                level.getEntity(id)?.let { e -> t.pos = e.position(); t.vel = e.deltaMovement }
                if (clientTick - t.tick > LOST_TICKS) { it.remove(); log("arrow_lost") { addProperty("id", id) }; miss() }
            }
            if (logArrows.isNotEmpty()) logUntil = maxOf(logUntil, clientTick + 20)
            if (logging) logStands()
        }

        onSend<ServerboundPlayerActionPacket> {
            val act = action
            mc.execute { onPacket(act.name, act == ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) }
        }
        onSend<ServerboundUseItemPacket> { mc.execute { onPacket("USE_ITEM", false) } }
        onSend<ServerboundPunchPacket> { mc.execute { onPacket("PUNCH", false) } }

        onReceive<ClientboundAddEntityPacket> {
            val id = getId()
            val type = BuiltInRegistries.ENTITY_TYPE.getKey(getType()).path
            val pos = Vec3(getX(), getY(), getZ())
            val data = getData()
            val vel = getMovement()
            mc.execute {
                val player = mc.player ?: return@execute
                if (record && type.contains("arrow") && clientTick - lastPacketTick in 0..10 && pos.distanceTo(player.eyePosition) <= 6.0) {
                    logArrows[id] = Tracked(clientTick, pos, vel)
                    log("arrow_spawn") {
                        addProperty("id", id); addProperty("etype", type); addProperty("data", data); addProperty("player", player.id)
                        addProperty("dt", clientTick - lastPacketTick); addProperty("dtRelease", clientTick - lastShotTick)
                        addProperty("dist", r(pos.distanceTo(player.eyePosition))); pos(pos); addProperty("speed", r(vel.length()))
                    }
                }
                if (!type.contains("arrow")) return@execute
                if (clientTick - lastShotTick !in 0..6) return@execute
                if (pos.distanceToSqr(player.eyePosition) > 4.0 * 4.0) return@execute
                arrows[id] = Tracked(clientTick, pos)
                lastShotTick = -100L // one arrow per shot
            }
        }

        onReceive<ClientboundRemoveEntitiesPacket> {
            val ids = entityIds().toIntArray()
            mc.execute {
                for (id in ids) {
                    val lt = logArrows.remove(id)
                    val t = arrows.remove(id)
                    val k = kuudra
                    if (lt != null) log("arrow_remove") {
                        addProperty("id", id); addProperty("tracked", t != null); addProperty("flight", clientTick - lt.tick)
                        pos(lt.pos); addProperty("speed", r(lt.vel.length()))
                        if (k != null) addProperty("kuudraDist", r(Math.sqrt(k.boundingBox.distanceToSqr(lt.pos))))
                        addProperty("kuudra", k != null)
                    }
                    if (t == null) continue
                    if (k != null && Math.sqrt(k.boundingBox.distanceToSqr(t.pos)) <= ARROW_MARGIN) hit() else miss()
                }
            }
        }

        onReceive<ClientboundSoundPacket> {
            val name = getSound().value().location().toString()
            val pos = Vec3(getX(), getY(), getZ())
            val vol = getVolume(); val pitch = getPitch(); val src = getSource().name
            mc.execute {
                if (!logging) return@execute
                log("sound") {
                    addProperty("name", name); addProperty("src", src); addProperty("vol", vol); addProperty("pitch", pitch); pos(pos)
                    mc.player?.let { addProperty("playerDist", r(pos.distanceTo(it.position()))) }
                    kuudra?.let { addProperty("kuudraDist", r(Math.sqrt(it.boundingBox.distanceToSqr(pos)))) }
                }
            }
        }

        onReceive<ClientboundSoundEntityPacket> {
            val name = getSound().value().location().toString()
            val id = getId(); val vol = getVolume(); val pitch = getPitch(); val src = getSource().name
            mc.execute {
                if (!logging) return@execute
                log("sound_entity") {
                    addProperty("name", name); addProperty("src", src); addProperty("vol", vol); addProperty("pitch", pitch); addProperty("entity", id)
                    addProperty("isPlayer", id == mc.player?.id); addProperty("isKuudra", id == kuudra?.id)
                }
            }
        }

        onReceive<ClientboundBossEventPacket> {
            dispatch(object : ClientboundBossEventPacket.Handler {
                override fun add(id: UUID, name: Component, progress: Float, color: BossEvent.BossBarColor, overlay: BossEvent.BossBarOverlay, darkenScreen: Boolean, playMusic: Boolean, createWorldFog: Boolean) {
                    barNames[id] = name.string
                }
                override fun updateName(id: UUID, name: Component) { barNames[id] = name.string }
                override fun remove(id: UUID) { barNames.remove(id) }
                override fun updateProgress(id: UUID, progress: Float) {
                    val n = barNames[id] ?: return
                    mc.execute { if (logging) log("boss") { addProperty("name", n); addProperty("progress", progress) } }
                }
            })
        }

        on<MessageEvent.Chat> {
            if (logging) log("chat") { addProperty("msg", message) }
        }
    }

    private fun onPacket(kind: String, release: Boolean) {
        if (!LocationUtils.isCurrentArea(Island.Kuudra)) return
        val stack = mc.player?.mainHandItem ?: return
        val id = stack.itemId
        val isLb = id.contains("LAST_BREATH") || stack.hoverName.string.contains("Last Breath")
        if (!isLb) return
        if (release && id.contains("LAST_BREATH")) lastShotTick = clientTick
        lastPacketTick = clientTick
        if (!record) return
        logUntil = maxOf(logUntil, clientTick + 40)
        log("packet") { addProperty("kind", kind); addProperty("itemId", id); addProperty("itemName", stack.hoverName.string) }
    }

    /** Named armor stands within 6 blocks of Kuudra's hitbox or a logged arrow, once per id + name. */
    private fun logStands() {
        val level = mc.level ?: return
        val k = kuudra
        for (e in level.entitiesForRendering()) {
            if (e !is ArmorStand) continue
            val name = e.customName?.string ?: continue
            val nearKuudra = k != null && k.boundingBox.distanceToSqr(e.position()) <= 36.0
            val nearArrow = logArrows.values.any { it.pos.distanceToSqr(e.position()) <= 36.0 }
            if (!nearKuudra && !nearArrow) continue
            if (loggedStands.put(e.id, name) == name) continue
            log("stand") {
                addProperty("id", e.id); addProperty("name", name); pos(e.position())
                addProperty("nearArrow", nearArrow); if (k != null) addProperty("kuudraDist", r(Math.sqrt(k.boundingBox.distanceToSqr(e.position()))))
            }
        }
    }

    private inline fun log(type: String, build: JsonObject.() -> Unit) {
        if (!record) return
        val obj = JsonObject().apply { addProperty("type", type); addProperty("t", System.currentTimeMillis()); addProperty("tick", clientTick); build() }
        runCatching { FileWriter(logFile, Charsets.UTF_8, true).use { it.write(obj.toString() + "\n") } }
    }

    private fun JsonObject.pos(p: Vec3) { addProperty("x", r(p.x)); addProperty("y", r(p.y)); addProperty("z", r(p.z)) }
    private fun r(d: Double) = Math.round(d * 1000) / 1000.0

    private fun hit() {
        val now = System.currentTimeMillis()
        if (now - lastHitMs > resetAfter * 1000L) hits = 0
        hits++
        lastHitMs = now
        log("result") { addProperty("hit", true); addProperty("count", hits) }
        modMessage("§aLast Breath hit Kuudra §fx$hits")
        party("Last Breath hit Kuudra x$hits")
    }

    private fun miss() {
        log("result") { addProperty("hit", false) }
    }

    /** Hypixel blocks the same message twice in a row and rate-limits chat → counters keep text unique, 1s gap. */
    private fun party(msg: String) {
        if (!partyChat) return
        val now = System.currentTimeMillis()
        if (now - lastPartyMs < 1000) return
        lastPartyMs = now
        sendCommand("pc $msg")
    }
}

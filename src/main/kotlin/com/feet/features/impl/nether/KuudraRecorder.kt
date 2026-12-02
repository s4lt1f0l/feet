package com.feet.features.impl.nether

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.features.Module
import com.feet.utils.itemId
import com.feet.utils.modMessage
import com.feet.utils.noControlCodes
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.cubemob.MagmaCube
import net.minecraft.world.entity.monster.cubemob.Slime
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter

/**
 * Research logger for two planned features (docs/plans/kuudra-tentacle-zones.md, docs/plans/kuudra-p5-peek-tracer.md).
 * Records a whole Kuudra instance (supply phase through P5) to config/feet/kuudra-research-log.jsonl:
 * chat, action bar, titles, sidebar, entity spawns/removes/details, periodic entity scans, big magma cubes,
 * own knockback/teleport/hurt/vehicle changes, and a "Mark Grab" key for ground truth.
 */
object KuudraRecorder : Module(
    name = "Kuudra Recorder",
    description = "Research logger: records Kuudra runs (supplies to P5) to config/feet/kuudra-research-log.jsonl. Press Mark Grab when a tentacle grabs you."
) {
    override val areas = setOf(Island.Kuudra)

    private val markKey by KeybindSetting("Mark Grab", InputConstants.UNKNOWN, desc = "Press right when a tentacle grabs you. Writes a marker to the log.")
        .onPress { if (enabled) mark() }

    private const val SPAWN_RANGE = 64.0
    private const val SCAN_RANGE = 32.0
    private const val SCAN_EVERY = 5
    private const val CUBE_EVERY = 2
    private const val SIDEBAR_EVERY = 100
    private const val FLUSH_EVERY = 100
    private const val POS_JUMP = 2.0
    private const val BIG_CUBE_SIZE = 20

    private val logFile = File(FeetMod.configFile, "kuudra-research-log.jsonl")

    @Volatile private var writer: BufferedWriter? = null
    private var tick = 0L // ticks since run start
    private var lastPos: Vec3? = null
    private var lastHurt = 0
    private var lastVehicle: Int? = null
    private var lastSidebar: List<String> = emptyList()
    private var lastActionBar = ""
    private val described = HashSet<Int>()

    init {
        on<LevelEvent.Load> { stop("world change") }

        on<TickEvent.End> {
            val inKuudra = LocationUtils.isCurrentArea(Island.Kuudra)
            if (!inKuudra) { if (writer != null) stop("left kuudra"); return@on }
            val player = mc.player ?: return@on
            if (writer == null) start()
            tick++
            val pos = player.position()

            lastPos?.let { if (it.distanceTo(pos) > POS_JUMP) log("pos_jump") { add("from", vec(it)); add("to", vec(pos)) } }
            lastPos = pos
            if (player.hurtTime > lastHurt) log("hurt") { add("pos", vec(pos)); addProperty("hp", r(player.health.toDouble())) }
            lastHurt = player.hurtTime
            val vehicle = player.vehicle?.id
            if (vehicle != lastVehicle) {
                log("vehicle") { addProperty("id", vehicle); player.vehicle?.let { addProperty("etype", typeOf(it)) }; add("pos", vec(pos)) }
                lastVehicle = vehicle
            }

            if (tick % CUBE_EVERY == 0L) logBigCubes()
            if (tick % SCAN_EVERY == 0L) scan(player)
            if (tick % SIDEBAR_EVERY == 0L) logSidebar()
            if (tick % FLUSH_EVERY == 0L) runCatching { writer?.flush() }
        }

        onReceive<ClientboundSystemChatPacket> {
            if (writer == null) return@onReceive
            val text = content().string
            val overlay = overlay()
            mc.execute {
                if (!overlay) log("chat") { addProperty("text", text) }
                else if (text != lastActionBar) { lastActionBar = text; log("actionbar") { addProperty("text", text) } }
            }
        }
        onReceive<ClientboundSetTitleTextPacket> {
            if (writer == null) return@onReceive
            val t = text().string
            mc.execute { log("title") { addProperty("text", t) } }
        }
        onReceive<ClientboundSetSubtitleTextPacket> {
            if (writer == null) return@onReceive
            val t = text().string
            mc.execute { log("subtitle") { addProperty("text", t) } }
        }

        onReceive<ClientboundAddEntityPacket> {
            if (writer == null) return@onReceive
            val id = getId()
            val type = BuiltInRegistries.ENTITY_TYPE.getKey(getType()).path
            val pos = Vec3(getX(), getY(), getZ())
            mc.execute {
                val player = mc.player ?: return@execute
                if (type == "player" || pos.distanceTo(player.position()) > SPAWN_RANGE) return@execute
                log("spawn") { addProperty("id", id); addProperty("etype", type); add("pos", vec(pos)) }
            }
        }
        onReceive<ClientboundRemoveEntitiesPacket> {
            if (writer == null) return@onReceive
            val ids = entityIds().toIntArray()
            mc.execute {
                val known = ids.filter { described.remove(it) }
                if (known.isNotEmpty()) log("remove") { add("ids", JsonArray().apply { known.forEach { add(it) } }) }
            }
        }
        onReceive<ClientboundSetEntityMotionPacket> {
            if (writer == null) return@onReceive
            val id = id()
            val m = movement()
            mc.execute {
                if (id == mc.player?.id) log("knockback") { add("motion", vec(m)); mc.player?.let { add("pos", vec(it.position())) } }
            }
        }
        onReceive<ClientboundSetPassengersPacket> {
            if (writer == null) return@onReceive
            val v = vehicle
            val p = passengers.copyOf()
            mc.execute {
                val me = mc.player?.id ?: return@execute
                if (me in p || v in described) log("passengers") { addProperty("vehicle", v); add("passengers", JsonArray().apply { p.forEach { add(it) } }) }
            }
        }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        stop("module disabled")
        DungeonTracking.release(this)
        super.onDisable()
    }

    private fun start() {
        writer = runCatching { FileWriter(logFile, Charsets.UTF_8, true).buffered() }.getOrNull() ?: return
        tick = 0; lastPos = null; lastHurt = 0; lastVehicle = null; lastSidebar = emptyList(); lastActionBar = ""; described.clear()
        log("start") {}
        logSidebar()
    }

    private fun stop(reason: String) {
        val w = writer ?: return
        log("stop") { addProperty("reason", reason) }
        writer = null
        runCatching { w.close() }
    }

    private fun mark() {
        val player = mc.player ?: return
        if (writer == null) { modMessage("§cKuudra Recorder: not recording (only in Kuudra)."); return }
        log("mark") { add("pos", vec(player.position())) }
        scan(player)
        modMessage("§aGrab marked.")
    }

    /** Non-player entities near you; first sighting also logs details. */
    private fun scan(player: Player) {
        val level = mc.level ?: return
        val list = JsonArray()
        for (e in level.entitiesForRendering()) {
            if (e === player || e is Player && e.isLocalPlayer) continue
            if (e.position().distanceTo(player.position()) > SCAN_RANGE) continue
            if (described.add(e.id)) describe(e)
            list.add(JsonArray().apply { add(e.id); add(r(e.x)); add(r(e.y)); add(r(e.z)) })
        }
        log("scan") { add("pos", vec(player.position())); add("e", list) }
    }

    private fun describe(e: Entity) = log("entity") {
        addProperty("id", e.id)
        addProperty("etype", typeOf(e))
        add("pos", vec(e.position()))
        e.customName?.let { addProperty("name", it.string) }
        addProperty("invisible", e.isInvisible)
        addProperty("w", r(e.bbWidth.toDouble())); addProperty("h", r(e.bbHeight.toDouble()))
        cubeSize(e)?.let { addProperty("size", it) }
        if (e is LivingEntity) {
            runCatching { addProperty("maxHp", e.getAttributeBaseValue(Attributes.MAX_HEALTH)) }
            val head = e.getItemBySlot(EquipmentSlot.HEAD)
            if (!head.isEmpty) addProperty("head", head.itemId.ifEmpty { head.item.toString() })
            val hand = e.getItemBySlot(EquipmentSlot.MAINHAND)
            if (!hand.isEmpty) addProperty("hand", hand.itemId.ifEmpty { hand.item.toString() })
        }
        e.vehicle?.let { addProperty("vehicle", it.id) }
    }

    private fun logBigCubes() {
        val level = mc.level ?: return
        val cubes = JsonArray()
        for (e in level.entitiesForRendering()) {
            val size = cubeSize(e) ?: continue
            if (size < BIG_CUBE_SIZE) continue
            cubes.add(JsonObject().apply {
                addProperty("id", e.id); addProperty("size", size); add("pos", vec(e.position()))
                addProperty("invisible", e.isInvisible); addProperty("hp", r((e as LivingEntity).health.toDouble()))
            })
        }
        if (cubes.size() > 0) log("cubes") { add("c", cubes) }
    }

    private fun logSidebar() {
        val teams = mc.level?.scoreboard?.playerTeams ?: return
        val lines = teams.map { (it.playerPrefix.string + it.playerSuffix.string).noControlCodes.trim() }.filter { it.isNotEmpty() }.sorted()
        if (lines == lastSidebar) return
        lastSidebar = lines
        log("sidebar") { add("lines", JsonArray().apply { lines.forEach { add(it) } }) }
    }

    /** MagmaCube is not a Slime subclass in this MC version, so check both. */
    private fun cubeSize(e: Entity): Int? = (e as? MagmaCube)?.size ?: (e as? Slime)?.size

    private fun typeOf(e: Entity) = BuiltInRegistries.ENTITY_TYPE.getKey(e.type).path

    private inline fun log(type: String, build: JsonObject.() -> Unit) {
        val w = writer ?: return
        val o = JsonObject().apply {
            addProperty("type", type)
            addProperty("t", System.currentTimeMillis())
            addProperty("tick", tick)
            build()
        }
        runCatching { w.write(o.toString()); w.newLine() }
    }

    private fun vec(v: Vec3) = JsonArray().apply { add(r(v.x)); add(r(v.y)); add(r(v.z)) }
    private fun r(d: Double) = Math.round(d * 1000) / 1000.0
}

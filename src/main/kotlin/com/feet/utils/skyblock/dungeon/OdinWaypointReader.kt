package com.feet.utils.skyblock.dungeon

import com.feet.FeetMod.logger
import com.feet.FeetMod.mc
import com.feet.FeetMod.scope
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.utils.modMessage
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.core.BlockPos
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reads dungeon waypoints from Odin's config folder (`config/odin`).
 *
 * Positions are room-relative, keyed by room name, exactly as Odin stores them.
 * Convert to world positions with [DungeonRoom.getRealCoords].
 *
 * Reloads on world load, on `/feet reloadwaypoints`, and automatically when Odin's files change
 * (checked every few seconds while in a dungeon, off the main thread).
 */
object OdinWaypointReader {

    /**
     * A waypoint as stored by Odin. [type] is Odin's WaypointType name, or null for "None". [title] is its label, if any.
     * [color] is its RGB, or null if missing/unparseable. [alpha] is the color's alpha (0 = hidden in Odin).
     */
    data class Waypoint(val pos: BlockPos, val type: String?, val title: String? = null, val color: Int? = null, val alpha: Int = 255)

    private val odinFolder get() = File(mc.gameDirectory, "config/odin")
    private val packsFolder get() = File(odinFolder, "dungeon-waypoints")
    private val legacyFile get() = File(odinFolder, "dungeon-waypoint-config.json")
    private val odinConfigFile get() = File(odinFolder, "odin-config.json")

    /** Room name -> room-relative waypoints (all types). */
    @Volatile
    var waypoints: Map<String, List<Waypoint>> = emptyMap()
        private set

    /** Bumped on every successful reload, so consumers can drop caches. */
    @Volatile
    var version: Int = 0
        private set

    @Volatile
    var loadedPacks: List<String> = emptyList()
        private set

    private const val CHANGE_CHECK_INTERVAL_TICKS = 100
    private var tickCounter = 0
    private val busy = AtomicBoolean(false)

    /** Modification signature of the files the last load read, to detect edits. */
    @Volatile
    private var lastSignature: String = ""

    init {
        on<LevelEvent.Load> { reload() }

        on<TickEvent.End> {
            if (!DungeonState.inDungeons || ++tickCounter < CHANGE_CHECK_INTERVAL_TICKS) return@on
            tickCounter = 0
            if (busy.get()) return@on
            scope.launch(Dispatchers.IO) {
                if (signature() != lastSignature) reload()
            }
        }
    }

    fun reload(announce: Boolean = false) {
        if (!busy.compareAndSet(false, true)) {
            if (announce) mc.execute { modMessage("§eAlready reloading Odin waypoints.") }
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val signature = signature()
                val (map, packs) = load()
                waypoints = map
                loadedPacks = packs
                lastSignature = signature
                version++
                if (announce) mc.execute {
                    val ether = map.values.sumOf { list -> list.count { it.type == "ETHERWARP" } }
                    modMessage("§aLoaded §f${map.values.sumOf { it.size }} §awaypoints (§f$ether §aetherwarp) in §f${map.size} §arooms from Odin packs: §f${packs.joinToString().ifEmpty { "none" }}")
                }
            } catch (e: Exception) {
                logger.error("Failed to read Odin dungeon waypoints", e)
                if (announce) mc.execute { modMessage("§cFailed to read Odin waypoints: ${e.message}") }
            } finally {
                busy.set(false)
            }
        }
    }

    /** Cheap: one stat per file. Covers Odin's config (pack selection) and every pack file. */
    private fun signature(): String = buildString {
        append(odinConfigFile.lastModified())
        packsFolder.listFiles { f -> f.extension == "json" }?.sortedBy { it.name }?.forEach {
            append('|').append(it.name).append(':').append(it.lastModified()).append(':').append(it.length())
        }
        append('|').append(legacyFile.lastModified())
    }

    private fun load(): Pair<Map<String, List<Waypoint>>, List<String>> {
        val packFiles: List<File> = packsFolder.listFiles { f -> f.extension == "json" }?.sortedBy { it.name }.orEmpty()

        val (files, names) = if (packFiles.isEmpty()) {
            if (legacyFile.exists()) listOf(legacyFile) to listOf("legacy") else return emptyMap<String, List<Waypoint>>() to emptyList()
        } else {
            val selected = selectedPacks(packFiles.map { it.nameWithoutExtension })
            selected.map { File(packsFolder, "$it.json") } to selected
        }

        val merged = HashMap<String, MutableList<Waypoint>>()
        for (file in files) {
            val root = runCatching { JsonParser.parseString(file.readText()) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            for ((roomName, list) in root.entrySet()) {
                if (!list.isJsonArray) continue
                for (element in list.asJsonArray) {
                    val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val pos = parsePos(obj) ?: continue
                    merged.getOrPut(roomName) { mutableListOf() }.add(Waypoint(pos, parseType(obj), parseTitle(obj), parseColor(obj), parseAlpha(obj)))
                }
            }
        }
        return merged to names
    }

    private fun parseType(obj: JsonObject): String? {
        obj.get("type")?.takeIf { it.isJsonPrimitive }?.asString?.let { return it }
        // Legacy Odin format: "secret": true
        if (obj.get("secret")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) return "SECRET"
        return null
    }

    /** Odin stores colors as "#RRGGBBAA". */
    private fun parseColor(obj: JsonObject): Int? {
        val hex = obj.get("color")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.removePrefix("#") ?: return null
        if (hex.length != 6 && hex.length != 8) return null
        return hex.substring(0, 6).toIntOrNull(16)
    }

    private fun parseAlpha(obj: JsonObject): Int {
        val hex = obj.get("color")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.removePrefix("#") ?: return 255
        return if (hex.length == 8) hex.substring(6, 8).toIntOrNull(16) ?: 255 else 255
    }

    private fun parseTitle(obj: JsonObject): String? =
        obj.get("title")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }

    /** Mirrors Odin's pack-state normalization: selected packs that exist, plus the edit pack. */
    private fun selectedPacks(available: List<String>): List<String> {
        var selected: List<String> = emptyList()
        var editPack: String? = null

        runCatching {
            val modules = JsonParser.parseString(odinConfigFile.readText()).asJsonArray
            val waypointModule = modules.firstOrNull {
                it.isJsonObject && it.asJsonObject.get("name")?.asString.equals("Dungeon Waypoints", ignoreCase = true)
            }?.asJsonObject
            val settings = waypointModule?.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject
            selected = settings?.get("Selected Waypoint Packs")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { it.takeIf(JsonElement::isJsonPrimitive)?.asString?.trim() }.orEmpty()
            editPack = settings?.get("Edit Waypoint Pack")?.takeIf { it.isJsonPrimitive }?.asString
        }

        val result = selected.filter { it.isNotBlank() && it in available }.distinct().toMutableList()
        val edit = editPack?.takeIf { it in available } ?: result.firstOrNull() ?: available.firstOrNull { it == "default" } ?: available.first()
        if (edit !in result) result.add(edit)
        return result
    }

    private fun parsePos(obj: JsonObject): BlockPos? {
        obj.get("blockPos")?.takeIf { it.isJsonObject }?.asJsonObject?.let { pos ->
            if (pos.has("x")) return BlockPos(pos["x"].asInt, pos["y"].asInt, pos["z"].asInt)
            if (pos.has("field_11175")) return BlockPos(pos["field_11175"].asInt, pos["field_11174"].asInt, pos["field_11173"].asInt)
        }
        if (obj.has("x") && obj.has("y") && obj.has("z")) return BlockPos(obj["x"].asInt, obj["y"].asInt, obj["z"].asInt)
        return null
    }
}

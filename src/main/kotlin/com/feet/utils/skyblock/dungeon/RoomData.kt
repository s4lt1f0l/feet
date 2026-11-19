// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
package com.feet.utils.skyblock.dungeon

import com.feet.FeetMod.logger
import com.feet.utils.IVec2
import com.feet.utils.JsonResourceLoader
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.resources.Identifier
import java.nio.file.Files
import kotlin.jvm.optionals.getOrNull

@ConsistentCopyVisibility
data class RoomData private constructor(
    val name: String,
    val type: RoomType,
    val shape: RoomShape,
    val cores: List<Int>,
    val crypts: Int,
    val maxSecrets: Int,
    val trappedChests: Int,
) {
    companion object {
        /**
         * Core hash -> room. Prefers the installed Odin's own rooms.json so room names always match
         * the keys in Odin's waypoint packs; Feet's bundled copy fills in anything missing.
         */
        private val coreToRoomData: HashMap<Int, RoomData> = run {
            val map: HashMap<Int, RoomData> = hashMapOf()
            for (room in loadOdinRooms().orEmpty()) for (core in room.cores) map[core] = room
            val bundled: ArrayList<RoomData> = JsonResourceLoader.loadJson(Identifier.fromNamespaceAndPath("feet", "rooms.json")) ?: arrayListOf()
            for (room in bundled) for (core in room.cores) map.putIfAbsent(core, room)
            map
        }

        private fun loadOdinRooms(): List<RoomData>? = runCatching {
            val path = FabricLoader.getInstance().getModContainer("odin").getOrNull()
                ?.findPath("assets/odin/rooms.json")?.getOrNull() ?: return null
            Files.newBufferedReader(path).use { reader ->
                JsonResourceLoader.defaultGson.fromJson<List<RoomData>>(reader, object : TypeToken<List<RoomData>>() {}.type)
            }
        }.onFailure { logger.warn("Failed to read Odin's rooms.json, using Feet's copy", it) }.getOrNull()

        fun getRoomData(core: Int): RoomData? = coreToRoomData[core]
    }
}

enum class RoomType {
    ENTRANCE, FAIRY, NORMAL, RARE, BLOOD, CHAMPION, UNKNOWN, PUZZLE, TRAP, UNDISCOVERED
}

enum class RoomShape(val tileAmount: Int) {
    @SerializedName("L")
    L(3),
    @SerializedName("1x1")
    OneByOne(1),
    @SerializedName("1x2")
    TwoByOne(2),
    @SerializedName("1x3")
    ThreeByOne(3),
    @SerializedName("1x4")
    FourByOne(4),
    @SerializedName("2x2")
    TwoByTwo(4);
}

enum class RoomRotation(val dx: Int, val dz: Int) {
    NORTH(15, 15),
    SOUTH(-15, -15),
    WEST(15, -15),
    EAST(-15, 15),
}

data class DungeonTile(
    val position: IVec2,
    var room: DungeonRoom? = null
)

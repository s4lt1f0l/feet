// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Room identification and layout logic from Odin's WorldScan/DungeonScan, changed to scan only the room you enter.
package com.feet.utils.skyblock.dungeon

import com.feet.FeetMod.mc
import com.feet.events.LevelEvent
import com.feet.events.RoomEnterEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.utils.IVec2
import com.feet.utils.devMessage
import com.feet.utils.equalsOneOf
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.chunk.LevelChunk
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tracks which dungeon room the player is in.
 *
 * Rooms are identified **only when you walk into them**: the tile you stand on is scanned, and for multi-tile
 * rooms only neighbouring tiles that belong to that same room are kept. Tiles of other rooms are never
 * identified or stored, so Feet never knows (or can show) anything about rooms you haven't entered.
 */
object WorldScan {

    var currentRoom: DungeonRoom? = null
        private set

    val tiles: Array<DungeonTile> = Array(36) { index -> DungeonTile(position = IVec2(x = index % 6, z = index / 6)) }

    /** Rooms you've entered this run (and only those). */
    val rooms: CopyOnWriteArrayList<DungeonRoom> = CopyOnWriteArrayList()

    private val dataToRoom = HashMap<RoomData, DungeonRoom>()

    /** Neighbour tiles checked and found not to belong to a room; holds tile indices only, never what they are. */
    private val notPartOf = HashMap<DungeonRoom, HashSet<Int>>()

    /** Only true while some feature needs dungeon tracking; see [DungeonTracking]. */
    @Volatile
    private var active = false

    private var ticks = 0
    private var lastIdentifyTile = -1
    private var lastIdentifyTick = Int.MIN_VALUE / 2
    private const val IDENTIFY_RETRY_TICKS = 10
    private const val LAYOUT_RETRY_TICKS = 20

    private val neighbours = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    fun start() {
        reset()
        active = true
    }

    fun stop() {
        active = false
        reset()
    }

    private fun reset() {
        repeat(36) { index -> tiles[index] = DungeonTile(position = IVec2(x = index % 6, z = index / 6)) }
        rooms.clear()
        dataToRoom.clear()
        notPartOf.clear()
        currentRoom = null
        lastIdentifyTile = -1
    }

    init {
        on<LevelEvent.Load> { reset() }

        on<TickEvent.End> {
            if (!active) return@on
            val player = mc.player ?: return@on
            ticks++

            if (!DungeonState.inDungeons || DungeonState.inBoss) {
                setCurrentRoom(null)
                return@on
            }

            val tileX = (player.blockX + 201) shr 5
            val tileZ = (player.blockZ + 201) shr 5
            if (tileX !in 0..5 || tileZ !in 0..5) {
                setCurrentRoom(null)
                return@on
            }
            val index = tileX + tileZ * 6

            var room = tiles[index].room
            if (room == null) {
                // Throttle retries on the same tile (e.g. its chunk isn't loaded yet, or it's not a known room).
                if (index == lastIdentifyTile && ticks - lastIdentifyTick < IDENTIFY_RETRY_TICKS) {
                    setCurrentRoom(null)
                    return@on
                }
                lastIdentifyTile = index
                lastIdentifyTick = ticks
                room = identify(index)
                if (room == null) {
                    setCurrentRoom(null)
                    return@on
                }
                completeLayout(room)
            } else if (ticks % LAYOUT_RETRY_TICKS == 0) {
                completeLayout(room)
            }

            if (room == currentRoom) return@on
            // Not resolved yet (or we're on its roof): no current room, rather than a wrong one.
            val highest = room.highestBlock
            if (room.rotation == null || room.clayPos == null || highest == null ||
                (player.blockY > highest - 10 && !LocationUtils.isCurrentArea(Island.SinglePlayer))
            ) {
                setCurrentRoom(null)
                return@on
            }

            room.walkedInto = true
            setCurrentRoom(room)
            devMessage("${room.data?.name ?: room.type} - ${room.rotation} || clay: ${room.clayPos}")
        }
    }

    private fun setCurrentRoom(room: DungeonRoom?) {
        if (room === currentRoom) return
        currentRoom = room
        RoomEnterEvent(room).postAndCatch()
    }

    /** Identifies the room on the tile you're standing on. */
    private fun identify(index: Int): DungeonRoom? {
        val (data, highest) = scanTile(index) ?: return null
        data ?: return null
        val room = dataToRoom.getOrPut(data) { DungeonRoom(data.type, tiles[index].position, data).also { rooms.add(it) } }
        attach(room, index, highest)
        return room
    }

    /**
     * For multi-tile rooms: finds the room's other tiles by checking neighbours of its known tiles.
     * Neighbours that turn out to be a different room are discarded (only their index is remembered).
     * Also retries 1x1 rotation, which needs the room's corner blocks loaded.
     */
    private fun completeLayout(room: DungeonRoom) {
        val data = room.data ?: return
        if (room.tiles.size < data.shape.tileAmount) {
            val rejected = notPartOf.getOrPut(room) { HashSet() }
            var grew = true
            while (grew && room.tiles.size < data.shape.tileAmount) {
                grew = false
                for (tile in room.tiles.toList()) for ((dx, dz) in neighbours) {
                    val nx = tile.x + dx
                    val nz = tile.z + dz
                    if (nx !in 0..5 || nz !in 0..5) continue
                    val neighbour = nx + nz * 6
                    if (tiles[neighbour].room != null || neighbour in rejected) continue
                    val (neighbourData, highest) = scanTile(neighbour) ?: continue // chunk not loaded: try again later
                    if (neighbourData == data) {
                        attach(room, neighbour, highest)
                        grew = true
                    } else rejected.add(neighbour)
                }
            }
        }
        if (room.shape == RoomShape.OneByOne && (room.rotation == null || room.clayPos == null) && room.highestBlock != null) {
            room.get1x1Rotation()
        }
    }

    private fun attach(room: DungeonRoom, index: Int, highest: Int) {
        val tile = tiles[index]
        if (tile.room === room) return
        room.highestBlock = highest
        tile.room = room
        room.addSegment(tile)
    }

    /** Reads the core of a tile's center chunk. Null if that chunk isn't loaded; data is null for an unknown core. */
    private fun scanTile(index: Int): Pair<RoomData?, Int>? {
        val level = mc.level ?: return null
        val chunkX = (index % 6 - 6) * 2
        val chunkZ = (index / 6 - 6) * 2
        val chunk = level.chunkSource.getChunkNow(chunkX, chunkZ) ?: return null
        val (core, highest) = getRoomCore(chunk, IVec2(chunkX * 16 + 7, chunkZ * 16 + 7))
        return RoomData.getRoomData(core) to highest
    }

    private val stringBuilder = StringBuilder(1024)

    private fun getRoomCore(chunk: LevelChunk, position: IVec2): Pair<Int, Int> {
        stringBuilder.setLength(0)

        var foundHighest = false
        var highestBlock = 0
        var bedrock = 0

        for (y in 140 downTo 12) {
            val blockState = chunk.getBlockState(position.x, y, position.z)

            if (!foundHighest) {
                if (!blockState.isAir && blockState.block !== Blocks.GOLD_BLOCK) {
                    foundHighest = true
                    highestBlock = y
                } else stringBuilder.append('0')
            }

            if (foundHighest) {
                if (blockState.isAir && bedrock >= 2 && y < 69) {
                    repeat(y - 11) { stringBuilder.append('0') }
                    break
                }
                if (blockState.block === Blocks.BEDROCK) bedrock++
                else {
                    bedrock = 0
                    if (blockState.block.equalsOneOf(Blocks.OAK_PLANKS, Blocks.TRAPPED_CHEST, Blocks.CHEST)) continue
                }
                stringBuilder.append(blockState.block)
            }
        }

        return stringBuilder.toString().hashCode() to highestBlock
    }

    private fun LevelChunk.getBlockState(x: Int, y: Int, z: Int): BlockState {
        val sectionIndex = getSectionIndex(y)
        if (sectionIndex >= 0 && sectionIndex < sections.size) {
            val section = sections[sectionIndex]
            if (!section.hasOnlyAir()) return section.getBlockState(x and 15, y and 15, z and 15)
        }
        return Blocks.AIR.defaultBlockState()
    }
}

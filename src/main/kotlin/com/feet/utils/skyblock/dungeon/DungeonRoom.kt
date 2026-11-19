// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Map-rendering state (checkmarks, centers, secrets) removed; only room layout and rotation remain.
package com.feet.utils.skyblock.dungeon

import com.feet.FeetMod.mc
import com.feet.utils.IVec2
import com.feet.utils.devMessage
import com.feet.utils.sortKey
import net.minecraft.core.BlockPos
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.block.Blocks

class DungeonRoom(var type: RoomType, initialPosition: IVec2, var data: RoomData? = null) {
    val tiles: ArrayList<IVec2> = ArrayList(4)
    var topLeft: IVec2 = initialPosition
    var rotation: RoomRotation? = null
    var shape: RoomShape = RoomShape.OneByOne
    var walkedInto: Boolean = false
    var clayPos: BlockPos? = null
    var highestBlock: Int? = null

    val name: String? get() = data?.name

    fun addSegment(segment: DungeonTile) {
        if (!tiles.contains(segment.position)) {
            tiles.add(segment.position)
            topLeft = IVec2(tiles.minOf { it.x }, tiles.minOf { it.z })
            highestBlock?.let { if (tiles.size == data?.shape?.tileAmount) inferLayout(it) }
        }
    }

    fun inferLayout(highestBlock: Int) {
        val roomData = data ?: return

        if (applyFairyFallback(highestBlock)) return

        shape = roomData.shape

        if (shape == RoomShape.OneByOne) {
            get1x1Rotation()
            return
        }

        val rot = resolveGeometryRotation()
        val pos = rot?.let { resolveClayPos(it, highestBlock) }

        if (rot == null || pos == null) {
            devMessage("Failed to resolve geometry for ${data?.name ?: type} at $topLeft with tiles $tiles")
            return
        }

        rotation = rot
        clayPos = pos
    }

    private fun resolveGeometryRotation(): RoomRotation? {
        val bottomRight = tiles.maxByOrNull { it.sortKey } ?: return null

        return if (shape == RoomShape.L) {
            val other = tiles.find { it != topLeft && it != bottomRight } ?: return null
            when {
                topLeft.x == bottomRight.x -> RoomRotation.EAST
                topLeft.z == bottomRight.z -> RoomRotation.WEST
                other.x == topLeft.x -> RoomRotation.SOUTH
                else -> RoomRotation.NORTH
            }
        } else {
            if (topLeft.x == bottomRight.x) RoomRotation.WEST else RoomRotation.SOUTH
        }
    }

    private fun resolveClayPos(rotation: RoomRotation, height: Int): BlockPos? {
        val bottomRight = tiles.maxByOrNull { it.sortKey } ?: return null

        val (tlX, tlZ) = getRealPosition(topLeft.x, topLeft.z)
        val (brX, brZ) = getRealPosition(bottomRight.x, bottomRight.z)

        return if (shape == RoomShape.L) {
            val other = tiles.find { it != topLeft && it != bottomRight } ?: return null
            val (otX, _) = getRealPosition(other.x, other.z)

            when (rotation) {
                RoomRotation.EAST -> BlockPos(otX - 15, height, tlZ + 15)
                RoomRotation.WEST -> BlockPos(brX + 15, height, brZ - 15)
                RoomRotation.SOUTH -> BlockPos(tlX - 15, height, tlZ - 15)
                RoomRotation.NORTH -> BlockPos(brX + 15, height, brZ + 15)
            }
        } else {
            if (rotation == RoomRotation.WEST) BlockPos(tlX + 15, height, tlZ - 15)
            else BlockPos(tlX - 15, height, tlZ - 15)
        }
    }

    fun get1x1Rotation(): Boolean {
        if (shape != RoomShape.OneByOne) return false
        val y = highestBlock ?: return false
        if (applyFairyFallback(y)) return true

        for (rot in RoomRotation.entries) {
            val pos = clayProbePos(rot, y)
            if (mc.level?.getBlockState(pos)?.block == Blocks.DYED_TERRACOTTA.pick(DyeColor.BLUE)) {
                rotation = rot
                clayPos = pos
                return true
            }
        }
        return false
    }

    private fun applyFairyFallback(highestBlock: Int): Boolean {
        if (data?.name != "Fairy") return false
        clayPos = clayProbePos(RoomRotation.SOUTH, highestBlock)
        rotation = RoomRotation.SOUTH
        return true
    }

    private fun clayProbePos(rotation: RoomRotation, y: Int): BlockPos {
        val (x, z) = getRealPosition()
        return BlockPos(x + rotation.dx, y, z + rotation.dz)
    }

    fun getRealPosition(x: Int = topLeft.x, z: Int = topLeft.z) = x * 32 - 185 to z * 32 - 185

    /** Converts a room-relative position (as stored in Odin's waypoint files) to a world position. */
    fun getRealCoords(pos: BlockPos): BlockPos? {
        val clay = clayPos ?: return null
        val rot = rotation ?: return null
        return pos.rotateAroundNorth(rot).offset(clay.x, 0, clay.z)
    }
}

private fun BlockPos.rotateAroundNorth(rotation: RoomRotation): BlockPos =
    when (rotation) {
        RoomRotation.NORTH -> BlockPos(-x, y, -z)
        RoomRotation.WEST -> BlockPos(-z, y, x)
        RoomRotation.SOUTH -> BlockPos(x, y, z)
        RoomRotation.EAST -> BlockPos(z, y, -x)
    }

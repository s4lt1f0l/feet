// Adapted from Odin's Etherwarp module (https://github.com/odtheking/Odin), BSD 3-Clause License.
// Voxel traversal by Bloom.
package com.feet.utils.skyblock

import com.feet.FeetMod.mc
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.EmptyBlockGetter
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.piston.PistonHeadBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.chunk.LevelChunk
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sign

/** Returns the item's custom data if it can Etherwarp, else null. */
fun ItemStack.etherwarpData(): CompoundTag? =
    customData.takeIf { it.getInt("ethermerge").orElse(0) == 1 || it.itemId == "ETHERWARP_CONDUIT" }

object EtherwarpSim {

    /** Eye height Etherwarp uses while sneaking. */
    const val SNEAK_EYE_HEIGHT = 1.27
    const val STAND_EYE_HEIGHT = 1.62

    data class Result(val succeeded: Boolean, val pos: BlockPos?)

    private val NONE = Result(false, null)

    fun distance(data: CompoundTag): Double = 57.0 + data.getInt("tuned_transmission").orElse(0)

    fun isConduit(data: CompoundTag): Boolean = data.itemId == "ETHERWARP_CONDUIT"

    /**
     * Simulates an Etherwarp from [eye] along [direction] (any length) for [distance] blocks.
     * [Result.pos] is the block hit; [Result.succeeded] is whether you'd be able to stand on it.
     *
     * [maxLength] stops the walk early (e.g. just past a target you're testing); anything it would
     * have hit beyond that is reported as no hit. Defaults to the full Etherwarp range.
     */
    fun simulate(eye: Vec3, direction: Vec3, distance: Double, maxLength: Double = distance): Result {
        val len = direction.length()
        if (len < 1e-9) return NONE
        val scale = minOf(distance, maxLength) / len
        return traverseVoxels(eye.x, eye.y, eye.z, eye.x + direction.x * scale, eye.y + direction.y * scale, eye.z + direction.z * scale)
    }

    private fun traverseVoxels(x0: Double, y0: Double, z0: Double, endX: Double, endY: Double, endZ: Double): Result {
        val level = mc.level ?: return NONE
        val flagTable = blockFlags
        val dirX = endX - x0
        val dirY = endY - y0
        val dirZ = endZ - z0

        var x = floor(x0).toInt()
        var y = floor(y0).toInt()
        var z = floor(z0).toInt()

        val stepX = sign(dirX).toInt()
        val stepY = sign(dirY).toInt()
        val stepZ = sign(dirZ).toInt()

        val tDeltaX = abs(1.0 / dirX)
        val tDeltaY = abs(1.0 / dirY)
        val tDeltaZ = abs(1.0 / dirZ)

        var tMaxX = (if (stepX < 0) x0 - x else x + 1 - x0) * tDeltaX
        var tMaxY = (if (stepY < 0) y0 - y else y + 1 - y0) * tDeltaY
        var tMaxZ = (if (stepZ < 0) z0 - z else z + 1 - z0) * tDeltaZ

        var remaining = abs(floor(endX).toInt() - x) + abs(floor(endY).toInt() - y) + abs(floor(endZ).toInt() - z)

        val pos = BlockPos.MutableBlockPos()
        // Most steps stay in the same chunk; only look it up again when crossing a chunk border.
        var chunkX = Int.MIN_VALUE
        var chunkZ = Int.MIN_VALUE
        var chunk: LevelChunk? = null
        while (true) {
            if (x shr 4 != chunkX || z shr 4 != chunkZ) {
                chunkX = x shr 4
                chunkZ = z shr 4
                chunk = level.chunkSource.getChunkNow(chunkX, chunkZ) ?: return NONE
            }
            val current = chunk!!
            val flags = flagTable[Block.getId(current.getBlockState(pos.set(x, y, z)))]

            if (flags and PASSABLE == 0) {
                val feetY = y + (flags ushr STAND_OFFSET_SHIFT)
                val clear = flagTable[Block.getId(current.getBlockState(pos.set(x, feetY, z)))] and OBSTRUCTS == 0 &&
                    flagTable[Block.getId(current.getBlockState(pos.set(x, feetY + 1, z)))] and OBSTRUCTS == 0
                return Result(clear, BlockPos(x, y, z))
            }

            if (remaining-- == 0) return NONE

            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                tMaxX += tDeltaX
                x += stepX
            } else if (tMaxY <= tMaxZ) {
                tMaxY += tDeltaY
                y += stepY
            } else {
                tMaxZ += tDeltaZ
                z += stepZ
            }
        }
    }

    private const val STAND_OFFSET_SHIFT = 3
    private const val OBSTRUCTS = 4
    private const val PASSABLE = 2
    private const val AIR = 1

    private fun computeFlags(state: BlockState): Int {
        val block = state.block
        val collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)

        val noHitbox = block is SignBlock || block is AbstractBannerBlock || block is TripWireHookBlock || block is BasePressurePlateBlock
        val passable = !noHitbox && when (block) {
            is ButtonBlock, is SkullBlock, is WallSkullBlock, is LadderBlock,
            is BubbleColumnBlock, is FlowerPotBlock, is PistonHeadBlock, is LeverBlock,
            is NetherWartBlock, is ComparatorBlock, is RedstoneTorchBlock, is RepeaterBlock -> true
            else -> collision.isEmpty
        }
        val blocksFeet = when (block) {
            is SkullBlock, is WallSkullBlock, is ComparatorBlock, is RepeaterBlock, is FlowerPotBlock, is LadderBlock -> true
            else -> false
        }
        val standOffset = max(1, ceil(collision.max(Direction.Axis.Y)).toInt())

        return (standOffset shl STAND_OFFSET_SHIFT) or
            (if (state.isAir) AIR else 0) or
            (if (passable) PASSABLE else 0) or
            (if ((!passable && !noHitbox) || blocksFeet) OBSTRUCTS else 0)
    }

    // Built on first use (block registry is ready by then); plain field afterwards, no lazy-delegate check per step.
    private var blockFlagsCache: IntArray? = null
    private val blockFlags: IntArray
        get() = blockFlagsCache ?: IntArray(Block.BLOCK_STATE_REGISTRY.size()) { id ->
            Block.BLOCK_STATE_REGISTRY.byId(id)?.let(::computeFlags) ?: 0
        }.also { blockFlagsCache = it }
}

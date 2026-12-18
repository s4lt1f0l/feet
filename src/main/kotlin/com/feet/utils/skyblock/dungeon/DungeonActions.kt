// Secret detection adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
package com.feet.utils.skyblock.dungeon

import com.feet.FeetMod.mc
import com.feet.events.BlockInteractEvent
import com.feet.events.EntityEvent
import com.feet.events.EtherwarpLandEvent
import com.feet.events.InputEvent
import com.feet.events.LevelEvent
import com.feet.events.SecretPickupEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.utils.containsOneOf
import com.feet.utils.equalsOneOf
import com.feet.utils.skyblock.etherwarpData
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SkullBlock
import net.minecraft.world.level.block.entity.SkullBlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3

/**
 * Detects things you do in a dungeon (collecting secrets, landing an Etherwarp) and posts them as events.
 * Started/stopped by [DungeonTracking]. Everything here is event-driven: no polling.
 */
object DungeonActions {

    private const val WITHER_ESSENCE_ID = "2865274b-3097-394e-8149-ec629c72d850"
    private const val REDSTONE_KEY = "fed95410-aba1-39df-9b95-1d4f361eb66e"
    private const val ETHERWARP_WINDOW_MS = 1000L

    private val dungeonItemDrops = listOf(
        "Health Potion VIII Splash Potion", "Healing Potion 8 Splash Potion", "Healing Potion VIII Splash Potion", "Healing VIII Splash Potion", "Healing 8 Splash Potion",
        "Decoy", "Inflatable Jerry", "Spirit Leap", "Trap", "Training Weights", "Defuse Kit", "Dungeon Chest Key", "Treasure Talisman", "Revive Stone", "Architect's First Draft",
        "Secret Dye", "Candycomb"
    )

    private inline val inClear: Boolean get() = DungeonState.inDungeons && !DungeonState.inBoss

    private var lastEtherClick = 0L

    init {
        on<LevelEvent.Load> { lastEtherClick = 0L }

        // --- Secrets (same rules as Odin) ---
        onReceive<ClientboundTakeItemEntityPacket> {
            if (!inClear) return@onReceive
            val itemEntity = mc.level?.getEntity(itemId) as? ItemEntity ?: return@onReceive
            if (isSecretItem(itemEntity)) SecretPickupEvent.Item(itemEntity).postAndCatch()
        }

        on<EntityEvent.Remove> {
            if (!inClear) return@on
            val itemEntity = entity as? ItemEntity ?: return@on
            if (isSecretItem(itemEntity)) SecretPickupEvent.Item(itemEntity).postAndCatch()
        }

        onReceive<ClientboundSoundPacket> {
            if (!inClear) return@onReceive
            if (sound.value().equalsOneOf(SoundEvents.BAT_HURT, SoundEvents.BAT_DEATH) && volume == 0.1f)
                SecretPickupEvent.Bat(Vec3(x, y, z)).postAndCatch()
        }

        on<BlockInteractEvent> {
            if (!DungeonState.inDungeons) return@on
            val state = mc.level?.getBlockState(pos) ?: return@on
            if (state.block is SkullBlock) {
                val distance = mc.player?.eyePosition?.distanceToSqr(Vec3(pos)) ?: return@on
                if (distance > 23) return@on
            }
            if (isSecret(state, pos)) SecretPickupEvent.Interact(pos, state).postAndCatch()
        }

        // --- Etherwarp landing: right-click with an Etherwarp item, then a server teleport within 1s ---
        on<InputEvent> {
            if (key.type != InputConstants.Type.MOUSE || key.value != InputConstants.MOUSE_BUTTON_RIGHT || mc.gui.screen() != null) return@on
            if (!inClear) return@on
            if (mc.player?.mainHandItem?.etherwarpData() != null) lastEtherClick = System.currentTimeMillis()
        }

        onReceive<ClientboundPlayerPositionPacket> {
            if (lastEtherClick == 0L || System.currentTimeMillis() - lastEtherClick > ETHERWARP_WINDOW_MS) return@onReceive
            lastEtherClick = 0L
            // Queued behind the packet's own handling, so the client has applied the teleport by then. Reading the
            // player's position works for both absolute and relative teleports (the packet field is a delta for relative).
            mc.execute { mc.player?.position()?.let { EtherwarpLandEvent(it).postAndCatch() } }
        }
    }

    private fun isSecretItem(entity: ItemEntity): Boolean {
        val player = mc.player ?: return false
        return entity.item.hoverName.string.containsOneOf(dungeonItemDrops, true) && entity.distanceTo(player) <= 6
    }

    private fun isSecret(state: BlockState, pos: BlockPos): Boolean = when {
        state.block.equalsOneOf(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.LEVER) -> true
        state.block is SkullBlock ->
            (mc.level?.getBlockEntity(pos) as? SkullBlockEntity)?.ownerProfile?.partialProfile()?.id
                ?.toString()?.equalsOneOf(WITHER_ESSENCE_ID, REDSTONE_KEY) ?: false
        else -> false
    }
}

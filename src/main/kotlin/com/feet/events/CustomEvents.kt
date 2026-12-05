package com.feet.events

import com.mojang.blaze3d.platform.InputConstants
import com.feet.events.core.CancellableEvent
import com.feet.events.core.Event
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.BossEvent
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3

class InputEvent(val key: InputConstants.Key) : CancellableEvent() // better mixin is prob ideal no need for cancellable

class BlockUpdateEvent(val pos: BlockPos, val old: BlockState, val updated: BlockState) : Event

class ParticleEvent(
    val particle: ParticleOptions, val overrideLimiter: Boolean, val alwaysShowParticles: Boolean,
    val x: Double, val y: Double, val z: Double, val xd: Double, val yd: Double, val zd: Double
) : CancellableEvent()

class BlockInteractEvent(val pos: BlockPos) : CancellableEvent()
class BlockClickEvent(val pos: BlockPos) : Event
class EntityInteractEvent(val pos: Vec3, val entity: Entity) : CancellableEvent()
class UseItemOnPostEvent(val hand: InteractionHand, val hitResult: BlockHitResult, val interactionResult: InteractionResult) : Event

open class MessageEvent(val message: String, open val component: Component) : CancellableEvent() {
    class Chat(value: String, component: Component) : MessageEvent(value, component)
    class Overlay(value: String, component: Component) : MessageEvent(value, component)
    class ModifyChat(value: String, override var component: Component) : MessageEvent(value, component)
    class ModifyOverlay(value: String, override var component: Component) : MessageEvent(value, component)
}

class MessageSentEvent(val message: String) : CancellableEvent()
class RenderBossBarEvent(val bossBar: BossEvent) : CancellableEvent()

interface TickEvent : Event {
    class End(val level: ClientLevel) : TickEvent
    object Server : TickEvent
}

interface LevelEvent : Event {
    object Load : LevelEvent
    object Unload : LevelEvent
}

class RenderExtractEvent(val context: LevelRenderContext) : Event

abstract class PartyEvent(val members: List<String>) : Event {
    class Leave(members: List<String>) : PartyEvent(members)
}

abstract class PacketEvent(val packet: Packet<*>) : CancellableEvent() { // ideally used less
    class Receive(packet: Packet<*>) : PacketEvent(packet)
    class Send(packet: Packet<*>) : PacketEvent(packet)
}

object LocationChangeEvent : Event
class RoomEnterEvent(val room: com.feet.utils.skyblock.dungeon.DungeonRoom?) : Event

/** Dungeon secret collected (ported from Odin's SecretPickupEvent). Posted by DungeonActions while dungeon tracking runs. */
sealed interface SecretPickupEvent : Event {
    /** Clicked a secret block (chest, trapped chest, lever, wither-essence/redstone-key skull). */
    class Interact(val blockPos: BlockPos, val blockState: BlockState) : SecretPickupEvent
    /** Picked up a secret item. */
    class Item(val entity: ItemEntity) : SecretPickupEvent
    /** A secret bat was hit/killed at this position. */
    class Bat(val pos: Vec3) : SecretPickupEvent
}

/** The server teleported you right after an Etherwarp click. [position] is where you landed (feet). */
/** Posted per entity per frame; cancel to skip rendering it. */
class RenderEntityCheckEvent(val entity: Entity) : CancellableEvent()

class EtherwarpLandEvent(val position: Vec3) : Event
object ScreenCloseEvent : Event
class SetSlotEvent(val slotIndex: Int, val itemStack: ItemStack, val slots: List<Slot>, val menu: AbstractContainerMenu) : Event

abstract class EntityEvent(val entity: Entity) : Event {
    class Add(entity: Entity) : EntityEvent(entity)
    class Remove(entity: Entity) : EntityEvent(entity)
    class Move(entity: Entity, val newPos: Vec3, val yRot: Float, val xRot: Float, val onGround: Boolean) : EntityEvent(entity)
    class SetItemSlot(entity: Entity, val slot: EquipmentSlot, val stack: ItemStack) : EntityEvent(entity)
    class SetData(entity: Entity, val synchedDataValues: List<SynchedEntityData.DataValue<*>>) : EntityEvent(entity)
    class Event(entity: Entity, val id: Byte) : EntityEvent(entity)
}
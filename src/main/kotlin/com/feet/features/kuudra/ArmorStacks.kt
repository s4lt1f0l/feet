package com.feet.features.kuudra

import com.feet.FeetMod.mc
import com.feet.ui.settings.ColorSetting
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.features.Module
import com.feet.utils.render.Color
import com.feet.utils.skyblock.itemId
import com.feet.utils.skyblock.loreString
import com.feet.utils.noControlCodes
import com.feet.utils.render.getStringWidth
import com.feet.utils.render.text
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack

/**
 * Hydra Strike (Terror) and Spirit (Hollow) stacks, ahead of the delayed number in Hypixel's action bar.
 *
 * - Hydra gain: the arrow ding only the shooter hears (entity.arrow.hit_player), at most 1 stack per 0.2s.
 * - Spirit gain: action bar only (stacks come from teammates' attacks, which the client can't see reliably).
 * - Loss (both): 1 stack after 4s without a gain.
 * - The action bar corrects the count, except right after a prediction, when it may still show the old number.
 *
 * Time is counted in server ticks, so server lag doesn't shift it. Visual only.
 */
object ArmorStacks : Module(
    name = "Armor Stacks",
    description = "Shows Hydra Strike (Terror) and Spirit (Hollow) stacks faster than the game's action bar."
) {
    private val color by ColorSetting("Color", Color(255, 170, 0), desc = "Color of the stack number.")
    private val maxColor by ColorSetting("Max Color", Color(255, 85, 85), desc = "Color of the stack number at max stacks.")

    private const val HYDRA_COOLDOWN = 4L // 0.2s
    private const val LOSS_TICKS = 80L // 4s
    private const val BAR_GRACE = 20L // the action bar may be this far behind a prediction

    private val ARMOR = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
    private val maxRegex = Regex("""Max (\d+) Stacks""")

    private var serverTick = 0L

    private class Stack(val symbol: Char, val idPart: String, val defaultMax: Int) {
        private val regex = Regex("""(\d+)$symbol""")
        var count = 0
        private var lastGain = -LOSS_TICKS
        private var lastPredicted = -BAR_GRACE
        private var timerStart = 0L

        /** The set bonus needs at least 2 pieces. */
        fun pieces(): List<ItemStack> {
            val player = mc.player ?: return emptyList()
            return ARMOR.map { player.getItemBySlot(it) }.filter { idPart in it.itemId }.takeIf { it.size >= 2 }.orEmpty()
        }

        /** Spirit's cap is in the lore and set by the weakest piece worn. */
        fun max(pieces: List<ItemStack>) = pieces.mapNotNull { piece ->
            maxRegex.find(piece.loreString.joinToString(" ") { it.noControlCodes.trim() })?.groupValues?.get(1)?.toInt()
        }.minOrNull() ?: defaultMax

        fun hit() {
            if (serverTick - lastGain < HYDRA_COOLDOWN || pieces().isEmpty()) return
            lastGain = serverTick
            timerStart = serverTick
            if (count >= defaultMax) return
            count++
            lastPredicted = serverTick
        }

        fun tick() {
            if (count == 0 || serverTick - timerStart < LOSS_TICKS) return
            // At Spirit's cap gains are invisible, so only the action bar can tell when the loss starts.
            if (this === spirit && count >= max(pieces())) return
            count--
            timerStart = serverTick
            lastPredicted = serverTick
        }

        private var lastBar = 0

        fun actionBar(message: String) {
            val shown = regex.find(message)?.groupValues?.get(1)?.toInt() ?: 0
            val rose = shown > lastBar
            lastBar = shown
            // Right after a prediction, only a number that rose above ours is surely newer than it.
            if (serverTick - lastPredicted < BAR_GRACE && !(rose && shown > count)) return
            if (shown == count) return
            count = shown
            timerStart = serverTick
        }

        fun reset() {
            count = 0
            lastBar = 0
        }
    }

    private val hydra = Stack('⁑', "TERROR_", 10)
    private val spirit = Stack('⚶', "HOLLOW_", 40)
    private val stacks = listOf(hydra, spirit)

    private val hud by HUD("Armor Stacks", "Hydra Strike / Spirit stacks while you wear at least 2 Terror / Hollow pieces.") { example ->
        val shown = if (example) listOf("10${hydra.symbol}" to true) else stacks.mapNotNull { stack ->
            if (stack.count == 0) return@mapNotNull null
            val pieces = stack.pieces().ifEmpty { return@mapNotNull null }
            "${stack.count}${stack.symbol}" to (stack.count >= stack.max(pieces))
        }
        if (shown.isEmpty()) return@HUD 0 to 0
        var x = 0
        for ((label, atMax) in shown) {
            text(label, x, 0, if (atMax) maxColor else color)
            x += getStringWidth(label) + 4
        }
        x - 4 to mc.font.lineHeight
    }

    init {
        // Packets are handled in arrival order on the main thread, so ticks, hits and action bars stay in sequence.
        on<TickEvent.Server> {
            mc.execute {
                serverTick++
                stacks.forEach { it.tick() }
            }
        }

        onReceive<ClientboundSoundPacket> {
            if (getSound().value().location().path == "entity.arrow.hit_player") mc.execute { hydra.hit() }
        }

        // Raw packet: other mods may hide or rewrite the stack text before the action bar is shown.
        onReceive<ClientboundSystemChatPacket> {
            if (!overlay()) return@onReceive
            val message = content().string.noControlCodes
            if ('❤' !in message && stacks.none { it.symbol in message }) return@onReceive // not the stats bar
            mc.execute { stacks.forEach { it.actionBar(message) } }
        }

        on<LevelEvent.Load> { stacks.forEach { it.reset() } }
    }
}

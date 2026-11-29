package com.feet.features.impl.skyblock

import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.features.Module
import com.feet.utils.modMessage
import com.feet.utils.sendCommand
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult

/**
 * Keybind that sends the coordinates of the block you're looking at to party / all / guild chat, as
 * "x: 12, y: 70, z: -340" (the pattern waypoint mods like Skytils, SkyHanni and Odin pick up).
 */
object SendCoords : Module(
    name = "Send Coords",
    description = "Press a key to send the coordinates of the block you're looking at to party, all or guild chat."
) {
    enum class Chat(val command: String) {
        PARTY("pc"), ALL("ac"), GUILD("gc");

        override fun toString() = when (this) {
            PARTY -> "Party"
            ALL -> "All"
            GUILD -> "Guild"
        }
    }

    private val chat by SelectorSetting("Chat", Chat.PARTY, desc = "Chat the coordinates go to: /pc, /ac or /gc.")
    private val maxDistance by NumberSetting("Max Distance", 100.0, 5.0..300.0, 5.0, desc = "How far to look for a block.", unit = " blocks")
    private val sendKey by KeybindSetting("Send Key", InputConstants.UNKNOWN, desc = "Press to send the looked-at block's coordinates (module must be enabled).")
        .onPress { if (enabled) send() }

    private var lastSent = 0L
    private const val COOLDOWN_MS = 1000L

    private fun send() {
        val player = mc.player ?: return
        if (mc.gui.screen() != null) return
        val now = System.currentTimeMillis()
        if (now - lastSent < COOLDOWN_MS) return

        val hit = player.pick(maxDistance, 1f, false)
        if (hit.type != HitResult.Type.BLOCK || hit !is BlockHitResult) {
            modMessage("§cNo block within ${maxDistance.toInt()} blocks.")
            return
        }
        lastSent = now
        val pos = hit.blockPos
        sendCommand("${chat.command} x: ${pos.x}, y: ${pos.y}, z: ${pos.z}")
    }
}

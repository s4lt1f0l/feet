package com.feet.features.impl.rift

// Ported from SkyHanni DanceRoomHelper (LGPL-2.1, see licenses/). Move list: SkyHanni-REPO DanceRoomInstructions.
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.RenderEntityCheckEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.features.Module
import com.feet.utils.SkyHanniRepo
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.world.phys.AABB

/** Mirrorverse Dance Room: shows the current and upcoming moves. Advances on the room's success sound, resets on failure. */
object DanceRoomHelper : Module(
    name = "Dance Room Helper",
    description = "Mirrorverse Dance Room: lists the current and next moves with a countdown."
) {
    override val areas = setOf(Island.Rift)

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }

    private val linesToShow by NumberSetting("Lines To Show", 3, 1..10, 1, desc = "Upcoming moves shown after the next one.")
    private val hidePlayers by BooleanSetting("Hide Players", false, desc = "Hides other players while you're in the Dance Room.")
    private val hideTitle by BooleanSetting("Hide Original Title", false, desc = "Hides the room's own move titles while you're in the Dance Room.")

    private val hud by HUD("Dance Room", "Moves for the Mirrorverse Dance Room.") { example ->
        val lines = if (example) listOf("§7Now: §eMove §f0:950", "§7Next: §5Sneak", "§7Later: §eStand") else display()
        if (lines.isEmpty()) return@HUD 0 to 0
        var w = 0
        lines.forEachIndexed { i, line -> w = maxOf(w, textDim(line, 0, i * 10).first) }
        w to lines.size * 10
    }

    private val danceRoom = AABB(-260.0, 32.0, -110.0, -267.0, 40.0, -102.0)
    private var instructions = emptyList<String>()
    @Volatile private var inRoom = false
    @Volatile private var index = 0
    @Volatile private var countdownTicks = 0
    private var tick = 0

    init {
        SkyHanniRepo.load("DanceRoomInstructions") { json ->
            instructions = json.asJsonObject.getAsJsonArray("instructions").map { it.asString }
        }

        on<LevelEvent.Load> { inRoom = false; index = 0; countdownTicks = 0 }

        on<TickEvent.End> {
            if (++tick % 10 == 0) {
                val player = mc.player
                inRoom = player != null && LocationUtils.isCurrentArea(Island.Rift) && danceRoom.contains(player.position())
            }
            if (!inRoom) { index = 0; countdownTicks = 0 }
        }

        on<TickEvent.Server> { if (inRoom && countdownTicks > 0) countdownTicks-- }

        onReceive<ClientboundSoundPacket> {
            if (!inRoom) return@onReceive
            val name = sound.value().location().path
            val success = name == "block.note_block.bass" && (pitch == 0.6984127f || pitch == 0.52380955f) && volume == 1f
            val failure = (name == "entity.player.burp" && volume == 0.8f) || (name == "entity.player.levelup" && pitch == 1.8412699f && volume == 1f)
            if (success) { index++; countdownTicks = 20 }
            else if (failure && (index > 0 || countdownTicks > 0)) { index = 0; countdownTicks = 0 }
        }

        onReceive<ClientboundSetTitleTextPacket> { if (inRoom && hideTitle) it.cancel() }
        onReceive<ClientboundSetSubtitleTextPacket> { if (inRoom && hideTitle) it.cancel() }

        on<RenderEntityCheckEvent> { if (inRoom && hidePlayers && RiftUtils.isRealPlayer(entity)) cancel() }
    }

    private fun display(): List<String> {
        if (!inRoom) return emptyList()
        if (instructions.isEmpty()) return listOf("§cDance Room moves not loaded (SkyHanni-REPO).")
        val i = index
        val countdown = if (countdownTicks <= 0) "" else (countdownTicks * 50).let { " §f%01d:%03d".format(it / 1000, it % 1000) }
        return instructions.mapIndexedNotNull { lineIndex, line ->
            val text = line.split(" ").joinToString(" ") { word -> colorFor(word) + word.replaceFirstChar { it.uppercase() } }
            when (lineIndex) {
                i -> "§7Now: $text$countdown"
                i + 1 -> "§7Next: $text"
                in i + 2..i + linesToShow -> "§7Later: $text"
                else -> null
            }
        }
    }

    private fun colorFor(word: String) = when (word.lowercase()) {
        "move", "stand" -> "§e"
        "sneak" -> "§5"
        "jump" -> "§b"
        "punch" -> "§d"
        else -> "§f"
    }
}

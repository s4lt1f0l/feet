// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
package com.feet.utils.skyblock

import com.feet.FeetMod.mc
import com.feet.events.LevelEvent
import com.feet.events.LocationChangeEvent
import com.feet.events.core.EventPriority
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.utils.equalsOneOf
import com.feet.utils.noControlCodes
import com.feet.utils.startsWithOneOf
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket
import kotlin.jvm.optionals.getOrNull

object LocationUtils {

    var isInSkyblock: Boolean = false
        private set

    var currentArea: Island = Island.Unknown
        private set(value) {
            field = value
            if (value !== Island.Unknown) LocationChangeEvent.postAndCatch()
        }

    var lobbyId: String? = null
        private set

    private val lobbyRegex = Regex("\\d\\d/\\d\\d/\\d\\d (\\w{0,6}) *")

    init {
        onReceive<ClientboundPlayerInfoUpdatePacket> {
            if (!isCurrentArea(Island.Unknown) || actions().none { it.equalsOneOf(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME) }) return@onReceive
            val area = entries().find { it.displayName?.string?.startsWithOneOf("Area: ", "Dungeon: ") == true }?.displayName?.string ?: return@onReceive
            currentArea = Island.entries.firstOrNull { area.contains(it.displayName, true) } ?: Island.Unknown
        }

        onReceive<ClientboundSetObjectivePacket> {
            if (!isInSkyblock) isInSkyblock = objectiveName == "SBScoreboard"
        }

        onReceive<ClientboundSetPlayerTeamPacket>(EventPriority.LOW) {
            if (!isCurrentArea(Island.Unknown)) return@onReceive
            val text = parameters.getOrNull()?.let { it.playerPrefix.string.plus(it.playerSuffix.string).noControlCodes } ?: return@onReceive

            lobbyRegex.find(text)?.groupValues?.get(1)?.let { lobbyId = it }
        }

        on<LevelEvent.Load> {
            currentArea = if (mc.hasSingleplayerServer()) Island.SinglePlayer else Island.Unknown
            isInSkyblock = false
            lobbyId = null
        }
    }

    /**
     * Re-reads the area from the current tab list. Used when tracking starts mid-session,
     * since the packets that normally set it may have arrived while we weren't listening.
     */
    fun resync() {
        isInSkyblock = mc.level?.scoreboard?.objectives?.any { it.name == "SBScoreboard" } == true
        lobbyId = null
        if (mc.hasSingleplayerServer()) {
            currentArea = Island.SinglePlayer
            return
        }
        currentArea = Island.Unknown
        val area = mc.connection?.onlinePlayers?.firstNotNullOfOrNull { info ->
            info.tabListDisplayName?.string?.takeIf { it.startsWithOneOf("Area: ", "Dungeon: ") }
        } ?: return
        currentArea = Island.entries.firstOrNull { area.contains(it.displayName, true) } ?: Island.Unknown
    }

    /**
     * Reads the current area from the tab list without changing state or posting events.
     * Works while location tracking is stopped (used by the Click GUI area badges).
     */
    fun peekArea(): Island {
        if (mc.hasSingleplayerServer()) return Island.SinglePlayer
        if (currentArea != Island.Unknown) return currentArea
        val area = mc.connection?.onlinePlayers?.firstNotNullOfOrNull { info ->
            info.tabListDisplayName?.string?.takeIf { it.startsWithOneOf("Area: ", "Dungeon: ") }
        } ?: return Island.Unknown
        return Island.entries.firstOrNull { area.contains(it.displayName, true) } ?: Island.Unknown
    }

    /** Always true in singleplayer, so features can be tested locally. */
    fun isCurrentArea(vararg areas: Island): Boolean =
        currentArea == Island.SinglePlayer || areas.any { currentArea == it }
}

// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.
package com.feet.utils.skyblock.dungeon

import com.feet.FeetMod.mc
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.utils.noControlCodes
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket
import kotlin.jvm.optionals.getOrNull

enum class Floor {
    E, F1, F2, F3, F4, F5, F6, F7,
    M1, M2, M3, M4, M5, M6, M7;

    val floorNumber: Int
        get() = when (this) {
            E -> 0
            F1, M1 -> 1
            F2, M2 -> 2
            F3, M3 -> 3
            F4, M4 -> 4
            F5, M5 -> 5
            F6, M6 -> 6
            F7, M7 -> 7
        }
}

/**
 * Minimal dungeon state: whether we're in a dungeon, which floor, and whether we're in the boss room.
 */
object DungeonState {

    inline val inDungeons: Boolean
        get() = LocationUtils.isCurrentArea(Island.Dungeon)

    var floor: Floor? = null
        private set

    var inBoss: Boolean = false
        private set

    private val floorRegex = Regex("The Catacombs \\((\\w+)\\)$")

    init {
        onReceive<ClientboundSetPlayerTeamPacket> {
            if (floor != null) return@onReceive
            val text = parameters.getOrNull()?.let { it.playerPrefix.string.plus(it.playerSuffix.string).noControlCodes } ?: return@onReceive
            floorRegex.find(text)?.groupValues?.get(1)?.let { name ->
                floor = Floor.entries.firstOrNull { it.name == name }
            }
        }

        on<TickEvent.End> {
            if (!inDungeons) return@on
            inBoss = isInBossArea()
        }

        on<LevelEvent.Load> {
            floor = null
            inBoss = false
        }
    }

    /** Re-reads the floor from the current scoreboard. Used when tracking starts mid-session. */
    fun resync() {
        floor = null
        inBoss = false
        val teams = mc.level?.scoreboard?.playerTeams ?: return
        for (team in teams) {
            val text = (team.playerPrefix.string + team.playerSuffix.string).noControlCodes
            val name = floorRegex.find(text)?.groupValues?.get(1) ?: continue
            floor = Floor.entries.firstOrNull { it.name == name } ?: continue
            break
        }
        if (inDungeons) inBoss = isInBossArea()
    }

    private fun isInBossArea(): Boolean {
        val player = mc.player ?: return false
        val x = player.x
        val z = player.z
        return when (floor?.floorNumber) {
            1 -> x > -71 && z > -39
            in 2..4 -> x > -39 && z > -39
            in 5..6 -> x > -39 && z > -7
            7 -> x > -7 && z > -7
            else -> false
        }
    }
}

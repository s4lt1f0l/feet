package com.feet.features.impl.rift

import com.feet.FeetMod.mc
import com.feet.utils.navigation.IslandGraphs
import net.minecraft.client.player.RemotePlayer
import net.minecraft.world.entity.Entity

object RiftUtils {
    /** Real players have version 4 UUIDs; Hypixel NPCs and mob "players" don't. */
    fun isRealPlayer(entity: Entity) = entity is RemotePlayer && entity !== mc.player && entity.uuid.version() == 4

    private var cachedArea: String? = null
    private var cachedAt = 0L

    /** Sidebar area ("⏣ ..."), refreshed at most once per second. */
    fun scoreboardArea(): String? {
        val now = System.currentTimeMillis()
        if (now - cachedAt > 1000) {
            cachedAt = now
            cachedArea = IslandGraphs.scoreboardArea()
        }
        return cachedArea
    }
}

package com.feet.utils.skyblock.dungeon

import com.feet.events.core.EventBus
import com.feet.utils.skyblock.LocationUtils

/**
 * Turns the dungeon trackers (location, floor/boss, room scan, Odin waypoint reader) on only while
 * some feature needs them. With no users, none of them listen to anything, so they cost nothing.
 */
object DungeonTracking {

    private val users = HashSet<Any>()

    private val trackers: List<Any> by lazy { listOf(LocationUtils, DungeonState, WorldScan, OdinWaypointReader, DungeonActions) }

    val isActive: Boolean get() = users.isNotEmpty()

    fun acquire(user: Any) {
        if (users.add(user) && users.size == 1) start()
    }

    fun release(user: Any) {
        if (users.remove(user) && users.isEmpty()) stop()
    }

    private fun start() {
        trackers.forEach { EventBus.subscribe(it) }
        // Packets that set these may have arrived while we weren't listening: read current state directly.
        LocationUtils.resync()
        DungeonState.resync() // after location: the boss check depends on the area
        WorldScan.start()
        OdinWaypointReader.reload()
    }

    private fun stop() {
        trackers.forEach { EventBus.unsubscribe(it) }
        WorldScan.stop()
    }
}

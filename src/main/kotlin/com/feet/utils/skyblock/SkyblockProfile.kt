package com.feet.utils.skyblock

import com.feet.FeetMod
import com.feet.events.MessageEvent
import com.feet.events.core.on
import java.io.File

/** Current SkyBlock profile name, from Hypixel's "You are playing on profile: X" chat line. Saved across restarts. */
object SkyblockProfile {
    private val regex = Regex("You are playing on profile: (\\w+)")
    private val file = File(FeetMod.configFile, "profile.txt")

    var name: String = runCatching { file.readText().trim() }.getOrNull()?.ifEmpty { null } ?: "default"
        private set

    init {
        on<MessageEvent.Chat> {
            val found = regex.find(message)?.groupValues?.get(1) ?: return@on
            if (found == name) return@on
            name = found
            runCatching { file.writeText(found) }
        }
    }
}

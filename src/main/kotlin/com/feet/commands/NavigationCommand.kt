// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni) /shnavigate, /shnavall, /shnavclipboard, LGPL-2.1.
package com.feet.commands

import com.feet.features.impl.skyblock.Navigation
import com.feet.utils.modMessage
import com.feet.utils.navigation.ChatActions
import com.feet.utils.navigation.GraphNodeTag
import com.feet.utils.navigation.IslandGraphs
import com.feet.utils.navigation.NavigateAll
import com.feet.utils.navigation.NavigationSearch
import com.github.stivais.commodore.Commodore
import com.github.stivais.commodore.utils.GreedyString
import net.minecraft.world.phys.Vec3

/**
 * /feetnav (alias /fnav):
 *  - `/fnav` all locations, `/fnav <search>` matching ones, `/fnav <x> <y> <z>` a custom goal
 *  - `/fnav stop`, `/fnav skip`, `/fnav undo`
 *  - `/fnav all <type>` every node of a type (fairy souls, hotspots...), `/fnav clipboard [optimized|ordered]`
 */
val navigationCommand = Commodore("feetnav", "fnav") {
    runs {
        if (Navigation.ensureEnabled()) NavigationSearch.search("")
    }

    literal("stop").runs { IslandGraphs.manualCancel() }
    literal("skip").runs { NavigateAll.handleSkip() }
    literal("undo").runs { NavigateAll.handleUndo() }

    literal("action").executable {
        param("token")
        runs { token: String ->
            if (!ChatActions.run(token)) modMessage("§cThat chat button expired.")
        }
    }

    literal("all").executable {
        param("type") {
            suggests { NavigateAll.validTags().map { it.cleanName.replace(" ", "_") } }
        }
        runs { type: GreedyString ->
            if (!Navigation.ensureEnabled()) return@runs
            val name = type.string.replace("_", " ").trim()
            val tag = GraphNodeTag.entries.firstOrNull { it in GraphNodeTag.multiNavigation && it.cleanName.equals(name, ignoreCase = true) }
                ?: return@runs modMessage("§cUnknown type §f$name§c. Valid here: ${NavigateAll.validTags().joinToString("§7, ") { it.displayName }}")
            NavigateAll.startTag(tag)
        }
    }

    literal("clipboard") {
        runs { if (Navigation.ensureEnabled()) NavigateAll.startClipboard(optimized = true) }
        literal("optimized").runs { if (Navigation.ensureEnabled()) NavigateAll.startClipboard(optimized = true) }
        literal("ordered").runs { if (Navigation.ensureEnabled()) NavigateAll.startClipboard(optimized = false) }
    }

    executable {
        param("search") {
            suggests { NavigationSearch.names() }
        }
        runs { search: GreedyString ->
            if (!Navigation.ensureEnabled()) return@runs
            val parts = search.string.trim().split(Regex("\\s+"))
            val coords = parts.takeIf { it.size == 3 }?.map { it.toDoubleOrNull() }
            if (coords != null && coords.all { it != null }) {
                val location = Vec3(coords[0]!!, coords[1]!!, coords[2]!!)
                if (IslandGraphs.currentIslandGraph == null) return@runs modMessage("§cNo navigation data for this island.")
                IslandGraphs.pathFind(location, "Custom Goal")
                modMessage("§eStarted navigating to custom goal at §f${parts.joinToString(" ")}")
                return@runs
            }
            NavigationSearch.search(search.string)
        }
    }
}

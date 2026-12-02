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
            val coords = parseCoords(search.string)
            if (coords != null) {
                if (IslandGraphs.currentIslandGraph == null) return@runs modMessage("§cNo navigation data for this island.")
                IslandGraphs.pathFind(coords, "Custom Goal")
                modMessage("§eStarted navigating to custom goal at §f${fmt(coords.x)} ${fmt(coords.y)} ${fmt(coords.z)}")
                return@runs
            }
            NavigationSearch.search(search.string)
        }
    }
}

private val NUMBER = Regex("""-?\d+(?:\.\d+)?""")
/** Leftovers allowed around the 3 numbers: any whitespace incl. no-break/narrow spaces (copied coords), commas, "x:" labels. */
private val COORD_FILLER = Regex("""[\s\p{Z},:xyzXYZ]*""")

/** "10 127 -938", "10, 127, -938", "x: 10, y: 127, z: -938" (any Unicode spaces) → Vec3; anything else → null. */
private fun parseCoords(input: String): Vec3? {
    val nums = NUMBER.findAll(input).map { it.value.toDouble() }.toList()
    if (nums.size != 3 || !COORD_FILLER.matches(NUMBER.replace(input, ""))) return null
    return Vec3(nums[0], nums[1], nums[2])
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()

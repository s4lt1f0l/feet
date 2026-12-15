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
 *  - `/fnav` all locations, `/fnav <search>` matching ones, `/fnav <x> <y> <z>` (or pasted chat line) a custom goal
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

private const val NUM = """(-?\d+(?:\.\d+)?)"""
private const val SP = """[\s\p{Z}]"""
private const val SEP = """(?:$SP*[,;/]$SP*|$SP+)"""

private val COLOR_CODE = Regex("§.")
private val NUMBER = Regex("""(?<![.\d-])-?\d+(?:\.\d+)?""")
/** Leftovers allowed around 3 bare numbers: any whitespace incl. no-break/narrow spaces, separators, brackets, "x:" labels. */
private val COORD_FILLER = Regex("""[\s\p{Z},;/|:xyzXYZ=()\[\]]*""")
/** Explicit X / Y / Z coordinates anywhere in the string (ignores timestamps like [18:14], SB level [469], sender, trailing notes). */
private val LABELED_COORDS = Regex(
    """(?i)(?<![a-z0-9_])x$SP*[:=]?$SP*$NUM(?:$SP*[,;/|]$SP*|$SP+)y$SP*[:=]?$SP*$NUM(?:$SP*[,;/|]$SP*|$SP+)z$SP*[:=]?$SP*$NUM(?![.\d])"""
)
/** Extracts the message body after a chat sender prefix (e.g. "[18:14] [469] 〣 [MVP+] MeSussy: ..."). */
private val CHAT_BODY = Regex(
    """^.*?(?<![:\[\w])[A-Za-z0-9_]{1,16}(?:$SP*(?:\[[^]\r\n]{1,20}]|\([^)\r\n]{1,20}\)|[^\w\s:\[\]()]+))*:$SP+(.+)$"""
)
/** Maximal contiguous run of 2+ numbers separated by spaces, commas, semicolons, or slashes. */
private val NUMBER_RUN = Regex("""(?<![.\d-])$NUM(?:$SEP$NUM)+""")

/**
 * Direct coords ("10 127 -938", "10, 127, -938", "x: 10, y: 127, z: -938") or a pasted chat line
 * ("[18:14] [469] 〣 [MVP+] MeSussy: X: 10 Y: 88 Z: 51", "Party > [MVP+] MeSussy: 10 88 51") → Vec3; anything else → null.
 */
private fun parseCoords(input: String): Vec3? {
    val clean = input.replace(COLOR_CODE, "")
    LABELED_COORDS.find(clean)?.destructured?.let { (x, y, z) ->
        return Vec3(x.toDouble(), y.toDouble(), z.toDouble())
    }
    parsePlainCoords(clean)?.let { return it }
    val body = CHAT_BODY.find(clean)?.groupValues?.get(1) ?: return null
    parsePlainCoords(body)?.let { return it }
    for (run in NUMBER_RUN.findAll(body)) {
        val nums = NUMBER.findAll(run.value).map { it.value.toDouble() }.toList()
        if (nums.size == 3) return Vec3(nums[0], nums[1], nums[2])
    }
    return null
}

private fun parsePlainCoords(text: String): Vec3? {
    val nums = NUMBER.findAll(text).map { it.value.toDouble() }.toList()
    if (nums.size != 3 || !COORD_FILLER.matches(NUMBER.replace(text, ""))) return null
    return Vec3(nums[0], nums[1], nums[2])
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()

package com.feet.features.rift.timecharm

// Blood Effigy states adapted from SkyHanni RiftBloodEffigies (LGPL-2.1, see licenses/). Positions: SkyHanni-REPO RiftEffigies.
import com.feet.FeetMod.mc
import com.feet.events.RenderExtractEvent
import com.feet.utils.render.Color
import com.feet.utils.skyblock.SkyHanniRepo
import com.feet.utils.noControlCodes
import com.feet.utils.render.BoxStyle
import com.feet.utils.render.drawStyledBox
import com.feet.utils.render.drawText
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.ButtonBlock
import net.minecraft.world.level.block.state.properties.AttachFace
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.scores.DisplaySlot

/** World highlights of the [TimecharmGuide], which calls these functions and owns the settings. Hidden behind blocks. */
object TimecharmHighlights {
    private val RED = Color(255, 85, 85)

    /** Called once per second. */
    fun update() {
        val inRift = LocationUtils.isCurrentArea(Island.Rift)
        standing = if (inRift && TimecharmGuide.bloodEffigies) effigyLine()?.let(::standingEffigies).orEmpty() else emptySet()
        updateButtons(inRift)
    }

    fun reset() {
        standing = emptySet()
        buttons = emptyList()
    }

    fun render(event: RenderExtractEvent) {
        val eye = mc.player?.eyePosition ?: return
        with(event) {
            for (i in standing) {
                val pos = effigies.getOrNull(i) ?: continue
                drawStyledBox(AABB(BlockPos.containing(pos)), RED, BoxStyle.FILLED_OUTLINE, depth = true)
                val scale = maxOf(1.5f, eye.distanceTo(pos).toFloat() * 0.04f)
                drawText("§cEffigy #${i + 1}", pos.add(0.5, 2.0, 0.5), scale, depth = true)
            }
            if (showButtons) buttons.forEachIndexed { i, pos -> drawText("§e§l${i + 1}", pos, 1f, depth = true) }
        }
    }

    // ---- Blood Effigies in Stillgore Château: +2 Rift Damage for 20 minutes each ----

    private var effigies = emptyList<Vec3>()
    /** Indices of effigies that can be broken now. */
    private var standing = emptySet<Int>()

    fun load() = SkyHanniRepo.load("RiftEffigies") { json ->
        effigies = json.asJsonObject.getAsJsonArray("locations").map { SkyHanniRepo.vec(it.asString) }
    }

    /** "Effigies: ⧯⧯⧯⧯⧯⧯" from the sidebar, only shown in Stillgore Château. */
    private fun effigyLine(): Component? {
        val scoreboard = mc.level?.scoreboard ?: return null
        val sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) ?: return null
        for (entry in scoreboard.listPlayerScores(sidebar)) {
            val team = scoreboard.getPlayersTeam(entry.owner()) ?: continue
            val line = Component.empty().append(team.playerPrefix).append(team.playerSuffix)
            if ("Effigies:" in line.string.noControlCodes) return line
        }
        return null
    }

    /** The nth ⧯ is effigy n: red = broken, otherwise standing. Colors can be styles or § codes. */
    fun standingEffigies(line: Component): Set<Int> {
        val result = HashSet<Int>()
        var index = 0
        var red = false
        for (part in line.toFlatList()) {
            part.style.color?.let { red = it.value == 0xFF5555 }
            val text = part.string
            for ((i, c) in text.withIndex()) {
                if (i > 0 && text[i - 1] == '§') red = c == 'c'
                if (c == '⧯') {
                    if (!red) result += index
                    index++
                }
            }
        }
        return result
    }

    // ---- Shen's 7 stone buttons in the Cerebral Citadel, numbered from the left ----

    private val CITADEL = BlockPos(-260, 19, -68)
    private var buttons = emptyList<Vec3>()
    private var showButtons = false

    private fun updateButtons(inRift: Boolean) {
        val player = mc.player ?: return
        showButtons = inRift && TimecharmGuide.shenButtons && TimecharmGuide.current()?.second?.id == "8.shen" &&
            player.blockPosition().closerThan(CITADEL, 25.0)
        if (showButtons && buttons.isEmpty()) buttons = findButtons()
    }

    /** The only 7 stone buttons on one side of the room, or nothing when that doesn't fit. */
    private fun findButtons(): List<Vec3> {
        val level = mc.level ?: return emptyList()
        val (facing, wall) = BlockPos.betweenClosed(CITADEL.offset(-12, -4, -12), CITADEL.offset(12, 4, 12))
            .map { it.immutable() } // the iterator reuses one position
            .filter { level.getBlockState(it).let { s -> s.block === Blocks.STONE_BUTTON && s.getValue(ButtonBlock.FACE) == AttachFace.WALL } }
            .groupBy { level.getBlockState(it).getValue(ButtonBlock.FACING) }
            .entries.singleOrNull { it.value.size == 7 } ?: return emptyList()
        val right = facing.opposite.clockWise // as seen when looking at the buttons
        return wall.sortedBy { it.x * right.stepX + it.z * right.stepZ }.map { Vec3.atCenterOf(it).add(0.0, 0.45, 0.0) }
    }
}

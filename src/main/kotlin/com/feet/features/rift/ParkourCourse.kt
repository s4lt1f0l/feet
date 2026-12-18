package com.feet.features.rift

// Ported from SkyHanni ParkourHelper (LGPL-2.1, see licenses/). Course data: SkyHanni-REPO.
import com.feet.FeetMod.mc
import com.feet.events.RenderExtractEvent
import com.feet.utils.render.Color
import com.feet.utils.skyblock.SkyHanniRepo
import com.feet.utils.render.drawFilledBox
import com.feet.utils.render.drawLine
import com.feet.utils.render.drawText
import com.feet.utils.render.drawWireFrameBox
import com.google.gson.JsonElement
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * One parkour course: highlights the next [lookAhead] platforms and the lines between them, starting once you stand on the
 * first platform. Everything is depth-tested (hidden behind blocks).
 */
class ParkourCourse(
    private val locations: List<Vec3>,
    private val shortCuts: List<Pair<Int, Int>>,
    private val platformSize: Double,
    private val detectionRange: Double,
) {
    private var current = -1
    private var visible = false

    fun inParkour() = current != -1

    fun reset() {
        current = -1
        visible = false
    }

    fun render(event: RenderExtractEvent, lookAheadSetting: Int, rainbow: Boolean, color: Color, outline: Boolean) {
        val player = mc.player ?: return
        if (locations.isEmpty()) return
        val lookAhead = lookAheadSetting + 1
        val playerPos = player.position()

        if (current == locations.size - 1) visible = false
        if (visible) {
            for ((index, location) in locations.withIndex()) {
                if (player.onGround() && center(location).distanceTo(playerPos) < detectionRange) current = index
            }
        }
        val toStart = center(locations.first()).distanceTo(playerPos)
        if (toStart < detectionRange) visible = true
        else if (toStart > 15 && current < 1) visible = false
        if (!visible || current < 0) return

        val inProgress = inProgressPair(playerPos, lookAhead)
        val segments = locations.withIndex().drop(current).take(lookAhead).zipWithNext() + listOfNotNull(inProgress)
        for ((prev, next) in segments) {
            event.drawLine(listOf(center(prev.value), center(next.value)), colorFor(prev.index, rainbow, color), depth = true, thickness = 5f)
        }

        val nextRange = current until current + lookAhead
        for ((from, to) in shortCuts) {
            if (from !in nextRange || to !in locations.indices) continue
            val a = center(locations[from])
            val b = center(locations[to])
            event.drawLine(listOf(a, b), SHORTCUT, depth = true, thickness = 3f)
            event.drawText("§cShortcut", a.add(b.subtract(a).normalize()).add(0.0, 1.0, 0.0), 1.8f, depth = true)
            val box = box(locations[to])
            event.drawFilledBox(box, SHORTCUT, depth = true)
            if (outline) event.drawWireFrameBox(box, Color(0, 0, 0), 2f, depth = true)
        }

        val steps = locations.withIndex().drop(current).take(lookAhead) + listOfNotNull(inProgress?.second)
        for ((index, location) in steps) {
            val moving = location !in locations
            val box = if (moving) box(location).inflate(0.01) else box(location)
            val c = colorFor(index, rainbow, color)
            event.drawFilledBox(box, if (moving) Color(c.rgba, c.alphaFloat * 0.6f) else c, depth = true)
            if (outline && !moving) event.drawWireFrameBox(box, Color(0, 0, 0), 2f, depth = true)
        }
    }

    /** The platform after the look-ahead window, sliding in as you move between the current and next platform. */
    private fun inProgressPair(playerPos: Vec3, lookAhead: Int): Pair<IndexedValue<Vec3>, IndexedValue<Vec3>>? {
        if (current < 0 || current + lookAhead >= locations.size) return null
        val cur = center(locations[current])
        val next = center(locations[current + 1])
        if (playerPos.distanceTo(next) > cur.distanceTo(next)) return null
        val factor = playerPos.distanceTo(cur) / cur.distanceTo(next)
        val start = locations[current + lookAhead - 1]
        val end = locations[current + lookAhead]
        return IndexedValue(current + lookAhead - 1, start) to IndexedValue(current + lookAhead, start.add(end.subtract(start).scale(factor)))
    }

    private fun center(v: Vec3) = v.add(platformSize / 2, 1.0, platformSize / 2)
    private fun box(v: Vec3) = AABB(v.x, v.y, v.z, v.x + platformSize, v.y + 1.0, v.z + platformSize).inflate(0.002)

    private fun colorFor(index: Int, rainbow: Boolean, color: Color): Color =
        if (!rainbow) color
        else Color(java.awt.Color.HSBtoRGB((-index / 12f).mod(1f), 1f, 0.7f), 1f)

    companion object {
        private val SHORTCUT = Color(255, 0, 0)

        /** Loads a SkyHanni-REPO parkour constant ({"locations": ["x:y:z"], "shortCuts": [{"from", "to"}]}). */
        fun load(name: String, offset: Vec3 = Vec3.ZERO, platformSize: Double, detectionRange: Double, onLoaded: (ParkourCourse) -> Unit) =
            SkyHanniRepo.load(name) { json: JsonElement ->
                val obj = json.asJsonObject
                val locations = obj.getAsJsonArray("locations").map { SkyHanniRepo.vec(it.asString).add(offset) }
                val shortCuts = obj.getAsJsonArray("shortCuts")?.map { it.asJsonObject.let { s -> s["from"].asInt to s["to"].asInt } }.orEmpty()
                onLoaded(ParkourCourse(locations, shortCuts, platformSize, detectionRange))
            }
    }
}

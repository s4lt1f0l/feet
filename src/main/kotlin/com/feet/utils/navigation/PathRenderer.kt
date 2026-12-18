// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.utils.navigation

import com.feet.FeetMod.mc
import com.feet.events.RenderExtractEvent
import com.feet.utils.render.Color
import com.feet.utils.render.Color.Companion.withAlpha
import com.feet.utils.navigation.GraphUtils.playerPosition
import com.feet.utils.render.drawFilledBox
import com.feet.utils.render.drawLine
import com.feet.utils.render.drawWireFrameBox
import net.minecraft.core.BlockPos
import net.minecraft.tags.FluidTags
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3

/**
 * Draws a navigation path: a smooth curve from in front of the player onto the path, then the path itself
 * (Catmull-Rom subdivided), a line to the target and a see-through box on it. Lines crossing a water surface
 * render through blocks near the crossing so they stay visible while diving.
 */
class PathRenderer(val path: Graph, private val color: Color, private val target: Vec3, private val startFromEye: () -> Boolean) {

    private class PathPoint(val pos: Vec3, val isWater: Boolean) {
        var isPeek = false
    }

    private class CurveEnd(val pos: Vec3, val tangent: Vec3, val nextIdx: Int)

    private val points: List<PathPoint> = subdivide(path.map { it.position.add(0.5, 0.5, 0.5) }).map { PathPoint(it, isWater(it)) }
    private var nearCurveLength = 0.0

    var remainingDistance = 0.0
        private set

    fun render(event: RenderExtractEvent) {
        renderSegments(event)
        val last = path.lastOrNull()?.position ?: return
        val targetCenter = target.add(0.5, 0.5, 0.5)
        event.drawLine(listOf(last.add(0.5, 0.5, 0.5), targetCenter), color, depth = !(points.lastOrNull()?.isPeek ?: false), thickness = FAR_WIDTH)
        val box = AABB(BlockPos.containing(target))
        event.drawFilledBox(box, color.withAlpha(0.35f), depth = false)
        event.drawWireFrameBox(box, color, thickness = 2f, depth = false)
    }

    private fun renderSegments(event: RenderExtractEvent) {
        val player = mc.player ?: return
        if (points.isEmpty()) return
        val eye = player.getEyePosition(mc.deltaTracker.getGameTimeDeltaPartialTick(false))
        val lineStart = lineStart(eye)
        val underwater = player.isEyeInFluid(FluidTags.WATER)

        if (points.size == 1) {
            val node = points[0].pos
            val dir = node.subtract(eye).normalize()
            val anchor = lineStart.add(dir.scale(ANCHOR_FORWARD))
            val control = node.subtract(dir.scale(anchor.distanceTo(node) * CONTROL_SCALE))
            event.drawLine(bezier(anchor, control, node), color, depth = !underwater, thickness = NEAR_WIDTH)
            return
        }

        val (startPos, nextIdx) = projectOntoPath(eye)
        val walk = listOf(startPos) + points.drop(nextIdx).map { it.pos }
        val end = findBezierEnd(walk, nextIdx) ?: return

        val dir = end.pos.subtract(eye).normalize()
        val anchor = lineStart.add(dir.scale(ANCHOR_FORWARD))
        val control = end.pos.subtract(end.tangent.scale(anchor.distanceTo(end.pos) * CONTROL_SCALE))
        event.drawLine(bezier(anchor, control, end.pos), color, depth = !underwater, thickness = NEAR_WIDTH)
        if (end.nextIdx > points.lastIndex) return

        // Draw the rest in runs with the same depth mode.
        var run = arrayListOf(end.pos, points[end.nextIdx].pos)
        var runDepth = !underwater && !points[end.nextIdx].isPeek
        for (i in end.nextIdx until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val depth = !a.isPeek && !b.isPeek
            if (depth != runDepth) {
                event.drawLine(run, color, depth = runDepth, thickness = NEAR_WIDTH)
                run = arrayListOf(a.pos)
                runDepth = depth
            }
            run.add(b.pos)
        }
        event.drawLine(run, color, depth = runDepth, thickness = NEAR_WIDTH)
    }

    private fun lineStart(eye: Vec3): Vec3 {
        val player = mc.player ?: return eye
        return if (startFromEye()) eye.add(player.lookAngle.scale(2.0))
        else Vec3(eye.x, eye.y - player.eyeHeight + STANDING_EYE_HEIGHT + ANCHOR_Y_OFFSET, eye.z)
    }

    private fun bezier(p1: Vec3, control: Vec3, p3: Vec3): List<Vec3> = (0..BEZIER_STEPS).map { step ->
        val t = step.toDouble() / BEZIER_STEPS
        val u = 1 - t
        p1.scale(u * u).add(control.scale(2 * u * t)).add(p3.scale(t * t))
    }

    private fun walkTangent(walk: List<Vec3>, startSeg: Int, startPos: Vec3): Vec3 {
        var remaining = TANGENT_LOOKAHEAD
        var prev = startPos
        for (i in startSeg until walk.size) {
            val next = walk[i]
            val d = prev.distanceTo(next)
            if (d >= remaining) return prev.add(next.subtract(prev).normalize().scale(remaining)).subtract(startPos).normalize()
            remaining -= d
            prev = next
        }
        return if (prev.distanceToSqr(startPos) > 0.0001) prev.subtract(startPos).normalize()
        else walk.last().subtract(walk[walk.lastIndex - 1]).normalize()
    }

    private fun findBezierEnd(walk: List<Vec3>, nextIdx: Int): CurveEnd? {
        var total = 0.0
        var result: CurveEnd? = null
        for (i in 1..walk.lastIndex) {
            val a = walk[i - 1]
            val b = walk[i]
            val len = a.distanceTo(b)
            val remaining = nearCurveLength - total
            if (len >= remaining) {
                val endPos = a.add(b.subtract(a).normalize().scale(remaining))
                return CurveEnd(endPos, walkTangent(walk, i, endPos), nextIdx + i - 1)
            }
            total += len
            result = CurveEnd(b, b.subtract(a).normalize(), nextIdx + i - 1)
        }
        return result
    }

    private fun projectOntoPath(eye: Vec3): Pair<Vec3, Int> {
        var best = Double.MAX_VALUE
        var bestPos = points[0].pos
        var bestNext = 1
        for (i in 0 until points.lastIndex) {
            val proj = nearestPointOnLine(eye, points[i].pos, points[i + 1].pos)
            val d = eye.distanceToSqr(proj)
            if (d < best) {
                best = d
                bestPos = proj
                bestNext = i + 1
            }
        }
        return bestPos to bestNext
    }

    /** Called every couple of ticks: remaining distance, length of the visible near curve, water peek points. */
    fun updateNearSegment() {
        if (points.isEmpty()) return
        for (p in points) p.isPeek = false
        val closest = points.indices.minBy { points[it].pos.distanceTo(playerPosition) }
        var distance = points[closest].pos.distanceTo(playerPosition)
        for (i in closest until points.lastIndex) distance += points[i].pos.distanceTo(points[i + 1].pos)
        remainingDistance = distance + points.last().pos.distanceTo(target.add(0.5, 0.5, 0.5))

        var total = 0.0
        for (i in (closest + 1)..points.lastIndex) {
            if (!canBeSeen(points[i].pos)) break
            total += points[i - 1].pos.distanceTo(points[i].pos)
            if (total >= CURVE_RADIUS) {
                total = CURVE_RADIUS
                break
            }
        }
        nearCurveLength = total.coerceAtLeast(SUBDIVISION_STEP)

        val peekSteps = (PEEK_DISTANCE / SUBDIVISION_STEP).toInt()
        for (i in maxOf(0, closest - 1) until points.lastIndex) {
            if (points[i].isWater == points[i + 1].isWater) continue
            if (!canBeSeen(points[i].pos)) break
            for (j in maxOf(0, i + 1 - peekSteps)..minOf(points.lastIndex, i + 1 + peekSteps)) points[j].isPeek = true
        }
    }

    fun nearestPathDistanceSq(): Double = points.minOfOrNull { it.pos.distanceToSqr(playerPosition) } ?: Double.MAX_VALUE

    private fun subdivide(positions: List<Vec3>): List<Vec3> {
        if (positions.size < 2) return positions
        val result = arrayListOf(positions.first())
        for (i in 0 until positions.lastIndex) {
            val p0 = positions.getOrElse(i - 1) { positions[i] }
            val p1 = positions[i]
            val p2 = positions[i + 1]
            val p3 = positions.getOrElse(i + 2) { positions[i + 1] }
            val steps = (p1.distanceTo(p2) / SUBDIVISION_STEP).toInt().coerceAtLeast(1)
            for (step in 1..steps) result.add(catmullRom(p0, p1, p2, p3, step.toDouble() / steps))
        }
        return result
    }

    private fun catmullRom(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, t: Double): Vec3 {
        val t2 = t * t
        val t3 = t2 * t
        val a = p1.scale(2.0)
        val b = p2.subtract(p0).scale(t)
        val c = p0.scale(2.0).subtract(p1.scale(5.0)).add(p2.scale(4.0)).subtract(p3).scale(t2)
        val d = p1.scale(3.0).subtract(p0).subtract(p2.scale(3.0)).add(p3).scale(t3)
        return a.add(b).add(c).add(d).scale(0.5)
    }

    companion object {
        private const val SUBDIVISION_STEP = 0.5
        private const val CURVE_RADIUS = 8.0
        private const val ANCHOR_Y_OFFSET = -1.0
        private const val ANCHOR_FORWARD = 0.7
        private const val CONTROL_SCALE = 0.5
        private const val TANGENT_LOOKAHEAD = 1.5
        private const val NEAR_WIDTH = 4f
        private const val FAR_WIDTH = 3f
        private const val PEEK_DISTANCE = 4.0
        private const val STANDING_EYE_HEIGHT = 1.62
        private const val BEZIER_STEPS = 16

        private fun isWater(pos: Vec3): Boolean = mc.level?.getFluidState(BlockPos.containing(pos))?.`is`(FluidTags.WATER) == true

        private fun nearestPointOnLine(p: Vec3, a: Vec3, b: Vec3): Vec3 {
            val ab = b.subtract(a)
            val len = ab.lengthSqr()
            if (len < 1e-9) return a
            val t = (p.subtract(a).dot(ab) / len).coerceIn(0.0, 1.0)
            return a.add(ab.scale(t))
        }

        /** Line of sight from the player's eyes, within 150 blocks. */
        fun canBeSeen(pos: Vec3, viewDistance: Double = 150.0): Boolean {
            val player = mc.player ?: return false
            val level = mc.level ?: return false
            val eye = player.eyePosition
            if (eye.distanceTo(pos) >= viewDistance) return false
            val hit = level.clip(ClipContext(eye, pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
            return hit.type == HitResult.Type.MISS
        }
    }
}

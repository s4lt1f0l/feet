package com.feet.features.impl.render

import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onSend
import com.feet.FeetMod
import com.feet.utils.itemId
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.File
import java.io.FileWriter
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import com.feet.features.Module
import com.feet.utils.Colors
import com.feet.utils.render.BillboardRect
import com.feet.utils.render.drawBillboard
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.network.chat.Style
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player
import java.util.Locale
import java.util.Optional
import kotlin.math.abs
import kotlin.math.roundToInt

object MobHealthBars : Module(
    name = "Mob Health Bars",
    description = "Draws a health bar above every mob. Uses SkyBlock nametag HP when available, vanilla health otherwise."
) {
    private val barsSection by SectionSetting("Bars")
    private val range by NumberSetting("Range", 32, 4..128, 1, desc = "Max distance to draw bars.", unit = " blocks")
    private val scale by NumberSetting("Scale", 1.0, 0.25..3.0, 0.05, desc = "Size of the bar and text.")
    private val heightOffset by NumberSetting("Height Offset", 0.3, -1.0..2.0, 0.05, desc = "Extra height above the mob (or its SkyBlock nametag).", unit = " blocks")
    private val showNumbers by BooleanSetting("Show Numbers", true, desc = "Shows current/max HP above the bar.")
    private val indicatorSection by SectionSetting("Indicators")
    private val showEffectGlyphs by BooleanSetting("Show Effect Glyphs", true, desc = "Appends ᛤ / ✯ after the HP text when the effect is active.")
    private val twilightColor by ColorSetting("Twilight Color", Colors.MINECRAFT_DARK_PURPLE, desc = "Bar color while Twilight Arrow Poison is active.")
    private val recordNametags by BooleanSetting("Record Nametags", true, desc = "Debug: logs every changed armor stand nametag near you (text + colors) and your Shuriken throws to config/feet/nametag-log.jsonl, to find how Hypixel marks Shuriken hits.")
    private val shurikenColor by ColorSetting("Shuriken Color", Colors.MINECRAFT_AQUA, desc = "Bar color while Extremely Real Shuriken is active.")
    private val bothColor by ColorSetting("Both Color", Colors.MINECRAFT_BLUE, desc = "Bar color while both Twilight and Shuriken are active.")

    private const val TWILIGHT = 1
    private const val SHURIKEN = 2
    private const val TWILIGHT_GLYPH = 'ᛤ'
    private const val SHURIKEN_GLYPH = '✯'
    private const val AQUA_RGB = 0x55FFFF

    private class Hp(val current: Double, val max: Double, val standTop: Double?)

    /** mob entity id -> HP parsed from the nearest SkyBlock nametag stand. Rebuilt every tick. */
    private var nametagHp: Map<Int, Hp> = emptyMap()
    /** mob entity id -> TWILIGHT/SHURIKEN flags found on nearby nametag stands. Rebuilt every tick. */
    private var effects: Map<Int, Int> = emptyMap()
    /** Highest HP seen per mob, for nametags that only show current HP (dungeons). */
    private val maxSeen = HashMap<Int, Double>()

    // "100/100❤", "1.2k/5k❤", "1.2M❤" (current only)
    private val hpRegex = Regex("""([\d.,]+[kKmMbB]?)(?:/([\d.,]+[kKmMbB]?))?❤""")
    private val formatCodes = Regex("§.")

    // ---- Record Nametags ----
    private val nametagLog = File(FeetMod.configFile, "nametag-log.jsonl")
    /** stand id -> last logged name */
    private val loggedNames = HashMap<Int, String>()

    private fun logLine(obj: JsonObject) {
        obj.addProperty("t", System.currentTimeMillis())
        runCatching { FileWriter(nametagLog, Charsets.UTF_8, true).use { it.write(obj.toString() + "\n") } }
    }

    /** Text segments with their resolved color (hex) and the raw string, so glyph + color can be read back. */
    private fun segments(name: Component): JsonArray {
        val out = JsonArray()
        name.visit(FormattedText.StyledContentConsumer<Unit> { style, seg ->
            out.add(JsonObject().apply {
                addProperty("text", seg)
                style.color?.let { addProperty("color", String.format(Locale.ROOT, "%06X", it.value)) }
                if (style.isBold) addProperty("bold", true)
                style.font?.let { addProperty("font", it.toString()) }
            })
            Optional.empty()
        }, Style.EMPTY)
        return out
    }

    private fun logStand(stand: ArmorStand, name: Component, mobs: List<LivingEntity>) {
        val text = name.string
        if (loggedNames.put(stand.id, text) == text) return
        val mob = nearestMob(stand, mobs)?.first
        logLine(JsonObject().apply {
            addProperty("type", "nametag"); addProperty("stand", stand.id); addProperty("name", text)
            add("segments", segments(name))
            addProperty("x", stand.x); addProperty("y", stand.y); addProperty("z", stand.z)
            if (mob != null) { addProperty("mob", mob.id); addProperty("mobType", BuiltInRegistries.ENTITY_TYPE.getKey(mob.type).path) }
            addProperty("flags", effectFlags(name))
        })
    }

    init {
        onSend<ServerboundUseItemPacket> {
            mc.execute {
                if (!recordNametags) return@execute
                val id = mc.player?.mainHandItem?.itemId ?: return@execute
                if (id.contains("SHURIKEN")) logLine(JsonObject().apply { addProperty("type", "use"); addProperty("item", id) })
            }
        }
        on<TickEvent.End> { scanNametags() }
        on<LevelEvent.Load> { maxSeen.clear(); nametagHp = emptyMap(); effects = emptyMap(); loggedNames.clear() }

        on<RenderExtractEvent> {
            val level = mc.level ?: return@on
            val player = mc.player ?: return@on
            val partial = mc.deltaTracker.getGameTimeDeltaPartialTick(false)
            val rangeSq = range.toDouble() * range

            for (entity in level.entitiesForRendering()) {
                if (entity !is LivingEntity || entity is Player || entity is ArmorStand) continue
                if (!entity.isAlive || entity.isDeadOrDying) continue
                if (entity.distanceToSqr(player) > rangeSq) continue

                val tag = nametagHp[entity.id]
                if (tag == null && entity.isInvisible) continue // invisible mobs without an HP nametag: no bar

                val current = tag?.current ?: entity.health.toDouble()
                val max = tag?.max ?: entity.maxHealth.toDouble()
                if (max <= 0) continue
                val pct = (current / max).coerceIn(0.0, 1.0).toFloat()

                val pos = entity.getPosition(partial)
                val mobTop = pos.y + entity.bbHeight
                // Stand top is from last tick; offset by this mob's interpolation delta so it doesn't jitter.
                val top = tag?.standTop?.let { maxOf(mobTop, it + (pos.y - entity.y)) } ?: mobTop
                val anchor = pos.add(0.0, top - pos.y + heightOffset, 0.0)

                val flags = effects[entity.id] ?: 0

                drawBar(anchor, pct, flags, barText(current, max, flags))
            }
        }
    }

    private fun barText(current: Double, max: Double, flags: Int): String? {
        val glyphs = if (showEffectGlyphs && flags != 0) buildString {
            if (flags and TWILIGHT != 0) append("§5").append(TWILIGHT_GLYPH)
            if (flags and SHURIKEN != 0) append("§b").append(SHURIKEN_GLYPH)
        } else ""
        val numbers = if (showNumbers) "${format(current)}/${format(max)}" else ""
        return when {
            numbers.isEmpty() && glyphs.isEmpty() -> null
            glyphs.isEmpty() -> numbers
            numbers.isEmpty() -> glyphs
            else -> "$numbers $glyphs"
        }
    }

    /** Effect color replaces the HP gradient entirely while active. */
    private fun fillColor(pct: Float, flags: Int): Int = when (flags) {
        TWILIGHT or SHURIKEN -> bothColor.rgba
        TWILIGHT -> twilightColor.rgba
        SHURIKEN -> shurikenColor.rgba
        else -> healthColor(pct)
    }

    private fun RenderExtractEvent.drawBar(anchor: net.minecraft.world.phys.Vec3, pct: Float, flags: Int, text: String?) {
        val s = scale.toFloat()
        val w = 0.5f * s       // half width
        val h = 0.07f * s      // bar height
        val b = 0.02f * s      // border
        val fillEnd = -w + 2 * w * pct

        val frame = 0xFF000000.toInt()
        val rects = buildList {
            // border (4 strips, no overlap with the inside)
            add(BillboardRect(-w - b, -b, w + b, 0f, frame))
            add(BillboardRect(-w - b, h, w + b, h + b, frame))
            add(BillboardRect(-w - b, 0f, -w, h, frame))
            add(BillboardRect(w, 0f, w + b, h, frame))
            if (pct > 0f) add(BillboardRect(-w, 0f, fillEnd, h, fillColor(pct, flags)))
            if (pct < 1f) add(BillboardRect(fillEnd, 0f, w, h, 0xFF3A3A3A.toInt()))
        }
        drawBillboard(anchor, rects, text, h + b + 0.03f * s, s * 0.8f, depth = true)
    }

    /** red (0) -> yellow (0.5) -> green (1) */
    private fun healthColor(pct: Float): Int {
        val r: Int
        val g: Int
        if (pct < 0.5f) { r = 255; g = (255 * pct * 2).roundToInt() }
        else { r = (255 * (1 - pct) * 2).roundToInt(); g = 255 }
        return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or 0x40
    }

    private fun scanNametags() {
        val level = mc.level ?: return
        val player = mc.player ?: return
        val scanRangeSq = (range + 8.0).let { it * it }

        val mobs = ArrayList<LivingEntity>()
        // stand, plain name (no format codes), effect flags
        val stands = ArrayList<Triple<ArmorStand, String, Int>>()
        for (e in level.entitiesForRendering()) {
            if (e.distanceToSqr(player) > scanRangeSq) continue
            if (e is ArmorStand) {
                val component = e.customName ?: continue
                val name = component.string
                val flags = effectFlags(component)
                if ('❤' in name || flags != 0) stands.add(Triple(e, name.replace(formatCodes, ""), flags))
            } else if (e is LivingEntity && e !is Player && e.isAlive) mobs.add(e)
        }

        if (recordNametags) {
            for (e in level.entitiesForRendering()) {
                if (e is ArmorStand && e.distanceToSqr(player) <= scanRangeSq) logStand(e, e.customName ?: continue, mobs)
            }
            if (loggedNames.size > 2048) loggedNames.clear()
        }

        val hpResult = HashMap<Int, Hp>()
        val effectResult = HashMap<Int, Int>()
        val bestScore = HashMap<Int, Double>()
        for ((stand, name, flags) in stands) {
            val (mob, cost) = nearestMob(stand, mobs) ?: continue
            if (flags != 0) effectResult.merge(mob.id, flags, Int::or)

            val match = hpRegex.findAll(name).lastOrNull() ?: continue
            val current = parseNumber(match.groupValues[1]) ?: continue
            val explicitMax = match.groupValues[2].takeIf { it.isNotEmpty() }?.let(::parseNumber)

            if (cost >= (bestScore[mob.id] ?: Double.MAX_VALUE)) continue
            bestScore[mob.id] = cost

            val max = explicitMax ?: maxOf(current, maxSeen[mob.id] ?: 0.0).also { maxSeen[mob.id] = it }
            // vanilla nametag sits ~0.5 above the stand's box; leave room for its text
            hpResult[mob.id] = Hp(current, max, stand.y + stand.bbHeight + 0.75)
        }

        if (maxSeen.size > 512) maxSeen.keys.retainAll(mobs.mapTo(HashSet()) { it.id })
        nametagHp = hpResult
        effects = effectResult
    }

    /** Nearest mob under the stand: horizontally close, stand between mob feet and a bit above its head. */
    private fun nearestMob(stand: ArmorStand, mobs: List<LivingEntity>): Pair<LivingEntity, Double>? {
        var best: LivingEntity? = null
        var bestCost = Double.MAX_VALUE
        for (mob in mobs) {
            val dx = mob.x - stand.x
            val dz = mob.z - stand.z
            val horiz = dx * dx + dz * dz
            if (horiz > 1.5 * 1.5) continue
            val dy = stand.y - mob.y
            if (dy < -1.0 || dy > mob.bbHeight + 3.0) continue
            val cost = horiz + abs(dy - mob.bbHeight) * 0.25
            if (cost < bestCost) { bestCost = cost; best = mob }
        }
        return best?.let { it to bestCost }
    }

    /**
     * Twilight Arrow Poison = ᛤ (any color, the glyph is unique). Extremely Real Shuriken = aqua ✯;
     * color is required because dungeon starred mobs use a gold ✯. Handles both Component styles
     * and legacy § codes inside literal text.
     */
    private fun effectFlags(name: Component): Int {
        var flags = 0
        name.visit(FormattedText.StyledContentConsumer<Unit> { style, seg ->
            var color = style.color?.value
            var i = 0
            while (i < seg.length) {
                val c = seg[i]
                if (c == '§' && i + 1 < seg.length) {
                    when (val code = seg[i + 1].lowercaseChar()) {
                        'r' -> color = null
                        in "0123456789abcdef" -> color = if (code == 'b') AQUA_RGB else -1 // only aqua matters
                    }
                    i += 2
                    continue
                }
                if (c == TWILIGHT_GLYPH) flags = flags or TWILIGHT
                else if (c == SHURIKEN_GLYPH && color == AQUA_RGB) flags = flags or SHURIKEN
                i++
            }
            Optional.empty()
        }, Style.EMPTY)
        return flags
    }

    private fun parseNumber(raw: String): Double? {
        val s = raw.replace(",", "")
        if (s.isEmpty()) return null
        val mult = when (s.last()) {
            'k', 'K' -> 1e3
            'm', 'M' -> 1e6
            'b', 'B' -> 1e9
            else -> 1.0
        }
        val num = if (mult != 1.0) s.dropLast(1) else s
        return num.toDoubleOrNull()?.times(mult)
    }

    private fun format(v: Double): String = when {
        v >= 1e9 -> String.format(Locale.ROOT, "%.1fB", v / 1e9)
        v >= 1e6 -> String.format(Locale.ROOT, "%.1fM", v / 1e6)
        v >= 1e4 -> String.format(Locale.ROOT, "%.1fk", v / 1e3)
        else -> v.roundToInt().toString()
    }.replace(".0", "")
}

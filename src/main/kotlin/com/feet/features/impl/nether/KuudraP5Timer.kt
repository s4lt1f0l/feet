package com.feet.features.impl.nether

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.features.Module
import com.feet.utils.ServerUtils
import com.feet.utils.modMessage
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundBossEventPacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.network.protocol.game.ClientboundRespawnPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.world.BossEvent
import net.minecraft.world.entity.Relative
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.cubemob.MagmaCube
import net.minecraft.world.phys.Vec3
import java.io.File
import java.io.FileWriter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Countdown title until P5 starts = the server teleporting you into Kuudra's lair (to about (-101.5, 6, -105.7)).
 *
 * Timing sources, best first (from 31 logged runs, see RECAP section 18):
 * 1. DROP: the server drops you from the top platform to y≈23. The lair teleport follows exactly 100 server ticks later.
 *    The drop is remembered even if it came a little before the boss bar anchor.
 * 2. KUUDRA: Kuudra first seen above y=100 after the anchor → lair ~96 ticks later (±2). Used when you were already down.
 * 3. BAR: Kuudra boss bar reaching 25% → ~100 ticks (spread ~3s). Shown as "(est.)".
 *
 * Counted in server ticks (Hypixel's per-tick ping packets), so TPS lag stretches it correctly. Both the drop and the
 * lair teleport reach you equally late, so no ping offset is needed for the moment you see the teleport.
 * Every transition is recorded to config/feet/kuudra-p5-log.jsonl.
 */
object KuudraP5Timer : Module(
    name = "Kuudra P5 Timer",
    description = "Title countdown until you're teleported into Kuudra's lair (P5). Times from your drop teleport, with fallbacks."
) {

    override val areas = setOf(Island.Kuudra)
    private val timingSection by SectionSetting("Timing")
    private val dropTicks by NumberSetting("Ticks After Drop", 100, 60..140, 1, desc = "Server ticks from being dropped to y≈23 until the lair teleport (measured: 100).", unit = " ticks")
    private val riseTicks by NumberSetting("Ticks After Kuudra Rise", 96, 60..140, 1, desc = "Fallback: server ticks from Kuudra first going above y=100 until the lair teleport (measured: 94-98).", unit = " ticks")
    private val transitionTicks by NumberSetting("Ticks After 25%", 100, 40..200, 1, desc = "Last fallback: server ticks from the Kuudra boss bar reaching 25% (rough, ±1.5s).", unit = " ticks")
    private val serverSideZero by BooleanSetting("Server-Side Zero", false, desc = "End half your ping early (the server-side moment) instead of when you see the teleport.")
    private val displaySection by SectionSetting("Display")
    private val endOnDetect by BooleanSetting("End On Detect", true, desc = "Switch to \"P5!\" as soon as the lair teleport happens, even if the countdown isn't done.")
    private val showTitle by BooleanSetting("Show Title", true, desc = "Shows the countdown as a big centered title.")
    private val loggingSection by SectionSetting("Logging")
    private val record by BooleanSetting("Record", true, desc = "Records each transition (ticks, teleports, Kuudra, Elle lines) to config/feet/kuudra-p5-log.jsonl.")
    private val chatSummary by BooleanSetting("Chat Summary", true, desc = "Prints the real lair teleport vs the prediction in chat after each transition.")

    private const val THRESHOLD = 0.2501f
    private const val CANCEL_BELOW = 0.249f
    private const val CANCEL_WINDOW = 40 // ticks: bar dropping further this soon = no P5 (lower tier)
    private const val JUMP_MIN_TICKS = 50
    private const val JUMP_DIST = 12.0
    private const val BIG_TELEPORT = 4.0
    private const val DROP_MIN_DIST = 10.0
    private const val DROP_MEMORY_TICKS = 60 // a drop this long before the bar anchor still counts
    private const val KUUDRA_RISE_Y = 100.0

    private val logFile = File(FeetMod.configFile, "kuudra-p5-log.jsonl")

    // ---- server tick clock (written on netty thread) ----
    @Volatile private var serverTicks = 0L
    @Volatile private var lastServerTickMs = 0L

    // ---- boss bars (netty thread) ----
    private val barNames = ConcurrentHashMap<UUID, String>()
    private val barProgress = ConcurrentHashMap<UUID, Float>()

    /** Last own drop teleport (absolute server tick), remembered outside a run. */
    @Volatile private var lastDropTick: Long? = null

    private enum class Source(val label: String) { DROP("drop"), KUUDRA("kuudra rise"), BAR("boss bar") }

    // ---- current transition ----
    private class Run(val anchorTick: Long, val anchorMs: Long, val pingAvg: Int, val tps: Float) {
        val events = JsonArray()
        val teleports = ArrayList<Pair<Long, Long>>() // serverTicks after anchor, ms after anchor
        var source = Source.BAR
        var targetTick = 0L // absolute server tick of the predicted lair teleport
        var jumpTick: Long? = null
        var lairTick: Long? = null // ticks after anchor
        var lairMs: Long? = null
        var zeroMs: Long? = null
        var endClientTick: Long? = null
        var lastKuudraPos: Vec3? = null
        var kuudraRiseSeen = false
    }

    @Volatile private var run: Run? = null
    private var clientTick = 0L
    private var kuudra: MagmaCube? = null

    init {
        on<TickEvent.Server> {
            serverTicks++
            lastServerTickMs = System.currentTimeMillis()
        }

        on<LevelEvent.Load> {
            barNames.clear(); barProgress.clear(); kuudra = null; lastDropTick = null
            run?.let { finish(it, "world change") }
        }

        onReceive<ClientboundBossEventPacket> {
            dispatch(object : ClientboundBossEventPacket.Handler {
                override fun add(id: UUID, name: Component, progress: Float, color: BossEvent.BossBarColor, overlay: BossEvent.BossBarOverlay, darkenScreen: Boolean, playMusic: Boolean, createWorldFog: Boolean) {
                    barNames[id] = name.string
                    barProgress[id] = progress
                }
                override fun updateName(id: UUID, name: Component) { barNames[id] = name.string }
                override fun remove(id: UUID) { barNames.remove(id); barProgress.remove(id) }
                override fun updateProgress(id: UUID, progress: Float) {
                    val prev = barProgress.put(id, progress) ?: return
                    if (barNames[id]?.contains("Kuudra") != true) return
                    onKuudraBar(prev, progress)
                }
            })
        }

        onReceive<ClientboundSystemChatPacket> {
            if (overlay()) return@onReceive
            val text = content().string
            if (!text.contains("[NPC] Elle")) return@onReceive
            val r = run ?: return@onReceive
            val tick = serverTicks
            val ms = System.currentTimeMillis()
            mc.execute { if (run === r) event(r, "elle", tick, ms) { addProperty("text", text.substringAfter(": ")) } }
        }

        onReceive<ClientboundPlayerPositionPacket> {
            val tick = serverTicks
            val ms = System.currentTimeMillis()
            val player = mc.player ?: return@onReceive
            val from = player.position()
            val c = change()
            val rel = relatives()
            val to = Vec3(
                if (Relative.X in rel) from.x + c.position().x else c.position().x,
                if (Relative.Y in rel) from.y + c.position().y else c.position().y,
                if (Relative.Z in rel) from.z + c.position().z else c.position().z,
            )
            val dist = from.distanceTo(to)
            val isDrop = dist >= DROP_MIN_DIST && from.y > 50 && to.y in 20.0..26.0
            val isLair = dist >= DROP_MIN_DIST && to.y < 8.0 && Relative.Y !in rel
            if (isDrop && LocationUtils.isCurrentArea(Island.Kuudra)) lastDropTick = tick
            val r = run ?: return@onReceive
            mc.execute {
                if (run !== r) return@execute
                if (dist >= BIG_TELEPORT) r.teleports.add((tick - r.anchorTick) to (ms - r.anchorMs))
                event(r, "teleport", tick, ms) {
                    add("from", vec(from)); add("to", vec(to)); addProperty("dist", round(dist))
                    addProperty("big", dist >= BIG_TELEPORT)
                    addProperty("relatives", rel.joinToString { it.name })
                    if (isDrop) addProperty("drop", true)
                    if (isLair) addProperty("lair", true)
                }
                if (isDrop) retarget(r, Source.DROP, tick + dropTicks, tick, ms)
                if (isLair && r.lairTick == null) {
                    r.lairTick = tick - r.anchorTick
                    r.lairMs = ms - r.anchorMs
                }
            }
        }

        onReceive<ClientboundSetTitleTextPacket> {
            val r = run ?: return@onReceive
            val tick = serverTicks
            val ms = System.currentTimeMillis()
            val t = text().string
            mc.execute { if (run === r) event(r, "server_title", tick, ms) { addProperty("text", t) } }
        }

        onReceive<ClientboundRespawnPacket> {
            val r = run ?: return@onReceive
            val tick = serverTicks
            val ms = System.currentTimeMillis()
            mc.execute { if (run === r) event(r, "respawn", tick, ms) {} }
        }

        on<TickEvent.End> {
            clientTick++
            val r = run ?: return@on
            val player = mc.player ?: return@on
            val now = System.currentTimeMillis()
            trackKuudra(r, now)
            event(r, "tick", serverTicks, now) {
                add("pos", vec(player.position()))
                kuudra?.let { add("kuudra", vec(it.position())) }
                addProperty("remainingMs", remainingMs(r))
                addProperty("source", r.source.name)
            }
            if (r.zeroMs == null && remainingMs(r) <= 0) {
                r.zeroMs = now - r.anchorMs
                event(r, "predicted_zero", serverTicks, now) { addProperty("source", r.source.name) }
            }
            if (r.endClientTick == null && r.zeroMs != null && r.lairTick != null) r.endClientTick = clientTick + 60 // 3s after
            val end = r.endClientTick
            if (end != null && clientTick >= end) finish(r, "done")
            else if (now - r.anchorMs > 20_000) finish(r, "timeout")
        }

        on<RenderExtractEvent> {
            if (!showTitle) return@on
            val r = run ?: return@on
            val rem = if (endOnDetect && r.lairMs != null) minOf(remainingMs(r), 0) else remainingMs(r)
            val sinceAnchor = System.currentTimeMillis() - r.anchorMs
            if (rem <= 0 && sinceAnchor - minOf(r.zeroMs ?: Long.MAX_VALUE, r.lairMs ?: Long.MAX_VALUE) > 1000) return@on
            val title = if (rem <= 0) "§a§lP5!" else {
                val color = when {
                    r.source == Source.BAR -> "§7"
                    rem > 3000 -> "§c"
                    rem > 1500 -> "§e"
                    else -> "§a"
                }
                val est = if (r.source == Source.BAR) " §8(est.)" else ""
                "${color}P5 in ${String.format(Locale.ROOT, "%.2f", rem / 1000.0)}s$est"
            }
            mc.gui.hud.setTimes(0, 4, 2)
            mc.gui.hud.setTitle(Component.literal(title))
        }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        run?.let { finish(it, "module disabled") }
        DungeonTracking.release(this)
        super.onDisable()
    }

    /** Netty thread. */
    private fun onKuudraBar(prev: Float, progress: Float) {
        val tick = serverTicks
        val ms = System.currentTimeMillis()
        val r = run
        if (r == null) {
            if (prev > THRESHOLD && progress <= THRESHOLD && LocationUtils.isCurrentArea(Island.Kuudra)) {
                val nr = Run(tick, ms, ServerUtils.averagePing, ServerUtils.averageTps)
                val drop = lastDropTick
                mc.execute { start(nr, prev, progress, drop) }
            }
        } else if (progress < CANCEL_BELOW && tick - r.anchorTick < CANCEL_WINDOW) {
            mc.execute { if (run === r) { run = null } } // lower tier: bar keeps dropping, no P5
        }
    }

    /** Switches to a better timing source. Never downgrades (DROP > KUUDRA > BAR). */
    private fun retarget(r: Run, source: Source, target: Long, tick: Long, ms: Long) {
        if (source.ordinal > r.source.ordinal || (source == r.source && source != Source.BAR)) return
        val old = r.source
        r.source = source
        r.targetTick = target
        r.zeroMs = null
        event(r, "retarget", tick, ms) { addProperty("from", old.name); addProperty("to", source.name); addProperty("targetTicks", target - r.anchorTick) }
    }

    private fun trackKuudra(r: Run, now: Long) {
        val level = mc.level ?: return
        if (kuudra?.isRemoved != false) kuudra = level.entitiesForRendering().firstOrNull {
            it is MagmaCube && it.size == 30 && it.getAttributeBaseValue(Attributes.MAX_HEALTH) == 100000.0
        } as MagmaCube?
        val k = kuudra ?: return
        val pos = k.position()
        if (!r.kuudraRiseSeen && pos.y > KUUDRA_RISE_Y) {
            r.kuudraRiseSeen = true
            event(r, "kuudra_rise", serverTicks, now) { add("pos", vec(pos)) }
            retarget(r, Source.KUUDRA, serverTicks + riseTicks, serverTicks, now)
        }
        val last = r.lastKuudraPos
        r.lastKuudraPos = pos
        if (last == null || r.jumpTick != null) return
        val ticks = serverTicks - r.anchorTick
        val horiz = Math.hypot(pos.x - last.x, pos.z - last.z)
        if (ticks >= JUMP_MIN_TICKS && horiz > JUMP_DIST) {
            r.jumpTick = ticks
            event(r, "kuudra_jump", serverTicks, now) { add("from", vec(last)); add("to", vec(pos)); addProperty("horiz", round(horiz)) }
        }
    }

    /** Milliseconds until the predicted lair teleport, interpolated between server tick packets. */
    private fun remainingMs(r: Run): Long {
        val sinceTick = (System.currentTimeMillis() - lastServerTickMs).coerceIn(0, 50)
        val offset = if (serverSideZero) ServerUtils.averagePing / 2 else 0
        return (r.targetTick - serverTicks) * 50 - sinceTick - offset
    }

    private fun start(r: Run, prev: Float, progress: Float, drop: Long?) {
        run?.let { finish(it, "re-anchored") }
        run = r
        r.targetTick = r.anchorTick + transitionTicks
        event(r, "anchor", r.anchorTick, r.anchorMs) {
            addProperty("pingAvg", r.pingAvg); addProperty("tps", r.tps)
            addProperty("barPrev", prev); addProperty("bar", progress)
            addProperty("transitionTicks", transitionTicks); addProperty("dropTicks", dropTicks); addProperty("riseTicks", riseTicks)
            addProperty("serverSideZero", serverSideZero)
        }
        // Dropped shortly before the bar hit 25%: time from that drop.
        if (drop != null && r.anchorTick - drop in 0..DROP_MEMORY_TICKS) {
            retarget(r, Source.DROP, drop + dropTicks, drop, r.anchorMs)
        }
    }

    private fun finish(r: Run, reason: String) {
        if (run === r) run = null
        val predictedTicks = r.targetTick - r.anchorTick
        val errorTicks = r.lairTick?.let { it - predictedTicks }
        val summary = JsonObject().apply {
            addProperty("type", "summary")
            addProperty("t", System.currentTimeMillis())
            addProperty("anchor", "bossbar25")
            addProperty("source", r.source.name)
            addProperty("reason", reason)
            addProperty("pingAvg", r.pingAvg)
            addProperty("tps", r.tps)
            addProperty("predictedTicks", predictedTicks)
            addProperty("lairTicks", r.lairTick)
            addProperty("lairMs", r.lairMs)
            addProperty("errorTicks", errorTicks)
            addProperty("kuudraJumpTicks", r.jumpTick)
            addProperty("predictedZeroMs", r.zeroMs)
            add("bigTeleports", JsonArray().apply {
                r.teleports.forEach { (t, ms) -> add(JsonObject().apply { addProperty("ticks", t); addProperty("ms", ms) }) }
            })
        }
        if (record) runCatching {
            FileWriter(logFile, Charsets.UTF_8, true).buffered().use { w ->
                for (e in r.events) { w.write(e.toString()); w.newLine() }
                w.write(summary.toString()); w.newLine()
            }
        }
        if (chatSummary) {
            val err = errorTicks?.let { e ->
                val c = if (kotlin.math.abs(e) <= 2) "§a" else if (kotlin.math.abs(e) <= 10) "§e" else "§c"
                "$c${if (e >= 0) "+" else ""}${e}t (${e * 50}ms)"
            } ?: "§7no lair teleport"
            modMessage("§7P5 timer (${r.source.label}): lair §f${r.lairTick?.let { "${it}t" } ?: "?"}§7, predicted §f${predictedTicks}t§7, error $err §7($reason)")
        }
    }

    private inline fun event(r: Run, type: String, tick: Long, ms: Long, build: JsonObject.() -> Unit) {
        if (!record) return
        r.events.add(JsonObject().apply {
            addProperty("type", type)
            addProperty("t", ms)
            addProperty("serverTick", tick - r.anchorTick)
            addProperty("ms", ms - r.anchorMs)
            build()
        })
    }

    private fun vec(v: Vec3) = JsonArray().apply { add(round(v.x)); add(round(v.y)); add(round(v.z)) }
    private fun round(d: Double) = Math.round(d * 1000) / 1000.0
}

package com.feet.features.kuudra

import com.feet.ui.settings.RenderableSetting.Companion.withDependency
import com.feet.ui.settings.SectionSetting
import com.feet.ui.settings.BooleanSetting
import com.feet.ui.settings.ColorSetting
import com.feet.ui.settings.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.features.Module
import com.feet.utils.render.Color
import com.feet.utils.render.drawTracer
import com.feet.utils.render.textDim
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.PartyUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundBossEventPacket
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.world.BossEvent
import net.minecraft.world.entity.Relative
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.entity.monster.cubemob.MagmaCube
import net.minecraft.world.phys.Vec3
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
 */
object KuudraP5Timer : Module(
    name = "P5 Timer",
    description = "Countdown until you're teleported into Kuudra's lair (P5). Times from your drop teleport, with fallbacks."
) {

    override val areas = setOf(Island.Kuudra)
    // Lair teleport timing, fixed from kuudra-p5-log.jsonl (77 runs, error = lair - predicted):
    // drop +100 (59 runs: 36x 0, 23x +1), Kuudra rise +97 (4 runs: -1..+2, was 96), bar 25% +110 (4 runs: -15..+31, was 100).
    private const val DROP_TICKS = 100L
    private const val RISE_TICKS = 97L
    private const val BAR_TICKS = 110L

    private const val UNPLACED = -10000

    private val displaySection by SectionSetting("Display")
    private val countdownHud by HUD(
        "P5 Countdown",
        "Movable countdown until the P5 lair teleport.",
        x = UNPLACED, y = UNPLACED, scale = 2f,
    ) { example ->
        centerCountdownHud()
        textDim(if (example) "§eP5 in 2.45s" else countdownText() ?: return@HUD 0 to 0, 0, 0)
    }

    private fun centerCountdownHud() {
        if (countdownHud.x > UNPLACED / 2) return
        val w = mc.font.width("P5 in 2.45s") * countdownHud.scale
        countdownHud.x = ((mc.window.guiScaledWidth - w) / 2f).toInt().coerceAtLeast(0)
        countdownHud.y = (mc.window.guiScaledHeight * 0.38f).toInt()
    }
    private val peekSection by SectionSetting("Peek Tracer")
    private val peekTracer by BooleanSetting("Peek Tracer", true, desc = "In P5 (lair), draws a line to Kuudra the whole time. Hidden behind blocks.")
    private val tracerColor by ColorSetting("Tracer Color", Color(255, 170, 0), desc = "Color of the peek tracer.").withDependency { peekTracer }
    private val tracerThickness by NumberSetting("Tracer Thickness", 3.0, 1.0..10.0, 0.5, desc = "Width of the peek tracer.").withDependency { peekTracer }
    private val dangerSection by SectionSetting("Danger")
    private val dangerHud by HUD("P5 Danger", "In P5 (lair), while the ground below you (even mid-air) is a colored warning block, time until it resets.") { example ->
        textDim(if (example) "§cDANGER §f1.2s" else dangerText() ?: return@HUD 0 to 0, 0, 0)
    }
    private val dangerSound by BooleanSetting("Danger Sound", true, desc = "Plays a sound when the ground below you becomes a warning block (you step onto one, or one appears under you).")
    private val soloSection by SectionSetting("Solo DPS")
    private val soloHud by HUD("Solo DPS", "In P5 (lair), while only one player is alive (the others FINAL KILLED or disconnected), that player's average DPS on Kuudra: his HP lost since the lair (or since going solo) ÷ time. Stays 5s after the solo ends.") { example ->
        textDim(if (example) "§cSolo DPS §7Player §f13.42M/s" else soloText() ?: return@HUD 0 to 0, 0, 0)
    }

    private const val THRESHOLD = 0.2501f
    private const val CANCEL_BELOW = 0.249f
    private const val CANCEL_WINDOW = 40 // ticks: bar dropping further this soon = no P5 (lower tier)
    private const val DROP_MIN_DIST = 10.0
    private const val DROP_MEMORY_TICKS = 60 // a drop this long before the bar anchor still counts
    private const val KUUDRA_RISE_Y = 100.0
    // Lair warning ground, from kuudra-p5-log.jsonl (33 lair runs): terracotta green → lime → yellow → orange → red,
    // ~16 server ticks per color, red resets to the floor block after ~15 ⇒ a block is dangerous for ~79 ticks.
    // Overlapping zones restart a block at green or set it straight to a later color, so time from the current color.
    private val DANGER_PHASES = listOf(DyeColor.GREEN, DyeColor.LIME, DyeColor.YELLOW, DyeColor.ORANGE, DyeColor.RED)
        .map { Blocks.DYED_TERRACOTTA.pick(it) }
    private const val PHASE_TICKS = 16
    private const val DANGER_TICKS = 79
    private const val LAIR_MAX_Y = 30 // updates above this are the arena overhead, not the lair floor

    // ---- server tick clock (written on netty thread) ----
    @Volatile private var serverTicks = 0L
    @Volatile private var lastServerTickMs = 0L

    // ---- boss bars (netty thread) ----
    private val barNames = ConcurrentHashMap<UUID, String>()
    private val barProgress = ConcurrentHashMap<UUID, Float>()

    /** Last own drop teleport (absolute server tick), remembered outside a run. */
    @Volatile private var lastDropTick: Long? = null

    private enum class Source { DROP, KUUDRA, BAR }

    // ---- current transition ----
    private class Run(val anchorTick: Long, val anchorMs: Long) {
        var source = Source.BAR
        var targetTick = 0L // absolute server tick of the predicted lair teleport
        var lairTick: Long? = null // ticks after anchor
        var lairMs: Long? = null
        var zeroMs: Long? = null
        var endClientTick: Long? = null
        var kuudraRiseSeen = false
    }

    @Volatile private var run: Run? = null
    private var clientTick = 0L
    private var kuudra: MagmaCube? = null
    /** Set by the lair teleport, cleared on world change. */
    @Volatile private var inLair = false
    /** Lair warning blocks: packed BlockPos → (phase index, server tick the block got that color). Netty thread writes. */
    private val dangerBlocks = ConcurrentHashMap<Long, Pair<Int, Long>>()
    private var wasInDanger = false

    // ---- Solo DPS ----
    // From chat logs (671 runs): P4/P5 deaths print "<name> was FINAL KILLED by Kuudra!" (no respawn); the last player's
    // death prints only the ghost line. "Why isn't he dying?" is Infernal only, ~10s before Elle's lair line.
    private val FINAL_KILL = Regex("^(\\w{1,16}) was FINAL KILLED by ")
    private val GHOST = Regex("^☠ (\\w{1,16}) (.+?) and became a ghost")
    private val RECONNECTED = Regex("^☠ (\\w{1,16}) reconnected")
    private const val RUN_START = "[NPC] Elle: Okay adventurers, I will go and fish up Kuudra!"
    private const val FINAL_STAGE = "[NPC] Elle: What's happening? Why isn't he dying?"
    /** P5 Kuudra: 25,000 entity HP = 240M real HP (Odin KuudraInfo, IQ). */
    private const val P5_HP_SCALE = 9600.0
    private const val SOLO_HOLD_MS = 5000L

    /** Players in this run: visible real players seen, plus names from death lines. */
    private val team = HashSet<String>()
    private val dead = HashSet<String>()
    private val disconnected = HashSet<String>()
    private var finalStage = false
    private var p5Hit = false
    private var lastKuudraId = -1
    private var lastKuudraHp = 0f

    private class Solo(val name: String) {
        var startTick = -1L // server tick the DPS clock started, -1 = not yet
        var startHp = 0f
        var hp = 0f
        var endTick: Long? = null
        var endMs: Long? = null
    }
    private var solo: Solo? = null

    init {
        on<TickEvent.Server> {
            serverTicks++
            lastServerTickMs = System.currentTimeMillis()
        }

        on<LevelEvent.Load> {
            barNames.clear(); barProgress.clear(); kuudra = null; lastDropTick = null; inLair = false
            dangerBlocks.clear(); wasInDanger = false
            resetSolo()
            run?.let { finish(it) }
        }

        on<MessageEvent.Chat> {
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) return@on
            val msg = PartyUtils.clean(message)
            if (msg == RUN_START) resetSolo()
            if (msg == FINAL_STAGE) finalStage = true
            if (msg == "KUUDRA DOWN!") endSolo()
            FINAL_KILL.find(msg)?.let { team += it.groupValues[1]; dead += it.groupValues[1] }
            GHOST.find(msg)?.let {
                val name = selfOr(it.groupValues[1])
                team += name
                if (it.groupValues[2] == "disconnected") disconnected += name
                else if (finalStage) dead += name // no respawn now, and the last player's death has no FINAL KILLED line
            }
            RECONNECTED.find(msg)?.let { disconnected -= selfOr(it.groupValues[1]) }
        }

        on<TickEvent.End> { trackSolo() }

        // Lair warning ground: remember when each block got its current color.
        onReceive<ClientboundBlockUpdatePacket> { trackDanger(pos, blockState) }
        onReceive<ClientboundSectionBlocksUpdatePacket> { runUpdates { pos, state -> trackDanger(pos, state) } }
        on<TickEvent.End> {
            val inDanger = dangerTicksLeft() != null
            if (inDanger && !wasInDanger && dangerSound) playSoundAtPlayer(SoundEvents.NOTE_BLOCK_BASS.value(), 1f, 0.6f)
            wasInDanger = inDanger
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
            if (isLair && LocationUtils.isCurrentArea(Island.Kuudra)) inLair = true
            val r = run ?: return@onReceive
            mc.execute {
                if (run !== r) return@execute
                if (isDrop) retarget(r, Source.DROP, tick + DROP_TICKS)
                if (isLair && r.lairTick == null) {
                    r.lairTick = tick - r.anchorTick
                    r.lairMs = ms - r.anchorMs
                }
            }
        }

        on<TickEvent.End> {
            clientTick++
            val r = run ?: return@on
            if (mc.player == null) return@on
            val now = System.currentTimeMillis()
            trackKuudra(r)
            if (r.zeroMs == null && remainingMs(r) <= 0) r.zeroMs = now - r.anchorMs
            if (r.endClientTick == null && r.zeroMs != null && r.lairTick != null) r.endClientTick = clientTick + 60 // 3s after
            val end = r.endClientTick
            if (end != null && clientTick >= end) finish(r)
            else if (now - r.anchorMs > 20_000) finish(r)
        }

        on<RenderExtractEvent> {
            if (!peekTracer || !inLair) return@on
            if (kuudra?.isRemoved != false) kuudra = findKuudra()
            val k = kuudra ?: return@on
            drawTracer(k.boundingBox.center, tracerColor, depth = true, thickness = tracerThickness.toFloat())
        }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        run?.let { finish(it) }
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
                val nr = Run(tick, ms)
                val drop = lastDropTick
                mc.execute { start(nr, drop) }
            }
        } else if (progress < CANCEL_BELOW && tick - r.anchorTick < CANCEL_WINDOW) {
            mc.execute { if (run === r) { run = null } } // lower tier: bar keeps dropping, no P5
        }
    }

    /** Switches to a better timing source. Never downgrades (DROP > KUUDRA > BAR). */
    private fun retarget(r: Run, source: Source, target: Long) {
        if (source.ordinal > r.source.ordinal || (source == r.source && source != Source.BAR)) return
        r.source = source
        r.targetTick = target
        r.zeroMs = null
    }

    /** Netty thread. */
    private fun trackDanger(pos: BlockPos, state: BlockState) {
        if (!inLair || pos.y >= LAIR_MAX_Y) return
        val phase = DANGER_PHASES.indexOf(state.block)
        if (phase < 0) dangerBlocks.remove(pos.asLong())
        else if (dangerBlocks[pos.asLong()]?.first != phase) dangerBlocks[pos.asLong()] = phase to serverTicks
    }

    /**
     * Server ticks (fractional, interpolated between tick packets) until the first non-air block below any part of your hitbox (most urgent column)
     * stops being a warning block. Null when it isn't one or you're not in the lair.
     */
    private fun dangerTicksLeft(): Double? {
        if (!inLair) return null
        val level = mc.level ?: return null
        val player = mc.player ?: return null
        // Every block column under your hitbox (up to 4 at an edge/corner), most urgent wins.
        val box = player.boundingBox
        var best: Double? = null
        for (x in Math.floor(box.minX + 1e-3).toInt()..Math.floor(box.maxX - 1e-3).toInt())
            for (z in Math.floor(box.minZ + 1e-3).toInt()..Math.floor(box.maxZ - 1e-3).toInt()) {
                val left = columnTicksLeft(level, BlockPos.MutableBlockPos(x, player.blockY, z)) ?: continue
                if (best == null || left < best) best = left
            }
        return best
    }

    private fun columnTicksLeft(level: net.minecraft.world.level.Level, pos: BlockPos.MutableBlockPos): Double? {
        while (pos.y > level.minY && level.getBlockState(pos).isAir) pos.move(0, -1, 0)
        val phase = DANGER_PHASES.indexOf(level.getBlockState(pos).block)
        if (phase < 0) return null
        // Colored before we saw it (e.g. already there when you landed): assume its color just started.
        val since = dangerBlocks[pos.asLong()]?.takeIf { it.first == phase }?.second ?: serverTicks
        val elapsed = serverTicks - since + (System.currentTimeMillis() - lastServerTickMs).coerceIn(0, 50) / 50.0
        return (DANGER_TICKS - phase * PHASE_TICKS - elapsed).coerceAtLeast(0.0)
    }

    private fun selfOr(name: String) = if (name == "You") mc.player?.name?.string ?: name else name

    private fun resetSolo() {
        team.clear(); dead.clear(); disconnected.clear()
        finalStage = false; p5Hit = false; lastKuudraId = -1; solo = null
    }

    private fun endSolo() {
        val s = solo ?: return
        if (s.endTick != null) return
        s.endTick = serverTicks
        s.endMs = System.currentTimeMillis()
    }

    /**
     * Every client tick in Kuudra. Solo = exactly one team player not FINAL KILLED / dead in P5 / disconnected.
     * The DPS clock starts at the lair teleport or the first P5 HP drop (whichever comes first), or when going solo
     * if P5 already started. Kuudra's HP only drops from the solo player's hits then, so his HP loss = their damage.
     */
    private fun trackSolo() {
        if (!LocationUtils.isCurrentArea(Island.Kuudra)) return
        val level = mc.level ?: return
        val player = mc.player ?: return
        team += player.name.string
        // Real players only (Hypixel NPCs use version 2 UUIDs); invisible ones are ghosts or Watchdog bots.
        for (p in level.players()) if (p.uuid.version() == 4 && !p.isInvisible) team += p.name.string
        if (!finalStage) return
        if (kuudra?.isRemoved != false) kuudra = findKuudra()
        val k = kuudra ?: return
        val hp = k.health
        if (k.id != lastKuudraId) { lastKuudraId = k.id; lastKuudraHp = hp; return }
        val prev = lastKuudraHp
        lastKuudraHp = hp
        val dropped = hp < prev
        val firstDrop = dropped && !p5Hit
        if (dropped) p5Hit = true
        val alone = team.filter { it !in dead && it !in disconnected }.singleOrNull()
        val s = solo ?: (if (alone != null) Solo(alone).also { solo = it } else return)
        if (s.endTick != null) return
        if (alone != s.name) return endSolo() // the solo player died, or someone reconnected
        if (s.startTick < 0) {
            if (!inLair && !p5Hit) return
            if (firstDrop) { s.startTick = serverTicks - 1; s.startHp = prev } else { s.startTick = serverTicks; s.startHp = hp }
        }
        s.hp = hp
        if (hp <= 0f) endSolo()
    }

    private fun soloText(): String? {
        val s = solo ?: return null
        if (s.startTick < 0) return null
        val endMs = s.endMs
        if (endMs != null && System.currentTimeMillis() - endMs > SOLO_HOLD_MS) return null
        val ticks = ((s.endTick ?: serverTicks) - s.startTick).coerceAtLeast(1)
        val dps = (s.startHp - s.hp) * P5_HP_SCALE / (ticks / 20.0)
        return "§cSolo DPS §7${s.name} §f${String.format(Locale.US, "%.2f", dps / 1e6)}M/s"
    }

    private fun countdownText(): String? {
        val r = run ?: return null
        // lair teleport detected = P5 now, even if the countdown isn't done
        val rem = if (r.lairMs != null) minOf(remainingMs(r), 0) else remainingMs(r)
        val sinceAnchor = System.currentTimeMillis() - r.anchorMs
        if (rem <= 0 && sinceAnchor - minOf(r.zeroMs ?: Long.MAX_VALUE, r.lairMs ?: Long.MAX_VALUE) > 1000) return null
        return if (rem <= 0) "§a§lP5!" else {
            val color = when {
                r.source == Source.BAR -> "§7"
                rem > 3000 -> "§c"
                rem > 1500 -> "§e"
                else -> "§a"
            }
            val est = if (r.source == Source.BAR) " §8(est.)" else ""
            "${color}P5 in ${String.format(Locale.ROOT, "%.2f", rem / 1000.0)}s$est"
        }
    }

    private fun dangerText(): String? {
        val ticks = dangerTicksLeft() ?: return null
        return "§cDANGER §f${String.format(Locale.US, "%.1f", ticks / 20.0)}s"
    }

    private fun findKuudra(): MagmaCube? = mc.level?.entitiesForRendering()?.firstOrNull {
        it is MagmaCube && it.size == 30 && it.getAttributeBaseValue(Attributes.MAX_HEALTH) == 100000.0
    } as MagmaCube?

    private fun trackKuudra(r: Run) {
        if (kuudra?.isRemoved != false) kuudra = findKuudra()
        val k = kuudra ?: return
        if (!r.kuudraRiseSeen && k.position().y > KUUDRA_RISE_Y) {
            r.kuudraRiseSeen = true
            retarget(r, Source.KUUDRA, serverTicks + RISE_TICKS)
        }
    }

    /** Milliseconds until the predicted lair teleport, interpolated between server tick packets. */
    private fun remainingMs(r: Run): Long {
        val sinceTick = (System.currentTimeMillis() - lastServerTickMs).coerceIn(0, 50)
        return (r.targetTick - serverTicks) * 50 - sinceTick
    }

    private fun start(r: Run, drop: Long?) {
        run?.let { finish(it) }
        run = r
        r.targetTick = r.anchorTick + BAR_TICKS
        // Dropped shortly before the bar hit 25%: time from that drop.
        if (drop != null && r.anchorTick - drop in 0..DROP_MEMORY_TICKS) {
            retarget(r, Source.DROP, drop + DROP_TICKS)
        }
    }

    private fun finish(r: Run) {
        if (run === r) run = null
    }
}

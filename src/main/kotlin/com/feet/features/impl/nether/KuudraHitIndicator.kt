package com.feet.features.impl.nether

import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.StringSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.events.core.onSend
import com.feet.features.Module
import com.feet.utils.ServerUtils
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import net.minecraft.sounds.SoundEvents
import com.feet.utils.itemId
import com.feet.utils.itemlist.NeuStacks
import com.feet.utils.modMessage
import com.feet.utils.sendCommand
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.network.protocol.game.ServerboundPunchPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.cubemob.MagmaCube
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.HitResult
import net.minecraft.world.level.ClipContext
import java.util.Locale

/**
 * Own-hit indicators for Kuudra. Hypixel sends no debuff info for Kuudra (no effects, no nametag glyph,
 * no damage packets), so both are inferred client-side and timed locally:
 *
 * - Ice Spray (5s freeze): your Ice Spray Wand click counts as a cast unless a failure chat line follows
 *   (cooldown / blocks in the way / mystical force). Hit = Kuudra's hitbox intersects the spray cone:
 *   30° half-angle from your feet, 7.5 blocks long (Ice Spray log: hits ≤30.12°, misses ≥30.34°; stationary
 *   hits ≤7.28, misses ≥7.62 blocks).
 * - Twilight Arrow Poison (20s): an arrow spawned right after your bow shot, next to you, that vanishes
 *   within 3 blocks of Kuudra's hitbox = hit (hits log: 297 arrows ≤2.61, then a gap, misses ≥4.46).
 *   Only counts if Twilight Arrow Poison was in your inventory when you fired.
 * Durations and detection are fixed from those logs; timers start half your ping after the click.
 * - Last Breath: local chat line "x N" per shot that hits (misses ignored, max 1 per shot). Shot = RELEASE_USE_ITEM
 *   holding LAST_BREATH; arrows spawning 0..14 ticks later are matched by [lbArrowOf] (max 2 per shot). Hit = Kuudra's synced HP drops (every arrow hit / fero proc
 *   in supplies + build = 1 HP) within [HP_MATCH_TICKS] of your arrow vanishing near him, while no other player's arrow
 *   vanished near him then (strict), or a fero proc sound at your feet. Arrows that left tracking range far away use the
 *   tick the forward sim reaches the box. Box geometry alone (crossed / near / predicted) never counts.
 */
object KuudraHitIndicator : Module(
    name = "Hit Indicator",
    description = "HUD timers for your own Ice Spray freeze (5s) and Twilight Arrow Poison (20s) hits on Kuudra, and Last Breath hit messages."
) {

    override val areas = setOf(Island.Kuudra)
    private val hitAlert by BooleanSetting("Hit Alert", true, desc = "Big \"FROZEN!\" / \"POISONED!\" title when your Ice Spray or Twilight arrow lands, and \"SPRAY FAILED\" if a cast didn't go off.")
    private val endingWarning by BooleanSetting("Ending Warning", true, desc = "Big title when the freeze has 1s left or the poison 3s left, so you can recast.")
    private val alertSound by BooleanSetting("Alert Sound", true, desc = "Play a sound with each title.")
    private val onlyInKuudra by BooleanSetting("Only In Kuudra", true, desc = "Hide the HUD outside Kuudra.")
    private val lastBreath by BooleanSetting("Last Breath", true, desc = "Local chat message when your Last Breath arrow hits Kuudra (x1, x2, ...). Only during supplies + build (until Elle says the Ballista is ready). Misses are ignored. Hit = Kuudra lost HP when your arrow vanished near him (not counted if a party arrow landed then) or a fero proc. Only you see it.")
    private val lbResetAfter by NumberSetting("Last Breath Reset After", 10, 1..60, 1, desc = "Last Breath hit counter goes back to 0 after this many seconds without a hit.", unit = "s").withDependency { lastBreath }
    private val lbPartyChat by BooleanSetting("Last Breath Party Chat", false, desc = "Also sends each Last Breath hit to party chat automatically. Auto-sending chat on events is against Hypixel rules: ban risk, your choice. Messages are queued 1 second apart, none skipped.").withDependency { lastBreath }
    private val lbText by StringSetting("Last Breath Text", "Last Breath hit Kuudra x{n}", 64, desc = "Text for the local and party chat hit message. {n} = hit count. Keep {n} for party chat: Hypixel blocks the same message twice in a row.", placeholder = "Last Breath hit Kuudra x{n}").withDependency { lastBreath }

    private val hud by HUD("Kuudra Hits", "Ice Spray freeze and Twilight timers on Kuudra.") { example ->
        if (example) {
            val (w1, h1) = textDim("§bFreeze §f3.2s §a✔", 0, 0)
            val (w2, _) = textDim("§5Twilight §f14.1s", 0, h1 + 1)
            return@HUD maxOf(w1, w2) to (h1 * 2 + 1)
        }
        if (onlyInKuudra && !LocationUtils.isCurrentArea(Island.Kuudra)) return@HUD 0 to 0
        val now = System.currentTimeMillis()
        val l1 = line("§bFreeze", freezeEnd, now) + flash(sprayFlash, now)
        val l2 = line("§5Twilight", twilightEnd, now) + flash(arrowFlash, now)
        val (w1, h1) = textDim(l1, 0, 0)
        val (w2, _) = textDim(l2, 0, h1 + 1)
        maxOf(w1, w2) to (h1 * 2 + 1)
    }

    /** Arrow poisons in your inventory. Next shot uses the first one in inventory order (hotbar 1-9, then main inventory). */
    private val poisonHud by HUD("Arrow Poisons", "Twilight / Toxic Arrow Poison count in your inventory. Outline + ▶ = the one your next arrow uses (first in inventory order).") { example ->
        if (!example && onlyInKuudra && !LocationUtils.isCurrentArea(Island.Kuudra)) return@HUD 0 to 0
        val counts = HashMap<String, Int>()
        var first: String? = null
        if (example) { counts[POISON_ID] = 32; counts[TOXIC_ID] = 64; first = POISON_ID }
        else {
            val inv = mc.player?.inventory ?: return@HUD 0 to 0
            for (i in 0 until 36) {
                val st = inv.getItem(i)
                val id = st.itemId
                if (id != POISON_ID && id != TOXIC_ID) continue
                counts.merge(id, st.count, Int::plus)
                if (first == null) first = id
            }
        }
        val w = 84
        POISONS.forEachIndexed { i, (id, label) ->
            val y = i * 18
            val n = counts[id] ?: 0
            if (id == first) outline(0, y, w, 18, 0xFFFFFF55.toInt())
            item(NeuStacks.stack(id), 1, y + 1)
            if (n == 0) fill(1, y + 1, 17, y + 17, 0xA0000000.toInt())
            val text = if (n == 0) "§8$label 0" else (if (id == first) "§e▶ " else "") + "$label §f$n"
            textDim(text, 20, y + 5)
        }
        w to POISONS.size * 18
    }

    // ---- Alerts ----
    private val alert = ScreenAlert()

    /** Movable title for hit / ending alerts. Starts centered, a bit above the crosshair. */
    private val alertHud by HUD(
        "Kuudra Hit Alerts", "Big titles for your Ice Spray / Twilight hits and when they are about to run out.",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) alert.renderCalloutPreview(this, "FROZEN!", "Ice Spray · 5s", FREEZE_COLOR)
        else if (!alert.render(this)) return@HUD 0 to 0
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    private fun centerAlertHud() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = (mc.window.guiScaledHeight * 0.22f).toInt()
    }

    private const val UNPLACED = -10000
    private const val FREEZE_COLOR = 0x55FFFF
    private const val POISON_COLOR = 0xAA00FF
    private const val WARN_COLOR = 0xFFAA00
    private const val FAIL_COLOR = 0xFF5555
    private const val FREEZE_WARN_MS = 1_000L
    private const val TWILIGHT_WARN_MS = 3_000L

    /** End time the ending warning already fired for (so each timer warns once). */
    private var warnedFreezeEnd = 0L
    private var warnedTwilightEnd = 0L

    private fun callout(title: String, subtitle: String, color: Int, sound: net.minecraft.sounds.SoundEvent, pitch: Float = 1f) {
        alert.showCallout(title, subtitle, color)
        if (alertSound) playSoundAtPlayer(sound, 1f, pitch)
    }

    private fun checkEndingWarnings() {
        if (!endingWarning) return
        val now = System.currentTimeMillis()
        val freezeLeft = freezeEnd - now
        if (freezeLeft in 1..FREEZE_WARN_MS && warnedFreezeEnd != freezeEnd) {
            warnedFreezeEnd = freezeEnd
            callout("FREEZE ENDING", "1s left · recast Ice Spray", WARN_COLOR, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f)
        }
        val poisonLeft = twilightEnd - now
        if (poisonLeft in 1..TWILIGHT_WARN_MS && warnedTwilightEnd != twilightEnd) {
            warnedTwilightEnd = twilightEnd
            callout("POISON ENDING", "3s left · shoot Twilight again", WARN_COLOR, SoundEvents.NOTE_BLOCK_PLING.value(), 1.2f)
        }
    }

    private const val FREEZE_MS = 5_000L
    private const val TWILIGHT_MS = 20_000L
    private const val SPRAY_RANGE = 7.5
    private const val SPRAY_ANGLE = 30f
    private const val ARROW_MARGIN = 3.0
    /** Server arrows hit entity boxes grown by 0.3; a bit more for client/server drift. */
    private const val ARROW_BOX_GROW = 0.5
    /** Arrow removed farther than this from you = probably left the server's tracking range, not a hit/landing. */
    private const val FAR_REMOVE = 40.0
    /** Fero sound counts up to this many ticks after a Last Breath arrow vanished (ping delay), and this close to you. */
    private const val FERO_WINDOW = 10
    private const val FERO_RANGE = 3.0
    /** An HP drop and an arrow vanishing match within this many ticks (one server tick's packets can split across client ticks). */
    private const val HP_MATCH_TICKS = 2
    /** Far arrows: HP drop within this many ticks of the simulated arrival tick. */
    private const val HP_FAR_TICKS = 5
    /** Arrows vanishing this close to Kuudra's box count as "near him" (own: can match a drop; others': block the match). */
    private const val HP_ARROW_RANGE = 5.0

    private const val POISON_ID = "TWILIGHT_ARROW_POISON"
    private const val TOXIC_ID = "TOXIC_ARROW_POISON"
    private val POISONS = listOf(POISON_ID to "§5Twilight", TOXIC_ID to "§2Toxic")
    private const val SPRAY_ID = "ICE_SPRAY_WAND"
    private val sprayFailRegex = Regex("mystical force|blocks in the way|on cooldown|enough mana", RegexOption.IGNORE_CASE)

    private var kuudra: MagmaCube? = null
    private var clientTick = 0L

    @Volatile private var freezeEnd = 0L
    @Volatile private var twilightEnd = 0L
    /** short-lived "✔ / ✘ / no poison" note after a cast or arrow result: text to expiry ms. */
    private var sprayFlash: Pair<String, Long>? = null
    private var arrowFlash: Pair<String, Long>? = null

    // ---- Ice Spray ----
    private class Cast(val ms: Long, val tick: Long, val hit: Boolean, val prevFreezeEnd: Long)
    private var lastCast: Cast? = null

    // ---- Twilight ----
    private class Shot(val tick: Long, val ms: Long, val poison: Boolean, var arrows: Int = 0)
    private var lastShot: Shot? = null
    private class Tracked(val shot: Shot, var pos: Vec3)
    private val arrows = HashMap<Int, Tracked>()

    // ---- Last Breath ----
    private const val LB_ID = "LAST_BREATH"
    /** Arrows appearing this many ticks after a release belong to it. */
    private const val ARROW_SPAWN_TICKS = 14
    /** An arrow whose spawn data names you counts up to this far from your eyes (fast arrow + late spawn packet). */
    private const val LB_SELF_RANGE = 16.0
    /** The volley's 2nd arrow: max ticks after the 1st, and max distance from where the 1st spawned (logged: always 0.00). */
    private const val LB_SECOND_TICKS = 12
    private const val LB_SECOND_RANGE = 0.5
    private const val BALLISTA_READY = "Ballista is finally ready"
    /** Supplies + build phase of this run (see the Elle chat handler); Last Breath shots only count then. */
    private var lbPhase = false
    private var lbBallistaReady = false
    /** [lastRemoveTick]: when one of this shot's arrows last vanished (fero sound window). [fero]: a proc was already credited to it. */
    private class LbShot(val tick: Long) {
        var hit = false; var lastRemoveTick = -1000L; var arrows = 0; var fero = false
        /** This shot's first arrow (spawn data names you): where/when it spawned; the 2nd arrow spawns at the same spot. */
        var firstPos: Vec3? = null; var firstTick = -1000L
    }
    /** Own Last Breath arrow vanished near Kuudra: an HP drop with tick in [from]..[to] can be this shot's hit. */
    private class LbRemove(val shot: LbShot, val from: Long, val to: Long, var used: Boolean = false)
    private class HpDrop(val tick: Long, val amount: Float)
    private val lbRemoves = ArrayList<LbRemove>()
    private val hpDrops = ArrayList<HpDrop>()
    private var lastKuudraHp = -1f
    /** Other players' arrows (id → last position) and ticks when one vanished near Kuudra (strict match blocker). */
    private val otherArrows = HashMap<Int, Vec3>()
    private val otherRemoves = ArrayList<Long>()
    /** [crossed]: the client's own copy of the arrow flew through Kuudra's box on some tick. */
    private class LbArrow(val shot: LbShot, var prev: Vec3, var pos: Vec3, var vel: Vec3, var crossed: Boolean = false)
    /** Newest shot: new arrows are matched to it. */
    private var lbShot: LbShot? = null
    /**
     * Every shot whose arrows may still be flying. Far shots fly 1.5–3s and you often fire again meanwhile:
     * with only [lbShot] kept, the newer (still arrowless) shot hid the older one and its fero proc was dropped.
     */
    private val lbShots = ArrayList<LbShot>()
    private val lbArrows = HashMap<Int, LbArrow>()
    private var lbHits = 0
    private var lbLastHitMs = 0L
    private var lbLastPartyMs = 0L
    private val lbPartyQueue = ArrayDeque<String>()

    init {
        on<LevelEvent.Load> {
            kuudra = null; arrows.clear(); lastShot = null; lastCast = null
            lbArrows.clear(); lbShot = null; lbShots.clear(); lbHits = 0; lbPartyQueue.clear()
            lbPhase = false; lbBallistaReady = false
            lbRemoves.clear(); hpDrops.clear(); otherArrows.clear(); otherRemoves.clear(); lastKuudraHp = -1f
            freezeEnd = 0; twilightEnd = 0; sprayFlash = null; arrowFlash = null
        }

        on<TickEvent.End> {
            clientTick++
            checkEndingWarnings()
            sendQueuedParty()
            if (!LocationUtils.isCurrentArea(Island.Kuudra)) {
                kuudra = null; lbArrows.clear(); lbShots.clear(); lbRemoves.clear(); hpDrops.clear(); otherArrows.clear(); otherRemoves.clear()
                return@on
            }
            val level = mc.level ?: return@on
            if (kuudra?.isRemoved != false) {
                kuudra = level.entitiesForRendering().firstOrNull {
                    it is MagmaCube && it.size == 30 && it.getAttributeBaseValue(Attributes.MAX_HEALTH) == 100000.0
                } as MagmaCube?
                lastKuudraHp = -1f
            }
            // Kuudra's HP is synced entity data: every arrow hit / fero proc in supplies + build takes exactly 1.
            kuudra?.let { k ->
                val hp = k.health
                if (lbPhase && lastKuudraHp > 0f && hp < lastKuudraHp) hpDrops += HpDrop(clientTick, lastKuudraHp - hp)
                lastKuudraHp = hp
            }
            for (e in otherArrows.entries) level.getEntity(e.key)?.let { e.setValue(it.position()) }
            val it = arrows.entries.iterator()
            while (it.hasNext()) {
                val (id, t) = it.next()
                val e = level.getEntity(id)
                if (e != null) t.pos = e.position()
                if (clientTick - t.shot.tick > 100) it.remove() // 5s: lost arrow
            }
            val lb = lbArrows.entries.iterator()
            while (lb.hasNext()) {
                val e = lb.next()
                val a = e.value
                level.getEntity(e.key)?.let { ent -> a.prev = a.pos; a.pos = ent.position(); a.vel = ent.deltaMovement }
                kuudra?.let { k -> if (!a.crossed && k.boundingBox.inflate(ARROW_BOX_GROW).clip(a.prev, a.pos).isPresent) a.crossed = true }
                if (clientTick - a.shot.tick > 100) lb.remove()
            }
            matchHpDrops()
            lbShots.removeAll { s ->
                val flying = lbArrows.values.any { it.shot === s } || lbRemoves.any { it.shot === s && it.to >= clientTick }
                val landed = s.lastRemoveTick >= 0 && clientTick - s.lastRemoveTick > FERO_WINDOW
                val noArrow = s.arrows == 0 && clientTick - s.tick > ARROW_SPAWN_TICKS + 1 // release that shot nothing
                (!flying && (landed || noArrow)) || clientTick - s.tick > 100
            }
        }

        onSend<ServerboundUseItemPacket> {
            val hand = hand
            mc.execute { onClick(hand) }
        }
        onSend<ServerboundPlayerActionPacket> {
            if (action != ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) return@onSend
            mc.execute {
                if (lastBreath && lbPhase && LocationUtils.isCurrentArea(Island.Kuudra) && mc.player?.mainHandItem?.itemId?.contains(LB_ID) == true) {
                    lbShot = LbShot(clientTick).also { lbShots += it }
                }
            }
        }
        onSend<ServerboundPunchPacket> {
            mc.execute { onClick(null) } // shortbows also fire on left click
        }

        // Last Breath detection runs from the run's first Elle line until the Ballista is ready (supplies + build).
        on<MessageEvent.Chat> {
            if (!message.startsWith("[NPC] Elle")) return@on
            if (message.contains(BALLISTA_READY)) { lbPhase = false; lbBallistaReady = true }
            else if (!lbBallistaReady) lbPhase = true
        }

        on<MessageEvent.Chat> {
            val c = lastCast ?: return@on
            if (clientTick - c.tick > 6 || !sprayFailRegex.containsMatchIn(message)) return@on
            // the click right before this failure didn't cast: undo it
            freezeEnd = c.prevFreezeEnd
            sprayFlash = "§7 (failed)" to System.currentTimeMillis() + 1000
            if (hitAlert && c.hit) callout("SPRAY FAILED", message.trim(), FAIL_COLOR, SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f)
            lastCast = null
        }

        onReceive<ClientboundAddEntityPacket> {
            val id = getId()
            val type = BuiltInRegistries.ENTITY_TYPE.getKey(getType()).path
            if (!type.contains("arrow")) return@onReceive
            val pos = Vec3(getX(), getY(), getZ())
            val vel = getMovement()
            val owner = getData()
            mc.execute {
                val player = mc.player ?: return@execute
                val s = lbShot
                val selfOwned = owner == player.id || owner == player.id + 1
                val distEye = pos.distanceTo(player.eyePosition)
                val matched = s != null && lbArrowOf(s, selfOwned, owner, pos, distEye)
                if (matched) {
                    lbArrows[id] = LbArrow(s!!, pos, pos, if (vel.lengthSqr() > 0.01) vel else player.lookAngle.scale(3.0))
                    s.arrows++
                    if (selfOwned && s.firstPos == null) { s.firstPos = pos; s.firstTick = clientTick }
                    return@execute
                }
                // Arrows naming you as shooter are never "another player's" (they used to block your own HP matches).
                if (lbPhase && !selfOwned && (otherPlayersArrow(owner) || distEye > 4.0)) otherArrows[id] = pos
                val shot = lastShot ?: return@execute
                if (clientTick - shot.tick !in 0..4) return@execute
                if (pos.distanceToSqr(player.eyePosition) > 4.0 * 4.0) return@execute
                shot.arrows++
                arrows[id] = Tracked(shot, pos)
            }
        }

        // Ferocity proc sound near you while your Last Breath arrows fly or just landed = sure hit (only with a proc).
        onReceive<ClientboundSoundPacket> {
            val name = getSound().value().location().path
            val pitch = getPitch()
            if (name != "entity.iron_golem.attack" && !(name == "entity.zombie.break_wooden_door" && pitch in 1.3f..1.36f)) return@onReceive
            val pos = Vec3(getX(), getY(), getZ())
            mc.execute {
                val player = mc.player ?: return@execute
                if (!lastBreath || !LocationUtils.isCurrentArea(Island.Kuudra)) return@execute
                // Oldest shot still in the air (or just landed) without a proc yet: procs come in the order arrows land.
                val s = lbShots.firstOrNull { !it.fero && inLbWindow(it) }
                val dist = pos.distanceTo(player.position())
                if (s == null || dist > FERO_RANGE) return@execute
                s.fero = true
                if (!s.hit) { s.hit = true; lastBreathHit() }
            }
        }

        onReceive<ClientboundRemoveEntitiesPacket> {
            val ids = entityIds().toIntArray()
            mc.execute {
                for (id in ids) {
                    lbArrows.remove(id)?.let { a ->
                        a.shot.lastRemoveTick = clientTick
                        val k = kuudra ?: return@let
                        // Geometry alone no longer counts: it only makes this arrow a candidate for Kuudra's HP drop.
                        val far = mc.player?.let { a.pos.distanceTo(it.eyePosition) > FAR_REMOVE } == true
                        val arrive = if (far) predictTicks(k, a) else null
                        when {
                            arrive != null -> lbRemoves += LbRemove(a.shot, clientTick + arrive - HP_FAR_TICKS, clientTick + arrive + HP_FAR_TICKS)
                            lbArrowHit(k, a) || distToBox(k, a.pos) <= HP_ARROW_RANGE ->
                                lbRemoves += LbRemove(a.shot, clientTick - HP_MATCH_TICKS, clientTick + HP_MATCH_TICKS)
                        }
                    }
                    otherArrows.remove(id)?.let { p ->
                        val k = kuudra
                        if (k != null && distToBox(k, p) <= HP_ARROW_RANGE) otherRemoves += clientTick
                    }
                    val t = arrows.remove(id) ?: continue
                    val k = kuudra ?: continue
                    val dist = distToBox(k, t.pos)
                    val hit = dist <= ARROW_MARGIN
                    if (!hit) continue
                    if (t.shot.poison) {
                        twilightEnd = t.shot.ms + comp() + TWILIGHT_MS
                        arrowFlash = "§a ✔" to System.currentTimeMillis() + 800
                        if (hitAlert) callout("POISONED!", "Twilight · 20s", POISON_COLOR, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f)
                    } else arrowFlash = "§c (no poison)" to System.currentTimeMillis() + 1500
                }
            }
        }
    }

    private fun onClick(hand: InteractionHand?) {
        if (!LocationUtils.isCurrentArea(Island.Kuudra)) return
        val player = mc.player ?: return
        val stack = if (hand == null) player.mainHandItem else player.getItemInHand(hand)
        val id = stack.itemId
        val now = System.currentTimeMillis()

        if (id == SPRAY_ID && hand != null) {
            // second click inside the cooldown = no cast (spam clicks come in pairs ~3 ticks apart)
            val prev = lastCast
            if (prev != null && now - prev.ms < 4500) return
            val k = kuudra
            val hit = k != null && sprayHits(k)
            val c = Cast(now, clientTick, hit, freezeEnd)
            lastCast = c
            if (hit) {
                freezeEnd = now + comp() + FREEZE_MS
                if (hitAlert) callout("FROZEN!", "Ice Spray · 5s", FREEZE_COLOR, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f)
            }
            sprayFlash = (if (hit) "§a ✔" else "§c ✘") to now + 1000
            return
        }

        if (id.contains("BOW")) {
            if (hand == null && lastShot?.let { clientTick - it.tick <= 1 } == true) return // use+punch same shot
            val poison = player.inventory.let { inv -> (0 until inv.containerSize).any { inv.getItem(it).itemId == POISON_ID } }
            lastShot = Shot(clientTick, now, poison)
        }
    }

    private fun lastBreathHit() {
        val now = System.currentTimeMillis()
        if (now - lbLastHitMs > lbResetAfter * 1000L) lbHits = 0
        lbHits++
        lbLastHitMs = now
        val text = lbText.ifBlank { "Last Breath hit Kuudra x{n}" }.replace("{n}", lbHits.toString())
        modMessage("§a$text")
        // Hypixel blocks the same message twice in a row and rate-limits chat → counter keeps text unique, queued 1s apart.
        if (lbPartyChat) { lbPartyQueue.addLast(text); sendQueuedParty() }
    }

    private fun sendQueuedParty() {
        val now = System.currentTimeMillis()
        if (lbPartyQueue.isEmpty() || now - lbLastPartyMs < 1000) return
        lbLastPartyMs = now
        sendCommand("pc ${lbPartyQueue.removeFirst()}")
    }

    /**
     * Could a removed Last Breath arrow have hit Kuudra:
     * - "crossed": the client's arrow flew through Kuudra's box on any tick (the remove packet comes a few ticks after the
     *   server hit, by then the client's arrow has flown on past him: far shots were missed by the old last-position check);
     * - "near": last position within [ARROW_MARGIN] of the box;
     * - "predicted": flying the arrow on from its last position (drag 0.99, gravity 0.05, stops at blocks) reaches the box.
     *   Up to ping + 3 ticks normally; up to 60 ticks when it vanished far from you (server stops sending arrows out of range).
     */
    private fun lbArrowHit(k: MagmaCube, a: LbArrow): Boolean =
        a.crossed || distToBox(k, a.pos) <= ARROW_MARGIN || predictTicks(k, a) != null

    /** Ticks until the arrow, flown on from its last position, reaches Kuudra's box; null = never (see [lbArrowHit]). */
    private fun predictTicks(k: MagmaCube, a: LbArrow): Int? {
        val player = mc.player ?: return null
        val level = mc.level ?: return null
        val box = k.boundingBox.inflate(ARROW_BOX_GROW)
        val maxTicks = if (a.pos.distanceTo(player.eyePosition) > FAR_REMOVE) 60 else ServerUtils.averagePing / 50 + 3
        var p = a.pos
        var v = a.pos.subtract(a.prev).takeIf { it.lengthSqr() > 0.01 } ?: a.vel
        repeat(maxTicks) { i ->
            val next = p.add(v)
            val block = level.clip(ClipContext(p, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
            val end = if (block.type == HitResult.Type.MISS) next else block.location
            if (box.clip(p, end).isPresent || box.contains(end)) return i + 1
            if (block.type != HitResult.Type.MISS) return null
            p = next
            v = v.scale(0.99).subtract(0.0, 0.05, 0.0)
        }
        return null
    }

    /**
     * Each HP drop, once [HP_MATCH_TICKS] have passed (an arrow's remove packet can come a tick after the HP update):
     * hit for up to (drop amount) of your shots whose arrow vanished near Kuudra around then, oldest first, unless another
     * player's arrow also vanished near him in that window (strict: the drop may be theirs, not counted).
     */
    private fun matchHpDrops() {
        val it = hpDrops.iterator()
        while (it.hasNext()) {
            val d = it.next()
            if (clientTick - d.tick < HP_MATCH_TICKS) continue
            it.remove()
            val own = lbRemoves.filter { !it.used && d.tick in it.from..it.to }
            val others = otherRemoves.count { Math.abs(it - d.tick) <= HP_MATCH_TICKS }
            if (own.isEmpty() || others > 0) continue
            own.forEach { it.used = true }
            own.map { it.shot }.distinct().sortedBy { it.tick }.take(maxOf(1, d.amount.toInt())).forEach { s ->
                if (!s.hit) { s.hit = true; lastBreathHit() }
            }
        }
        lbRemoves.removeAll { it.to < clientTick - HP_MATCH_TICKS - 1 }
        otherRemoves.removeAll { clientTick - it > HP_MATCH_TICKS * 2 + 2 }
    }

    /** A shot's arrow is flying, or one vanished ≤[FERO_WINDOW] ticks ago (sound/proc packets come ~ping later). */
    private fun inLbWindow(s: LbShot) = lbArrows.values.any { it.shot === s } || (s.lastRemoveTick >= 0 && clientTick - s.lastRemoveTick <= FERO_WINDOW)

    /**
     * Is this new arrow part of Last Breath shot [s]? From 10 days of spawn logs, a volley is always 2 arrows:
     * - the 1st names you as shooter, but often spawns 4–12 blocks from your eyes: yours up to [LB_SELF_RANGE] blocks away;
     * - the 2nd names no shooter and spawns at exactly the 1st one's spot, 0–10 ticks after it (515 of 515, never two).
     */
    private fun lbArrowOf(s: LbShot, selfOwned: Boolean, owner: Int, pos: Vec3, distEye: Double): Boolean {
        if (s.arrows >= 2) return false
        if (selfOwned) return clientTick - s.tick in 0..ARROW_SPAWN_TICKS && distEye <= LB_SELF_RANGE
        val first = s.firstPos ?: return false
        return !otherPlayersArrow(owner) && clientTick - s.firstTick <= LB_SECOND_TICKS && first.distanceTo(pos) <= LB_SECOND_RANGE
    }

    /** Spawn data of an arrow = shooter's entity id (0 = unknown; 1.8 servers send id + 1). */
    private fun otherPlayersArrow(owner: Int): Boolean {
        val player = mc.player ?: return false
        if (owner == 0 || owner == player.id || owner == player.id + 1) return false
        val level = mc.level ?: return false
        return level.getEntity(owner) is Player || level.getEntity(owner - 1) is Player
    }

    /** Rays across the cone from the feet; any ray reaching Kuudra's hitbox within range = hit. */
    private fun sprayHits(k: MagmaCube): Boolean {
        val player = mc.player ?: return false
        val origin = player.position()
        val box = k.boundingBox
        if (box.contains(origin) || box.contains(player.eyePosition)) return true
        val steps = 4
        for (i in -steps..steps) for (j in -steps..steps) {
            val dir = Vec3.directionFromRotation(player.xRot + SPRAY_ANGLE * j / steps, player.yRot + SPRAY_ANGLE * i / steps)
            if (box.clip(origin, origin.add(dir.scale(SPRAY_RANGE))).isPresent) return true
        }
        return false
    }

    private fun comp(): Long = ServerUtils.averagePing / 2L

    private fun line(label: String, end: Long, now: Long): String {
        val left = end - now
        return if (left > 0) "$label §f${String.format(Locale.ROOT, "%.1f", left / 1000.0)}s" else "$label §7—"
    }

    private fun flash(f: Pair<String, Long>?, now: Long) = if (f != null && f.second > now) f.first else ""

    private fun distToBox(k: MagmaCube, p: Vec3): Double = Math.sqrt(k.boundingBox.distanceToSqr(p))
}

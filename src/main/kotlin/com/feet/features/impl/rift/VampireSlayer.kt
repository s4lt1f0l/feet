package com.feet.features.impl.rift

// Ported from SkyHanni VampireSlayerFeatures (LGPL-2.1, see licenses/). Skull textures: SkyHanni-REPO Skulls.
import com.feet.FeetMod
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.events.EntityEvent
import com.feet.events.LevelEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.events.core.onSend
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.noControlCodes
import com.feet.utils.render.BoxStyle
import com.feet.utils.render.drawBeaconBeam
import com.feet.utils.render.drawLine
import com.feet.utils.render.drawStyledBox
import com.feet.utils.render.drawText
import com.feet.utils.render.drawTracer
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.feet.utils.texture
import net.minecraft.client.player.RemotePlayer
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.protocol.game.ServerboundAttackPacket
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Rift Vampire Slayer (Stillgore Château): STEAK!/TWINCLAWS titles, Blood Ichor / Killer Spring markers and a boss box.
 * A boss is tracked once you hit it. Everything is hidden behind blocks.
 */
object VampireSlayer : Module(
    name = "Vampire Slayer",
    description = "Vampire slayer helpers: STEAK!/TWINCLAWS titles, Blood Ichor and Killer Spring markers, boss box. Hidden behind blocks."
) {
    override val areas = setOf(Island.Rift)

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }

    private val bossSection by SectionSetting("Boss")
    private val steakAlert by BooleanSetting("Steak Alert", true, desc = "Title when a boss you hit can be steaked.")
    private val twinclawsTitle by BooleanSetting("Twinclaws Title", true, desc = "Title when Twinclaws is about to hit.")
    private val twinclawsDelay by NumberSetting("Twinclaws Delay", 0, 0..1000, 50, desc = "Waits this long before the Twinclaws title.", unit = "ms").withDependency { twinclawsTitle }
    private val highlightBoss by BooleanSetting("Highlight Boss", true, desc = "Box around the boss you hit.")
    private val bossColor by ColorSetting("Boss Color", Color(127, 0, 255, 0.5f), true, desc = "Boss box color.").withDependency { highlightBoss }
    private val steakColorOn by BooleanSetting("Steak Color", true, desc = "Box changes color when the boss can be steaked.").withDependency { highlightBoss }
    private val steakColor by ColorSetting("Can Steak Color", Color(255, 0, 88, 1f), true, desc = "Box color when the boss can be steaked.").withDependency { highlightBoss && steakColorOn }
    private val drawBossLine by BooleanSetting("Line To Boss", false, desc = "Line from your crosshair to the boss.")
    private val lineColor by ColorSetting("Line Color", Color(255, 0, 88, 1f), true, desc = "Boss line color.").withDependency { drawBossLine }
    private val lineWidth by NumberSetting("Line Width", 1.0, 1.0..10.0, 0.5, desc = "Boss line width.").withDependency { drawBossLine }

    private val ichorSection by SectionSetting("Blood Ichor")
    private val ichorHighlight by BooleanSetting("Highlight Ichor", true, desc = "Marks Blood Ichor.")
    private val ichorBeam by BooleanSetting("Ichor Beacon", true, desc = "Beacon beam at Blood Ichor.").withDependency { ichorHighlight }
    private val ichorColor by ColorSetting("Ichor Color", Color(100, 0, 88, 199 / 255f), true, desc = "Blood Ichor marker color.").withDependency { ichorHighlight }
    private val ichorLines by BooleanSetting("Ichor Lines", false, desc = "Line from the boss to the Blood Ichor.").withDependency { ichorHighlight }

    private val springSection by SectionSetting("Killer Spring")
    private val springHighlight by BooleanSetting("Highlight Spring", true, desc = "Marks Killer Springs.")
    private val springBeam by BooleanSetting("Spring Beacon", false, desc = "Beacon beam at Killer Springs.").withDependency { springHighlight }
    private val springColor by ColorSetting("Spring Color", Color(100, 0, 88, 199 / 255f), true, desc = "Killer Spring marker color.").withDependency { springHighlight }
    private val springLines by BooleanSetting("Spring Lines", false, desc = "Line from the boss to the Killer Spring.").withDependency { springHighlight }
    private val fixSoundSpam by BooleanSetting("Fix Spring Sound Spam", true, desc = "Plays the Killer Spring wither sound once per server tick instead of many times.")

    private const val MAX_DISTANCE = 20.0
    private const val ICHOR_HASH = "c0340923a6de4825a176813d133503eff186db0896e32b6704928c2a2bf68422"
    private const val SPRING_HASH = "77f7a7bc8ac86f23ca7bf98afeb76960227e1832fe209a3026f6ceb8bde74f54"
    private val steakRegex = Regex("""Bloodfiend .* [\d,]+/[\d,]+❤ ҉""")

    private enum class Effect(val label: String) { ICHOR("§4Ichor"), SPRING("§4Spring") }

    private class Boss(val entity: RemotePlayer) {
        val effects = LinkedHashMap<ArmorStand, Effect>()
        var canSteak = false
    }

    private val bosses = ArrayList<Boss>()
    private var lastTwinclaws = 0L
    @Volatile private var serverTicks = 0L
    @Volatile private var lastWitherTick = -1L

    init {
        on<LevelEvent.Load> { bosses.clear() }
        on<TickEvent.Server> { serverTicks++ }

        onSend<ServerboundAttackPacket> {
            if (!enabledHere()) return@onSend
            val entity = mc.level?.getEntity(entityId()) as? RemotePlayer ?: return@onSend
            if (!entity.name.string.noControlCodes.startsWith("Bloodfiend ")) return@onSend
            if (bosses.none { it.entity === entity }) bosses += Boss(entity)
        }

        on<EntityEvent.SetItemSlot> {
            val stand = entity as? ArmorStand ?: return@on
            if (slot != EquipmentSlot.HEAD || bosses.isEmpty()) return@on
            val url = stack.texture?.let { runCatching { String(Base64.getDecoder().decode(it)) }.getOrNull() } ?: return@on
            val effect = when {
                ICHOR_HASH in url -> Effect.ICHOR
                SPRING_HASH in url -> Effect.SPRING
                else -> return@on
            }
            bosses.filter { it.entity.distanceTo(stand) <= MAX_DISTANCE }.minByOrNull { it.entity.distanceTo(stand) }?.effects?.put(stand, effect)
        }

        on<EntityEvent.Remove> { bosses.forEach { it.effects.remove(entity) } }

        on<TickEvent.End> {
            val player = mc.player ?: return@on
            bosses.removeIf { it.entity.isRemoved || it.entity.distanceTo(player) > MAX_DISTANCE }
            if (bosses.isEmpty() || !enabledHere()) return@on
            val stands = mc.level?.entitiesForRendering()?.filterIsInstance<ArmorStand>()?.filter { it.hasCustomName() } ?: return@on
            for (boss in bosses) {
                val near = stands.filter { abs(it.x - boss.entity.x) < 3 && abs(it.z - boss.entity.z) < 3 && it.y - boss.entity.y in -1.0..4.0 }
                val nameTag = near.map { it.customName!!.string.noControlCodes }.firstOrNull { it.startsWith("Bloodfiend ") && "❤" in it }
                val canSteak = nameTag != null && steakRegex.containsMatchIn(nameTag)
                if (canSteak && !boss.canSteak && steakAlert) title("§c§lSTEAK!", 6)
                boss.canSteak = canSteak
                if (twinclawsTitle && stands.any { it.distanceTo(boss.entity) < 5 && "TWINCLAWS" in it.customName!!.string }) {
                    val now = System.currentTimeMillis()
                    if (now - lastTwinclaws >= 5000) {
                        lastTwinclaws = now
                        val delay = twinclawsDelay.toLong()
                        val showTicks = ((1750 - delay) / 50).toInt().coerceAtLeast(1)
                        if (delay <= 0) title("§6§lTWINCLAWS", showTicks)
                        else FeetMod.scope.launchDelayed(delay) { if (bosses.any { it === boss }) title("§6§lTWINCLAWS", showTicks) }
                    }
                }
            }
        }

        onReceive<ClientboundSoundPacket> {
            if (!fixSoundSpam || sound.value().location().path != "entity.wither.spawn" || !LocationUtils.isCurrentArea(Island.Rift)) return@onReceive
            if (lastWitherTick == serverTicks) it.cancel() else lastWitherTick = serverTicks
        }

        on<RenderExtractEvent> {
            if (bosses.isEmpty() || !enabledHere()) return@on
            val pt = mc.deltaTracker.getGameTimeDeltaPartialTick(false)
            for (boss in bosses) {
                val e = boss.entity
                if (highlightBoss) {
                    val c = if (boss.canSteak && steakColorOn) steakColor else bossColor
                    drawStyledBox(e.boundingBox.move(e.getPosition(pt).subtract(e.position())), c, BoxStyle.FILLED_OUTLINE, depth = true)
                }
                if (drawBossLine) drawTracer(e.getPosition(pt).add(0.0, 1.27, 0.0), lineColor, depth = true, thickness = lineWidth.toFloat())
                renderEffects(boss)
            }
        }
    }

    private fun RenderExtractEvent.renderEffects(boss: Boss) {
        val player = mc.player ?: return
        val eyeY = player.eyeY
        // Killer Spring is a stack of stands: mark only the one closest to your eye height per column.
        val springs = boss.effects.filterValues { it == Effect.SPRING }.keys.groupBy { it.blockX to it.blockZ }.values
            .map { col -> col.minBy { abs(it.blockY + 0.5 - eyeY) } }.toSet()
        for ((stand, effect) in boss.effects) {
            if (effect == Effect.SPRING && stand !in springs) continue
            val ichor = effect == Effect.ICHOR
            if (!(if (ichor) ichorHighlight else springHighlight)) continue
            val color = if (ichor) ichorColor else springColor
            val lines = if (ichor) ichorLines else springLines
            val beam = if (ichor) ichorBeam else springBeam
            val pos = stand.blockPosition()
            if (Vec3.atCenterOf(pos).distanceTo(player.position()) > MAX_DISTANCE) continue
            drawStyledBox(AABB(pos.above(2)), color, BoxStyle.FILLED_OUTLINE, depth = true)
            drawText(effect.label, Vec3(pos.x + 0.5, pos.y + 3.5, pos.z + 0.5), 1.5f, depth = true)
            if (lines) drawLine(listOf(boss.entity.eyePosition, stand.eyePosition), color, depth = true)
            if (beam) drawBeaconBeam(pos.below(2), color)
        }
    }

    private fun title(text: String, ticks: Int) = mc.execute {
        mc.gui.hud.setTimes(0, ticks, 2)
        mc.gui.hud.setTitle(Component.literal(text))
    }

    private fun enabledHere(): Boolean {
        if (!LocationUtils.isCurrentArea(Island.Rift)) return false
        val area = RiftUtils.scoreboardArea() ?: return false
        return area.startsWith("Stillgore Ch") || area == "Oubliette"
    }

    private fun CoroutineScope.launchDelayed(ms: Long, block: () -> Unit) = launch { delay(ms); mc.execute(block) }
}

package com.feet.features.impl.rift

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.events.MessageEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.features.impl.skyblock.Navigation
import com.feet.utils.Color
import com.feet.utils.itemId
import com.feet.utils.navigation.IslandGraphs
import com.feet.utils.render.BoxStyle
import com.feet.utils.render.drawBeaconBeam
import com.feet.utils.render.drawStyledBox
import com.feet.utils.render.drawText
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.SkyblockProfile
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.io.File

/**
 * Leads through all 8 Rift Timecharms ([TimecharmData]): HUD, marker and checklist. Steps tick themselves off from the
 * inventory and NPC chat lines; the rest by hand in the checklist. Progress is saved per profile.
 */
object TimecharmGuide : Module(
    name = "Timecharm Guide",
    description = "Shows the next step to all 8 Rift Timecharms: HUD, marker and checklist (/feet timecharm)."
) {
    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }

    private val marker by BooleanSetting("Marker", true, desc = "Marks the next step in the world. Hidden behind blocks.")
    private val color by ColorSetting("Color", Color(85, 255, 255, 1f), true, desc = "Marker color.")

    private const val LINE = 10
    private const val HUD_WIDTH = 230

    private val EXAMPLE_LINES = listOf(
        "§b§lTimecharms §f0/8",
        "§aSupreme Timecharm",
        "§eKill Deadgehogs for 24 Spines",
        " §c10/24 §7Deadgehog Spine",
        "§8Black Lagoon needs 4:00",
        "§712 more for the Leech Sword",
    )

    private val hud by HUD("Timecharm Guide", "Next step to the Rift Timecharms.") { example ->
        val lines = if (example) EXAMPLE_LINES else hudLines
        var w = 0
        lines.forEachIndexed { i, line -> w = maxOf(w, textDim(line, 0, i * LINE).first) }
        w to lines.size * LINE
    }

    // ---- progress, saved per profile ----

    /** [done]: step ids and the item ids of secured charms. */
    private class Progress(val done: MutableSet<String> = mutableSetOf())

    private val gson = Gson()
    private val file = File(FeetMod.configFile, "timecharm-guide.json")
    private val saved: MutableMap<String, Progress> by lazy {
        runCatching {
            gson.fromJson<MutableMap<String, Progress>>(file.readText(), object : TypeToken<MutableMap<String, Progress>>() {}.type)
        }.getOrNull() ?: mutableMapOf()
    }
    private val done: MutableSet<String> get() = saved.getOrPut(SkyblockProfile.name) { Progress() }.done

    private fun save() {
        runCatching { file.writeText(gson.toJson(saved)) }.onFailure { FeetMod.logger.error("Saving Timecharm Guide progress failed", it) }
        updateHud()
    }

    private fun charmOf(step: Step) = TimecharmData.charms.first { step in it.steps }
    private fun isSecureStep(step: Step) = step.id.endsWith(".secure")

    fun isSecured(charm: Charm): Boolean = charm.itemId in done
    fun isDone(step: Step): Boolean = step.id in done || isSecured(charmOf(step))

    /** Step clicked in the checklist; shown until it's done. */
    private var selected: Step? = null

    fun current(): Pair<Charm, Step>? {
        selected?.takeIf { !isDone(it) }?.let { return charmOf(it) to it }
        val charm = TimecharmData.charms.firstOrNull { !isSecured(it) } ?: return null
        return charm to charm.steps.first { !isDone(it) }
    }

    fun toggle(step: Step) {
        val charm = charmOf(step)
        if (isSecureStep(step)) return toggleSecured(charm)
        if (isSecured(charm)) return
        if (!done.remove(step.id)) done += step.id
        save()
    }

    fun toggleSecured(charm: Charm) {
        if (!done.remove(charm.itemId)) done += charm.itemId
        save()
    }

    /** Makes [step] the current one (unless it's done) and starts a path to it when it's on this island. */
    fun goTo(step: Step) {
        val track = !isDone(step)
        if (track) {
            selected = step
            updateHud()
        }
        val pos = step.pos ?: return
        if (!LocationUtils.isCurrentArea(step.island) || !Navigation.ensureEnabled()) return
        IslandGraphs.pathFind(pos, step.title, condition = { !track || current()?.second === step })
    }

    // ---- detection ----

    private val securedRegex = Regex("""^RIFTASTIC! (?:\[[^]]+] )?(\w+) has secured (.+) into their gallery!""")
    private val gallerySlotRegex = Regex("""^This is the (.+)!$""")

    private var items = emptyMap<String, Int>()
    private var tick = 0

    fun owned(id: String): Int = items[id] ?: 0

    private fun checkItems() {
        val inventory = mc.player?.inventory ?: return
        val counts = HashMap<String, Int>()
        for (i in 0 until inventory.containerSize) {
            val stack = inventory.getItem(i)
            if (!stack.isEmpty) counts.merge(stack.itemId, stack.count, Int::plus)
        }
        items = counts

        val found = ArrayList<String>()
        // Having a Timecharm proves every step up to the one that gives it.
        for (charm in TimecharmData.charms) {
            if (isSecured(charm) || owned(charm.itemId) == 0) continue
            val last = charm.steps.indexOfFirst { step -> step.needs.any { it.id == charm.itemId } }
            charm.steps.take(last + 1).mapTo(found) { it.id }
        }
        // Only the current charm: later ones reuse some materials.
        current()?.first?.steps?.filter { step -> step.needs.isNotEmpty() && step.needs.all { owned(it.id) >= it.count } }?.mapTo(found) { it.id }
        if (done.addAll(found)) save()
    }

    private fun checkChat(message: String) {
        val secured = securedRegex.find(message)?.let { m -> m.groupValues[2].takeIf { m.groupValues[1] == mc.player?.gameProfile?.name } }
            ?: gallerySlotRegex.find(message)?.groupValues?.get(1)
        if (secured != null) {
            val charm = TimecharmData.charms.firstOrNull { it.name == secured } ?: return
            if (done.add(charm.itemId)) save()
            return
        }
        val step = TimecharmData.charms.filter { !isSecured(it) }.flatMap { it.steps }.firstOrNull {
            it.doneChat != null && it.doneChat in message && !isDone(it) && LocationUtils.isCurrentArea(it.island)
        } ?: return
        done += step.id
        save()
    }

    // ---- display ----

    private var hudLines = emptyList<String>()

    private fun onStepIsland(step: Step) = LocationUtils.isCurrentArea(Island.Rift, step.island)

    private fun updateHud() {
        val (charm, step) = current()?.takeIf { onStepIsland(it.second) } ?: run { hudLines = emptyList(); return }
        hudLines = buildList {
            add("§b§lTimecharms §f${TimecharmData.charms.count { isSecured(it) }}/8")
            add("§a${charm.name}")
            addAll(wrap(step.title, "§e"))
            for (need in step.needs) {
                val have = owned(need.id)
                add(" ${if (have >= need.count) "§a" else "§c"}$have/${need.count} §7${need.name}")
            }
            addAll(wrap(charm.gate, "§8"))
            step.tip?.split("\n")?.forEach { addAll(wrap(it, "§7")) }
        }
    }

    private fun wrap(text: String, color: String): List<String> {
        val lines = ArrayList<String>()
        var line = ""
        for (word in text.split(" ")) {
            val longer = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && mc.font.width(longer) > HUD_WIDTH) {
                lines += color + line
                line = word
            } else line = longer
        }
        lines += color + line
        return lines
    }

    init {
        on<TickEvent.End> {
            if (++tick % 20 != 0) return@on
            checkItems()
            updateHud()
        }

        on<MessageEvent.Chat> { checkChat(message.trim()) }

        on<RenderExtractEvent> {
            if (!marker) return@on
            val step = current()?.second ?: return@on
            val pos = step.pos ?: return@on
            if (!LocationUtils.isCurrentArea(step.island)) return@on
            val block = BlockPos.containing(pos)
            drawStyledBox(AABB(block), color, BoxStyle.FILLED_OUTLINE, depth = true)
            drawBeaconBeam(block, color)
            drawText("§b${step.title}", Vec3.atCenterOf(block).add(0.0, 2.0, 0.0), 1.5f, depth = true)
        }
    }
}

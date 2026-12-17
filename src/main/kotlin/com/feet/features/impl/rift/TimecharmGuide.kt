package com.feet.features.impl.rift

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.ScreenEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.features.impl.skyblock.Navigation
import com.feet.utils.Color
import com.feet.utils.itemId
import com.feet.utils.navigation.IslandGraphs
import com.feet.utils.navigation.NavigateAll
import com.feet.utils.noControlCodes
import com.feet.utils.render.BoxStyle
import com.feet.utils.render.drawBeaconBeam
import com.feet.utils.render.drawStyledBox
import com.feet.utils.render.drawText
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.HypixelProfiles
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.SkyblockProfile
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.io.File

/**
 * Leads through all 8 Rift Timecharms ([TimecharmData]): HUD, marker and checklist. Steps tick themselves off from the
 * inventory, the Rift Ender Chest, NPC chat lines and the Hypixel API; the rest by hand in the checklist. Progress is saved per profile.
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
    private val autoPath by BooleanSetting("Auto Path", true, desc = "Starts a path to the next step when you have no other path. Needs the Navigation module.")
    private val sidePanel by BooleanSetting("Side Panel", true, desc = "Checklist left of your inventory and the Rift Guide menu.")
    val bloodEffigies by BooleanSetting("Blood Effigies", true, desc = "Marks the Blood Effigies in Stillgore Château you can break (+2 Rift Damage for 20 minutes each). Hidden behind blocks.")
    val shenButtons by BooleanSetting("Shen Buttons", true, desc = "Numbers the stone buttons in the Cerebral Citadel while you solve them.")
    private val correctAnswers by BooleanSetting("Correct Answers", true, desc = "Shows only the correct answer when Barry's protestors ask you something. You still click it yourself.")
    private val hypixelApi by BooleanSetting("Hypixel API", true, desc = "Imports your progress once per game start. Sends your UUID to hypixel.odtheking.com, like the Kuudra pet lookup.")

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

    /**
     * [done]: step ids and the item ids of secured charms. [chest]: Rift Ender Chest page title -> item id -> count.
     * Every parameter needs a default, or files saved by older versions stop loading.
     */
    private class Progress(
        val done: MutableSet<String> = mutableSetOf(),
        val chest: MutableMap<String, Map<String, Int>> = mutableMapOf(),
    )

    private val gson = Gson()
    private val file = File(FeetMod.configFile, "timecharm-guide.json")
    private val saved: MutableMap<String, Progress> by lazy {
        runCatching {
            gson.fromJson<MutableMap<String, Progress>>(file.readText(), object : TypeToken<MutableMap<String, Progress>>() {}.type)
        }.getOrNull() ?: mutableMapOf()
    }
    private fun progressOf(profile: String): Progress = saved.getOrPut(profile) { Progress() }
    private val progress: Progress get() = progressOf(SkyblockProfile.name)
    private val done: MutableSet<String> get() = progress.done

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
        if (step.pos != null && LocationUtils.isCurrentArea(step.island) && Navigation.ensureEnabled()) startPath(step, track)
    }

    // ---- paths ----

    /** Barry HQ lies below the paths of the Rift map and is only reachable by the teleporter in Barry Center. */
    private val BARRY_HQ = AABB(-80.0, 50.0, -165.0, -30.0, 66.0, -128.0)
    /** Back end of Barry Center; the exact teleporter spot isn't known. */
    private val BARRY_TELEPORTER = Vec3(-10.0, 74.0, -111.0)

    private fun inBarryHq(): Boolean = LocationUtils.isCurrentArea(Island.Rift) && mc.player?.position()?.let(BARRY_HQ::contains) == true

    /** Where to go now for [step]: its spot or the teleporter on the way; null if it has none or you must leave Barry HQ first. */
    private fun target(step: Step): Vec3? {
        val pos = step.pos ?: return null
        if (step.island != Island.Rift) return pos
        val inside = inBarryHq()
        return if (BARRY_HQ.contains(pos) == inside) pos else if (inside) null else BARRY_TELEPORTER
    }

    /** Closer than this to a step's spot, no automatic path is needed. */
    private const val NEARBY_SQ = 10.0 * 10.0

    /** Steps that already had a path since the last world change, so a cancelled one doesn't come back. */
    private val pathed = HashSet<String>()

    /** [track]: ends the path as soon as [step] is no longer the current one. */
    private fun startPath(step: Step, track: Boolean) {
        if (inBarryHq()) return // no paths in there
        val pos = target(step) ?: return
        pathed += step.id
        IslandGraphs.pathFind(pos, step.title, condition = { (!track || current()?.second === step) && target(step) == pos })
    }

    /** Never replaces another path: the player's own route finishes first. */
    private fun autoPath() {
        if (!autoPath || !Navigation.enabled || IslandGraphs.currentIslandGraph == null) return
        if (IslandGraphs.isNavigating || NavigateAll.currentlyNavigating) return
        val step = current()?.second ?: return
        val pos = target(step) ?: return
        if (step.id in pathed || !LocationUtils.isCurrentArea(step.island)) return
        val player = mc.player ?: return
        if (player.position().distanceToSqr(pos) < NEARBY_SQ) pathed += step.id else startPath(step, track = true)
    }

    // ---- detection ----

    private val securedRegex = Regex("""^RIFTASTIC! (?:\[[^]]+] )?(\w+) has secured (.+) into their gallery!""")
    private val gallerySlotRegex = Regex("""^This is the (.+)!$""")

    private var items = emptyMap<String, Int>()
    private var tick = 0

    private fun inChest(id: String): Int = progress.chest.values.sumOf { it[id] ?: 0 }

    /** Inventory + Rift Ender Chest. */
    fun owned(id: String): Int = (items[id] ?: 0) + inChest(id)

    /**
     * Remembers the open Rift Ender Chest page. Runs every tick: an item moved out just before closing would otherwise
     * still be remembered here and count twice.
     */
    private fun scanChest() {
        val screen = mc.gui.screen() as? AbstractContainerScreen<*> ?: return
        val title = screen.title.string.noControlCodes
        if ("Ender Chest" !in title || !LocationUtils.isCurrentArea(Island.Rift)) return
        val stacks = screen.menu.slots.filter { it.container !is Inventory }.map { it.item }
        if (stacks.all { it.isEmpty }) return // contents not received yet
        val counts = HashMap<String, Int>()
        for (stack in stacks) if (stack.itemId in TimecharmData.itemIds) counts.merge(stack.itemId, stack.count, Int::plus)
        if (progress.chest[title] == counts) return
        progress.chest.remove(API_PAGE) // the real pages replace it
        progress.chest[title] = counts
        checkItems()
        save()
    }

    /** Chest "page" holding the API's contents until a real page was seen. */
    private const val API_PAGE = "api"

    /** Profiles already looked up since the game started, failed ones included. */
    private val fetched = HashSet<String>()

    private fun importFromApi() {
        if (!hypixelApi || !LocationUtils.isCurrentArea(Island.Rift)) return
        val profile = SkyblockProfile.name
        if (!fetched.add(profile)) return
        val uuid = mc.user.profileId.toString().replace("-", "")
        FeetMod.scope.launch(Dispatchers.IO) {
            runCatching { TimecharmApi.read(HypixelProfiles.fetch(uuid), uuid, profile) }
                .onSuccess { result -> mc.execute { apply(profile, result) } }
                .onFailure { FeetMod.logger.error("Timecharm Guide: Hypixel API import failed", it) }
        }
    }

    /** Only ever adds progress. */
    private fun apply(profile: String, result: TimecharmApi.Result) {
        val progress = progressOf(profile)
        progress.done += result.secured
        progress.done += result.done
        if (progress.chest.keys.none { it != API_PAGE }) progress.chest[API_PAGE] = result.chest
        save()
    }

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
            if (step.pos != null && LocationUtils.isCurrentArea(step.island)) when (target(step)) {
                null -> add("§bFirst: leave Barry HQ by the teleporter")
                BARRY_TELEPORTER -> add("§bFirst: take the teleporter in Barry Center")
            }
            for (need in step.needs) {
                val have = owned(need.id)
                val stored = inChest(need.id)
                add(" ${if (have >= need.count) "§a" else "§c"}$have/${need.count} §7${need.name}" + if (stored > 0) " §8($stored in Ender Chest)" else "")
            }
            addAll(wrap(charm.gate, "§8"))
            step.tip?.split("\n")?.forEach { addAll(wrap(it, "§7")) }
        }
    }

    fun wrap(text: String, color: String): List<String> {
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

    // ---- side panel ----

    /** Kept between screens so the opened charm and scroll stay; a new one when the current charm changes. */
    private var panel: TimecharmList? = null
    private var panelCharm: Charm? = null
    /** Screen the panel was last drawn on; null = not drawn. */
    private var panelScreen: Screen? = null
    private var panelPressed = false

    private fun drawPanel(screen: Screen, g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        panelScreen = null
        val (charm, step) = current() ?: return
        val container = screen as AbstractContainerScreen<*>
        val w = minOf(container.leftPos - 8, 230)
        if (!sidePanel || w < 140 || !onStepIsland(step)) return
        if (container.leftPos != (container.width - container.imageWidth) / 2) return // moved aside: the recipe book is open there
        if (panelCharm !== charm) {
            panelCharm = charm
            panel = TimecharmList()
        }
        val list = panel ?: return
        list.draw(g, 4, 4, w, minOf(list.height(), screen.height - 8), mouseX, mouseY)
        panelScreen = screen
    }

    /** The list, if it's on [screen] right now. */
    private fun panelOn(screen: Screen) = panel?.takeIf { enabled && panelScreen === screen }

    init {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is InventoryScreen && !(screen is AbstractContainerScreen<*> && "Rift Guide" in screen.title.string.noControlCodes)) return@register
            // Tooltips must be queued before the screen draws; panel right after the background (under the container).
            ScreenEvents.beforeExtract(screen).register { s, g, mx, my, _ -> panelOn(s)?.queueTooltip(g, mx, my) }
            ScreenEvents.afterBackground(screen).register { s, g, mx, my, _ -> if (enabled) drawPanel(s, g, mx, my) }
            ScreenMouseEvents.allowMouseScroll(screen).register { s, mx, my, _, vy -> panelOn(s)?.scroll(mx.toInt(), my.toInt(), vy) != true }
        }

        on<ScreenEvent.MouseClick> {
            panelPressed = !isCancelled && panelOn(screen)?.click(click.x().toInt(), click.y().toInt(), click.button()) == true
            if (panelPressed) cancel()
        }

        // The game drops a carried item when the button is released outside the container: swallow that too.
        on<ScreenEvent.MouseRelease> {
            if (panelPressed) cancel()
            panelPressed = false
        }

        on<TickEvent.End> {
            scanChest()
            if (++tick % 20 != 0) return@on
            importFromApi()
            checkItems()
            updateHud()
            autoPath()
            TimecharmHighlights.update()
        }

        on<LevelEvent.Load> {
            pathed.clear()
            TimecharmHighlights.reset()
        }

        on<MessageEvent.Chat> { checkChat(message.trim()) }

        on<MessageEvent.ModifyChat> {
            if (correctAnswers && LocationUtils.isCurrentArea(Island.Rift)) TimecharmAnswers.solve(component)?.let { component = it }
        }

        TimecharmHighlights.load()
        on<RenderExtractEvent> { TimecharmHighlights.render(this) }

        on<RenderExtractEvent> {
            if (!marker) return@on
            val step = current()?.second ?: return@on
            val pos = target(step) ?: return@on
            if (!LocationUtils.isCurrentArea(step.island)) return@on
            val block = BlockPos.containing(pos)
            drawStyledBox(AABB(block), color, BoxStyle.FILLED_OUTLINE, depth = true)
            drawBeaconBeam(block, color)
            val title = if (pos == BARRY_TELEPORTER) "Teleporter to Barry HQ" else step.title
            drawText("§b$title", Vec3.atCenterOf(block).add(0.0, 2.0, 0.0), 1.5f, depth = true)
        }
    }
}

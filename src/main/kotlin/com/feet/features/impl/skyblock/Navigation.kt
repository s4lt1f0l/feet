// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.features.impl.skyblock

import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.ActionSetting
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.HudElement
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.clickgui.settings.impl.drawAtHud
import com.feet.events.GuiEvent
import com.feet.events.LevelEvent
import com.feet.events.LocationChangeEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.ScreenEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onSend
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.modMessage
import com.feet.utils.navigation.IslandAreas
import com.feet.utils.navigation.IslandGraphs
import com.feet.utils.navigation.NavigateAll
import com.feet.utils.navigation.NavigationSearch
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ServerboundPunchPacket

/**
 * SkyHanni's island navigation: /feetnav (alias /fnav) search + path finding, /feetnav all <type>,
 * /feetnav clipboard, island area list / in-world names / enter titles. Graph data from SkyHanni-REPO.
 */
object Navigation : Module(
    name = "Navigation",
    description = "SkyHanni path finder: /feetnav <place> draws a path to NPCs, areas and more. /feetnav all <type>, /feetnav clipboard.",
) {
    enum class ChatInterval(val ms: Long, private val label: String) {
        IMMEDIATELY(0, "1/20 second"), PERFECT(100, "1/10 second"), SHORT(250, "1/4 second"), LESS_SHORT(500, "1/2 second"),
        MID(1000, "Every second"), A_BIT_LONGER(2000, "Every 2 seconds"), LONG(5000, "5 seconds");
        override fun toString() = label
    }

    private val pathSection by SectionSetting("Path Finding")
    private val feedbackMode by SelectorSetting("Feedback Mode", IslandGraphs.FeedbackMode.GUI, desc = "How navigation progress is shown: nothing, a chat line that updates in place, or the movable HUD.")
    private val chatInterval by SelectorSetting("Chat Update Interval", ChatInterval.PERFECT, desc = "How often the chat progress line updates (Chat feedback mode only).")
        .withDependency { feedbackMode == IslandGraphs.FeedbackMode.CHAT }
    private val startFromEye by BooleanSetting("Start From Eye", true, desc = "Start the path line from where you're looking instead of your feet.")
    private val allowInstant by BooleanSetting("Allow Instant Navigation", true, desc = "/feetnav <name> starts navigating right away on an exact or single match.")

    private val areaSection by SectionSetting("Areas")
    private val showInWorld by BooleanSetting("Show In World", false, desc = "Show neighboring area names as waypoints at their borders.")
    private val enterTitle by BooleanSetting("Title On Enter", false, desc = "Title on screen when you enter an area.")
    private val smallAreas by BooleanSetting("Small Areas", false, desc = "Include small areas (houses etc.) in the list and world names.")
    private val areasList by BooleanSetting("Areas List", false, desc = "List of all island areas while your inventory is open. Click one to navigate there.")
    private val areasAlways by BooleanSetting("Show List Always", false, desc = "Show the areas list outside the inventory too (not clickable there).")
        .withDependency { areasList }
    private val listCurrent by BooleanSetting("Current Area", false, desc = "Show the area you're in at the top of the list.")
        .withDependency { areasList }
    private val areaColor by ColorSetting("Area Path Color", Color(85, 255, 85), desc = "Path color when navigating from the areas list.")
        .withDependency { areasList }

    private val dataSection by SectionSetting("Data")
    private val redownload by ActionSetting("Redownload Graphs", desc = "Delete the cached island graphs (config/feet/graphs) and download the current island again.") {
        IslandGraphs.forceRedownload()
        modMessage("§aRedownloading navigation data for this island.")
    }

    private val progressHud by HUD("Navigation Progress", "Navigation target, remaining distance and progress (GUI feedback mode).", toggleable = false, x = 200, y = 200) { example ->
        if (example) return@HUD textDim("§eNavigating to §aBazaar Alley §f[§e57.3§f] §f(§c42.0%§f)", 0, 0)
        if (feedbackMode != IslandGraphs.FeedbackMode.GUI || !IslandGraphs.feedbackVisible) return@HUD 0 to 0
        textDim(IslandGraphs.feedbackText ?: return@HUD 0 to 0, 0, 0)
    }

    private val areasHud by HUD("Island Areas", "Island areas by walking distance. Click one (inventory open) to navigate there.", toggleable = false, x = 10, y = 100) { example ->
        if (example) return@HUD drawAreaLines(exampleLines(), -1, -1)
        if (!areasList || !areasAlways || mc.gui.screen() is InventoryScreen) return@HUD 0 to 0
        if (IslandGraphs.currentIslandGraph == null) return@HUD 0 to 0
        drawAreaLines(areaLines(), -1, -1)
    }

    // ---------------------------------------------------------------- area list lines

    private class AreaLine(val text: String, val tips: List<String> = emptyList(), val onClick: (() -> Unit)? = null)

    private var lineBounds = emptyList<IntArray>()
    private var lastLines = emptyList<AreaLine>()

    private fun areaLines(): List<AreaLine> = buildList {
        val areas = IslandAreas.areaNodes
        if (areas.isEmpty()) {
            add(AreaLine("§cThere is no area data for this island yet!"))
            return@buildList
        }
        val current = areas.first()
        if (listCurrent) {
            add(AreaLine(if (!current.isNoArea && current.isVisible) "§eCurrent area: ${current.coloredName}" else "§7Not in an area."))
        }
        val nearby = areas.drop(1).filter { !it.isNoArea && it.isVisible }
        if (nearby.isEmpty()) {
            add(AreaLine("§cThere is only one area here, nothing else to navigate to!"))
            return@buildList
        }
        add(AreaLine("§eAreas nearby:"))
        for (area in nearby) {
            val target = IslandAreas.isNavigationTarget(area)
            val color = if (target) "§6" else area.tag.chatColor
            val distance = Math.round(area.distance).toInt()
            val tips = buildList {
                add(area.coloredName)
                add("§7Type: ${area.tag.displayName}")
                add("§7Distance: §e$distance blocks")
                add("")
                if (target) { add("§aPath Finder points to this!"); add(""); add("§eClick to stop navigating!") }
                else add("§eClick to find a path!")
            }
            add(AreaLine("$color${area.name}§7: §e$distance", tips) { IslandAreas.toggleTarget(area) })
        }
    }

    private fun exampleLines() = listOf(AreaLine("§eAreas nearby:"), AreaLine("§2Village§7: §e42"), AreaLine("§2Bazaar Alley§7: §e87"), AreaLine("§aBank§7: §e130"))

    /** Draws [lines] in HUD-local space; (hoverX, hoverY) highlights a clickable line. */
    private fun GuiGraphicsExtractor.drawAreaLines(lines: List<AreaLine>, hoverX: Int, hoverY: Int): Pair<Int, Int> {
        val bounds = ArrayList<IntArray>(lines.size)
        var w = 0
        var y = 0
        for (line in lines) {
            val width = mc.font.width(line.text)
            val box = intArrayOf(0, y, width, y + LINE_HEIGHT)
            val hovered = line.onClick != null && hoverX in box[0]..box[2] && hoverY in box[1] until box[3]
            if (hovered) fill(-1, y - 1, width + 1, y + LINE_HEIGHT - 1, 0x40FFFFFF)
            textDim(line.text, 0, y)
            bounds.add(box)
            w = maxOf(w, width)
            y += LINE_HEIGHT
        }
        lineBounds = bounds
        lastLines = lines
        return w to y
    }

    private fun toLocal(hud: HudElement, mouseX: Double, mouseY: Double): Pair<Int, Int> =
        ((mouseX - hud.x) / hud.scale).toInt() to ((mouseY - hud.y) / hud.scale).toInt()

    private const val LINE_HEIGHT = 10

    // ---------------------------------------------------------------- events

    init {
        on<TickEvent.End> {
            pushSettings()
            IslandGraphs.checkIsland()
            IslandGraphs.onTick()
            NavigateAll.onTick()
            IslandAreas.onTick()
        }
        on<LocationChangeEvent> { IslandGraphs.checkIsland() }
        on<LevelEvent.Load> { IslandGraphs.onWorldChange() }
        on<RenderExtractEvent> {
            IslandGraphs.onRender(this)
            NavigateAll.onRender(this)
            IslandAreas.onRender(this)
        }
        onSend<ServerboundPunchPacket> { mc.execute { NavigateAll.onLeftClick() } }

        on<GuiEvent.DrawTooltip> {
            if (!areasList || screen !is InventoryScreen || IslandGraphs.currentIslandGraph == null) return@on
            val hud = areasHud
            val (lx, ly) = toLocal(hud, mouseX.toDouble(), mouseY.toDouble())
            guiGraphics.drawAtHud(hud) {
                val (w, h) = drawAreaLines(areaLines(), lx, ly)
                hud.onMeasured(w, h)
            }
            val index = lineBounds.indexOfFirst { lx in it[0]..it[2] && ly in it[1] until it[3] }
            lastLines.getOrNull(index)?.tips?.takeIf { it.isNotEmpty() }?.let { tips ->
                guiGraphics.setComponentTooltipForNextFrame(mc.font, tips.map { Component.literal(it) }, mouseX, mouseY)
            }
        }

        on<ScreenEvent.MouseClick> {
            if (!areasList || screen !is InventoryScreen) return@on
            val (lx, ly) = toLocal(areasHud, click.x(), click.y())
            val index = lineBounds.indexOfFirst { lx in it[0]..it[2] && ly in it[1] until it[3] }
            val action = lastLines.getOrNull(index)?.onClick ?: return@on
            action()
            cancel()
        }
    }

    private fun pushSettings() {
        IslandGraphs.feedbackMode = feedbackMode
        IslandGraphs.chatUpdateMs = chatInterval.ms
        IslandGraphs.startFromEye = startFromEye
        NavigationSearch.allowInstant = allowInstant
        IslandAreas.showInWorld = showInWorld
        IslandAreas.enterTitle = enterTitle
        IslandAreas.includeSmallAreas = smallAreas
        IslandAreas.listEnabled = areasList
        IslandAreas.pathColor = areaColor
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
        pushSettings()
    }

    override fun onDisable() {
        super.onDisable()
        DungeonTracking.release(this)
        NavigateAll.reset()
        IslandGraphs.stopNavigation()
    }

    /** Commands need the module on; tells the player otherwise. */
    fun ensureEnabled(): Boolean {
        if (enabled) return true
        modMessage("§cEnable the §fNavigation §cmodule first (/feet).")
        return false
    }
}

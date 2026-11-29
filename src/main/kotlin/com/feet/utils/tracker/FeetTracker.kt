/*
 * Adapted from SkyHanni (https://github.com/SkyHanniStudios/SkyHanni),
 * utils/tracker/SkyHanniTracker.kt.
 *
 * This file is licensed under the GNU Lesser General Public License v2.1,
 * see licenses/SkyHanni-LGPL-2.1.txt. Changes from the original: SkyHanni's Renderable UI, profile
 * storage, config objects and uptime tracking replaced with a plain line list drawn on a Feet HUD
 * element, and JSON file storage under config/feet/trackers/. Only the Total and Session views are kept.
 */
package com.feet.utils.tracker

import com.feet.FeetMod
import com.feet.FeetMod.logger
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.impl.HudElement
import com.feet.clickgui.settings.impl.drawAtHud
import com.feet.utils.modMessage
import com.feet.utils.render.getStringWidth
import com.feet.utils.render.text
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import java.io.File

/**
 * One drawn row of a tracker. [onClick] makes it clickable while a container screen is open
 * (`ctrl` = Control held).
 */
class TrackerLine(
    val text: String,
    val tooltip: List<String> = emptyList(),
    val onClick: ((ctrl: Boolean) -> Unit)? = null,
)

/**
 * Base tracker: keeps a persisted Total view and an in-memory Session view of the same [Data], and draws
 * them as a list of [TrackerLine]s. Interactive (buttons, hide/remove) only while an inventory is open.
 */
abstract class FeetTracker<Data : TrackerData>(
    val name: String,
    fileName: String,
    private val dataClass: Class<Data>,
    private val createNewSession: () -> Data,
) {
    enum class DisplayMode(val displayName: String) {
        TOTAL("Total"),
        SESSION("Session");

        override fun toString() = displayName
    }

    private val file = File(FeetMod.configFile, "trackers/$fileName.json")

    private val total: Data by lazy { load() }
    private val session: Data by lazy { createNewSession() }

    var displayMode: DisplayMode = DisplayMode.TOTAL
        private set

    /** True while drawn inside a container/inventory screen: shows buttons and hidden items. */
    var inventoryOpen = false
        private set

    private var dirty = true
    private var lines: List<TrackerLine> = emptyList()
    private var lineBounds: List<IntArray> = emptyList() // x1, y1, x2, y2 per line, local coords
    private var lastSessionReset = 0L

    fun get(mode: DisplayMode): Data = when (mode) {
        DisplayMode.TOTAL -> total
        DisplayMode.SESSION -> session
    }

    /** Applies [modifyFunction] to both Total and Session, then saves. */
    fun modify(modifyFunction: (Data) -> Unit) {
        modifyFunction(total)
        modifyFunction(session)
        save()
        update()
    }

    /** Applies [modifyFunction] to one view only. */
    fun modify(mode: DisplayMode, modifyFunction: (Data) -> Unit) {
        modifyFunction(get(mode))
        if (mode == DisplayMode.TOTAL) save()
        update()
    }

    fun update() {
        dirty = true
    }

    fun reset(mode: DisplayMode) {
        get(mode).reset()
        if (mode == DisplayMode.TOTAL) save()
        modMessage("§eReset ${mode.displayName.lowercase()} $name.")
        update()
    }

    /** Lines for the current view, without the shared footer. */
    protected abstract fun drawDisplay(data: Data): List<TrackerLine>

    private fun buildLines(): List<TrackerLine> = buildList {
        total // load first: loading restores the saved displayMode
        addAll(drawDisplay(get(displayMode)))
        if (inventoryOpen) {
            add(TrackerLine("§7Display Mode: §e$displayMode", listOf("§eClick to switch Total / Session.")) {
                displayMode = if (displayMode == DisplayMode.TOTAL) DisplayMode.SESSION else DisplayMode.TOTAL
                save()
                update()
            })
            if (displayMode == DisplayMode.SESSION) add(TrackerLine("§cReset session!", listOf("§cThis will reset your", "§ccurrent session of", "§c$name")) {
                val now = System.currentTimeMillis()
                if (now - lastSessionReset > 3000) {
                    reset(DisplayMode.SESSION)
                    lastSessionReset = now
                }
            })
        }
    }

    private fun refresh(inventory: Boolean) {
        if (inventoryOpen != inventory) {
            inventoryOpen = inventory
            dirty = true
        }
        if (dirty) {
            lines = buildLines()
            dirty = false
        }
    }

    /**
     * Draws all lines at the current pose origin. Returns the drawn (width, height).
     * [hoverX]/[hoverY] are local (unscaled, HUD-relative) mouse coordinates, or negative for none.
     */
    private fun GuiGraphicsExtractor.drawLines(hoverX: Int, hoverY: Int): Pair<Int, Int> {
        var y = 0
        var width = 0
        val bounds = ArrayList<IntArray>(lines.size)
        for (line in lines) {
            val w = getStringWidth(line.text)
            val box = intArrayOf(0, y, w, y + LINE_HEIGHT)
            bounds.add(box)
            if (inventoryOpen && line.onClick != null && hoverX in box[0]..box[2] && hoverY in box[1] until box[3]) {
                fill(box[0] - 1, box[1] - 1, box[2] + 1, box[3] - 1, 0x40FFFFFF)
            }
            text(line.text, 0, y)
            width = maxOf(width, w)
            y += LINE_HEIGHT
        }
        lineBounds = bounds
        return width to y
    }

    /** Plain HUD draw (no interaction). Use inside a Feet `HUD { }` block. */
    fun renderHud(graphics: GuiGraphicsExtractor): Pair<Int, Int> {
        refresh(inventory = false)
        return graphics.drawLines(-1, -1)
    }

    /** Interactive draw on top of a container screen at [hud]'s position, with hover highlight and tooltip. */
    fun renderInScreen(graphics: GuiGraphicsExtractor, hud: HudElement, mouseX: Int, mouseY: Int) {
        refresh(inventory = true)
        val (lx, ly) = toLocal(hud, mouseX.toDouble(), mouseY.toDouble())
        graphics.drawAtHud(hud) {
            val (w, h) = drawLines(lx, ly)
            hud.onMeasured(w, h)
        }
        hoveredLine(lx, ly)?.tooltip?.takeIf { it.isNotEmpty() }?.let { tips ->
            graphics.setComponentTooltipForNextFrame(mc.font, tips.map { Component.literal(it) }, mouseX, mouseY)
        }
    }

    /** Handles a click on a line drawn by [renderInScreen]. Returns true if a line consumed it. */
    fun mouseClick(hud: HudElement, mouseX: Double, mouseY: Double, ctrl: Boolean): Boolean {
        if (!inventoryOpen) return false
        val (lx, ly) = toLocal(hud, mouseX, mouseY)
        val line = hoveredLine(lx, ly) ?: return false
        val onClick = line.onClick ?: return false
        onClick(ctrl)
        update()
        return true
    }

    private fun toLocal(hud: HudElement, mouseX: Double, mouseY: Double): Pair<Int, Int> =
        ((mouseX - hud.x) / hud.scale).toInt() to ((mouseY - hud.y) / hud.scale).toInt()

    private fun hoveredLine(lx: Int, ly: Int): TrackerLine? {
        val index = lineBounds.indexOfFirst { lx in it[0]..it[2] && ly in it[1] until it[3] }
        return lines.getOrNull(index)
    }

    private fun load(): Data {
        try {
            if (file.isFile) {
                val obj = JsonParser.parseString(file.readText()) as? JsonObject
                if (obj != null) {
                    obj.get("displayMode")?.asString?.let { mode -> DisplayMode.entries.firstOrNull { it.name == mode }?.let { displayMode = it } }
                    obj.get("total")?.let { return gson.fromJson(it, dataClass) ?: createNewSession() }
                }
            }
        } catch (e: Exception) {
            logger.error("Failed to load tracker $name from $file", e)
            // Keep the broken file instead of overwriting it on the next save.
            runCatching { file.copyTo(File(file.parentFile, "${file.name}.broken"), overwrite = true) }
        }
        return createNewSession()
    }

    fun save() {
        try {
            file.parentFile.mkdirs()
            val obj = JsonObject().apply {
                addProperty("displayMode", displayMode.name)
                add("total", gson.toJsonTree(total, dataClass))
            }
            file.writeText(gson.toJson(obj))
        } catch (e: Exception) {
            logger.error("Failed to save tracker $name to $file", e)
        }
    }

    companion object {
        const val LINE_HEIGHT = 10
        private val gson = GsonBuilder().setPrettyPrinting().create()
    }
}

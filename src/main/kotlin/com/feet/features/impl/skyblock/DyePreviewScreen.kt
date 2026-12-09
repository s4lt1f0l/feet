package com.feet.features.impl.skyblock

import com.feet.FeetMod.mc
import com.feet.utils.itemlist.NeuStacks
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import com.mojang.blaze3d.platform.InputConstants
import java.util.Locale
import java.util.Optional

/**
 * `/feet dye` screen (layout from the Dye Preview mockup): armor slots + player model on the left,
 * dye / helmet skin picker on the right. Picks live in [DyePreview.preview]; nothing is sent to the server.
 */
class DyePreviewScreen : Screen(Component.literal("Dye Preview")) {

    private enum class Tab(val label: String) { ALL("All"), STATIC("Static"), ANIMATED("Animated"), SKINS("Skins") }

    /** One pickable row: a dye, a helmet (Skins tab, no helmet chosen yet), a helmet skin, or one look of a skin ([skinOf] set). */
    private class Entry(val id: String, val name: String, val dye: DyePreview.Dye?, val helmet: DyePreview.Helmet? = null, val skinOf: String? = null)

    private var slot = EquipmentSlot.CHEST
    private var all = false
    private var tab = Tab.ALL
    private var query = ""
    private var scroll = 0
    /** Skins tab: helmet whose skins are listed; null = list helmets. */
    private var helmet: DyePreview.Helmet? = null
    /** Skins tab: skin whose swappable looks are listed; null = list skins. */
    private var variantsOf: String? = null
    private lateinit var search: EditBox

    // Layout (GUI px), recomputed in init().
    private var winW = 0; private var winH = 0; private var x0 = 0; private var y0 = 0
    private val leftW = 140
    private val pad = 6
    private val rowH = 18
    private val cols = 3

    private val rx get() = x0 + leftW + pad * 2          // right panel x
    private val rw get() = winW - leftW - pad * 3         // right panel width
    private val gridY get() = y0 + 40
    private val gridH get() = winH - 40 - 18
    private val cellW get() = rw / cols
    private val visibleRows get() = gridH / rowH

    override fun isPauseScreen() = false

    override fun init() {
        winW = minOf(420, width - 16); winH = minOf(250, height - 16)
        x0 = (width - winW) / 2; y0 = (height - winH) / 2
        val sx = font.width("< Back") + 8
        search = EditBox(font, rx + sx, y0 + 20, rw - sx - tabsWidth() - 4, 14, Component.literal("Search"))
        search.setHint(Component.literal("§8Search…"))
        search.setValue(query)
        search.setResponder { query = it; scroll = 0 }
        addRenderableWidget(search)
    }

    private fun tabsWidth() = Tab.entries.sumOf { font.width(it.label) + 8 } + (Tab.entries.size - 1) * 2

    private fun choice(s: EquipmentSlot) = DyePreview.preview?.get(s) ?: DyePreview.Choice()

    private fun entries(): List<Entry> {
        val q = query.trim().lowercase(Locale.ROOT)
        val h = helmet
        val list = if (tab == Tab.SKINS && h == null) DyePreview.helmets().map { Entry(it.iconId ?: "", it.label, null, it) }
        else if (tab == Tab.SKINS && variantsOf != null) variantsOf!!.let { sk ->
            val keys = DyePreview.variants(sk).let { if (sk in it) it else listOf(sk) + it }
            keys.map { Entry(it, DyePreview.variantName(sk, it), null, skinOf = sk) }
        }
        else if (tab == Tab.SKINS) DyePreview.skinsFor(h!!.name).map { Entry(it.id, it.name, null) }
        else DyePreview.dyes.filter { tab == Tab.ALL || (tab == Tab.ANIMATED) == it.animated }.map { Entry(it.id, it.name, it) }
        return if (q.isEmpty()) list else list.filter { q in it.name.lowercase(Locale.ROOT) }
    }

    /** What the slot icon shows: the worn piece with the picked dye, or the picked helmet skin. */
    /** Helmet slot shows a skin: dyes don't apply to it. */
    private fun dyeLocked() = tab != Tab.SKINS && !all && slot == EquipmentSlot.HEAD && choice(EquipmentSlot.HEAD).skin != null

    private fun openSkins() {
        tab = Tab.SKINS; scroll = 0; slot = EquipmentSlot.HEAD; all = false; variantsOf = null
        helmet = DyePreview.helmetFor(mc.player?.getItemBySlot(EquipmentSlot.HEAD) ?: ItemStack.EMPTY)
    }

    private fun displayStack(s: EquipmentSlot): ItemStack {
        val player = mc.player ?: return ItemStack.EMPTY
        val c = choice(s)
        if (s == EquipmentSlot.HEAD && c.skin != null) return DyePreview.skinStack(c.skin, c.variant)
        return DyePreview.armor(player, s, player.getItemBySlot(s).copy())
    }

    override fun extractRenderState(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        val player = mc.player ?: return
        g.fill(x0, y0, x0 + winW, y0 + winH, BG)
        g.text(font, "§fDye Preview", x0 + pad, y0 + pad, -1)

        // Left panel: slots, player, info, buttons.
        val lx = x0 + pad; val ly = y0 + 20; val lh = winH - 20 - pad
        panel(g, lx, ly, leftW, lh)
        var hoveredSlot: EquipmentSlot? = null
        DyePreview.SLOTS.forEachIndexed { i, s ->
            val sx = lx + 6; val sy = ly + 6 + i * 24
            val selected = all || s == slot
            g.fill(sx, sy, sx + 20, sy + 20, if (selected) ACCENT else BORDER)
            g.fill(sx + 1, sy + 1, sx + 19, sy + 19, BUTTON)
            g.item(displayStack(s), sx + 2, sy + 2)
            if (mouseX in sx until sx + 20 && mouseY in sy until sy + 20) hoveredSlot = s
        }
        val mx0 = lx + 32; val my0 = ly + 6; val mx1 = lx + leftW - 6; val my1 = ly + 6 + 92
        g.fill(mx0, my0, mx1, my1, DARK)
        InventoryScreen.extractEntityInInventoryFollowsMouse(g, mx0, my0, mx1, my1, 38, 0.0625f, mouseX.toFloat(), mouseY.toFloat(), player)

        val info = ly + 104
        val c = choice(slot)
        g.text(font, "§7" + if (all) "Full set" else slotName(slot), lx + 6, info, -1)
        val picked = if (slot == EquipmentSlot.HEAD && c.skin != null) DyePreview.skins().firstOrNull { it.id == c.skin }?.name ?: c.skin
            else DyePreview.dye(c.dye)?.name
        g.text(font, "§f" + font.plainSubstrByWidth(picked ?: "Own look", leftW - 12), lx + 6, info + 11, -1)
        if (slot == EquipmentSlot.HEAD && c.skin != null && c.variant != null)
            g.text(font, "§7" + font.plainSubstrByWidth(DyePreview.variantName(c.skin, c.variant), leftW - 12), lx + 6, info + 22, -1)
        DyePreview.dye(c.dye)?.let { d ->
            val hex = String.format("#%06X", d.color() and 0xFFFFFF)
            g.text(font, "§8$hex", lx + 6, info + 22, -1)
        }

        val by = ly + lh - 38
        button(g, lx + 6, by, leftW - 12, 15, if (all) "Applying to full set" else "Apply to full set", all, mouseX, mouseY)
        button(g, lx + 6, by + 18, leftW - 12, 15, "Reset to own look", false, mouseX, mouseY)

        // Right panel: label, search, tabs, grid.
        panel(g, rx, ly, rw, lh)
        g.text(font, if (tab != Tab.SKINS) "§7Dyes" else if (helmet != null) "§b< Back" else "§7Skins", rx + 4, y0 + 23, -1)
        var tx = rx + rw - tabsWidth() - 2
        for (t in Tab.entries) {
            val w = font.width(t.label) + 8
            button(g, tx, y0 + 20, w, 14, t.label, t == tab, mouseX, mouseY)
            tx += w + 2
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick) // widgets (search box) on top of the panels

        val list = entries()
        val maxScroll = maxOf(0, (list.size + cols - 1) / cols - visibleRows)
        scroll = scroll.coerceIn(0, maxScroll)
        val head = choice(EquipmentSlot.HEAD)
        val current = when {
            tab != Tab.SKINS -> c.dye
            variantsOf != null -> if (head.skin == variantsOf) head.variant ?: head.skin else null
            else -> head.skin
        }
        var hovered: Entry? = null
        g.enableScissor(rx, gridY, rx + rw, gridY + gridH)
        for (i in scroll * cols until minOf(list.size, (scroll + visibleRows) * cols)) {
            val e = list[i]
            val cx = rx + 2 + (i % cols) * cellW; val cy = gridY + (i / cols - scroll) * rowH
            val hover = mouseX in cx until cx + cellW - 2 && mouseY in cy until cy + rowH - 2
            if (hover) hovered = e
            val on = e.id == current
            g.fill(cx, cy, cx + cellW - 2, cy + rowH - 2, if (on) ACCENT else CELL)
            g.fill(cx + 1, cy + 1, cx + cellW - 3, cy + rowH - 3, if (on) ACTIVE else if (hover) HOVER else CELL)
            if (e.dye != null) {
                g.fill(cx + 2, cy + 2, cx + 14, cy + 14, 0xFF000000.toInt())
                g.fill(cx + 3, cy + 3, cx + 13, cy + 13, 0xFF000000.toInt() or e.dye.color())
            } else if (e.skinOf != null) g.item(DyePreview.skinStack(e.skinOf, e.id), cx, cy)
            else if (e.helmet == null && e.id.isNotEmpty()) g.item(DyePreview.skinStack(e.id), cx, cy)
            else if (e.id.isNotEmpty()) g.item(NeuStacks.stack(e.id), cx, cy)
            val mark = when {
                e.dye?.animated == true -> "§6✦"
                e.skinOf != null -> if (DyePreview.animated(e.id)) "§6✦" else ""
                e.helmet == null && e.dye == null && hasLooks(e.id) -> "§b▸"
                else -> ""
            }
            val nameW = cellW - 22 - if (mark.isNotEmpty()) 8 else 0
            g.text(font, "§f" + font.plainSubstrByWidth(e.name.removeSuffix(" Dye"), nameW), cx + 18, cy + 4, -1)
            if (mark.isNotEmpty()) g.text(font, mark, cx + cellW - 10, cy + 4, -1)
        }
        g.disableScissor()
        if (dyeLocked()) {
            g.fill(rx + 1, gridY, rx + rw - 1, gridY + gridH, 0xC0101215.toInt())
            g.centeredText(font, "§7Your helmet has a skin: dyes don't apply.", rx + rw / 2, gridY + gridH / 2 - 10, -1)
            g.centeredText(font, "§8Right-click the helmet slot to remove it.", rx + rw / 2, gridY + gridH / 2 + 2, -1)
            hovered = null
        }

        val footer = when {
            dyeLocked() -> "Helmet skins can't be dyed"
            tab != Tab.SKINS && DyePreview.dyes.isEmpty() -> "Loading dyes…"
            tab == Tab.SKINS && helmet == null -> "${list.size} helmets · Pick a helmet to see its skins"
            tab == Tab.SKINS && variantsOf != null -> "${list.size} looks · ✦ animated"
            tab == Tab.SKINS -> "${list.size} skins for ${helmet!!.label} · ▸ has more looks"
            else -> "${list.size} dyes · Click to dye · Right-click a slot to clear it"
        }
        g.text(font, "§8$footer", rx + 4, y0 + winH - pad - 9, -1)

        hovered?.let { e ->
            val lines = mutableListOf<Component>(Component.literal(e.name))
            if (e.helmet != null) lines += Component.literal("§8${DyePreview.skinsFor(e.helmet.name).size} skins")
            if (e.helmet == null && e.dye == null && e.skinOf == null && hasLooks(e.id)) lines += Component.literal("§8${looks(e.id)} looks · Click to pick one")
            if (e.skinOf != null && DyePreview.animated(e.id)) lines += Component.literal("§6Animated")
            e.dye?.let { lines += Component.literal("§8" + String.format("#%06X", it.color() and 0xFFFFFF) + if (it.animated) " §6Animated" else "") }
            g.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY)
        }
        if (hovered == null) hoveredSlot?.let { s ->
            g.setTooltipForNextFrame(font, listOf(Component.literal(slotName(s)), Component.literal("§8Left: select · Right: clear")), Optional.empty(), mouseX, mouseY)
        }
    }

    private fun panel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) {
        g.fill(x, y, x + w, y + h, BORDER)
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL)
    }

    private fun button(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, label: String, on: Boolean, mx: Int, my: Int) {
        val hover = mx in x until x + w && my in y until y + h
        g.fill(x, y, x + w, y + h, BORDER)
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, if (on) ACTIVE else if (hover) HOVER else BUTTON)
        g.centeredText(font, label, x + w / 2, y + (h - 8) / 2, if (on || hover) 0xFFF2F3F5.toInt() else 0xFFB5BAC2.toInt())
    }

    private fun slotName(s: EquipmentSlot) = when (s) {
        EquipmentSlot.HEAD -> "Helmet"; EquipmentSlot.CHEST -> "Chestplate"; EquipmentSlot.LEGS -> "Leggings"; else -> "Boots"
    }

    private fun set(s: EquipmentSlot, c: DyePreview.Choice) { DyePreview.preview?.set(s, c) }

    /** Number of looks a skin can swap between (its default included); 1 = none to pick. */
    private fun looks(skin: String) = DyePreview.variants(skin).let { if (skin in it) it.size else it.size + 1 }
    private fun hasLooks(skin: String) = looks(skin) > 1

    private fun pick(e: Entry) {
        if (e.helmet != null) { helmet = e.helmet; scroll = 0; search.setValue(""); return }
        if (e.skinOf != null) {
            set(EquipmentSlot.HEAD, DyePreview.Choice(null, e.skinOf, e.id.takeIf { it != e.skinOf }))
            return
        }
        if (e.dye == null && hasLooks(e.id)) {
            // Wear it (keeping a look already picked for it) and list its looks.
            val c = choice(EquipmentSlot.HEAD)
            if (c.skin != e.id) set(EquipmentSlot.HEAD, DyePreview.Choice(null, e.id))
            variantsOf = e.id; scroll = 0; search.setValue(""); return
        }
        if (e.dye == null) {
            // A skin replaces the helmet, so its dye goes.
            val c = choice(EquipmentSlot.HEAD)
            set(EquipmentSlot.HEAD, if (c.skin == e.id) DyePreview.Choice() else DyePreview.Choice(null, e.id))
            return
        }
        if (dyeLocked()) return
        // Full set skips a helmet that shows a skin.
        for (s in if (all) DyePreview.SLOTS else listOf(slot)) if (choice(s).skin == null) set(s, DyePreview.Choice(e.id, null))
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val mx = event.x().toInt(); val my = event.y().toInt()
        val right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT
        val lx = x0 + pad; val ly = y0 + 20; val lh = winH - 20 - pad

        DyePreview.SLOTS.forEachIndexed { i, s ->
            val sx = lx + 6; val sy = ly + 6 + i * 24
            if (mx in sx until sx + 20 && my in sy until sy + 20) {
                if (right) set(s, DyePreview.Choice()) else { slot = s; all = false; if (tab == Tab.SKINS && s != EquipmentSlot.HEAD) tab = Tab.ALL }
                return true
            }
        }
        val by = ly + lh - 38
        if (mx in lx + 6 until lx + leftW - 6) {
            if (my in by until by + 15) { all = !all; return true }
            if (my in by + 18 until by + 33) { DyePreview.SLOTS.forEach { set(it, DyePreview.Choice()) }; return true }
        }
        var tx = rx + rw - tabsWidth() - 2
        for (t in Tab.entries) {
            val w = font.width(t.label) + 8
            if (mx in tx until tx + w && my in y0 + 20 until y0 + 34) {
                if (t == Tab.SKINS) openSkins() else { tab = t; scroll = 0 }
                return true
            }
            tx += w + 2
        }
        if (tab == Tab.SKINS && helmet != null && mx in rx + 2 until rx + 2 + font.width("< Back") && my in y0 + 20 until y0 + 34) {
            if (variantsOf != null) variantsOf = null else helmet = null
            scroll = 0; return true
        }
        if (mx in rx until rx + rw && my in gridY until gridY + gridH) {
            val col = (mx - rx - 2) / cellW
            val i = (scroll + (my - gridY) / rowH) * cols + col
            entries().getOrNull(i)?.takeIf { col in 0 until cols }?.let { pick(it); return true }
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (scrollY != 0.0) scroll += if (scrollY < 0) 1 else -1 // clamped while drawing
        return true
    }

    override fun removed() {
        DyePreview.closeScreen()
        super.removed()
    }

    private companion object {
        const val BG = 0xF00B0C0F.toInt()
        const val PANEL = 0xFF191B20.toInt()
        const val BORDER = 0xFF2C3038.toInt()
        const val BUTTON = 0xFF2A2E35.toInt()
        const val HOVER = 0xFF343943.toInt()
        const val ACTIVE = 0xFF26405E.toInt()
        const val ACCENT = 0xFF5AA9FF.toInt()
        const val CELL = 0xFF22252B.toInt()
        const val DARK = 0xFF111317.toInt()
    }
}

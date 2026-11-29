package com.feet.clickgui.ui.window

import androidx.compose.runtime.*
import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.clickgui.ClickGUI
import com.feet.clickgui.ClickGUIModule
import com.feet.clickgui.HudManager
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.impl.DropdownSetting
import com.feet.clickgui.settings.impl.HUDSetting
import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.AnimatedVisibility
import com.feet.clickgui.ui.animateFloatAsState
import com.feet.clickgui.ui.animateProgress
import com.feet.clickgui.ui.kit.*
import com.feet.features.Category
import com.feet.features.Module
import com.feet.features.ModuleManager
import com.feet.utils.render.Corners
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.render.roundedShadow
import com.feet.utils.skyblock.Island
import com.feet.utils.ui.animations.Easing
import com.feet.utils.ui.compose.*
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt
import com.feet.utils.ui.guiText
import com.feet.utils.ui.GuiFont

/*
 * Single-window Click GUI: header (wordmark, search, HUD), then sidebar | module list | settings pane.
 */

const val WINDOW_WIDTH = 460
const val WINDOW_HEIGHT = 280
private const val HEADER_HEIGHT = 28
private const val SIDEBAR_WIDTH = 108
private const val LIST_WIDTH = 176
private const val MAX_LIST_WIDTH = 240
private const val MAX_SETTING_WIDTH = 320
private const val SCREEN_MARGIN = Tokens.S4
private const val SIDEBAR_ITEM = 20
private const val MODULE_ROW = 30
private const val LIST_HEADER = 26
private const val SEARCH_WIDTH = 150

/**
 * Window size and column widths. Fixed 460x280 when "Fullscreen" is off; otherwise the window fills the
 * screen (minus a margin) and the extra width goes mostly to the settings pane.
 */
data class WindowLayout(val width: Int, val height: Int, val listWidth: Int) {
    val bodyHeight: Int get() = height - HEADER_HEIGHT
    val paneWidth: Int get() = width - SIDEBAR_WIDTH - listWidth
    val settingWidth: Int get() = (paneWidth - Tokens.S4 * 2).coerceAtMost(MAX_SETTING_WIDTH)
}

/** Reads snapshot state (screen size, Fullscreen setting), so composables using it follow changes. */
fun windowLayout(): WindowLayout {
    if (!ClickGUIModule.fullscreen) return WindowLayout(WINDOW_WIDTH, WINDOW_HEIGHT, LIST_WIDTH)
    val (screenW, screenH) = ClickGUI.screenSize
    val width = (screenW - SCREEN_MARGIN * 2).coerceAtLeast(WINDOW_WIDTH)
    val height = (screenH - SCREEN_MARGIN * 2).coerceAtLeast(WINDOW_HEIGHT)
    val list = (LIST_WIDTH + (width - WINDOW_WIDTH) / 4).coerceAtMost(MAX_LIST_WIDTH)
    return WindowLayout(width, height, list)
}

/** [text] cut to [width] pixels with an ellipsis (first line only). */
fun truncate(text: String, width: Int): String {
    val firstLine = text.lineSequence().firstOrNull().orEmpty()
    if (GuiFont.width(firstLine) <= width) return firstLine
    if (width <= GuiFont.width("…")) return ""
    var end = firstLine.length
    while (end > 0 && GuiFont.width(firstLine.substring(0, end).trimEnd() + "…") > width) end--
    return firstLine.substring(0, end).trimEnd() + "…"
}

/** Modules listed in the GUI. The Click GUI module itself lives under "Settings" in the sidebar. */
fun modulesIn(category: Category): List<Module> =
    ModuleManager.modulesByCategory[category].orEmpty().filter { it !== ClickGUIModule }.sortedBy { it.name }

fun visibleCategories(): List<Category> = Category.categories.values.filter { modulesIn(it).isNotEmpty() }

/** Matches module name/description or any visible-type setting name (Click GUI settings included). */
private fun searchResults(query: String): List<Module> =
    ModuleManager.modulesByCategory.values.flatten()
        .filter { (it !== ClickGUIModule && (it.name.contains(query, true) || it.description.contains(query, true))) || it.matchingSetting(query) != null }
        .sortedBy { it.name }

/** First setting whose name contains [query], or null. */
fun Module.matchingSetting(query: String): RenderableSetting<*>? =
    if (query.isEmpty()) null
    else settings.values.firstOrNull { it is RenderableSetting<*> && it !is SectionSetting && it.name.contains(query, true) } as RenderableSetting<*>?

/** True while searching and this setting's name matches: shown even in a collapsed section, label tinted. */
fun RenderableSetting<*>.matchesSearch(): Boolean =
    ClickGUI.searchString.isNotEmpty() && name.contains(ClickGUI.searchString, true)

private fun Module.areaLabel(): String? = when (areas.firstOrNull()) {
    null -> null
    Island.Dungeon, Island.DungeonHub -> "Dungeon"
    Island.Kuudra -> "Kuudra"
    Island.CrimsonIsle -> "Crimson"
    else -> areas.first().displayName
}

/** True when the module's area is unknown to matter or the player is in it (singleplayer counts as everywhere). */
private fun Module.inArea(): Boolean =
    areas.isEmpty() || ClickGUI.currentArea == Island.SinglePlayer || ClickGUI.currentArea in areas

@Composable
fun FeetWindow() {
    val layout = windowLayout()
    Column {
        WindowHeader()
        Row {
            Sidebar()
            ModuleList()
            SettingsPane()
        }
    }
        .size(layout.width, layout.height)
        .offset({ ((ClickGUI.virtualWidth - layout.width) / 2).coerceAtLeast(0) }, { ((ClickGUI.virtualHeight - layout.height) / 2).coerceAtLeast(0) })
        .drawBehind { graphics ->
            graphics.roundedShadow(x, y, right, bottom, Tokens.SHADOW, 16f, Tokens.LARGE)
            graphics.roundedRect(x, y, right, bottom, Tokens.BASE, Tokens.LARGE)
            graphics.roundedOutline(x, y, right, bottom, Tokens.LINE, 1f, Tokens.LARGE)
        }
}

// ---------- Header ----------

@Composable
private fun WindowHeader() {
    val version = remember { FeetMod.version.friendlyString }
    val windowWidth = windowLayout().width
    Box {
        KitTextField(
            ClickGUI.searchString, { ClickGUI.searchString = it },
            placeholder = "Search    Ctrl+F", maxLength = 24, focusRequester = ClickGUI.searchFocus,
        ).width(SEARCH_WIDTH).offset({ windowWidth - SEARCH_WIDTH - Tokens.S3 - HUD_BUTTON - Tokens.S2 }, { (HEADER_HEIGHT - TEXT_FIELD_HEIGHT) / 2 })
        KitButton("HUD", fixedWidth = HUD_BUTTON) { mc.setScreenAndShow(HudManager) }
            .offset({ windowWidth - Tokens.S3 - HUD_BUTTON }, { (HEADER_HEIGHT - BUTTON_HEIGHT) / 2 })
    }
        .size(windowWidth, HEADER_HEIGHT)
        .drawBehind { graphics ->
            val textY = y + (height - 8) / 2
            graphics.roundedRect(x + Tokens.S4, y + height / 2 - 3, x + Tokens.S4 + 6, y + height / 2 + 3, Tokens.accent, 1.5f)
            val wordX = x + Tokens.S4 + 6 + Tokens.S2 + 2
            graphics.guiText("§lFeet", wordX, textY, Tokens.TEXT, false)
            graphics.guiText(version, wordX + GuiFont.width("§lFeet") + Tokens.S2, textY, Tokens.TEXT_MUTED, false)
            graphics.fill(x, bottom - 1, right, bottom, Tokens.LINE)
        }
}

private const val HUD_BUTTON = 36

// ---------- Sidebar ----------

@Composable
private fun Sidebar() {
    val categories = remember { visibleCategories() }
    val settingsSelected = { ClickGUI.selectedModule === ClickGUIModule && ClickGUI.searchString.isEmpty() }
    val selectedIndex = categories.indexOf(ClickGUI.selectedCategory)
    val slide = animateFloatAsState(selectedIndex.coerceAtLeast(0).toFloat(), Tokens.NORMAL, Easing.EASE_OUT)
    val showSlide = selectedIndex >= 0 && ClickGUI.searchString.isEmpty() && !settingsSelected()
    val bodyHeight = windowLayout().bodyHeight

    Box {
        Column {
            Box().height(Tokens.S3)
            Canvas { graphics -> graphics.guiText("MODULES", x + Tokens.S4, y, Tokens.TEXT_MUTED, false) }.size(SIDEBAR_WIDTH, 12)
            Column {
                for (category in categories) key(category) {
                    SidebarItem(category.name, modulesIn(category).size.toString(), { ClickGUI.selectedCategory == category && !settingsSelected() }) {
                        ClickGUI.selectCategory(category)
                    }
                }
            }.drawBehind { graphics ->
                if (!showSlide) return@drawBehind
                val top = y + (slide.value * SIDEBAR_ITEM).roundToInt()
                graphics.roundedRect(x + Tokens.S2, top + 1, right - Tokens.S2, top + SIDEBAR_ITEM - 1, Tokens.accentSoft, Tokens.R_MEDIUM)
                graphics.roundedRect(x + Tokens.S2, top + 5, x + Tokens.S2 + 2, top + SIDEBAR_ITEM - 5, Tokens.accent, 1f)
            }
        }
        Column {
            KitDivider().width(SIDEBAR_WIDTH - Tokens.S4 * 2).offset({ Tokens.S4 })
            Box().height(Tokens.S2)
            SidebarItem("Settings", null, settingsSelected) { ClickGUI.selectModule(ClickGUIModule) }
                .drawBehind { graphics ->
                    if (!settingsSelected()) return@drawBehind
                    graphics.roundedRect(x + Tokens.S2, y + 1, right - Tokens.S2, bottom - 1, Tokens.accentSoft, Tokens.R_MEDIUM)
                }
        }.offset(y = { bodyHeight - SIDEBAR_ITEM - Tokens.S3 - Tokens.S2 - 1 })
    }
        .size(SIDEBAR_WIDTH, bodyHeight)
        .drawBehind { graphics -> graphics.fill(right - 1, y, right, bottom, Tokens.LINE) }
}

@Composable
private fun SidebarItem(label: String, trailing: String?, selected: () -> Boolean, onClick: () -> Unit): UiNode {
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    return Canvas { graphics ->
        if (hover.value > 0f && !selected())
            graphics.roundedRect(x + Tokens.S2, y + 1, right - Tokens.S2, bottom - 1, Tokens.alpha(Tokens.CONTROL, hover.value), Tokens.R_MEDIUM)
        val textY = y + (height - 8) / 2
        val color = if (selected()) Tokens.TEXT else Tokens.mix(Tokens.TEXT_SECONDARY, Tokens.TEXT, hover.value)
        val labelSpace = width - Tokens.S4 * 2 - (trailing?.let { GuiFont.width(it) + Tokens.S2 } ?: 0)
        graphics.guiText(truncate(label, labelSpace), x + Tokens.S4, textY, color, false)
        if (trailing != null) graphics.guiText(trailing, right - Tokens.S4 - GuiFont.width(trailing), textY, Tokens.TEXT_MUTED, false)
    }.size(SIDEBAR_WIDTH, SIDEBAR_ITEM).hoverable(interaction).clickable(onClick = onClick)
}

// ---------- Module list ----------

@Composable
private fun ModuleList() {
    val query = ClickGUI.searchString
    val category = ClickGUI.selectedCategory
    val modules = remember(query, category) { if (query.isNotEmpty()) searchResults(query) else category?.let(::modulesIn).orEmpty() }
    val scroll = remember(query, category) { ScrollState(MODULE_ROW / 2) }
    val selectedIndex = modules.indexOf(ClickGUI.selectedModule)
    val slide = animateFloatAsState(selectedIndex.coerceAtLeast(0).toFloat(), Tokens.NORMAL, Easing.EASE_OUT)
    val layout = windowLayout()
    val listWidth = layout.listWidth
    val viewport = layout.bodyHeight - LIST_HEADER - Tokens.S2
    SideEffect {
        ClickGUI.listedModules = modules
        if (selectedIndex >= 0) {
            val top = selectedIndex * MODULE_ROW
            if (top + scroll.offset < 0) scroll.offset = -top
            else if (top + MODULE_ROW + scroll.offset > viewport) scroll.offset = viewport - top - MODULE_ROW
        }
    }

    Column {
        val title = if (query.isNotEmpty()) "Results" else category?.name ?: ""
        Canvas { graphics ->
            val textY = y + (height - 8) / 2
            val count = modules.size.toString()
            // Count pinned to the right edge, title cut to the space before it: the two can't touch even if a
            // font measures bold text differently from how it draws it.
            val countX = right - Tokens.S4 - GuiFont.width(count)
            val shown = boldTruncate(title, countX - Tokens.S3 - (x + Tokens.S4))
            graphics.guiText(shown, x + Tokens.S4, textY, Tokens.TEXT, false)
            graphics.guiText(count, countX, textY, Tokens.TEXT_MUTED, false)
        }.size(listWidth, LIST_HEADER)

        if (modules.isEmpty()) {
            Canvas { graphics ->
                val text = "No modules match"
                graphics.guiText(text, x + (width - GuiFont.width(text)) / 2, y + 20, Tokens.TEXT_MUTED, false)
            }.size(listWidth, 40)
        } else {
            ScrollArea(scroll, { viewport }) {
                Column {
                    for (module in modules) key(module) { ModuleRow(module, query, listWidth) }
                }.drawBehind { graphics ->
                    if (selectedIndex < 0) return@drawBehind
                    val top = y + (slide.value * MODULE_ROW).roundToInt()
                    graphics.roundedRect(x + Tokens.S2, top + 1, right - Tokens.S2, top + MODULE_ROW - 1, Tokens.OVERLAY, Tokens.R_MEDIUM)
                    graphics.roundedRect(x + Tokens.S2, top + 8, x + Tokens.S2 + 2, top + MODULE_ROW - 8, Tokens.accent, 1f)
                }
            }.width(listWidth)
        }
    }
        .size(listWidth, layout.bodyHeight)
        .drawBehind { graphics -> graphics.fill(right - 1, y, right, bottom, Tokens.LINE) }
}

@Composable
private fun ModuleRow(module: Module, query: String, listWidth: Int) {
    val showCategory = query.isNotEmpty()
    val isSettings = module === ClickGUIModule
    val interaction = remember { InteractionSource() }
    val hover = animateProgress(Tokens.FAST) { interaction.hovered }
    val badge = remember(showCategory) { if (isSettings) "Settings" else if (showCategory) module.category.name else module.areaLabel() }
    val textRight = listWidth - Tokens.S4 - SWITCH_WIDTH - Tokens.S3
    val viaSetting = remember(query) {
        if (query.isEmpty() || (!isSettings && (module.name.contains(query, true) || module.description.contains(query, true)))) null
        else module.matchingSetting(query)?.name
    }
    val description = remember(viaSetting, textRight) { truncate(viaSetting?.let { "› $it" } ?: module.description, textRight - Tokens.S4) }
    val name = remember(textRight) { truncate(module.name, textRight - Tokens.S4) }

    Box {
        if (!isSettings) KitSwitch(module.enabled) { module.toggle() }
            .offset({ listWidth - Tokens.S4 - SWITCH_WIDTH }, { (MODULE_ROW - SWITCH_HEIGHT) / 2 })
    }
        .size(listWidth, MODULE_ROW)
        .hoverable(interaction)
        .clickable(onRightClick = { if (!isSettings) module.toggle() }) { ClickGUI.selectModule(module) }
        .drawBehind { graphics ->
            val selected = ClickGUI.selectedModule === module
            if (hover.value > 0f && !selected)
                graphics.roundedRect(x + Tokens.S2, y + 1, right - Tokens.S2, bottom - 1, Tokens.alpha(Tokens.RAISED, hover.value), Tokens.R_MEDIUM)
            val dim = !module.inArea()
            val nameX = x + Tokens.S4
            graphics.guiText(name, nameX, y + 6, if (dim) Tokens.TEXT_SECONDARY else Tokens.TEXT, false)
            if (badge != null) {
                val badgeX = nameX + GuiFont.width(name) + Tokens.S2
                val badgeW = GuiFont.width(badge) + Tokens.S2 * 2
                if (badgeX + badgeW <= x + textRight) {
                    val badgeColor = if (dim || showCategory) Tokens.TEXT_MUTED else Tokens.accent
                    graphics.roundedRect(badgeX, y + 5, badgeX + badgeW, y + 5 + BADGE_HEIGHT, Tokens.alpha(badgeColor, 0.16f), Tokens.R_SMALL)
                    graphics.guiText(badge, badgeX + Tokens.S2, y + 6, badgeColor, false)
                }
            }
            graphics.guiText(description, nameX, y + 17, if (viaSetting != null) Tokens.accent else Tokens.TEXT_MUTED, false)
        }
}

/** Bold "§l" title cut to [width] pixels (bold glyphs are wider, so measure with the prefix). */
private fun boldTruncate(text: String, width: Int): String {
    if (GuiFont.width("§l$text") <= width) return "§l$text"
    var end = text.length
    while (end > 0 && GuiFont.width("§l" + text.substring(0, end).trimEnd() + "…") > width) end--
    return if (end == 0) "" else "§l" + text.substring(0, end).trimEnd() + "…"
}

// ---------- Settings pane ----------

@Composable
private fun SettingsPane() {
    val module = ClickGUI.selectedModule
    val layout = windowLayout()
    Box {
        if (module != null) key(module) { ModuleSettings(module, layout) }
    }
        .size(layout.paneWidth, layout.bodyHeight)
        .drawBehind { graphics ->
            graphics.roundedRect(x, y, right, bottom, Tokens.RAISED, Corners(0f, 0f, Tokens.R_LARGE, 0f))
        }
}

@Composable
private fun ModuleSettings(module: Module, layout: WindowLayout) {
    val paneWidth = layout.paneWidth
    val settingWidth = layout.settingWidth
    val settings = remember { arrangeSettings(module) }
    val scroll = remember { ScrollState() }
    val showSwitch = module !== ClickGUIModule
    val title = if (module === ClickGUIModule) "Settings" else module.name
    val lines = remember(paneWidth) { GuiFont.split(module.description, paneWidth - Tokens.S4 * 2).take(3) }
    val titleSpace = paneWidth - Tokens.S4 * 2 - (if (showSwitch) SWITCH_WIDTH + Tokens.S3 else 0)
    val shownTitle = remember(titleSpace) { boldTruncate(title, titleSpace) }
    val enter = remember { Animatable(0f) }
    SideEffect { enter.animateTo(1f, Tokens.SLOW, Easing.EASE_OUT) }

    Column {
        val header = Box {
            if (showSwitch) KitSwitch(module.enabled) { module.toggle() }
                .offset({ paneWidth - Tokens.S4 - SWITCH_WIDTH }, { Tokens.S4 - 2 })
        }
            .size(paneWidth, Tokens.S4 + 12 + lines.size * 10 + Tokens.S3)
            .drawBehind { graphics ->
                graphics.guiText(shownTitle, x + Tokens.S4, y + Tokens.S4, Tokens.TEXT, false)
                lines.forEachIndexed { index, line ->
                    graphics.guiText(line, x + Tokens.S4, y + Tokens.S4 + 14 + index * 10, Tokens.TEXT_MUTED, false)
                }
            }
        KitDivider().width(paneWidth - Tokens.S4 * 2).offset({ Tokens.S4 })

        if (settings.isEmpty()) {
            Canvas { graphics -> graphics.guiText("No settings", x + Tokens.S4, y + Tokens.S3, Tokens.TEXT_MUTED, false) }.size(paneWidth, 24)
        } else {
            ScrollArea(scroll, { layout.bodyHeight - header.height - 1 - Tokens.S2 }) {
                CompositionLocalProvider(LocalRowWidth provides settingWidth) {
                    Column {
                        Box().height(Tokens.S2)
                        for ((setting, section) in settings) AnimatedVisibility({ setting.isVisible && (section?.value != false || setting.matchesSearch()) }) { setting.Content() }
                        Box().height(Tokens.S3)
                    }.offset({ Tokens.S4 })
                }
            }.width(paneWidth)
        }
    }.offset(y = { ((1f - enter.value) * 6).roundToInt() })
}

/**
 * Settings in pane order, each paired with the section that owns it (null = always shown).
 * The module keybind and HUD rows come first, outside any section; the rest keep declaration
 * order, and a [SectionSetting] or [DropdownSetting] starts a new section.
 */
private fun arrangeSettings(module: Module): List<Pair<RenderableSetting<*>, RenderableSetting<Boolean>?>> {
    val all = module.settings.values.filterIsInstance<RenderableSetting<*>>()
    val general = all.filter { (it is KeybindSetting && it.name == "Keybind") || it is HUDSetting }
    val result = ArrayList<Pair<RenderableSetting<*>, RenderableSetting<Boolean>?>>()
    general.forEach { result += it to null }
    var section: RenderableSetting<Boolean>? = null
    for (setting in all) {
        if (setting in general) continue
        when (setting) {
            is SectionSetting -> { section = setting; result += setting to null }
            is DropdownSetting -> { section = setting; result += setting to null }
            else -> result += setting to section
        }
    }
    return result
}

// ---------- Shared ----------

/** Vertical scroll container: clips to [viewport] and scrolls its content with the wheel. */
@Composable
fun ScrollArea(scroll: ScrollState, viewport: () -> Int, content: @Composable () -> Unit): UiNode {
    val eased = remember { Animatable(0f) }
    return Box {
        Box(content).offset(y = {
            eased.animateTo(scroll.offset.toFloat(), Tokens.FAST, Easing.EASE_OUT)
            eased.value.roundToInt()
        })
    }
        .height {
            scroll.maxScroll = height - viewport()
            viewport()
        }
        .clip()
        .onScroll { amount -> scroll.by(amount); true }
        .drawBehind { graphics ->
            if (scroll.maxScroll <= 0) return@drawBehind
            val content = height + scroll.maxScroll
            val thumb = (height.toFloat() * height / content).roundToInt().coerceAtLeast(12)
            val top = y + ((height - thumb) * (-eased.value / scroll.maxScroll)).roundToInt()
            graphics.roundedRect(right - 4, top, right - 2, top + thumb, Tokens.alpha(Tokens.TEXT, 0.18f), 1f)
        }
}

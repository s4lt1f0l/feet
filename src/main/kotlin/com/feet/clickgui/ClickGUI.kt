package com.feet.clickgui

import androidx.compose.runtime.*
import com.mojang.blaze3d.platform.InputConstants
import com.feet.FeetMod.mc
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.Popover
import com.feet.clickgui.ui.window.FeetWindow
import com.feet.clickgui.ui.window.WINDOW_HEIGHT
import com.feet.clickgui.ui.window.WINDOW_WIDTH
import com.feet.clickgui.ui.window.modulesIn
import com.feet.clickgui.ui.window.visibleCategories
import com.feet.features.Category
import com.feet.features.Module
import com.feet.features.ModuleManager
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.ui.animations.Easing
import com.feet.utils.ui.compose.FocusRequester
import com.feet.utils.ui.compose.UiHost
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component

object ClickGUI : FeetScreen(Component.literal("Click GUI")) {

    var searchString by mutableStateOf("")

    var selectedCategory by mutableStateOf<Category?>(null)
        private set
    var selectedModule by mutableStateOf<Module?>(null)
        private set

    /** Area the player is in, read once when the GUI opens (for location badges). */
    var currentArea: Island = Island.Unknown
        private set

    val searchFocus = FocusRequester()

    override val ui by lazy {
        UiHost {
            FeetWindow()
            Popover.PopoverLayer()
        }
    }

    /** Modules currently shown in the list (set by the list each composition), for arrow-key navigation. */
    var listedModules: List<Module> = emptyList()

    /** Virtual screen size at the last open/resize, as state so the window layout follows it. */
    var screenSize by mutableStateOf(WINDOW_WIDTH to WINDOW_HEIGHT)
        private set

    private var scale: Float = 1f
    override val guiScale: Float get() = scale

    private var openedAt = 0L

    val virtualWidth get() = (mc.window.guiScaledWidth / scale).toInt()
    val virtualHeight get() = (mc.window.guiScaledHeight / scale).toInt()

    fun selectCategory(category: Category) {
        Popover.close()
        searchString = ""
        selectedCategory = category
        selectedModule = modulesIn(category).firstOrNull()
        saveWindowState()
    }

    fun selectModule(module: Module) {
        Popover.close()
        selectedModule = module
        if (module !== ClickGUIModule) selectedCategory = module.category
        saveWindowState()
    }

    private fun saveWindowState() {
        val state = ClickGUIModule.windowState
        selectedCategory?.let { state[ClickGUIModule.WINDOW_CATEGORY] = it.name } ?: state.remove(ClickGUIModule.WINDOW_CATEGORY)
        selectedModule?.let { state[ClickGUIModule.WINDOW_MODULE] = it.name } ?: state.remove(ClickGUIModule.WINDOW_MODULE)
    }

    /** Selects the category/module saved in [ClickGUIModule.windowState]; false if nothing usable was saved. */
    private fun restoreWindowState(): Boolean {
        val state = ClickGUIModule.windowState
        val module = state[ClickGUIModule.WINDOW_MODULE]?.let { ModuleManager.modules[it.lowercase()] }
        val category = state[ClickGUIModule.WINDOW_CATEGORY]?.let { Category.categories[it] }?.takeIf { it in visibleCategories() }
        when {
            module != null && (module === ClickGUIModule || module.category in visibleCategories()) -> {
                selectedCategory = if (module === ClickGUIModule) category else module.category
                selectedModule = module
            }
            category != null -> selectCategory(category)
            else -> return false
        }
        return true
    }

    /** Forgets the saved selection; the next open starts at the first category. */
    fun resetWindowState() {
        ClickGUIModule.windowState.clear()
        selectedCategory = null
        selectedModule = null
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        val open = Easing.EASE_OUT.at(((System.nanoTime() - openedAt) / (Tokens.NORMAL * 1_000_000f)).coerceIn(0f, 1f))
        graphics.fill(0, 0, mc.window.guiScaledWidth, mc.window.guiScaledHeight, Tokens.alpha(Tokens.SCRIM, open))

        graphics.pose().pushMatrix()
        graphics.pose().scale(scale, scale)
        if (open < 1f) {
            val pivotX = virtualWidth / 2f
            val pivotY = virtualHeight / 2f
            val factor = 0.96f + 0.04f * open
            graphics.pose().translate(pivotX, pivotY)
            graphics.pose().scale(factor, factor)
            graphics.pose().translate(-pivotX, -pivotY)
        }

        ui.render(graphics, virtualWidth, virtualHeight, (mouseX / scale).toInt(), (mouseY / scale).toInt())

        graphics.pose().popMatrix()
        super.extractRenderState(graphics, mouseX, mouseY, partialTick)
    }

    override fun init() {
        super.init()
        scale = ClickGUIModule.clickGuiScale / mc.window.guiScale
        screenSize = virtualWidth to virtualHeight
        openedAt = System.nanoTime()
        currentArea = LocationUtils.peekArea()
        if (selectedCategory == null && selectedModule == null && !restoreWindowState()) visibleCategories().firstOrNull()?.let(::selectCategory)
        ui.focus(searchFocus)
    }

    override fun unhandledKey(event: KeyEvent): Boolean {
        when {
            event.key == InputConstants.KEY_ESCAPE && Popover.isOpen -> Popover.close()
            event.key == InputConstants.KEYCODE_F && event.hasControlDownWithQuirk() -> ui.focus(searchFocus)
            event.key == InputConstants.KEY_DOWN -> moveSelection(1)
            event.key == InputConstants.KEY_UP -> moveSelection(-1)
            event.key == InputConstants.KEY_RETURN -> selectedModule?.takeIf { it !== ClickGUIModule }?.toggle() ?: return false
            else -> return false
        }
        return true
    }

    private fun moveSelection(step: Int) {
        val list = listedModules.ifEmpty { return }
        val index = list.indexOf(selectedModule)
        val next = if (index < 0) (if (step > 0) 0 else list.lastIndex) else (index + step).coerceIn(0, list.lastIndex)
        selectModule(list[next])
    }

    override fun onClose() {
        Popover.close()
        super.onClose()
    }
}

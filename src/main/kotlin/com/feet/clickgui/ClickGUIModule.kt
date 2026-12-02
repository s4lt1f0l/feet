package com.feet.clickgui

import com.mojang.blaze3d.platform.InputConstants
import com.feet.clickgui.settings.AlwaysActive
import com.feet.clickgui.settings.impl.*
import com.feet.features.Category
import com.feet.features.Module
import com.feet.utils.Color

@AlwaysActive
object ClickGUIModule : Module(
    name = "Click GUI",
    description = "Allows you to customize the UI.",
    key = InputConstants.KEY_RSHIFT,
    category = Category.RENDER
) {
    val clickGuiScale: Float by NumberSetting("Click GUI Size", 2f, 1.0..4.0, 1, desc = "GUI scale the Click GUI is drawn at, whatever the video setting says. Capped to the biggest size that fits your screen; the size actually used then shows in brackets, e.g. 4 (3).",
        note = { ClickGUI.maxFittingSize().takeIf { it < clickGuiScale.toInt() }?.toString() })
    val fullscreen by BooleanSetting("Fullscreen", true, desc = "Click GUI window fills the screen. Off = fixed size window in the middle.")
    val font by SelectorSetting("Font", com.feet.utils.ui.FontChoice.NOTO_SANS, desc = "Font of the Click GUI and HUD editor. Noto Sans is cleaner; Minecraft is the pixel font. Reopen the GUI after changing.")
    val toggleNotification by SelectorSetting("Toggle Notifications", ToggleNotification.TOAST, desc = "How to tell you when a module is toggled with its keybind.")

    enum class ToggleNotification { TOAST, CHAT, OFF }
    val clickGUIColor by ColorSetting("Color", Color(50, 150, 220), desc = "The color of the Click GUI.")
    var hudSnap by BooleanSetting("HUD Snap", true, desc = "Snap HUDs to screen edges, the screen center and other HUDs while moving them. Hold Shift to move freely.")
    private val action by ActionSetting("Open HUD Editor", desc = "Opens the HUD editor when clicked.") { mc.setScreenAndShow(HudManager) }

    val devMessage by BooleanSetting("Developer Message", false, desc = "Sends development related messages to the chat.")

    val favoriteColors by MapSetting("Favorite Colors", mutableMapOf<Int, Color>())

    override fun onKeybind() {
        mc.setScreenAndShow(ClickGUI)
    }

    override fun onEnable() {
        mc.setScreenAndShow(ClickGUI)
        super.onEnable()
        toggle()
    }

    /** Last selected category and module of the Click GUI window (keys [WINDOW_CATEGORY], [WINDOW_MODULE]). */
    val windowState by MapSetting("Window State", mutableMapOf<String, String>())

    const val WINDOW_CATEGORY = "category"
    const val WINDOW_MODULE = "module"
}

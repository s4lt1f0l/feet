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
    val clickGuiScale by NumberSetting("Click GUI Size", 2f, 1.0..4.0, 0.25, desc = "GUI scale the Click GUI is drawn at, whatever the video setting says.")
    val enableNotification by BooleanSetting("Chat notifications", true, desc = "Sends a message when you toggle a module with a keybind")
    val clickGUIColor by ColorSetting("Color", Color(50, 150, 220), desc = "The color of the Click GUI.")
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

    val panelSetting by MapSetting("Panel Data", mutableMapOf<String, PanelData>())
    data class PanelData(var x: Int, var y: Int, var extended: Boolean = true)

    fun resetPositions() {
        Category.categories.forEach { (categoryName, category) ->
            panelSetting.getOrPut(categoryName) { PanelData(0, 0) }.apply {
                x = category.x
                y = category.y
                extended = true
            }
        }
    }
}

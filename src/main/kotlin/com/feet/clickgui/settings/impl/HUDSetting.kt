package com.feet.clickgui.settings.impl

import androidx.compose.runtime.Composable
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.feet.FeetMod.mc
import com.feet.clickgui.HudManager
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.clickgui.ui.kit.KitChip
import com.feet.clickgui.ui.kit.KitRow
import com.feet.clickgui.ui.kit.KitSwitch
import com.feet.features.Module
import com.feet.utils.ui.compose.clickable

class HUDSetting(
    name: String,
    hud: HudElement,
    val toggleable: Boolean = false,
    desc: String,
    val module: Module,
    val content: @Composable (example: Boolean) -> Unit,
) : RenderableSetting<HudElement>(name, desc), Saving {

    override val default: HudElement = hud
    override var value: HudElement = default

    val isEnabled: Boolean get() = module.enabled && value.enabled
    val hud get() = value

    @Composable
    override fun Content() {
        KitRow {
            KitChip({ "Move" }).clickable { mc.setScreenAndShow(HudManager) }
            if (toggleable) KitSwitch(hud.enabled) { hud.enabled = !hud.enabled }
        }
    }

    override fun write(gson: Gson): JsonElement = value.write()

    override fun read(element: JsonElement, gson: Gson) = value.read(element, toggleable)
}

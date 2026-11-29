package com.feet.clickgui.settings.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.clickgui.ui.kit.KitRow
import com.feet.clickgui.ui.kit.KitSwitch
import com.feet.utils.ui.compose.clickable

class BooleanSetting(
    name: String,
    override val default: Boolean = false,
    desc: String,
) : RenderableSetting<Boolean>(name, desc), Saving {

    override var value: Boolean by mutableStateOf(default)
    var enabled: Boolean by this::value

    @Composable
    override fun Content() {
        KitRow { KitSwitch(enabled) { enabled = !enabled } }.clickable { enabled = !enabled }
    }

    override fun write(gson: Gson): JsonElement = JsonPrimitive(enabled)

    override fun read(element: JsonElement, gson: Gson) {
        enabled = element.asBoolean
    }
}

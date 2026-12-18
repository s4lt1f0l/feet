package com.feet.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.feet.ui.settings.RenderableSetting
import com.feet.ui.settings.Saving
import com.feet.ui.kit.KitRow
import com.feet.ui.kit.KitSwitch
import com.feet.ui.compose.clickable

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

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
import com.feet.ui.theme.LocalRowWidth
import com.feet.ui.theme.Tokens
import com.feet.ui.kit.KitRow
import com.feet.ui.kit.KitTextField
import com.feet.ui.compose.Box
import com.feet.ui.compose.Column
import com.feet.ui.compose.height
import com.feet.ui.compose.width

class StringSetting(
    name: String,
    override val default: String = "",
    val length: Int = 32,
    desc: String,
    private val placeholder: String
) : RenderableSetting<String>(name, desc), Saving {

    private var text by mutableStateOf(default)

    override var value: String
        get() = text
        set(value) {
            if (value.length <= length) text = value
        }

    @Composable
    override fun Content() {
        Column {
            KitRow(height = LABEL_HEIGHT)
            KitTextField(value, { value = it }, placeholder, length).width(LocalRowWidth.current)
            Box().height(Tokens.S2)
        }
    }

    override fun write(gson: Gson): JsonElement = JsonPrimitive(value)

    override fun read(element: JsonElement, gson: Gson) {
        element.asString?.let { value = it }
    }

    private companion object {
        const val LABEL_HEIGHT = 16
    }
}

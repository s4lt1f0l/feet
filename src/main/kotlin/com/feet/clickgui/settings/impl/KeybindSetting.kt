package com.feet.clickgui.settings.impl

import androidx.compose.runtime.*
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.mojang.blaze3d.platform.InputConstants
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.settings.Saving
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.KitChip
import com.feet.clickgui.ui.kit.KitRow
import com.feet.utils.ui.compose.onFocusChanged
import com.feet.utils.ui.compose.onKey
import com.feet.utils.ui.compose.pointerInput
import org.lwjgl.sdl.SDLMouse

class KeybindSetting(
    name: String,
    override val default: InputConstants.Key,
    desc: String
) : RenderableSetting<InputConstants.Key>(name, desc), Saving {

    constructor(name: String, defaultKeyCode: Int, desc: String = "") : this(name, InputConstants.Type.KEYBOARD.getOrCreate(defaultKeyCode), desc)

    override var value: InputConstants.Key = default
    val boundKey: InputConstants.Key get() = value

    var onPress: (() -> Unit)? = null

    private var namedKey: InputConstants.Key? = null
    private var keyName = ""

    private val boundName: String
        get() {
            val key = value
            if (key !== namedKey) {
                namedKey = key
                keyName = if (key == InputConstants.UNKNOWN) "None" else key.displayName.string
            }
            return keyName
        }

    fun onPress(block: () -> Unit): KeybindSetting {
        onPress = block
        return this
    }

    @Composable
    override fun Content() {
        var listening by remember { mutableStateOf(false) }

        KitRow {
            KitChip(
                { if (listening) "Press a key…" else boundName },
                active = { listening },
                color = { if (listening) Tokens.accent else if (value == InputConstants.UNKNOWN) Tokens.TEXT_MUTED else Tokens.TEXT },
            )
                .pointerInput { event ->
                    when {
                        listening -> {
                            value = InputConstants.Type.MOUSE.getOrCreate(event.button())
                            listening = false
                        }
                        event.button() == InputConstants.MOUSE_BUTTON_LEFT -> listening = true
                        event.button() == InputConstants.MOUSE_BUTTON_RIGHT -> value = InputConstants.UNKNOWN
                        else -> return@pointerInput false
                    }
                    true
                }
                .onKey { event ->
                    if (!listening) return@onKey false
                    when (event.key) {
                        InputConstants.KEY_ESCAPE, InputConstants.KEY_BACKSPACE -> value = InputConstants.UNKNOWN
                        InputConstants.KEY_RETURN -> Unit
                        else -> value = InputConstants.getKey(event)
                    }
                    listening = false
                    true
                }
                .onFocusChanged { if (!it) listening = false }
        }
    }

    override fun write(gson: Gson): JsonElement = JsonPrimitive(value.name)

    override fun read(element: JsonElement, gson: Gson) {
        value = element.asString?.let(InputConstants::getKey) ?: return
    }

    companion object {
        fun InputConstants.Key.isDown(): Boolean =
            this != InputConstants.UNKNOWN && when (type) {
                InputConstants.Type.KEYBOARD -> InputConstants.isKeyDown(value)
                InputConstants.Type.MOUSE -> SDLMouse.SDL_GetMouseState(null, null) and (1 shl (value - 1)) != 0
            }
    }
}

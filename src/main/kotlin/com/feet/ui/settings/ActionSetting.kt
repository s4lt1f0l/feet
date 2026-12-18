package com.feet.ui.settings

import androidx.compose.runtime.Composable
import com.feet.ui.settings.RenderableSetting
import com.feet.ui.theme.LocalRowWidth
import com.feet.ui.theme.Tokens
import com.feet.ui.kit.BUTTON_HEIGHT
import com.feet.ui.kit.KitButton
import com.feet.ui.kit.hint
import com.feet.ui.compose.Box
import com.feet.ui.compose.offset
import com.feet.ui.compose.size

class ActionSetting(
    name: String,
    desc: String,
    override val default: () -> Unit = {}
) : RenderableSetting<() -> Unit>(name, desc) {

    override var value: () -> Unit = default

    var action: () -> Unit by this::value

    @Composable
    override fun Content() {
        val width = LocalRowWidth.current
        Box {
            KitButton(name, fixedWidth = width) { action() }.offset(y = { (Tokens.ROW_HEIGHT + 2 - BUTTON_HEIGHT) / 2 })
        }.size(width, Tokens.ROW_HEIGHT + 2).hint(description)
    }
}

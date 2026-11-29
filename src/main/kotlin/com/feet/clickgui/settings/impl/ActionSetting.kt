package com.feet.clickgui.settings.impl

import androidx.compose.runtime.Composable
import com.feet.clickgui.settings.RenderableSetting
import com.feet.clickgui.theme.LocalRowWidth
import com.feet.clickgui.theme.Tokens
import com.feet.clickgui.ui.kit.BUTTON_HEIGHT
import com.feet.clickgui.ui.kit.KitButton
import com.feet.clickgui.ui.kit.hint
import com.feet.utils.ui.compose.Box
import com.feet.utils.ui.compose.offset
import com.feet.utils.ui.compose.size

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

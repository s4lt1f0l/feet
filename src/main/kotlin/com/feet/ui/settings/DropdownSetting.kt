package com.feet.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.feet.ui.settings.RenderableSetting
import com.feet.ui.theme.LocalRowWidth
import com.feet.ui.kit.KitSectionHeader
import com.feet.ui.kit.hint
import com.feet.ui.compose.width

/**
 * A setting intended to show or hide other settings in the GUI (via `withDependency`).
 * Drawn as a collapsible section header; also ends the previous [SectionSetting].
 *
 * @author Bonsai
 */
class DropdownSetting(
    name: String,
    override val default: Boolean = false,
    desc: String
) : RenderableSetting<Boolean>(name, desc) {

    override var value: Boolean by mutableStateOf(default)
    private var enabled: Boolean by this::value

    @Composable
    override fun Content() {
        KitSectionHeader(name, enabled) { enabled = !enabled }.width(LocalRowWidth.current).hint(description)
    }
}

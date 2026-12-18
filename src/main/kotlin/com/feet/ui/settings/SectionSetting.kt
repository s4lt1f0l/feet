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
 * Collapsible group header in the settings pane. Every setting declared after it, up to the next
 * section (or [DropdownSetting]), belongs to it and hides while it is collapsed.
 *
 * Not saved: only the open/closed state, which resets each session. The name must be unique within
 * the module (settings are keyed by name).
 */
class SectionSetting(
    name: String,
    override val default: Boolean = true,
    desc: String = "",
) : RenderableSetting<Boolean>(name, desc) {

    override var value: Boolean by mutableStateOf(default)
    var expanded: Boolean by this::value

    @Composable
    override fun Content() {
        KitSectionHeader(name, expanded) { expanded = !expanded }.width(LocalRowWidth.current).hint(description)
    }
}

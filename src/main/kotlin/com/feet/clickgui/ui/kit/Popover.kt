package com.feet.clickgui.ui.kit

import androidx.compose.runtime.*
import com.feet.clickgui.ClickGUI
import com.feet.clickgui.theme.Tokens
import com.feet.utils.render.roundedOutline
import com.feet.utils.render.roundedRect
import com.feet.utils.render.roundedShadow
import com.feet.utils.ui.animations.Easing
import com.feet.utils.ui.compose.*
import kotlin.math.roundToInt

/**
 * One floating panel at a time, anchored below (or above, if no room) a node.
 * Drawn by [PopoverLayer], which must be the last child of the GUI root so it is picked first.
 * Clicking outside, scrolling outside or pressing Esc closes it.
 */
object Popover {
    private class Entry(val anchor: UiNode, val owner: Any, val content: @Composable () -> Unit)

    private var current by mutableStateOf<Entry?>(null)

    val isOpen: Boolean get() = current != null

    fun isOpenFor(owner: Any): Boolean = current?.owner === owner

    /** Opens [content] under [anchor]; calling again for the same [owner] toggles it closed. */
    fun toggle(anchor: UiNode, owner: Any, content: @Composable () -> Unit) {
        current = if (current?.owner === owner) null else Entry(anchor, owner, content)
    }

    fun close() {
        current = null
    }

    @Composable
    fun PopoverLayer() {
        val entry = current ?: return
        key(entry) {
            val enter = remember { Animatable(0f) }
            SideEffect { enter.animateTo(1f, Tokens.FAST, Easing.EASE_OUT) }

            // Outside-click catcher covering the screen.
            Box()
                .width { ClickGUI.virtualWidth }.height { ClickGUI.virtualHeight }
                .pointerInput { close(); true }
                .onScroll { close(); true }

            lateinit var panel: UiNode
            panel = Box { Padded(Tokens.S3) { entry.content() } }
                .offset(
                    {
                        // right-aligned with the anchor
                        (entry.anchor.right - panel.width).coerceIn(Tokens.S2, (ClickGUI.virtualWidth - panel.width - Tokens.S2).coerceAtLeast(0))
                    },
                    {
                        val anchor = entry.anchor
                        val below = anchor.bottom + Tokens.S2
                        val y = if (below + panel.height > ClickGUI.virtualHeight - Tokens.S2) anchor.y - Tokens.S2 - panel.height else below
                        y.coerceAtLeast(Tokens.S2) + ((1f - enter.value) * -4).roundToInt()
                    },
                )
                .pointerInput { true } // clicks on the panel background don't fall through to the catcher
                .onScroll { true }
                .scale { 0.97f + 0.03f * enter.value }
                .drawBehind { graphics ->
                    graphics.roundedShadow(x, y, right, bottom, Tokens.SHADOW, 10f, Tokens.MEDIUM)
                    graphics.roundedRect(x, y, right, bottom, Tokens.OVERLAY, Tokens.R_MEDIUM)
                    graphics.roundedOutline(x, y, right, bottom, Tokens.LINE, 1f, Tokens.R_MEDIUM)
                }
        }
    }
}

/** Adds [pad] pixels of empty space on every side of [content]. */
@Composable
fun Padded(pad: Int, content: @Composable () -> Unit): UiNode =
    Column {
        Box().height(pad)
        Row {
            Box().size(pad, 1)
            Column(content = content)
            Box().size(pad, 1)
        }
        Box().height(pad)
    }

// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.utils.navigation

import com.feet.FeetMod.mc
import net.minecraft.client.multiplayer.chat.GuiMessage
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import java.util.UUID

/**
 * Clickable chat lines that run Kotlin code (via the hidden `/feetnav action <token>` command),
 * and chat lines that replace their previous version instead of stacking.
 */
object ChatActions {

    private class Action(val run: () -> Unit, val oneTime: Boolean)

    private val actions = LinkedHashMap<String, Action>()

    fun clickable(text: String, hover: String? = null, oneTime: Boolean = false, onClick: () -> Unit): MutableComponent {
        val token = UUID.randomUUID().toString().substring(0, 8)
        actions[token] = Action(onClick, oneTime)
        while (actions.size > MAX_ACTIONS) actions.remove(actions.keys.first())
        return Component.literal(text).withStyle { style ->
            var s = style.withClickEvent(ClickEvent.RunCommand("/feetnav action $token"))
            if (hover != null) s = s.withHoverEvent(HoverEvent.ShowText(Component.literal(hover)))
            s
        }
    }

    /** Runs the action behind [token]; false if it expired. */
    fun run(token: String): Boolean {
        val action = actions[token] ?: return false
        if (action.oneTime) actions.remove(token)
        action.run()
        return true
    }

    /** Sends [component] to chat, removing the previous line sent with the same [key] first. */
    fun replaceable(key: String, component: Component) {
        val tagged = Component.empty().append(component).withStyle { it.withInsertion(INSERTION_PREFIX + key) }
        mc.execute {
            val chat = mc.gui.hud.chat
            val removed = chat.allMessages.removeIf { hasInsertion(it, INSERTION_PREFIX + key) }
            if (removed) chat.refreshTrimmedMessages()
            chat.addClientSystemMessage(tagged)
        }
    }

    fun remove(key: String) = mc.execute {
        val chat = mc.gui.hud.chat
        if (chat.allMessages.removeIf { hasInsertion(it, INSERTION_PREFIX + key) }) chat.refreshTrimmedMessages()
    }

    private fun hasInsertion(message: GuiMessage, insertion: String): Boolean = hasInsertion(message.content(), insertion, 0)

    private fun hasInsertion(component: Component, insertion: String, depth: Int): Boolean {
        if (component.style.insertion == insertion) return true
        if (depth > 3) return false
        return component.siblings.any { hasInsertion(it, insertion, depth + 1) }
    }

    private const val MAX_ACTIONS = 500
    private const val INSERTION_PREFIX = "feet:replace:"
}

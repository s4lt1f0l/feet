package com.feet.features.impl.skyblock

// Port of SkyHanni's UltraRareBookAlert (LGPL, see licenses/); ultra-rare item list from SkyHanni-REPO ExperimentationTable.
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.drawAtHud
import com.feet.events.GuiEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.SkyHanniRepo
import com.feet.utils.itemId
import com.feet.utils.loreString
import com.feet.utils.modMessage
import com.feet.utils.noControlCodes
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import com.feet.utils.skyblock.Island
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.sounds.SoundEvents

/**
 * Superpairs (Experimentation Table): title + sound + chat line when an ULTRA-RARE book
 * (or ultra-rare item) is uncovered. Once per Superpairs GUI.
 */
object UltraRareBookAlert : Module(
    name = "Ultra Rare Book Alert",
    description = "Superpairs: title, sound and chat message when you uncover an ULTRA-RARE book or item."
) {
    override val areas = setOf(Island.PrivateIsland)

    private val sound by BooleanSetting("Sound", true, desc = "Plays the ender dragon growl with the title.")
    private val chat by BooleanSetting("Chat Message", true, desc = "Local chat line naming what you found.")

    private val alert = ScreenAlert()
    private val alertHud by HUD(
        "Ultra Rare Alert", "Title shown over the Superpairs GUI when an ultra-rare reward is uncovered.",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) alert.renderCalloutPreview(this, "ULTRA-RARE BOOK!", "Smite VII", COLOR)
        else if (mc.gui.screen() is AbstractContainerScreen<*> || !alert.render(this)) return@HUD 0 to 0
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    private const val UNPLACED = -10000
    private const val COLOR = 0xAA00AA
    // "Superpairs (Metaphysical)"
    private val superpairsRegex = Regex("""Superpairs \(.+\)""")

    private var ultraRareItems: Set<String> = emptySet()
    private var screen: AbstractContainerScreen<*>? = null
    private var found = false

    init {
        on<TickEvent.End> {
            val container = mc.gui.screen() as? AbstractContainerScreen<*>
            if (container == null || !superpairsRegex.matches(container.title.string.noControlCodes.trim())) {
                screen = null
                return@on
            }
            if (container !== screen) {
                screen = container
                found = false
            }
            if (!found) scan(container)
        }

        on<GuiEvent.DrawTooltip> {
            if (!alert.isShowing || screen !is AbstractContainerScreen<*>) return@on
            centerAlertHud()
            guiGraphics.drawAtHud(alertHud) { alert.render(this) } // above the GUI
        }
    }

    private fun scan(container: AbstractContainerScreen<*>) {
        for (slot in container.menu.slots) {
            if (slot.container === mc.player?.inventory) continue
            val stack = slot.item.takeUnless { it.isEmpty } ?: continue
            val lore = stack.loreString
            // Book: "XX ULTRA-RARE BOOK! XX" as first lore line, enchant name two lines below.
            if (lore.firstOrNull()?.contains("ULTRA-RARE BOOK!") == true) {
                val name = lore.getOrNull(2)?.noControlCodes?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                return notify(name, isBook = true)
            }
            if (stack.itemId in ultraRareItems) return notify(stack.hoverName.string.noControlCodes.trim(), isBook = false)
        }
    }

    private fun notify(name: String, isBook: Boolean) {
        found = true
        val label = if (isBook) "ULTRA-RARE BOOK!" else "ULTRA-RARE ITEM!"
        alert.showCallout(label, name, COLOR, 2000)
        if (sound) playSoundAtPlayer(SoundEvents.ENDER_DRAGON_GROWL, 1f, 1f)
        if (chat) modMessage("You have uncovered an §d§kXX§5 $label §d§kXX§r! You found: §9$name")
    }

    private fun centerAlertHud() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = (mc.window.guiScaledHeight * 0.12f).toInt()
    }

    override fun onEnable() {
        super.onEnable()
        SkyHanniRepo.load("ExperimentationTable") { json ->
            ultraRareItems = json.asJsonObject.getAsJsonArray("ultra_rare_rewards")?.map { it.asString }?.toSet().orEmpty()
        }
    }
}

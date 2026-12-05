package com.feet.features.impl.skyblock

import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.noControlCodes
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.sounds.SoundEvents

/**
 * Crimson Isle: big title + sound when the tab list's "Volcano Explosivity" reads CATACLYSMIC,
 * once when you join a lobby that already is, and whenever it becomes Cataclysmic.
 */
object VolcanoAlert : Module(
    name = "Volcano Alert",
    description = "Crimson Isle: title + sound when the volcano is CATACLYSMIC (on join and when it changes)."
) {
    override val areas = setOf(Island.CrimsonIsle)

    private val sound by BooleanSetting("Sound", true, desc = "Plays a sound with the title.")

    private val alert = ScreenAlert()
    private val alertHud by HUD(
        "Volcano Alert", "Title shown when the volcano is Cataclysmic.",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) alert.renderCalloutPreview(this, "CATACLYSMIC!", "Volcano erupting", COLOR)
        else if (!alert.render(this)) return@HUD 0 to 0
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    private const val UNPLACED = -10000
    private const val COLOR = 0xFF5500
    // "Volcano Explosivity: CATACLYSMIC" (tab list widget, may be indented)
    private val volcanoRegex = Regex("""Volcano Explosivity:\s*(\w+)""", RegexOption.IGNORE_CASE)

    /** Last level read in this lobby; null until the first read after joining. */
    private var lastLevel: String? = null
    private var tick = 0

    init {
        on<LevelEvent.Load> { lastLevel = null }

        on<TickEvent.End> {
            if (++tick % 20 != 0 || !LocationUtils.isCurrentArea(Island.CrimsonIsle)) return@on
            val level = readLevel() ?: return@on
            val cataclysmic = level.equals("CATACLYSMIC", true)
            if (cataclysmic && !lastLevel.equals("CATACLYSMIC", true)) {
                alert.showCallout("CATACLYSMIC!", "Volcano erupting", COLOR, 3000)
                if (sound) playSoundAtPlayer(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.8f)
            }
            lastLevel = level
        }
    }

    private fun readLevel(): String? = mc.connection?.onlinePlayers?.firstNotNullOfOrNull { info ->
        info.tabListDisplayName?.string?.noControlCodes?.let { volcanoRegex.find(it)?.groupValues?.get(1) }
    }

    private fun centerAlertHud() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = (mc.window.guiScaledHeight * 0.22f).toInt()
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }
}

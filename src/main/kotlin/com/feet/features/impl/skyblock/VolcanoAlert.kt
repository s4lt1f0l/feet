package com.feet.features.impl.skyblock

import com.feet.FeetMod
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.LevelEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.noControlCodes
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import com.feet.utils.render.textDim
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import net.minecraft.sounds.SoundEvents
import java.io.File

/**
 * Crimson Isle: big title + sound when the tab list's "Volcano Explosivity" reads CATACLYSMIC,
 * once when you join a lobby that already is, and whenever it becomes Cataclysmic.
 * Lobby Visited HUD: how many different Crimson lobbies you were in within Revisit Span, and "Visited Xm ago" when you rejoin a Crimson lobby id you were in less than Revisit Span ago
 * (config/feet/volcano-lobbies.json, lobby id -> last time seen, saved every minute while there).
 */
object VolcanoAlert : Module(
    name = "Volcano Alert",
    description = "Crimson Isle: title + sound when the volcano is CATACLYSMIC (on join and when it changes)."
) {
    override val areas = setOf(Island.CrimsonIsle)

    private val sound by BooleanSetting("Sound", true, desc = "Plays a sound with the title.")
    private val revisitSpan by NumberSetting("Revisit Span", 120, 10..1440, 10, desc = "Lobby Visited HUD: counts the different Crimson lobbies you were in within this time, and shows 'Visited X ago' when you rejoin one.", unit = "min")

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

    private val visitedHud by HUD("Lobby Visited", "Crimson Isle lobbies you were in within Revisit Span (this one included), and 'Visited X ago' when you rejoin one (same lobby id).") { example ->
        if (example) {
            val (w, h) = textDim("§7Lobbies §f12 §8in 2h", 0, 0)
            val (w2, h2) = textDim("§7Visited §f42m §7ago §8(mini123A)", 0, h + 1)
            return@HUD maxOf(w, w2) to h + 1 + h2
        }
        if (!LocationUtils.isCurrentArea(Island.CrimsonIsle) || lobbyKeyLoaded == null) return@HUD 0 to 0
        val (w, h) = textDim("§7Lobbies §f$lobbyCount §8in ${fmtAgo(revisitSpan * 60_000L)}", 0, 0)
        val ago = visitedAgo ?: return@HUD w to h
        val (w2, h2) = textDim("§7Visited §f${fmtAgo(ago)} §7ago §8(${lobbyKeyLoaded.orEmpty()})", 0, h + 1)
        maxOf(w, w2) to h + 1 + h2
    }

    private const val UNPLACED = -10000
    private const val COLOR = 0xFF5500
    // "Volcano Explosivity: CATACLYSMIC" (tab list widget, may be indented)
    private val volcanoRegex = Regex("""Volcano Explosivity:\s*(\w+)""", RegexOption.IGNORE_CASE)

    /** Last level read in this lobby; null until the first read after joining. */
    private var lastLevel: String? = null
    private var tick = 0

    init {
        on<LevelEvent.Load> {
            lastLevel = null
            visitedAgo = null
            lobbyKeyLoaded = null
        }

        on<TickEvent.End> {
            if (++tick % 20 != 0 || !LocationUtils.isCurrentArea(Island.CrimsonIsle)) return@on
            trackLobby()
            val level = readLevel() ?: return@on
            val cataclysmic = level.equals("CATACLYSMIC", true)
            if (cataclysmic && !lastLevel.equals("CATACLYSMIC", true)) {
                alert.showCallout("CATACLYSMIC!", "Volcano erupting", COLOR, 3000)
                if (sound) playSoundAtPlayer(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.8f)
            }
            lastLevel = level
        }
    }

    // ---- Lobby memory: config/feet/volcano-lobbies.json, lobby id -> last time seen (ms) ----

    private val file = File(FeetMod.configFile, "volcano-lobbies.json")
    private val gson = Gson()
    private val type = object : TypeToken<MutableMap<String, Long>>() {}.type
    private var lobbyKeyLoaded: String? = null
    /** Ms between your last time in this lobby and joining it again, if within Revisit Span. */
    private var visitedAgo: Long? = null
    private var lastSave = 0L
    /** Different lobby ids seen within Revisit Span, current one included. */
    private var lobbyCount = 0

    private fun readSaved(): MutableMap<String, Long> =
        runCatching { gson.fromJson<MutableMap<String, Long>>(file.readText(), type) }.getOrNull() ?: mutableMapOf()

    /** First tick in a lobby: compare with the saved last-seen time. Then saves "seen now" once a minute. */
    private fun trackLobby() {
        val id = LocationUtils.lobbyId ?: return
        val now = System.currentTimeMillis()
        if (lobbyKeyLoaded != id) {
            lobbyKeyLoaded = id
            val ago = readSaved()[id]?.let { now - it }
            visitedAgo = ago?.takeIf { it in 0 until revisitSpan * 60_000L }
            lastSave = 0L
        }
        if (now - lastSave < 60_000) return
        lastSave = now
        val map = readSaved()
        map.entries.removeIf { now - it.value > 24 * 3600_000L } // longest Revisit Span
        map[id] = now
        lobbyCount = map.values.count { now - it < revisitSpan * 60_000L }
        runCatching { file.writeText(gson.toJson(map)) }
    }

    private fun fmtAgo(ms: Long): String {
        val m = ms / 60_000
        return if (m >= 60) "${m / 60}h" + (if (m % 60 != 0L) " ${m % 60}m" else "") else "${m}m"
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

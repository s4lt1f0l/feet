package com.feet.features.impl.skyblock

import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.clickgui.settings.impl.StringSetting
import com.feet.events.LevelEvent
import com.feet.events.MessageEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.events.core.onReceive
import com.feet.features.Module
import com.feet.utils.itemId
import com.feet.utils.modMessage
import com.feet.utils.noControlCodes
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.render.ScreenAlert
import com.feet.utils.sendCommand
import com.feet.utils.setTitle
import com.feet.utils.weaponStrength
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.sounds.SoundEvents
import java.util.Locale
import kotlin.math.abs

/**
 * Ragnarock Axe announcements and alerts.
 *
 * Uses dual detection so a server-side sound rename never breaks it:
 * 1. Sound packet at pitch 1.4920635 (94/63): Hypixel's custom wolf howl sounds (Dec 2026+) or legacy wolf death sounds.
 * 2. Raw Action Bar state machine: `CASTING IN ` while holding RAGNAROCK_AXE -> `CASTING` or `CANCELLED`.
 *
 * Deduplicates casts over 10s and cancels over 2s, and caches weapon Strength while channeling across quick swaps.
 */
object Ragnarock : Module(
    name = "Ragnarock",
    description = "Announces Strength gained from Ragnarock and alerts when a cast completes or is cancelled."
) {
    enum class MessageStyle(private val label: String) {
        ODIN("Odin"),
        COMPACT("Compact"),
        DETAILED("Detailed"),
        CUSTOM("Custom");

        override fun toString() = label
    }

    enum class AlertStyle(private val label: String) {
        TITLE("Title"),
        CALLOUT("Callout"),
        NEON("Neon"),
        GLITCH("Glitch"),
        FLASHY("Flashy");

        override fun toString() = label

        fun toScreenAlertStyle(): ScreenAlert.Style? = when (this) {
            NEON -> ScreenAlert.Style.NEON
            GLITCH -> ScreenAlert.Style.GLITCH
            FLASHY -> ScreenAlert.Style.FLASHY_AD
            TITLE, CALLOUT -> null
        }
    }

    private val strengthGained by BooleanSetting(
        "Strength Gained", true,
        desc = "Local chat message showing how much Strength you gained (1.5x the axe's Strength)."
    )
    private val announceParty by BooleanSetting(
        "Announce in Party", false,
        desc = "Also sends the gained Strength to party chat (/pc). Auto-sending chat on events is against Hypixel rules: ban risk, your choice."
    )
    private val messageStyle by SelectorSetting(
        "Message Style", MessageStyle.ODIN,
        desc = "Preset format for the gained-Strength message, or Custom to edit your own."
    ).withDependency { strengthGained || announceParty }
    private val localText by StringSetting(
        "Local Text", "&7Gained strength: &4{strength}", 96,
        desc = "Custom local chat text. {strength} = gained Strength, {base} = axe Strength. Supports & color codes.",
        placeholder = "&7Gained strength: &4{strength}"
    ).withDependency { (strengthGained || announceParty) && messageStyle == MessageStyle.CUSTOM }
    private val partyText by StringSetting(
        "Party Text", "Gained strength from Ragnarock: {strength}", 96,
        desc = "Custom party chat text. {strength} = gained Strength, {base} = axe Strength.",
        placeholder = "Gained strength from Ragnarock: {strength}"
    ).withDependency { (strengthGained || announceParty) && messageStyle == MessageStyle.CUSTOM }

    private val castAlert by BooleanSetting(
        "Cast Alert", true,
        desc = "On-screen alert when your Ragnarock cast finishes."
    )
    private val cancelAlert by BooleanSetting(
        "Cancel Alert", true,
        desc = "On-screen alert when your Ragnarock cast is cancelled."
    )
    private val alertSound by BooleanSetting(
        "Alert Sound", true,
        desc = "Play a pling sound with Cast and Cancel alerts."
    ).withDependency { castAlert || cancelAlert }
    private val alertStyle by SelectorSetting(
        "Alert Style", AlertStyle.TITLE,
        desc = "Title: vanilla title like Odin. Callout / Neon / Glitch / Flashy: movable HUD alert (move \"Ragnarock Alerts\" in the HUD editor)."
    ).withDependency { castAlert || cancelAlert }
    private val castText by StringSetting(
        "Cast Text", "&aCasted Rag", 64,
        desc = "Cast alert text. Supports {strength}, {base}, and & color codes.",
        placeholder = "&aCasted Rag"
    ).withDependency { castAlert }
    private val cancelText by StringSetting(
        "Cancel Text", "&cRagnarock Cancelled!", 64,
        desc = "Cancel alert text. Supports & color codes.",
        placeholder = "&cRagnarock Cancelled!"
    ).withDependency { cancelAlert }

    private const val UNPLACED = -10000
    private const val CAST_COLOR = 0x55FF55
    private const val CANCEL_COLOR = 0xFF5555

    private val alert = ScreenAlert()
    private val alertHud by HUD(
        "Ragnarock Alerts",
        "Movable alert for Ragnarock Cast and Cancel (used when Alert Style is not Title).",
        toggleable = false, x = UNPLACED, y = UNPLACED, scale = 0.6f,
    ) { example ->
        centerAlertHud()
        if (example) {
            val screenStyle = alertStyle.toScreenAlertStyle()
            if (screenStyle == null) alert.renderCalloutPreview(this, "Casted Rag", "+1236❁", CAST_COLOR)
            else alert.renderPreview(this, screenStyle, "Casted Rag", "+1236❁")
        } else if (!alert.render(this)) {
            return@HUD 0 to 0
        }
        ScreenAlert.BOX_WIDTH to ScreenAlert.BOX_HEIGHT
    }

    private fun centerAlertHud() {
        if (alertHud.x > UNPLACED / 2) return
        alertHud.x = ((mc.window.guiScaledWidth - ScreenAlert.BOX_WIDTH * alertHud.scale) / 2).toInt().coerceAtLeast(0)
        alertHud.y = (mc.window.guiScaledHeight * 0.22f).toInt()
    }

    private const val RAG_ID = "RAGNAROCK_AXE"
    private const val RAG_PITCH = 1.4920635f
    private const val CHANNEL_WINDOW_MS = 4_500L
    private const val CAST_DEDUP_MS = 10_000L
    private const val CANCEL_DEDUP_MS = 2_000L

    private val CANCEL_CHAT = Regex("""^Ragnarock was cancelled\b""")
    private val CASTING_WORD = Regex("""\bCASTING\b""")
    private val AMP_COLOR = Regex("""&([0-9a-fk-orA-FK-OR])""")

    // Lazy so SoundEvents registries aren't evaluated during ModuleManager.<clinit>.
    private val legacyWolfDeaths by lazy {
        SoundEvents.WOLF_SOUNDS.values.mapTo(HashSet()) { it.adultSounds().deathSound().value().location() }
    }

    private var cachedStrength = 0.0
    private var lastHeldMs = 0L
    private var channelUntilMs = 0L
    private var lastCastMs = 0L
    private var lastCancelMs = 0L
    private var lastPartyMs = 0L

    init {
        on<LevelEvent.Load> {
            channelUntilMs = 0L
            lastCastMs = 0L
            lastCancelMs = 0L
        }

        on<TickEvent.End> {
            val held = mc.player?.mainHandItem?.takeIf { it.itemId == RAG_ID } ?: return@on
            val s = held.weaponStrength
            if (s > 0.0) {
                cachedStrength = s
                lastHeldMs = System.currentTimeMillis()
            }
        }

        onReceive<ClientboundSoundPacket> {
            if (abs(getPitch() - RAG_PITCH) > 1e-4f) return@onReceive
            val loc = getSound().value().location()
            val match = (loc.namespace == "hypixel_skyblock" && loc.path.startsWith("mob.wolf_howl")) || loc in legacyWolfDeaths
            if (!match) return@onReceive

            mc.execute {
                val now = System.currentTimeMillis()
                val holding = mc.player?.mainHandItem?.itemId == RAG_ID
                if (!holding && now > channelUntilMs) return@execute
                onCastComplete(now)
            }
        }

        // Raw packet so other mods rewriting the action bar cannot mask CASTING / CANCELLED states.
        onReceive<ClientboundSystemChatPacket> {
            if (!overlay()) return@onReceive
            val bar = content().string.noControlCodes
            if ("CASTING" !in bar && "CANCELLED" !in bar) return@onReceive

            mc.execute {
                val now = System.currentTimeMillis()
                val held = mc.player?.mainHandItem?.takeIf { it.itemId == RAG_ID }
                when {
                    "CASTING IN " in bar -> {
                        if (held != null) {
                            held.weaponStrength.takeIf { it > 0.0 }?.let {
                                cachedStrength = it
                                lastHeldMs = now
                            }
                            channelUntilMs = now + CHANNEL_WINDOW_MS
                        }
                    }
                    "CANCELLED" in bar -> {
                        if (now <= channelUntilMs) {
                            channelUntilMs = 0L
                            onCancelled(now)
                        }
                    }
                    CASTING_WORD.containsMatchIn(bar) -> {
                        if (now <= channelUntilMs) {
                            channelUntilMs = 0L
                            onCastComplete(now)
                        }
                    }
                }
            }
        }

        on<MessageEvent.Chat> {
            if (CANCEL_CHAT.containsMatchIn(message.noControlCodes.trim())) {
                channelUntilMs = 0L
                onCancelled(System.currentTimeMillis())
            }
        }
    }

    private fun onCastComplete(now: Long) {
        if (now - lastCastMs < CAST_DEDUP_MS) return
        lastCastMs = now
        channelUntilMs = 0L

        val mainHand = mc.player?.mainHandItem
        val base = when {
            mainHand?.itemId == RAG_ID -> mainHand.weaponStrength.takeIf { it > 0.0 } ?: cachedStrength
            now - lastHeldMs <= CHANNEL_WINDOW_MS -> cachedStrength
            else -> 0.0
        }
        if (base > 0.0) cachedStrength = base

        val gained = (base * 1.5).toInt()
        val baseStr = if (base % 1.0 == 0.0) base.toInt().toString() else String.format(Locale.US, "%.1f", base)
        val gainedStr = if (base > 0.0) gained.toString() else "?"

        if (castAlert) {
            val rawTemplate = castText.ifBlank { "&aCasted Rag" }
            val expanded = expandTokens(rawTemplate, gainedStr, if (base > 0.0) baseStr else "?")
            val subtitle = if ("{strength}" in rawTemplate || base <= 0.0) "" else "+${gained}❁"
            showAlert(expanded, subtitle, CAST_COLOR)
        }

        if (base <= 0.0) return

        val (localMsg, partyMsg) = formatMessages(gained.toString(), baseStr)
        if (strengthGained) modMessage(toSectionCodes(localMsg))
        if (announceParty && now - lastPartyMs >= 1_000L) {
            val clean = stripAllColors(partyMsg).trim()
            if (clean.isNotEmpty()) {
                lastPartyMs = now
                sendCommand("pc $clean")
            }
        }
    }

    private fun onCancelled(now: Long) {
        if (now - lastCancelMs < CANCEL_DEDUP_MS) return
        lastCancelMs = now
        if (cancelAlert) showAlert(cancelText.ifBlank { "&cRagnarock Cancelled!" }, "", CANCEL_COLOR)
    }

    private fun formatMessages(gained: String, base: String): Pair<String, String> = when (messageStyle) {
        MessageStyle.ODIN -> "§7Gained strength: §4$gained" to "Gained strength from Ragnarock: $gained"
        MessageStyle.COMPACT -> "§7Rag: §c+${gained}❁" to "Rag: +$gained Strength"
        MessageStyle.DETAILED -> "§7Ragnarock: §c+${gained}❁ §8($base × 1.5)" to "Ragnarock: +$gained Strength (from $base)"
        MessageStyle.CUSTOM -> {
            val local = expandTokens(localText.ifBlank { "&7Gained strength: &4{strength}" }, gained, base)
            val party = expandTokens(partyText.ifBlank { "Gained strength from Ragnarock: {strength}" }, gained, base)
            local to party
        }
    }

    private fun expandTokens(template: String, gained: String, base: String): String =
        template.replace("{strength}", gained).replace("{base}", base)

    private fun toSectionCodes(text: String): String = AMP_COLOR.replace(text, "§$1")

    private fun stripAllColors(text: String): String = AMP_COLOR.replace(text, "").noControlCodes

    private fun showAlert(rawText: String, subtitle: String, color: Int) {
        val formatted = toSectionCodes(rawText)
        if (alertStyle == AlertStyle.TITLE) {
            setTitle(formatted)
        } else {
            val plain = formatted.noControlCodes
            val screenStyle = alertStyle.toScreenAlertStyle()
            if (screenStyle == null) alert.showCallout(plain, subtitle, color, 1500)
            else alert.show(screenStyle, plain, subtitle, durationMs = 1800, sound = null)
        }
        if (alertSound) playSoundAtPlayer(SoundEvents.NOTE_BLOCK_PLING.value())
    }
}

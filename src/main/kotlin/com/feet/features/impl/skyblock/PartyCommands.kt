package com.feet.features.impl.skyblock

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.DropdownSetting
import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SelectorSetting
import com.feet.events.MessageEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.alert
import com.feet.utils.getPositionString
import com.feet.utils.modMessage
import com.feet.utils.navigation.ChatActions
import com.feet.utils.noControlCodes
import com.feet.utils.playSoundAtPlayer
import com.feet.utils.sendCommand
import com.feet.utils.ServerUtils
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.PartyUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/**
 * `!` commands typed in party chat (by anyone not blacklisted, you included).
 * Confirm mode: `!pt`, `!w`, `!kick` wait for a [Run] click / Run Key; everything else is sent automatically.
 * Auto mode: everything is sent automatically.
 * Ideas from Odin ChatCommands (BSD) and Devonian PartyCommands (GPL-3, no code copied).
 */
object PartyCommands : Module(
    name = "Party Commands",
    description = "Reacts to !commands in party chat (!w, !pt, !f7, !coords, ...). Sends chat automatically: Hypixel ban risk."
) {
    enum class Mode { CONFIRM, AUTO; override fun toString() = if (this == CONFIRM) "Confirm" else "Auto" }

    private val mode by SelectorSetting("Mode", Mode.CONFIRM, desc = "Confirm: !pt, !w and !kick wait for your [Run] click or Run Key; the rest is sent automatically. Auto: everything is sent automatically.")
    private val runKey by KeybindSetting("Run Key", InputConstants.UNKNOWN, desc = "Runs the newest waiting !pt / !w / !kick.")
        .onPress { if (enabled) runNewest() }
    private val pendingTimeout by NumberSetting("Pending Timeout", 30, 5..120, 5, desc = "How long a waiting !pt / !w / !kick can still be run.", unit = "s")
    private val requestSound by BooleanSetting("Request Sound", true, desc = "Plays a ping when a command waits for your click.")
    private val delay by NumberSetting("Delay", 6, 0..20, 1, desc = "Ticks before sending. Raise it if Hypixel says 'Woah slow down'.", unit = " ticks")
    private val joinCooldown by NumberSetting("Join Cooldown", 30, 0..120, 1, desc = "Queue commands (!f7, !t5, ...) are refused this long after the party entered an instance (like Odin).", unit = "s")

    private val requeueSection by DropdownSetting("Auto Requeue", desc = "Starts the next run by itself when a run ends. Automation: Hypixel ban risk.")
    private val requeueDungeon by BooleanSetting("Requeue Dungeon", false, desc = "Sends /instancerequeue after '> EXTRA STATS <'.").withDependency { requeueSection }
    private val requeueKuudra by BooleanSetting("Requeue Kuudra", false, desc = "Sends /instancerequeue after Kuudra's 'Click HERE to re-queue' line.").withDependency { requeueSection }
    private val requeueDelay by NumberSetting("Requeue Delay", 2, 0..30, 1, desc = "Seconds after the run ends.", unit = "s").withDependency { requeueSection }
    private val stopOnLeave by BooleanSetting("Stop On Leave", true, desc = "No requeue if someone left or was kicked during the run.").withDependency { requeueSection }

    private val showCommands by DropdownSetting("Commands", desc = "Which ! command groups are enabled.")
    private val info by BooleanSetting("Info", true, desc = "!coords !fps !ping !tps !location !holding !time !help").withDependency { showCommands }
    private val fun_ by BooleanSetting("Fun", true, desc = "!cf !dice !8ball !boop").withDependency { showCommands }
    private val warp by BooleanSetting("Warp", true, desc = "!warp / !w → /p warp (leader).").withDependency { showCommands }
    private val transfer by BooleanSetting("Transfer", true, desc = "!pt [name] / !ptme → /p transfer (leader).").withDependency { showCommands }
    private val kick by BooleanSetting("Kick", true, desc = "!kick <name> → /p kick (leader).").withDependency { showCommands }
    private val allInvite by BooleanSetting("Allinvite", true, desc = "!allinv → /p settings allinvite (leader).").withDependency { showCommands }
    private val promoteDemote by BooleanSetting("Promote/Demote", true, desc = "!promote / !demote [name] (leader).").withDependency { showCommands }
    private val kickOffline by BooleanSetting("Kick Offline", true, desc = "!ko → /p kickoffline (leader).").withDependency { showCommands }
    private val invite by BooleanSetting("Invite", true, desc = "!inv <name> → /p invite (leader).").withDependency { showCommands }
    private val reinvite by BooleanSetting("Reinvite", true, desc = "!reinvite → invites the sender again after 5 s (leader).").withDependency { showCommands }
    private val queue by BooleanSetting("Queue", true, desc = "!e !f1-7 !m1-7 !t1-5 → /joininstance (leader).").withDependency { showCommands }
    private val downtime by BooleanSetting("Downtime", true, desc = "!dt [reason] → skips the next auto requeue and shows a reminder when the run ends. Clears itself after that one run.").withDependency { showCommands }

    private val partyMessage = Regex("""^Party > (?:\[[^]]*?] ?)?(\w{1,16})(?: [ቾ⚒])?: ?(.+)$""")
    private val dungeonEnd = Regex("""> EXTRA STATS <""")
    // Elle's "Good job everyone" line only shows in some runs; Hypixel's re-queue line ends every completed run.
    private val kuudraEnd = Regex("""Click HERE to re-queue into Kuudra's Hollow!""")
    // Odin: "[MVP+] Name entered MM The Catacombs, Floor VII!". Kuudra line unverified.
    private val instanceEnter = Regex("""\w{1,16} entered (?:MM )?(?:The Catacombs|Kuudra)""")

    private val floors = listOf("one", "two", "three", "four", "five", "six", "seven")
    private val kuudraTiers = listOf("normal", "hot", "burning", "fiery", "infernal")

    // ---- Sending ----
    private val outbox = ArrayDeque<Pair<Long, String>>() // send-at time → command (without /)
    private var lastSent = 0L
    private var lastJoin = 0L
    private var runStart = System.currentTimeMillis() // instance enter or previous run end
    private const val SEND_GAP_MS = 1000L

    private fun send(command: String, extraDelayMs: Long = 0) {
        outbox.addLast(System.currentTimeMillis() + delay * 50L + extraDelayMs to command)
    }

    private fun reply(text: Any) = send("pc $text")

    // ---- Confirm queue ----
    private class Pending(val key: String, val command: String, val at: Long)
    private val pending = ArrayList<Pending>()
    private var pendingId = 0

    private fun requestConfirm(sender: String, typed: String, command: String) {
        if (mode == Mode.AUTO) return send(command)
        val p = Pending("pcmd-${pendingId++}", command, System.currentTimeMillis())
        pending.add(p)
        while (pending.size > 5) ChatActions.remove(pending.removeAt(0).key)
        val line = Component.literal("§3Feet §8»§r §b$sender§7: §f$typed §8→ §7/$command ")
            .append(ChatActions.clickable("§a[Run]", "Send /$command", oneTime = true) { runPending(p) })
            .append(" ")
            .append(ChatActions.clickable("§c[Ignore]", "Drop it", oneTime = true) { dropPending(p) })
        ChatActions.replaceable(p.key, line)
        if (requestSound) playSoundAtPlayer(SoundEvents.NOTE_BLOCK_PLING.value())
    }

    private fun expired(p: Pending) = System.currentTimeMillis() - p.at > pendingTimeout * 1000L

    private fun runPending(p: Pending) {
        if (p !in pending) return modMessage("§cAlready handled.")
        dropPending(p)
        if (expired(p)) return modMessage("§cExpired (${pendingTimeout}s).")
        lastSent = 0 // explicit click: don't wait for the send gap
        outbox.addFirst(0L to p.command)
    }

    private fun dropPending(p: Pending) {
        pending.remove(p)
        ChatActions.remove(p.key)
    }

    fun runNewest() {
        pending.removeAll { expired(it).also { e -> if (e) ChatActions.remove(it.key) } }
        val p = pending.lastOrNull() ?: return modMessage("§7No waiting party command.")
        runPending(p)
    }

    fun clearPending() {
        pending.forEach { ChatActions.remove(it.key) }
        pending.clear()
        modMessage("§7Cleared waiting party commands.")
    }

    // ---- Blacklist ----
    private val blacklistFile = File(FeetMod.configFile, "party-blacklist.json")
    val blacklist: MutableSet<String> by lazy {
        runCatching { Gson().fromJson<MutableList<String>>(blacklistFile.readText(), object : TypeToken<MutableList<String>>() {}.type) }
            .getOrNull()?.toMutableSet() ?: mutableSetOf()
    }

    fun setBlacklisted(name: String, add: Boolean): Boolean {
        val changed = if (add) blacklist.add(name.lowercase()) else blacklist.remove(name.lowercase())
        if (changed) runCatching { blacklistFile.writeText(Gson().toJson(blacklist.sorted())) }
        return changed
    }

    // ---- Downtime ----
    private val dtReasons = LinkedHashMap<String, String>()
    private val dtCommands = setOf("downtime", "dt")

    private fun enabledCommands(): List<String> = buildList {
        if (info) addAll(listOf("coords", "fps", "ping", "tps", "location", "holding", "time", "help"))
        if (fun_) addAll(listOf("cf", "dice", "8ball", "boop"))
        if (warp) add("warp"); if (transfer) add("pt"); if (kick) add("kick")
        if (allInvite) add("allinv"); if (promoteDemote) addAll(listOf("promote", "demote"))
        if (kickOffline) add("ko"); if (invite) add("inv"); if (reinvite) add("reinvite")
        if (queue) addAll(listOf("f1-7", "m1-7", "t1-5", "e"))
        if (downtime) add("dt")
    }

    fun describe(): String = "§7Mode: §f$mode§7. Commands: §f!" + enabledCommands().joinToString(" §7!§f")

    init {
        on<MessageEvent.Chat> {
            val message = PartyUtils.clean(message)
            if (instanceEnter.containsMatchIn(message)) { lastJoin = System.currentTimeMillis(); runStart = lastJoin; return@on }
            if (dungeonEnd.containsMatchIn(message)) return@on onRunEnd(requeueDungeon)
            if (kuudraEnd.containsMatchIn(message)) return@on onRunEnd(requeueKuudra)
            val match = partyMessage.find(message) ?: return@on
            val (sender, text) = match.destructured
            if (!text.startsWith("!")) return@on
            // Blacklisted players can still ask for downtime: a lost !dt means an unwanted requeue.
            val cmd = text.drop(1).substringBefore(' ').lowercase()
            if (sender.lowercase() in blacklist && cmd !in dtCommands) return@on
            handle(sender, text.trim())
        }

        on<TickEvent.End> {
            val now = System.currentTimeMillis()
            val next = outbox.firstOrNull() ?: return@on
            if (now < next.first || now - lastSent < SEND_GAP_MS) return@on
            outbox.removeFirst()
            lastSent = now
            sendCommand(next.second)
        }
    }

    override fun onDisable() {
        outbox.clear()
        pending.forEach { ChatActions.remove(it.key) }
        pending.clear()
        super.onDisable()
    }

    private fun handle(sender: String, text: String) {
        val words = text.drop(1).split(" ").filter { it.isNotEmpty() }
        val cmd = words.firstOrNull()?.lowercase() ?: return
        val arg = words.getOrNull(1)?.takeIf { it.length in 1..16 && it.all { c -> c.isLetterOrDigit() || c == '_' } }
        val leader = PartyUtils.isLeader()

        when (cmd) {
            // Info
            "coords", "co" -> if (info) reply(getPositionString())
            "fps" -> if (info) reply("FPS: ${mc.fps}")
            "ping" -> if (info) reply("Ping: ${ServerUtils.currentPing}ms")
            "tps" -> if (info) reply("TPS: ${ServerUtils.getTpsString()}")
            "location", "loc" -> if (info) reply("Location: ${LocationUtils.peekArea().displayName}")
            "holding" -> if (info) reply("Holding: ${mc.player?.mainHandItem?.takeUnless { it.isEmpty }?.hoverName?.string?.noControlCodes ?: "nothing"}")
            "time" -> if (info) reply("Time: ${ZonedDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss z"))}")
            "help", "h" -> if (info) reply("Commands: !" + enabledCommands().joinToString(" !"))

            // Fun
            "cf" -> if (fun_) reply(if (Random.nextBoolean()) "Heads" else "Tails")
            "dice" -> if (fun_) reply("Dice: ${Random.nextInt(1, 7)}")
            "8ball" -> if (fun_) reply(eightBall.random())
            "boop" -> if (fun_ && arg != null) send("boop $arg")

            // Party (leader)
            "warp", "w" -> if (warp && leader) requestConfirm(sender, text, "p warp")
            "pt", "ptme", "transfer" -> if (transfer && leader) {
                val target = if (cmd == "ptme") sender else arg?.let(PartyUtils::findMember) ?: sender
                if (!target.equals(PartyUtils.selfName(), true)) requestConfirm(sender, text, "p transfer $target")
            }
            "kick", "k" -> if (kick && leader && arg != null) {
                val target = PartyUtils.findMember(arg)
                if (!target.equals(PartyUtils.selfName(), true)) requestConfirm(sender, text, "p kick $target")
            }
            "allinvite", "allinv" -> if (allInvite && leader) send("p settings allinvite")
            "promote" -> if (promoteDemote && leader) send("p promote ${arg?.let(PartyUtils::findMember) ?: sender}")
            "demote" -> if (promoteDemote && leader) send("p demote ${arg?.let(PartyUtils::findMember) ?: sender}")
            "kickoffline", "ko" -> if (kickOffline && leader) send("p kickoffline")
            "inv", "invite" -> if (invite && leader && arg != null) send("p invite $arg")
            "reinvite", "reinv" -> if (reinvite && leader) send("p invite $sender", extraDelayMs = 5000)

            // Downtime
            "downtime", "dt" -> if (downtime) {
                if (sender in dtReasons) return modMessage("§6$sender §calready has a downtime reminder.")
                dtReasons[sender] = words.drop(1).joinToString(" ").ifBlank { "no reason given" }
                modMessage("§aDowntime reminder set for §6$sender§a: §f${dtReasons[sender]}")
            }

            // Queue (leader)
            else -> if (queue && leader) instanceFor(cmd)?.let { joinInstance(it) }
        }
    }

    private fun instanceFor(cmd: String): String? {
        if (cmd == "e") return "catacombs_entrance"
        if (cmd.length != 2) return null
        val n = cmd[1].digitToIntOrNull() ?: return null
        return when (cmd[0]) {
            'f' -> floors.getOrNull(n - 1)?.let { "catacombs_floor_$it" }
            'm' -> floors.getOrNull(n - 1)?.let { "master_catacombs_floor_$it" }
            't' -> kuudraTiers.getOrNull(n - 1)?.let { "kuudra_$it" }
            else -> null
        }
    }

    private fun joinInstance(instance: String) {
        val left = lastJoin + joinCooldown * 1000L - System.currentTimeMillis()
        if (left > 0) return reply("Queue cooldown: ${(left + 999) / 1000}s")
        if (outbox.any { it.second.startsWith("joininstance") || it.second == "instancerequeue" }) return
        send("joininstance $instance")
    }

    private fun onRunEnd(requeue: Boolean) {
        val hadDowntime = dtReasons.isNotEmpty()
        if (requeue) when {
            hadDowntime -> modMessage("§eAuto requeue skipped: downtime requested.")
            stopOnLeave && PartyUtils.lastLeave > runStart -> modMessage("§eAuto requeue skipped: someone left the party.")
            PartyUtils.isInParty && !PartyUtils.isLeader() -> {}
            else -> send("instancerequeue", extraDelayMs = requeueDelay * 1000L)
        }
        runStart = System.currentTimeMillis()
        if (!downtime || !hadDowntime) return
        val reasons = LinkedHashMap(dtReasons)
        dtReasons.clear()
        alert("§cDowntime needed")
        modMessage("§cDowntime: §f" + reasons.entries.joinToString("§7, §f") { "${it.key}: ${it.value}" })
        reasons.entries.find { it.key.equals(PartyUtils.selfName(), true) }?.let { reply("Downtime needed: ${it.value}") }
    }

    private val eightBall = listOf(
        "It is certain", "It is decidedly so", "Without a doubt", "Yes definitely", "You may rely on it",
        "As I see it, yes", "Most likely", "Outlook good", "Yes", "Signs point to yes",
        "Reply hazy, try again", "Ask again later", "Better not tell you now", "Cannot predict now",
        "Concentrate and ask again", "Don't count on it", "My reply is no", "My sources say no",
        "Outlook not so good", "Very doubtful"
    )
}

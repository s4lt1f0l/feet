// Ported from Odin (https://github.com/odtheking/Odin), BSD 3-Clause. See LICENSE.
package com.feet.utils.skyblock

import com.feet.FeetMod.mc
import com.feet.events.MessageEvent
import com.feet.events.core.on

/** Tracks party leader and members from Hypixel party chat lines. */
object PartyUtils {

    private const val NAME = "((?:\\[[^]]*?])? ?)?(\\w{1,16})"
    private val joinedSelf = Regex("^You have joined $NAME's? party!$")
    private val joinedOther = Regex("^$NAME joined the party\\.$")
    private val leftParty = Regex("^$NAME has left the party\\.$")
    private val kickedParty = Regex("^$NAME has been removed from the party\\.$")
    private val kickedOffline = Regex("^Kicked $NAME because they were offline\\.$")
    private val kickedDisconnected = Regex("^$NAME was removed from your party because they disconnected\\.$")
    private val transferLeave = Regex("^The party was transferred to $NAME because $NAME left$")
    private val transferBy = Regex("^The party was transferred to $NAME by $NAME$")
    private val partyChat = Regex("^Party > $NAME(?: [ቾ⚒])?: (.+)$")
    private val partyInvite = Regex("^$NAME invited $NAME to the party! They have 60 seconds to accept.$")
    private val leaderDisconnected = Regex("^The party leader, $NAME has disconnected, they have 5 minutes to rejoin before the party is disbanded\\.$")
    private val leaderRejoined = Regex("^The party leader $NAME has rejoined\\.$")
    private val memberFormat = Regex("^$NAME$")
    private val partyWith = Regex("^You'll be partying with: (.+)$")
    private val queuedInFinder = Regex("^Party Finder > Your party has been queued in the (?:dungeon|party) finder!$")
    /** Only the leader can start a run: "[MVP+] Name entered Kuudra's Hollow, Infernal Tier!" / "... entered The Catacombs, Floor VII!" (bordered, multi-line). */
    private val enteredInstance = Regex("(\\w{1,16}) entered (?:MM )?(?:The Catacombs|Kuudra's Hollow)")
    private val dungeonJoin = Regex("^Party Finder > (\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$")
    private val kuudraJoin = Regex("^Party Finder > $NAME joined the group! \\(Combat Level (\\d+)\\)$")
    private val membersList = Regex("^Party (Leader|Moderators|Members): (.+)$")

    private val disbandPatterns = listOf(
        Regex("^$NAME has disbanded the party!$"),
        Regex("^You have been kicked from the party by $NAME$"),
        Regex("^The party was disbanded because all invites expired and the party was empty.$"),
        Regex("^The party was disbanded because the party leader disconnected.$"),
        Regex("^You left the party.$"),
        Regex("^You are not currently in a party.$")
    )

    /** Hypixel's server pack puts private-use glyphs (badges, icons) into chat lines. */
    private val privateUse = Regex("[-]")

    val members = mutableListOf<String>()

    var partyLeader: String? = null
        private set

    var isInParty: Boolean = false
        private set

    /** Time (ms) a member last left / was kicked, or the party ended. */
    var lastLeave: Long = 0L
        private set

    /** Chat line without formatting codes and Hypixel private-use glyphs. */
    fun clean(message: String): String = message.replace(privateUse, "").replace("  ", " ").trim()

    init {
        on<MessageEvent.Chat> {
            val message = clean(message)
            joinedOther.find(message)?.let { return@on addMember(it.groupValues[2]) }

            joinedSelf.find(message)?.let {
                addMember(it.groupValues[2])
                partyLeader = it.groupValues[2]
                addMember(selfName() ?: return@on)
                return@on
            }

            leftParty.find(message)?.let { return@on removeMember(it.groupValues[2]) }
            kickedParty.find(message)?.let { return@on removeMember(it.groupValues[2]) }
            kickedOffline.find(message)?.let { return@on removeMember(it.groupValues[2]) }
            kickedDisconnected.find(message)?.let { return@on removeMember(it.groupValues[2]) }

            transferBy.find(message)?.let {
                addMember(it.groupValues[2])
                addMember(it.groupValues[4])
                partyLeader = it.groupValues[2]
                return@on
            }

            transferLeave.find(message)?.let {
                addMember(it.groupValues[2])
                partyLeader = it.groupValues[2]
                removeMember(it.groupValues[4])
                return@on
            }

            leaderDisconnected.find(message)?.let { partyLeader = it.groupValues[2]; return@on }
            leaderRejoined.find(message)?.let { partyLeader = it.groupValues[2]; return@on }
            partyChat.find(message)?.let { return@on addMember(it.groupValues[2]) }

            partyInvite.find(message)?.let {
                addMember(it.groupValues[2])
                if (partyLeader == null) partyLeader = it.groupValues[2]
                return@on
            }

            enteredInstance.find(message)?.let { partyLeader = it.groupValues[1]; return@on }

            if (queuedInFinder.matches(message)) {
                val self = selfName() ?: return@on
                addMember(self)
                if (partyLeader == null) partyLeader = self
                return@on
            }

            if (disbandPatterns.any { it.containsMatchIn(message) }) return@on disband()

            membersList.find(message)?.let { match ->
                val type = match.groupValues[1]
                match.groupValues[2].split("●").forEach { segment ->
                    val member = memberFormat.find(segment.trim())?.groupValues?.get(2) ?: return@forEach
                    addMember(member)
                    if (type == "Leader") partyLeader = member
                }
                return@on
            }

            partyWith.find(message)?.let { match ->
                match.groupValues[1].split(", ").forEach { name ->
                    memberFormat.find(name.trim())?.let { addMember(it.groupValues[2]) }
                }
                return@on
            }

            kuudraJoin.find(message)?.let { return@on addMember(it.groupValues[2]) }
            dungeonJoin.find(message)?.let { return@on addMember(it.groupValues[1]) }
        }
    }

    private fun addMember(name: String) {
        isInParty = true
        if (members.none { it.equals(name, true) }) members.add(name)
    }

    private fun removeMember(name: String) {
        if (!members.removeIf { it.equals(name, true) }) return
        lastLeave = System.currentTimeMillis()
        if (members.isEmpty()) disband()
    }

    private fun disband() {
        lastLeave = System.currentTimeMillis()
        members.clear()
        partyLeader = null
        isInParty = false
    }

    fun selfName(): String? = mc.player?.name?.string

    fun isLeader(): Boolean = partyLeader != null && partyLeader.equals(selfName(), true)

    /** Party member whose name starts with [partial], or [partial] itself. */
    fun findMember(partial: String): String = members.find { it.startsWith(partial, true) } ?: partial
}

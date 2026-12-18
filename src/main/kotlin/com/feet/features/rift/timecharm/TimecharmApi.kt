package com.feet.features.rift.timecharm

import com.feet.FeetMod
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import java.util.Base64

/**
 * Timecharm progress in a Hypixel profile. Only fields whose meaning is certain are read; any of them can be missing
 * (nothing done yet, or the player's API settings hide it).
 */
object TimecharmApi {
    /** [secured]: item ids of secured charms. [done]: step ids. [chest]: Rift Ender Chest, item id -> count. */
    class Result(val secured: Set<String>, val done: Set<String>, val chest: Map<String, Int>)

    /** Boolean fields that prove a step. */
    private val FLAGS = mapOf(
        "rift.black_lagoon.received_science_paper" to "1.paper",
        "rift.black_lagoon.delivered_science_paper" to "1.edwin",
        "rift.west_village.glyphs.claimed_wand" to "2.okron",
        "rift.west_village.mirrorverse.claimed_reward" to "2.rooms",
        "rift.village_plaza.barry_center.first_talk_to_barry" to "4.barry",
        "slayer.slayer_bosses.vampire.claimed_levels.level_3" to "7.slayer",
    )

    /** Reads the profile named [profileName], or the selected one when there's none with that name. */
    fun read(profiles: JsonArray, uuid: String, profileName: String): Result {
        val list = profiles.mapNotNull { it as? JsonObject }
        val profile = list.firstOrNull { it.at("cute_name").string() == profileName }
            ?: list.firstOrNull { it.at("selected").isTrue() } ?: error("no selected profile")
        val member = profile.at("members.$uuid") as? JsonObject ?: error("not a member of the profile")

        val charmIds = TimecharmData.charms.map { it.itemId }
        val secured = member.at("rift.gallery.secured_trophies").list()
            .mapNotNull { it.at("type").string()?.let { type -> "RIFT_TROPHY_${type.uppercase()}" } }
            .filterTo(HashSet()) { it in charmIds }

        val stepIds = TimecharmData.charms.flatMap { it.steps }.map { it.id }
        val convinced = member.at("rift.village_plaza.barry_center.convinced").list()
            .mapNotNull { name -> name.string()?.let { "4.${it.lowercase()}" } }.filter { it in stepIds }
        val done = FLAGS.filterKeys { member.at(it).isTrue() }.values + convinced

        // An unreadable chest must not cost the rest.
        val chest = runCatching { chest(member.at("rift.inventory.ender_chest_contents.data").string()) }
            .onFailure { FeetMod.logger.error("Timecharm Guide: Rift Ender Chest from the API is unreadable", it) }.getOrDefault(emptyMap())
        return Result(secured, done.toSet(), chest)
    }

    /** Item counts in a Base64 + GZIP inventory (1.8 item format). */
    private fun chest(data: String?): Map<String, Int> {
        if (data.isNullOrEmpty()) return emptyMap()
        val items = NbtIo.readCompressed(Base64.getDecoder().decode(data).inputStream(), NbtAccounter.defaultQuota()).getListOrEmpty("i")
        val counts = HashMap<String, Int>()
        for (i in 0 until items.size) {
            val item = items.getCompoundOrEmpty(i)
            val id = item.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes").getStringOr("id", "")
            if (id in TimecharmData.itemIds) counts.merge(id, item.getIntOr("Count", 1), Int::plus)
        }
        return counts
    }

    // Missing or differently typed fields read as null / false / empty.

    private fun JsonElement?.at(path: String): JsonElement? = path.split(".").fold(this) { e, key -> (e as? JsonObject)?.get(key) }
    private fun JsonElement?.string(): String? = this?.takeIf { it.isJsonPrimitive }?.asString
    private fun JsonElement?.isTrue(): Boolean = this?.takeIf { it.isJsonPrimitive }?.asBoolean == true
    private fun JsonElement?.list(): List<JsonElement> = (this as? JsonArray)?.toList().orEmpty()
}

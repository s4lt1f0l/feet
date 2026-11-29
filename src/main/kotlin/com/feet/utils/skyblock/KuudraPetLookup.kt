package com.feet.utils.skyblock

import com.feet.FeetMod.logger
import com.feet.FeetMod.mc
import com.feet.FeetMod.scope
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Best Kuudra pet rarity on the player's selected SkyBlock profile, read from Hypixel profile data
 * (the same data SkyCrypt shows) through Odin's Hypixel API proxy. The Kuudra pet's essence perk works
 * while the pet is only in the pet menu, so the best owned one counts, not the active one.
 *
 * Fetched at most once per game session ([fetchOnce]); result stays null when the lookup fails.
 */
object KuudraPetLookup {

    private const val PROXY_URL = "https://hypixel.odtheking.com/get/"
    private val tiers = listOf("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC")

    /** Best Kuudra pet tier ("RARE", "EPIC", ...), "NONE" when the profile has none, null = not known. */
    @Volatile
    var bestTier: String? = null
        private set

    @Volatile
    var failed: Boolean = false
        private set

    private val started = AtomicBoolean(false)

    private val client: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    fun fetchOnce() {
        if (!started.compareAndSet(false, true)) return
        val uuid = mc.user.profileId?.toString()?.replace("-", "") ?: run { failed = true; return }
        scope.launch(Dispatchers.IO) {
            runCatching { bestTier = read(uuid) }.onFailure {
                failed = true
                logger.error("Kuudra pet lookup failed", it)
            }
        }
    }

    private fun read(uuid: String): String {
        val request = HttpRequest.newBuilder(URI(PROXY_URL + uuid)).timeout(Duration.ofSeconds(30)).header("User-Agent", "Feet").GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
        val root = JsonParser.parseString(response.body()).asJsonObject
        if (root.get("success")?.asBoolean == false) error("proxy: ${root.get("cause")}")
        val profiles = root.getAsJsonArray("profiles") ?: error("no profiles")
        val profile = profiles.map { it.asJsonObject }.firstOrNull { it.get("selected")?.asBoolean == true } ?: error("no selected profile")
        val member = profile.getAsJsonObject("members")?.getAsJsonObject(uuid) ?: error("not a member of selected profile")
        val pets = member.getAsJsonObject("pets_data")?.getAsJsonArray("pets") ?: return "NONE"
        val best = pets.mapNotNull { it as? JsonObject }
            .filter { it.get("type")?.asString == "KUUDRA" }
            .maxOfOrNull { tierIndex(it) } ?: return "NONE"
        return tiers[best]
    }

    /** Pet tier index; a Tier Boost held item raises it by one. */
    private fun tierIndex(pet: JsonObject): Int {
        val base = tiers.indexOf(pet.get("tier")?.asString).coerceAtLeast(0)
        val boosted = pet.get("heldItem")?.takeIf { !it.isJsonNull }?.asString == "PET_ITEM_TIER_BOOST"
        return (base + if (boosted) 1 else 0).coerceAtMost(tiers.lastIndex)
    }
}

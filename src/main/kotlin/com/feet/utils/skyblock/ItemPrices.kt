package com.feet.utils.skyblock

import com.feet.FeetMod.logger
import com.feet.FeetMod.mc
import com.feet.utils.modMessage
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Item prices:
 * - Bazaar items: Hypixel bazaar (no API key), "sell offer" price (quick_status.buyPrice: what buyers instantly pay).
 *   [bazaarOrders] = top of book (highest buy order / lowest sell order) for tooltips.
 * - Everything else (auction items): Coflnet live lowest BIN, fetched per item on first use and cached for
 *   [AUCTION_TTL_MS]. A SkyBlock id carries no upgrade stars (✪ / ➊..➎), so this is the cheapest listing of
 *   the base item at any star count. Until the request answers, [price] returns null (shown as "?").
 * - Known item ids (Hypixel items resource) decide which guessed ids exist, so guesses never hit Coflnet.
 * - Pets: [petPrice] = Coflnet lowest BIN for one pet type + rarity at an exact level (Rarity / PetLevel filters).
 * - [lowestBin]: bulk lowest BIN of every auction item (lb.tricked.pro, one request), fetched with the bazaar.
 * - [accessories]: every ACCESSORY in the Hypixel items resource (tier, obtainment text, soulbound).
 */
object ItemPrices {

    private const val BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar"
    private const val ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items"
    private const val COFLNET_BIN_URL = "https://sky.coflnet.com/api/item/price/%s/bin"
    private const val LOWEST_BINS_URL = "https://lb.tricked.pro/lowestbins"
    private const val COFLNET_PET_URL = "https://sky.coflnet.com/api/item/price/PET_%s/bin?Rarity=%s&PetLevel=%d"
    private const val REFRESH_MS = 10 * 60 * 1000L
    private const val AUCTION_TTL_MS = 5 * 60 * 1000L
    private const val AUCTION_RETRY_MS = 60 * 1000L

    @Volatile private var bazaar: Map<String, Double> = emptyMap()
    /** Bazaar top of book: id → (highest buy order, lowest sell order). 0 = no orders. */
    @Volatile private var orders: Map<String, Pair<Double, Double>> = emptyMap()
    @Volatile private var itemIds: Set<String> = emptySet()
    @Volatile private var lowestBins: Map<String, Double> = emptyMap()

    /** One accessory from the Hypixel items resource. [tier] null in the resource = COMMON. */
    class AccessoryInfo(val id: String, val name: String, val tier: String, val obtainment: String, val soulbound: Boolean, val canRecomb: Boolean)

    @Volatile var accessories: Map<String, AccessoryInfo> = emptyMap()
        private set
    @Volatile var lastUpdate = 0L
        private set

    private class AuctionEntry(val price: Double?, val time: Long)
    private val auction = ConcurrentHashMap<String, AuctionEntry>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private val busy = AtomicBoolean(false)
    private val listeners = mutableListOf<() -> Unit>()

    private val client: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    val loaded: Boolean get() = bazaar.isNotEmpty()

    /** Price of one [id]: bazaar, else Coflnet lowest BIN (cached; null while loading or unknown). */
    fun price(id: String): Double? = bazaar[id] ?: auctionPrice(id)

    fun isBazaarItem(id: String): Boolean = id in bazaar

    /** Bulk lowest BIN (no per-item request); null if nothing listed or not loaded. */
    fun lowestBin(id: String): Double? = lowestBins[id]

    /** (highest buy order, lowest sell order) for a bazaar [id], null if not on the bazaar. 0 = no such orders. */
    fun bazaarOrders(id: String): Pair<Double, Double>? = orders[id]

    /** True when [id] is a real SkyBlock item id (bazaar product or Hypixel item list). No network request. */
    fun exists(id: String): Boolean = id in bazaar || id in itemIds

    /** Lowest BIN of pet [type] (e.g. BLAZE) at rarity [tier] (e.g. LEGENDARY) and exactly [level]. Cached like [price]. */
    fun petPrice(type: String, tier: String, level: Int): Double? =
        auctionPrice("PET_$type|$tier|$level", COFLNET_PET_URL.format(type, tier, level))

    private fun auctionPrice(id: String, url: String = COFLNET_BIN_URL.format(id)): Double? {
        val now = System.currentTimeMillis()
        val cached = auction[id]
        val ttl = if (cached?.price == null) AUCTION_RETRY_MS else AUCTION_TTL_MS
        if (cached == null || now - cached.time > ttl) fetchAuction(id, url)
        return cached?.price
    }

    private fun fetchAuction(id: String, url: String) {
        if (id.isEmpty() || !inFlight.add(id)) return
        scope.launch(Dispatchers.IO) {
            try {
                val price = runCatching {
                    val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(15))
                        .header("User-Agent", "Feet").GET().build()
                    val response = client.send(request, HttpResponse.BodyHandlers.ofString())
                    if (response.statusCode() != 200) null
                    else JsonParser.parseString(response.body()).asJsonObject.get("lowest")?.asDouble?.takeIf { it > 0 }
                }.onFailure { logger.warn("Coflnet BIN lookup failed for $id: ${it.message}") }.getOrNull()
                auction[id] = AuctionEntry(price, System.currentTimeMillis())
            } finally {
                inFlight.remove(id)
            }
        }
    }

    /** Runs [listener] on the client thread after each successful refresh. */
    fun onUpdate(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun refreshIfStale() {
        if (System.currentTimeMillis() - lastUpdate > REFRESH_MS) refresh()
    }

    /** Re-fetches bazaar prices when the last fetch is older than [maxAgeMs]. */
    fun refreshIfOlderThan(maxAgeMs: Long) {
        if (System.currentTimeMillis() - lastUpdate > maxAgeMs) refresh()
    }

    fun refresh(announce: Boolean = false) {
        if (!busy.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val bz = runCatching { fetchBazaar() }.onFailure { logger.error("Failed to fetch bazaar prices", it) }.getOrNull()
                if (bz != null) { bazaar = bz.first; orders = bz.second }
                runCatching { fetchLowestBins() }.onFailure { logger.warn("Failed to fetch lowest BINs: ${it.message}") }.getOrNull()?.let { lowestBins = it }
                if (itemIds.isEmpty()) runCatching { fetchItemIds() }.onFailure { logger.error("Failed to fetch item list", it) }.getOrNull()?.let { itemIds = it }
                if (announce) auction.clear()
                lastUpdate = System.currentTimeMillis()
                mc.execute {
                    listeners.forEach { runCatching(it) }
                    if (announce) {
                        if (bz == null) modMessage("§cFailed to refresh bazaar prices.")
                        else modMessage("§aRefreshed item prices: §f${bazaar.size} §abazaar; auction items re-fetched from Coflnet on use.")
                    }
                }
            } finally {
                busy.set(false)
            }
        }
    }

    private fun get(url: String): String {
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(20)).header("User-Agent", "Feet").GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()} from $url")
        return response.body()
    }

    private fun fetchBazaar(): Pair<Map<String, Double>, Map<String, Pair<Double, Double>>> {
        val root = JsonParser.parseString(get(BAZAAR_URL)).asJsonObject
        val products = root.getAsJsonObject("products") ?: error("No products in bazaar response")
        val out = HashMap<String, Double>(products.size() * 2)
        val book = HashMap<String, Pair<Double, Double>>(products.size() * 2)
        for ((id, product) in products.entrySet()) {
            val obj = product as? JsonObject ?: continue
            val quick = obj.getAsJsonObject("quick_status") ?: continue
            val buy = quick.get("buyPrice")?.asDouble ?: 0.0
            val sell = quick.get("sellPrice")?.asDouble ?: 0.0
            val price = if (buy > 0) buy else sell
            if (price > 0) out[id] = price
            // sell_summary = buy orders (highest first), buy_summary = sell offers (lowest first)
            fun top(key: String) = obj.getAsJsonArray(key)?.firstOrNull()?.asJsonObject?.get("pricePerUnit")?.asDouble ?: 0.0
            book[id] = top("sell_summary") to top("buy_summary")
        }
        return out to book
    }

    private fun fetchLowestBins(): Map<String, Double> =
        JsonParser.parseString(get(LOWEST_BINS_URL)).asJsonObject.entrySet()
            .mapNotNull { (id, v) -> v.asDouble.takeIf { it > 0 }?.let { id to it } }.toMap()

    private fun fetchItemIds(): Set<String> {
        val items = JsonParser.parseString(get(ITEMS_URL)).asJsonObject.getAsJsonArray("items") ?: error("No items in response")
        val acc = HashMap<String, AccessoryInfo>()
        for (el in items) {
            val o = el as? JsonObject ?: continue
            if (o.get("category")?.asString != "ACCESSORY") continue
            val id = o.get("id")?.asString ?: continue
            acc[id] = AccessoryInfo(
                id, o.get("name")?.asString ?: id, o.get("tier")?.asString ?: "COMMON", o.get("obtainment")?.asString.orEmpty(),
                o.get("soulbound") != null, o.get("can_recombobulate")?.asBoolean ?: true,
            )
        }
        accessories = acc
        return items.mapNotNullTo(HashSet(items.size() * 2)) { (it as? JsonObject)?.get("id")?.asString }
    }
}

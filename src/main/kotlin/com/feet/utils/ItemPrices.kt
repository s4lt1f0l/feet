package com.feet.utils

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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Item prices:
 * - Bazaar items: Hypixel bazaar (no API key), "sell offer" price (quick_status.buyPrice: what buyers instantly pay).
 * - Everything else (auction items): Coflnet live lowest BIN, fetched per item on first use and cached for
 *   [AUCTION_TTL_MS]. A SkyBlock id carries no upgrade stars (✪ / ➊..➎), so this is the cheapest listing of
 *   the base item at any star count. Until the request answers, [price] returns null (shown as "?").
 * - Known item ids (Hypixel items resource) decide which guessed ids exist, so guesses never hit Coflnet.
 */
object ItemPrices {

    private const val BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar"
    private const val ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items"
    private const val COFLNET_BIN_URL = "https://sky.coflnet.com/api/item/price/%s/bin"
    private const val REFRESH_MS = 10 * 60 * 1000L
    private const val AUCTION_TTL_MS = 5 * 60 * 1000L
    private const val AUCTION_RETRY_MS = 60 * 1000L

    @Volatile private var bazaar: Map<String, Double> = emptyMap()
    @Volatile private var itemIds: Set<String> = emptySet()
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

    /** True when [id] is a real SkyBlock item id (bazaar product or Hypixel item list). No network request. */
    fun exists(id: String): Boolean = id in bazaar || id in itemIds

    private fun auctionPrice(id: String): Double? {
        val now = System.currentTimeMillis()
        val cached = auction[id]
        val ttl = if (cached?.price == null) AUCTION_RETRY_MS else AUCTION_TTL_MS
        if (cached == null || now - cached.time > ttl) fetchAuction(id)
        return cached?.price
    }

    private fun fetchAuction(id: String) {
        if (id.isEmpty() || !inFlight.add(id)) return
        scope.launch(Dispatchers.IO) {
            try {
                val price = runCatching {
                    val request = HttpRequest.newBuilder(URI(COFLNET_BIN_URL.format(id))).timeout(Duration.ofSeconds(15))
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

    fun refresh(announce: Boolean = false) {
        if (!busy.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val bz = runCatching { fetchBazaar() }.onFailure { logger.error("Failed to fetch bazaar prices", it) }.getOrNull()
                if (bz != null) bazaar = bz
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

    private fun fetchBazaar(): Map<String, Double> {
        val root = JsonParser.parseString(get(BAZAAR_URL)).asJsonObject
        val products = root.getAsJsonObject("products") ?: error("No products in bazaar response")
        val out = HashMap<String, Double>(products.size() * 2)
        for ((id, product) in products.entrySet()) {
            val quick = (product as? JsonObject)?.getAsJsonObject("quick_status") ?: continue
            val buy = quick.get("buyPrice")?.asDouble ?: 0.0
            val sell = quick.get("sellPrice")?.asDouble ?: 0.0
            val price = if (buy > 0) buy else sell
            if (price > 0) out[id] = price
        }
        return out
    }

    private fun fetchItemIds(): Set<String> {
        val items = JsonParser.parseString(get(ITEMS_URL)).asJsonObject.getAsJsonArray("items") ?: error("No items in response")
        return items.mapNotNullTo(HashSet(items.size() * 2)) { (it as? JsonObject)?.get("id")?.asString }
    }
}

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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Item prices from the Hypixel bazaar (no API key needed) and Moulberry's lowest BIN list.
 * Bazaar price = "sell offer" price (quick_status.buyPrice: what buyers instantly pay). Falls back to lowest BIN.
 */
object ItemPrices {

    private const val BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar"
    private const val LOWEST_BIN_URL = "https://moulberry.codes/lowestbin.json"
    private const val REFRESH_MS = 10 * 60 * 1000L

    @Volatile private var bazaar: Map<String, Double> = emptyMap()
    @Volatile private var lowestBin: Map<String, Double> = emptyMap()
    @Volatile var lastUpdate = 0L
        private set

    private val busy = AtomicBoolean(false)
    private val listeners = mutableListOf<() -> Unit>()

    private val client: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    val loaded: Boolean get() = bazaar.isNotEmpty() || lowestBin.isNotEmpty()

    /** Price of one [id], or null if neither source knows it. */
    fun price(id: String): Double? = bazaar[id] ?: lowestBin[id]

    fun isBazaarItem(id: String): Boolean = id in bazaar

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
                val bin = runCatching { fetchLowestBin() }.onFailure { logger.error("Failed to fetch lowest BIN prices", it) }.getOrNull()
                if (bz != null) bazaar = bz
                if (bin != null) lowestBin = bin
                lastUpdate = System.currentTimeMillis()
                mc.execute {
                    listeners.forEach { runCatching(it) }
                    if (announce) {
                        if (bz == null && bin == null) modMessage("§cFailed to refresh item prices.")
                        else modMessage("§aRefreshed item prices: §f${bazaar.size} §abazaar, §f${lowestBin.size} §alowest BIN.")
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

    private fun fetchLowestBin(): Map<String, Double> {
        val root = JsonParser.parseString(get(LOWEST_BIN_URL)).asJsonObject
        val out = HashMap<String, Double>(root.size() * 2)
        for ((id, value) in root.entrySet()) {
            val price = runCatching { value.asDouble }.getOrNull() ?: continue
            if (price > 0) out[id] = price
        }
        return out
    }
}

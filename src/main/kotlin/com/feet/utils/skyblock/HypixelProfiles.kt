package com.feet.utils.skyblock

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Hypixel SkyBlock profile data (the same data SkyCrypt shows) through Odin's Hypixel API proxy. */
object HypixelProfiles {

    private const val PROXY_URL = "https://hypixel.odtheking.com/get/"

    private val client: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    /** All profiles of the player ([uuid] without dashes). Blocking, throws when the lookup fails. */
    fun fetch(uuid: String): JsonArray {
        val request = HttpRequest.newBuilder(URI(PROXY_URL + uuid)).timeout(Duration.ofSeconds(30)).header("User-Agent", "Feet").GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
        val root = JsonParser.parseString(response.body()).asJsonObject
        if (root.get("success")?.asBoolean == false) error("proxy: ${root.get("cause")}")
        return root.getAsJsonArray("profiles") ?: error("no profiles")
    }
}

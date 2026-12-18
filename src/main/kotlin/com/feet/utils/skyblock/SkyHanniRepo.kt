package com.feet.utils.skyblock

// Data: SkyHanni-REPO constants (https://github.com/hannibal002/SkyHanni-REPO), downloaded and cached in config/feet/repo.
import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.world.phys.Vec3
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Loads SkyHanni-REPO `constants/<name>.json` files: cached copy if younger than 24h, else downloaded (cache as fallback). */
object SkyHanniRepo {
    private const val REPO_URL = "https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/"
    private const val CACHE_MAX_AGE_MS = 24 * 60 * 60 * 1000L

    private val cacheDir by lazy { File(FeetMod.configFile, "repo").apply { mkdirs() } }
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }
    private val requested: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Loads [name] once per game session; [onLoaded] runs on the client thread with the parsed JSON. */
    fun load(name: String, onLoaded: (JsonElement) -> Unit) {
        if (!requested.add(name)) return
        FeetMod.scope.launch(Dispatchers.IO) {
            val file = File(cacheDir, "$name.json")
            val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < CACHE_MAX_AGE_MS
            val text = (if (fresh) null else runCatching { download(name, file) }
                .onFailure { FeetMod.logger.warn("Feet: could not download SkyHanni-REPO $name", it) }.getOrNull())
                ?: runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            val json = text?.let { runCatching { JsonParser.parseString(it) }.getOrNull() }
            if (json == null) {
                requested.remove(name) // retry next time
                return@launch
            }
            mc.execute { onLoaded(json) }
        }
    }

    private fun download(name: String, file: File): String {
        val request = HttpRequest.newBuilder(URI("$REPO_URL$name.json")).timeout(Duration.ofSeconds(30)).header("User-Agent", "Feet").GET().build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
        val body = response.body()
        JsonParser.parseString(body) // validate before caching
        file.writeText(body, Charsets.UTF_8)
        return body
    }

    /** SkyHanni vector string "x:y:z". */
    fun vec(s: String): Vec3 = s.split(":").map { it.trim().toDouble() }.let { Vec3(it[0], it[1], it[2]) }
}

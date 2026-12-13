package com.feet.utils.itemlist

// Data: NotEnoughUpdates-REPO (https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO, MIT License),
// downloaded as a zip and cached in config/feet/neu-repo.
import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

/** One NEU-REPO item (items/<ID>.json). Strings keep their § color codes. */
class NeuItem(
    val id: String,
    val displayName: String,
    val lore: List<String>,
    val legacyItemId: String,
    val damage: Int,
    val nbt: String,
    /** Wiki page from the item's "info" list (infoType WIKI_URL), null if none. */
    val wikiUrl: String? = null,
)

data class Ingredient(val id: String, val count: Double) {
    companion object {
        /** "ID:count" (count may be "8.0"); "" = empty slot. */
        fun parse(s: String): Ingredient? {
            if (s.isBlank()) return null
            val i = s.lastIndexOf(':')
            if (i <= 0) return Ingredient(s, 1.0)
            return Ingredient(s.substring(0, i), s.substring(i + 1).toDoubleOrNull() ?: 1.0)
        }
    }
}

sealed class NeuRecipe {
    abstract val outputs: List<Ingredient>
    abstract val inputs: List<Ingredient>

    /** 3x3 grid, row-major (A1 A2 A3 / B1 ... / C1 ...), null = empty. */
    class Crafting(val grid: List<Ingredient?>, val output: Ingredient) : NeuRecipe() {
        override val outputs get() = listOf(output)
        override val inputs get() = grid.filterNotNull()
    }
    class Forge(override val inputs: List<Ingredient>, val output: Ingredient, val durationSeconds: Int) : NeuRecipe() {
        override val outputs get() = listOf(output)
    }
    class NpcShop(val npcId: String, val cost: List<Ingredient>, val result: Ingredient) : NeuRecipe() {
        override val outputs get() = listOf(result)
        override val inputs get() = cost
    }
    class Trade(val cost: Ingredient, val result: Ingredient) : NeuRecipe() {
        override val outputs get() = listOf(result)
        override val inputs get() = listOf(cost)
    }
    class Drops(val mobId: String, val mobName: String, val drops: List<Pair<Ingredient, String>>, val extra: List<String>) : NeuRecipe() {
        override val outputs get() = drops.map { it.first }
        override val inputs get() = listOf(Ingredient(mobId, 1.0))
    }
    class KatUpgrade(val input: Ingredient, val output: Ingredient, val items: List<Ingredient>, val coins: Long, val seconds: Int) : NeuRecipe() {
        override val outputs get() = listOf(output)
        override val inputs get() = listOf(input) + items
    }
    class Anvil(override val inputs: List<Ingredient>, val output: Ingredient) : NeuRecipe() {
        override val outputs get() = listOf(output)
    }
}

object NeuRepo {
    private const val ZIP_URL = "https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/archive/refs/heads/master.zip"
    private const val SHA_URL = "https://api.github.com/repos/NotEnoughUpdates/NotEnoughUpdates-REPO/commits/master"
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private val dir by lazy { File(FeetMod.configFile, "neu-repo").apply { mkdirs() } }
    private val zipFile get() = File(dir, "repo.zip")
    private val shaFile get() = File(dir, "sha.txt")
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    @Volatile var items: Map<String, NeuItem> = emptyMap(); private set
    /** Items in display order (by clean name). */
    @Volatile var sorted: List<NeuItem> = emptyList(); private set
    @Volatile var recipesFor: Map<String, List<NeuRecipe>> = emptyMap(); private set
    @Volatile var usagesOf: Map<String, List<NeuRecipe>> = emptyMap(); private set
    /** constants/misc.json talisman_upgrades: accessory id → ids of its higher tiers. */
    @Volatile var talismanUpgrades: Map<String, List<String>> = emptyMap(); private set
    /** constants/misc.json ignored_talisman: accessories that give no Magical Power. */
    @Volatile var ignoredTalismans: Set<String> = emptySet(); private set
    /** constants/animatedskulls.json skins: skull variant key (e.g. BLAZING_CRIMSON_RED) → frames. */
    @Volatile var animatedSkulls: Map<String, AnimatedSkull> = emptyMap(); private set
    @Volatile var status = "not loaded"; private set
    private var started = false
    private var lastFailure = 0L
    /** One load at a time: two would share repo.zip.tmp. */
    private val loading = AtomicBoolean(false)
    val isLoading get() = loading.get()

    /** Loads the cached repo and checks GitHub for a newer one (at most every 6h). Safe to call often. */
    fun ensureLoaded(force: Boolean = false) {
        // After a failure, try again at most once a minute (e.g. next time an inventory opens).
        val retry = items.isEmpty() && lastFailure != 0L && System.currentTimeMillis() - lastFailure > 60_000
        if (started && !force && !retry) return
        if (!loading.compareAndSet(false, true)) return
        started = true
        FeetMod.scope.launch(Dispatchers.IO) {
            runCatching {
                status = "checking"
                val haveZip = zipFile.exists()
                val stale = !shaFile.exists() || System.currentTimeMillis() - shaFile.lastModified() > CHECK_INTERVAL_MS
                if (haveZip && items.isEmpty()) parse() // show cached data right away
                if (!haveZip || stale || force) {
                    val sha = runCatching { latestSha() }.getOrNull()
                    val cachedSha = shaFile.takeIf { it.exists() }?.readText()?.trim()
                    if (!haveZip || (sha != null && sha != cachedSha)) {
                        status = "downloading"
                        download()
                        parse()
                    }
                    if (sha != null) shaFile.writeText(sha) else shaFile.setLastModified(System.currentTimeMillis())
                }
                status = if (items.isEmpty()) "no data" else "loaded"
                lastFailure = 0L
            }.onFailure {
                status = "failed: ${it.message ?: it::class.simpleName}"
                lastFailure = System.currentTimeMillis()
                FeetMod.logger.warn("Feet: NEU-REPO load failed", it)
            }
            loading.set(false)
        }
    }

    private fun latestSha(): String {
        val request = HttpRequest.newBuilder(URI(SHA_URL)).timeout(Duration.ofSeconds(20))
            .header("User-Agent", "Feet").header("Accept", "application/vnd.github.sha").GET().build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
        return response.body().trim()
    }

    private fun download() {
        val tmp = File(dir, "repo.zip.tmp")
        val request = HttpRequest.newBuilder(URI(ZIP_URL)).timeout(Duration.ofMinutes(3)).header("User-Agent", "Feet").GET().build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofFile(tmp.toPath()))
        if (response.statusCode() != 200) error("HTTP ${response.statusCode()}")
        ZipFile(tmp).use { } // validate
        Files.move(tmp.toPath(), zipFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun parse() {
        val newItems = HashMap<String, NeuItem>()
        val recipes = ArrayList<NeuRecipe>()
        var upgrades: Map<String, List<String>> = emptyMap()
        var ignored: Set<String> = emptySet()
        var skulls: Map<String, AnimatedSkull> = emptyMap()
        ZipFile(zipFile).use { zip ->
            for (entry in zip.entries()) {
                val name = entry.name
                if (name.endsWith("/constants/misc.json")) runCatching {
                    val misc = zip.getInputStream(entry).reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
                    upgrades = misc.getAsJsonObject("talisman_upgrades")?.entrySet()?.associate { (k, v) -> k to v.asJsonArray.map { it.asString } }.orEmpty()
                    if ("POWDER_OF_THE_PEOPLE" in upgrades) {
                        upgrades = upgrades.toMutableMap().apply {
                            remove("POWDER_OF_THE_PEOPLE")
                            put("POWDER_OF_ONE", listOf("POWDER_OF_THE_FEW", "POWDER_OF_THE_MANY", "POWDER_OF_THE_PEOPLE"))
                            put("POWDER_OF_THE_FEW", listOf("POWDER_OF_THE_MANY", "POWDER_OF_THE_PEOPLE"))
                            put("POWDER_OF_THE_MANY", listOf("POWDER_OF_THE_PEOPLE"))
                        }
                    }
                    ignored = misc.getAsJsonArray("ignored_talisman")?.map { it.asString }?.toSet().orEmpty()
                }
                if (name.endsWith("/constants/animatedskulls.json")) runCatching {
                    val o = zip.getInputStream(entry).reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
                    skulls = o.getAsJsonObject("skins")?.entrySet()?.mapNotNull { (k, v) ->
                        val s = v.asJsonObject
                        // "uuid:base64" per frame; only the texture part is needed.
                        val frames = s.getAsJsonArray("textures")?.map { it.asString.substringAfter(':') }.orEmpty()
                        if (frames.isEmpty()) null else k to AnimatedSkull(frames, s["ticks"]?.asInt?.coerceAtLeast(1) ?: 1)
                    }?.toMap().orEmpty()
                }
                if (entry.isDirectory || !name.endsWith(".json") || !name.substringBeforeLast('/').endsWith("/items")) continue
                val json = runCatching { zip.getInputStream(entry).reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject } }.getOrNull() ?: continue
                val item = runCatching { readItem(json) }.getOrNull() ?: continue
                newItems[item.id] = item
                runCatching { readRecipes(item.id, json, recipes) }
            }
        }
        if ("POWDER_OF_THE_PEOPLE" in newItems && recipes.none { r -> r.outputs.any { it.id == "POWDER_OF_THE_PEOPLE" } }) {
            recipes += NeuRecipe.Anvil(
                listOf(Ingredient("POWDER_OF_THE_MANY", 1.0), Ingredient("DIVAN_POWDER_COATING", 1.0)),
                Ingredient("POWDER_OF_THE_PEOPLE", 1.0),
            )
        }
        val forIndex = HashMap<String, MutableList<NeuRecipe>>()
        val useIndex = HashMap<String, MutableList<NeuRecipe>>()
        for (r in recipes) {
            for (o in r.outputs.map { it.id }.distinct()) forIndex.getOrPut(o) { ArrayList() } += r
            for (i in r.inputs.map { it.id }.distinct()) useIndex.getOrPut(i) { ArrayList() } += r
        }
        val sortedItems = newItems.values.sortedBy { ItemSearch.cleanName(it) }
        mc.execute {
            items = newItems
            sorted = sortedItems
            recipesFor = forIndex
            usagesOf = useIndex
            talismanUpgrades = upgrades
            ignoredTalismans = ignored
            animatedSkulls = skulls
            NeuStacks.clear()
            ItemSearch.clearCache()
        }
    }

    private fun readItem(o: JsonObject) = NeuItem(
        id = o["internalname"].asString,
        displayName = o["displayname"]?.asString ?: o["internalname"].asString,
        lore = LoreFixes.apply(o["internalname"].asString, o.getAsJsonArray("lore")?.map { it.asString }.orEmpty()),
        legacyItemId = o["itemid"]?.asString ?: "minecraft:stone",
        damage = o["damage"]?.asInt ?: 0,
        nbt = o["nbttag"]?.asString.orEmpty(),
        wikiUrl = o.getAsJsonArray("info")?.takeIf { o["infoType"]?.asString == "WIKI_URL" }?.firstOrNull()?.asString,
    )

    private fun readRecipes(id: String, o: JsonObject, out: MutableList<NeuRecipe>) {
        o.getAsJsonObject("recipe")?.let { out += crafting(it, id) }
        val list = o.getAsJsonArray("recipes") ?: return
        for (el in list) {
            val r = el.asJsonObject
            fun str(k: String) = r[k]?.takeIf { !it.isJsonNull }?.asString
            out += when (r["type"]?.asString) {
                "crafting" -> crafting(r, id)
                "forge" -> NeuRecipe.Forge(
                    r.getAsJsonArray("inputs").mapNotNull { Ingredient.parse(it.asString) },
                    Ingredient(str("overrideOutputId") ?: id, r["count"]?.asDouble ?: 1.0),
                    r["duration"]?.asInt ?: 0,
                )
                "npc_shop" -> NeuRecipe.NpcShop(id, r.getAsJsonArray("cost").mapNotNull { Ingredient.parse(it.asString) }, Ingredient.parse(str("result") ?: continue) ?: continue)
                "trade" -> NeuRecipe.Trade(Ingredient.parse(str("cost") ?: continue) ?: continue, Ingredient.parse(str("result") ?: continue) ?: continue)
                "drops" -> NeuRecipe.Drops(
                    id, str("name") ?: id,
                    r.getAsJsonArray("drops")?.mapNotNull { d ->
                        val dobj = d.asJsonObject
                        Ingredient.parse(dobj["id"].asString)?.let { it to (dobj["chance"]?.asString ?: "") }
                    }.orEmpty(),
                    r.getAsJsonArray("extra")?.map { it.asString }.orEmpty(),
                )
                "katgrade" -> NeuRecipe.KatUpgrade(
                    Ingredient.parse(str("input") ?: continue) ?: continue,
                    Ingredient.parse(str("output") ?: continue) ?: continue,
                    r.getAsJsonArray("items")?.mapNotNull { Ingredient.parse(it.asString) }.orEmpty(),
                    r["coins"]?.asLong ?: 0, r["time"]?.asInt ?: 0,
                )
                else -> continue
            }
        }
    }

    private fun crafting(r: JsonObject, id: String): NeuRecipe.Crafting {
        val grid = listOf("A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3").map { k -> r[k]?.asString?.let { Ingredient.parse(it) } }
        val outId = r["overrideOutputId"]?.takeIf { !it.isJsonNull }?.asString ?: id
        return NeuRecipe.Crafting(grid, Ingredient(outId, r["count"]?.asDouble ?: 1.0))
    }
}

/** One skull variant: texture per frame, [ticks] game ticks per frame. */
class AnimatedSkull(val frames: List<String>, val ticks: Int) {
    fun frame(): String = frames[((System.currentTimeMillis() / (ticks * 50L)) % frames.size).toInt()]
}

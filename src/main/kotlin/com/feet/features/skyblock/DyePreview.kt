package com.feet.features.skyblock

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.ui.settings.SelectorSetting
import com.feet.events.LevelEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.skyblock.itemId
import com.feet.utils.skyblock.itemUUID
import com.feet.utils.itemlist.NeuRepo
import com.feet.utils.itemlist.NeuStacks
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.minecraft.core.component.DataComponents
import net.minecraft.tags.ItemTags
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.DyedItemColor
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * `/feet dye`: try Hypixel dyes and helmet skins on your own armor. Client-side look only.
 * Dye colors: meowdding-repo `skyocean/dyes.json` (MIT, as used by SkyOcean). Helmet skins: NEU-REPO.
 */
object DyePreview : Module(
    name = "Dye Preview",
    description = "/feet dye: try dyes and helmet skins on your armor. Only you see it, nothing is sent."
) {
    private val mode by SelectorSetting("Mode", Mode.PREVIEW, desc = "Preview: only while the Dye Preview screen is open. Stay on armor: your picks stay on those exact items (saved), only you see them.")

    enum class Mode(private val label: String) {
        PREVIEW("Preview"), STAY("Stay on armor");
        override fun toString() = label
    }

    val stayMode get() = mode == Mode.STAY

    /** [variant]: animatedskulls.json key of a swappable skin look; null = the skin's default look. */
    class Choice(val dye: String? = null, val skin: String? = null, val variant: String? = null) {
        val isEmpty get() = dye == null && skin == null
    }

    class Dye(val id: String, val name: String, val frames: IntArray) {
        val animated get() = frames.size > 1
        fun color(): Int = frames[((System.currentTimeMillis() / 100) % frames.size).toInt()] // 2 ticks per frame, like SkyOcean
    }

    /** [targets]: helmet names from the skin's lore ("This skin can be applied to …"). */
    class Skin(val id: String, val name: String, val targets: List<String>)

    /** A helmet that has skins. [any] = lore said "any tier/type of", so every helmet whose name contains [name] counts. */
    class Helmet(val name: String, val any: Boolean, val iconId: String?) {
        val label get() = if (any) "Any $name" else name
    }

    val SLOTS = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)

    @Volatile var dyes: List<Dye> = emptyList(); private set
    private var dyesById: Map<String, Dye> = emptyMap()
    private var skinCache: List<Skin>? = null
    private var skinCacheFor: Map<*, *>? = null

    /** Picks shown while the screen is open (slot → choice). Null = screen closed. */
    var preview: MutableMap<EquipmentSlot, Choice>? = null

    /** Stay-on-armor picks, keyed by item UUID (or id when it has none). */
    private val saved = HashMap<String, Choice>()
    private val saveFile by lazy { File(FeetMod.configFile, "armor-dyes.json") }
    private val dyeCacheFile by lazy { File(FeetMod.configFile, "repo/skyocean-dyes.json") }
    private const val DYES_URL = "https://raw.githubusercontent.com/meowdding/meowdding-repo/master/repo/skyocean/dyes.json"
    private var dyesRequested = false

    init {
        load()
        on<LevelEvent.Load> { if (saved.isNotEmpty()) { NeuRepo.ensureLoaded(); loadDyes() } }
    }

    fun dye(id: String?) = id?.let { dyesById[it] }

    /** Helmet skins from NEU-REPO: items whose lore says the skin applies to a helmet-slot item. */
    fun skins(): List<Skin> {
        val items = NeuRepo.items
        if (skinCacheFor === items) skinCache?.let { return it }
        val anyNames = HashSet<String>()
        val list = items.values.mapNotNull { item ->
            val lore = item.lore.joinToString(" ").replace(Regex("§."), "")
            // Mutated Helianthus says "This helmet skin can be applied to all tiers of the Helianthus Helmet upgrade line".
            val target = Regex("This (?:helmet )?skin can be applied to ([^.]*)").find(lore)?.groupValues?.get(1)
                ?.replace("all tiers of the ", "any tier of ")?.replace(" upgrade line", "") ?: return@mapNotNull null
            if (item.id.startsWith("PET_SKIN") || Regex("Backpack|Power Orb|Umberella").containsMatchIn(target)) return@mapNotNull null
            // e.g. "any tier of Crimson Helmet, Aurora Helmet, and Hollow Helmet", "Bonzo's Mask and ✪ Bonzo's Mask", "Perfect Helmets"
            val text = target.substringBefore("  ").trim()
            val any = text.startsWith("any ")
            val names = text.removePrefix("any tier of ").removePrefix("any type of ")
                .split(Regex(",\\s*(?:and\\s+)?|\\s+and\\s+"))
                .map { part -> part.trimStart { !it.isLetter() }.trim().let { if (it.endsWith("Helmets")) it.dropLast(1) else it } }
                .filter { it.isNotEmpty() }.distinct()
            if (any) anyNames += names
            Skin(item.id, item.displayName.replace(Regex("§."), ""), names)
        }.sortedBy { it.name }
        val byName = items.values.associateBy { it.displayName.replace(Regex("§."), "").trim() }
        helmetCache = list.flatMap { it.targets }.distinct().map { n ->
            val icon = byName[n]?.id ?: items.values.firstOrNull { it.displayName.replace(Regex("§."), "").endsWith(n) }?.id
            Helmet(n, n in anyNames, icon)
        }.sortedBy { it.name }
        skinCache = list; skinCacheFor = items
        return list
    }

    private var helmetCache: List<Helmet> = emptyList()
    private var variantCache: Map<String, List<String>> = emptyMap()
    private var variantCacheFor: Map<*, *>? = null

    /**
     * Swappable looks of a skin (NEU constants/animatedskulls.json): keys equal to the skin id or starting with "<id>_".
     * The skin id itself (when present) is its default look and comes first. Some skins (e.g. Helix Elven) aren't listed there.
     */
    fun variants(skin: String): List<String> {
        val skulls = NeuRepo.animatedSkulls
        if (variantCacheFor !== skulls) {
            val ids = skins().map { it.id }.sortedByDescending { it.length } // longest id owns the key
            variantCache = skulls.keys.mapNotNull { k -> ids.firstOrNull { k == it || k.startsWith(it + "_") }?.let { it to k } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (id, keys) -> keys.sortedBy { if (it == id) 0 else 1 } }
            variantCacheFor = skulls
        }
        return variantCache[skin].orEmpty()
    }

    fun variantName(skin: String, key: String) = if (key == skin) "Default"
        else key.removePrefix(skin + "_").split('_').joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }

    fun animated(key: String) = (NeuRepo.animatedSkulls[key]?.frames?.size ?: 0) > 1

    /** Skin (or one of its variants) as a skull, animated when it has frames. */
    fun skinStack(skin: String, variant: String? = null): ItemStack {
        val anim = NeuRepo.animatedSkulls[variant ?: skin] ?: return NeuStacks.stack(skin)
        return NeuStacks.withTexture(skin, anim.frame())
    }

    /** Every helmet that has at least one skin. */
    fun helmets(): List<Helmet> { skins(); return helmetCache }

    /** Skins that fit [helmetName] (a real helmet name may hold the target, e.g. "Superior Dragon Helmet" ⊃ "Dragon Helmet"). */
    fun skinsFor(helmetName: String) = skins().filter { s -> s.targets.any { it in helmetName } }

    /** The skinnable helmet matching a worn item's name (longest match, so "Superior Dragon Helmet" beats "Dragon Helmet"). */
    fun helmetFor(stack: ItemStack): Helmet? {
        if (stack.isEmpty) return null
        val name = stack.hoverName.string.replace(Regex("§."), "")
        return helmets().filter { it.name in name }.maxByOrNull { it.name.length }
    }

    fun key(stack: ItemStack): String? {
        if (stack.isEmpty) return null
        return stack.itemUUID.ifEmpty { stack.itemId.ifEmpty { null }?.let { "id:$it" } }
    }

    fun savedFor(stack: ItemStack): Choice? = key(stack)?.let { saved[it] }

    fun canDye(stack: ItemStack) = !stack.isEmpty && stack.`is`(ItemTags.CAULDRON_CAN_REMOVE_DYE) // 26.3 has no DYEABLE tag; this one = leather armor (+ horse/wolf armor)

    private fun choiceFor(entity: LivingEntity, slot: EquipmentSlot, original: ItemStack): Choice? {
        if (entity !== mc.player) return null
        preview?.let { return it[slot] }
        if (!enabled || !stayMode) return null
        return savedFor(original)
    }

    /** Mixin hook: worn armor piece about to be drawn (already a copy). */
    @JvmStatic
    fun armor(entity: LivingEntity, slot: EquipmentSlot, stack: ItemStack): ItemStack {
        val original = entity.getItemBySlot(slot)
        val c = choiceFor(entity, slot, original) ?: return stack
        if (slot == EquipmentSlot.HEAD && c.skin != null) return ItemStack.EMPTY // drawn as a skull instead
        val d = dye(c.dye) ?: return stack
        if (stack.isEmpty || !canDye(stack)) return stack
        stack.set(DataComponents.DYED_COLOR, DyedItemColor(d.color()))
        return stack
    }

    /** Mixin hook: inventory slot icon. Stay on armor mode shows the saved dye / helmet skin on that exact item. */
    @JvmStatic
    fun icon(stack: ItemStack): ItemStack {
        if (!enabled || !stayMode || saved.isEmpty() || stack.isEmpty) return stack
        val c = savedFor(stack) ?: return stack
        if (c.skin != null && NeuRepo.items[c.skin] != null) return skinStack(c.skin, c.variant)
        val d = dye(c.dye) ?: return stack
        if (!canDye(stack)) return stack
        return stack.copy().apply { set(DataComponents.DYED_COLOR, DyedItemColor(d.color())) }
    }

    /** Mixin hook: the head item read for skull / head-item drawing. */
    @JvmStatic
    fun head(entity: LivingEntity, stack: ItemStack): ItemStack {
        val c = choiceFor(entity, EquipmentSlot.HEAD, stack) ?: return stack
        val skin = c.skin ?: return stack
        if (NeuRepo.items[skin] == null) return stack
        return skinStack(skin, c.variant)
    }

    fun openScreen() {
        NeuRepo.ensureLoaded()
        loadDyes()
        val player = mc.player ?: return
        preview = SLOTS.associateWith { savedFor(player.getItemBySlot(it)) ?: Choice() }.toMutableMap()
        mc.setScreenAndShow(DyePreviewScreen())
    }

    /** Screen closed: in Stay mode the picks are saved onto the worn items. */
    fun closeScreen() {
        val picks = preview ?: return
        preview = null
        if (!stayMode) return
        val player = mc.player ?: return
        for ((slot, c) in picks) {
            val k = key(player.getItemBySlot(slot)) ?: continue
            if (c.isEmpty) saved.remove(k) else saved[k] = c
        }
        save()
    }

    private fun load() {
        runCatching {
            if (!saveFile.exists()) return
            val obj = JsonParser.parseString(saveFile.readText(Charsets.UTF_8)).asJsonObject
            for ((k, v) in obj.entrySet()) {
                val o = v.asJsonObject
                saved[k] = Choice(o["dye"]?.asString, o["skin"]?.asString, o["variant"]?.asString)
            }
        }.onFailure { FeetMod.logger.warn("Feet: could not read armor-dyes.json", it) }
    }

    private fun save() {
        val obj = JsonObject()
        for ((k, c) in saved) obj.add(k, JsonObject().apply { c.dye?.let { addProperty("dye", it) }; c.skin?.let { addProperty("skin", it) }; c.variant?.let { addProperty("variant", it) } })
        runCatching { saveFile.writeText(GsonBuilder().setPrettyPrinting().create().toJson(obj), Charsets.UTF_8) }
            .onFailure { FeetMod.logger.warn("Feet: could not save armor-dyes.json", it) }
    }

    /** Downloads the dye list (24h cache, cached copy as fallback). */
    private fun loadDyes() {
        if (dyesRequested) return
        dyesRequested = true
        FeetMod.scope.launch(Dispatchers.IO) {
            val file = dyeCacheFile
            val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 24 * 60 * 60 * 1000L
            val text = (if (fresh) null else runCatching {
                val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
                val res = http.send(HttpRequest.newBuilder(URI(DYES_URL)).timeout(Duration.ofSeconds(30)).header("User-Agent", "Feet").GET().build(), HttpResponse.BodyHandlers.ofString())
                if (res.statusCode() != 200) error("HTTP ${res.statusCode()}")
                JsonParser.parseString(res.body())
                file.parentFile.mkdirs(); file.writeText(res.body(), Charsets.UTF_8)
                res.body()
            }.onFailure { FeetMod.logger.warn("Feet: could not download dye list", it) }.getOrNull())
                ?: runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            val parsed = text?.let { runCatching { parseDyes(JsonParser.parseString(it).asJsonObject) }.getOrNull() }
            if (parsed == null) { dyesRequested = false; return@launch }
            mc.execute { dyes = parsed; dyesById = parsed.associateBy { it.id } }
        }
    }

    private fun hex(s: String) = s.removePrefix("#").toInt(16)

    private fun parseDyes(o: JsonObject): List<Dye> {
        val out = ArrayList<Dye>()
        o.getAsJsonObject("static")?.entrySet()?.forEach { (id, v) -> out += Dye(id, dyeName(id), intArrayOf(hex(v.asString))) }
        o.getAsJsonObject("animated")?.entrySet()?.forEach { (id, v) ->
            if (!id.startsWith("FAIRY_")) out += Dye(id, dyeName(id), v.asJsonArray.map { hex(it.asString) }.toIntArray())
        }
        return out.sortedBy { it.name }
    }

    private fun dyeName(id: String) = (NeuRepo.items[id]?.displayName?.replace(Regex("§."), ""))
        ?: id.removePrefix("DYE_").removeSuffix("_DYE").lowercase().split('_').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } } + " Dye"
}

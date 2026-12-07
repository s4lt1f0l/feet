@file:Suppress("unused")

package com.feet.config

import com.google.gson.*
import com.feet.FeetMod
import com.feet.FeetMod.logger
import com.feet.clickgui.settings.Saving
import com.feet.features.Module
import java.io.File

/**
 * # ModuleConfig
 *
 * This class handles saving Modules, and their settings, into a JSON format.
 */
class ModuleConfig internal constructor(file: File) {

    /**
     * Main constructor for Addons. (config/feet/addons/{fileName})
     */
    constructor(fileName: String) : this(File(FeetMod.configFile, "addons/$fileName"))

    // key is module name in lowercase
    internal val modules: HashMap<String, Module> = hashMapOf()

    private val file: File = file.apply {
        try {
            parentFile.mkdirs()
            createNewFile()
        } catch (e: Exception) {
            logger.error("Error initializing module config", e)
        }
    }

    /**
     * Loads configuration from file, into [modules].
     */
    fun load() {
        try {
            with(file.bufferedReader().use { it.readText() }) {
                if (isEmpty()) return

                val jsonArray = JsonParser.parseString(this).asJsonArray ?: return
                for (modules in jsonArray) {
                    val moduleObj = modules?.asJsonObject ?: continue
                    val savedName = moduleObj.get("name").asString.lowercase()
                    // Last Breath Alert (0.28.15) merged into Hit Indicator: its on/off + settings become "Last Breath …" settings.
                    val lastBreath = savedName == "last breath alert"
                    // Lore Info (0.28.31) merged into Item List: same setting names; Lore Info off = both its settings off.
                    if (savedName == "lore info") {
                        val itemList = this@ModuleConfig.modules["item list"] ?: continue
                        val on = moduleObj.get("enabled")?.asBoolean ?: true
                        val saved = moduleObj.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject
                        for (name in listOf("Dungeon Quality", "Dye Hex")) {
                            val value = if (on) saved?.get(name) ?: continue else com.google.gson.JsonPrimitive(false)
                            (itemList.settings[name] as? Saving)?.read(value, gson)
                        }
                        continue
                    }
                    val module = this@ModuleConfig.modules[if (lastBreath) "hit indicator" else RENAMED[savedName] ?: savedName] ?: continue
                    if (lastBreath) (module.settings["Last Breath"] as? Saving)?.read(moduleObj.get("enabled"), gson)
                    else if (moduleObj.get("enabled").asBoolean != module.enabled) module.toggle()
                    val settingObj = moduleObj.get("settings")?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet() ?: continue
                    for ((key, value) in settingObj) {
                        val name = if (lastBreath) "Last Breath $key" else key
                        (module.settings[name] as? Saving)?.apply { read(value ?: continue, gson) }
                    }
                }
            }
        } catch (e: Exception) {
            logger.error("Error initializing module config", e)
        }
    }

    /**
     * Saves configuration to files, from [modules].
     */
    fun save() {
        try {
            // reason doing this is better is that
            // using like a custom serializer leaves 'null' in settings that don't save
            // code looks hideous tho, but it fully works
            val jsonArray = JsonArray().apply {
                for ((_, module) in modules) {
                    add(JsonObject().apply {
                        add("name", JsonPrimitive(module.name))
                        add("enabled", JsonPrimitive(module.enabled))
                        add("settings", JsonObject().apply {
                            for ((name, setting) in module.settings) {
                                if (setting is Saving) add(name, setting.write(gson))
                            }
                        })
                    })
                }
            }
            file.bufferedWriter().use { it.write(gson.toJson(jsonArray)) }
        } catch (e: Exception) {
            logger.error("Error saving module config.", e)
        }
    }

    private companion object {
        private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
        /** Old saved module name (lowercase) → current one, so renamed modules keep their settings. */
        private val RENAMED = mapOf(
            "kuudra hit indicator" to "hit indicator",
            "kuudra p5 timer" to "p5 timer",
            "kuudra reminders" to "reminders",
        )
    }

    override fun toString(): String {
        return "ModuleConfig(file=$file)"
    }
}
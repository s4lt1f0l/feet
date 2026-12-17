@file:Suppress("unused")

package com.feet.features

import com.mojang.blaze3d.platform.InputConstants
import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.feet.clickgui.Toasts
import com.feet.clickgui.ClickGUIModule
import com.feet.clickgui.HudLayer
import com.feet.clickgui.HudManager
import com.feet.clickgui.settings.impl.HUDSetting
import com.feet.clickgui.settings.impl.KeybindSetting
import com.feet.config.ModuleConfig
import com.feet.events.InputEvent
import com.feet.events.core.on
import com.feet.features.impl.dungeon.EtherwarpAim
import com.feet.features.impl.dungeon.RouteGuide
import com.feet.features.impl.nether.ArmorStacks
import com.feet.features.impl.nether.KuudraHitIndicator
import com.feet.features.impl.nether.KuudraP5Timer
import com.feet.features.impl.nether.KuudraReminders
import com.feet.features.impl.render.ArmorHud
import com.feet.features.impl.render.CpsCounter
import com.feet.features.impl.render.LavaReplacement
import com.feet.features.impl.render.MobHealthBars
import com.feet.features.impl.render.PeachBlossom
import com.feet.features.impl.skyblock.Clock
import com.feet.features.impl.skyblock.CroesusProfit
import com.feet.features.impl.skyblock.SackValue
import com.feet.features.impl.skyblock.DyePreview
import com.feet.features.impl.skyblock.MagicalPower
import com.feet.features.impl.skyblock.SendCoords
import com.feet.features.impl.skyblock.PartyCommands
import com.feet.features.impl.skyblock.Ragnarock
import com.feet.features.impl.skyblock.Navigation
import com.feet.features.impl.skyblock.UltraRareBookAlert
import com.feet.features.impl.skyblock.ItemList
import com.feet.features.impl.rift.CruxTalisman
import com.feet.features.impl.rift.DanceRoomHelper
import com.feet.features.impl.rift.EnigmaSouls
import com.feet.features.impl.rift.MirrorverseParkour
import com.feet.features.impl.rift.TimecharmGuide
import com.feet.features.impl.rift.VampireSlayer
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.DeltaTracker
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.resources.Identifier
import net.minecraft.resources.Identifier.fromNamespaceAndPath
import java.io.File

/**
 * # Module Manager
 *
 * This object stores all [Modules][Module] and provides functionality to [HUDs][Module.HUD]
 */
object ModuleManager {

    /**
     * Map containing all modules in Feet,
     * where the key is the modules name in lowercase.
     */
    val modules: HashMap<String, Module> = linkedMapOf()

    /**
     * Map containing all modules under their category.
     */
    val modulesByCategory: HashMap<Category, ArrayList<Module>> = hashMapOf()

    /**
     * List of all configurations handled by Feet.
     */
    val configs: ArrayList<ModuleConfig> = arrayListOf()

    val keybindSettingsCache: ArrayList<KeybindSetting> = arrayListOf()
    val hudSettingsCache: ArrayList<HUDSetting> = arrayListOf()

    private val HUD_LAYER: Identifier = fromNamespaceAndPath(FeetMod.MOD_ID, "feet_hud")

    init {
        registerModules(config = ModuleConfig(file = File(FeetMod.configFile, "feet-config.json")),
            ClickGUIModule, Clock, PeachBlossom, EtherwarpAim, RouteGuide, MobHealthBars, KuudraP5Timer, KuudraHitIndicator, KuudraReminders, ArmorStacks, CroesusProfit, SackValue, SendCoords, PartyCommands, LavaReplacement, Navigation, CpsCounter, ArmorHud,
            UltraRareBookAlert, ItemList, DyePreview, MagicalPower, Ragnarock, DanceRoomHelper, MirrorverseParkour, CruxTalisman, EnigmaSouls, VampireSlayer, TimecharmGuide,
        )

        // hashmap, but would need to keep track when setting values change
        on<InputEvent> {
            for (setting in keybindSettingsCache) {
                if (setting.boundKey != InputConstants.UNKNOWN && setting.boundKey == key) setting.onPress?.invoke()
            }
        }

        HudElementRegistry.attachElementBefore(VanillaHudElements.SLEEP, HUD_LAYER, ModuleManager::render)
    }

    /**
     * Registers modules to the [ModuleManager] and initializes them.
     *
     * @param config the config the [Module] is saved to,
     * it is recommended that each unique mod that uses this has its own config
     */
    fun registerModules(config: ModuleConfig, vararg modules: Module) {
        for (module in modules) {
            if (module.isDevModule && !FabricLoader.getInstance().isDevelopmentEnvironment) continue

            val lowercase = module.name.lowercase()
            config.modules[lowercase] = module
            this.modules[lowercase] = module
            this.modulesByCategory.getOrPut(module.category) { arrayListOf() }.add(module)

            module.key?.let { keybind ->
                val setting = KeybindSetting("Keybind", keybind, "Toggles this module.")
                setting.onPress = module::onKeybind
                module.registerSetting(setting)
            }

            for ((_, setting) in module.settings) {
                when (setting) {
                    is KeybindSetting -> keybindSettingsCache.add(setting)
                    is HUDSetting -> hudSettingsCache.add(setting)
                }
            }
        }
        configs.add(config)
        config.load()
    }

    /**
     * Loads all [configs] from disk, into the respective modules.
     */
    fun loadConfigurations() {
        for (config in configs) {
            config.load()
        }
    }

    /**
     * Saves all [configs] to disk, from the respective modules.
     */
    fun saveConfigurations() {
        for (config in configs) {
            config.save()
        }
    }

    fun render(guiGraphics: GuiGraphicsExtractor, tickCounter: DeltaTracker) {
        if (mc.level == null || mc.player == null || mc.gui.screen() == HudManager) return

        HudLayer.render(guiGraphics, example = false, mouseX = -1, mouseY = -1)
        Toasts.render(guiGraphics)
    }
}
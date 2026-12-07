package com.feet.features

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mojang.blaze3d.platform.InputConstants
import com.feet.FeetMod
import com.feet.clickgui.HudLayer
import com.feet.clickgui.settings.AlwaysActive
import com.feet.clickgui.settings.DevModule
import com.feet.clickgui.settings.Setting
import com.feet.clickgui.settings.impl.HUDSetting
import com.feet.clickgui.settings.impl.HudElement
import com.feet.events.core.EventBus
import com.feet.clickgui.ClickGUIModule
import com.feet.clickgui.Toasts
import com.feet.clickgui.theme.Tokens
import com.feet.utils.modMessage
import com.feet.utils.skyblock.Island
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.reflect.full.hasAnnotation

/**
 * Class that represents a module. And handles all the settings.
 * @author Aton
 */
abstract class Module(
    val name: String,
    val key: Int? = InputConstants.UNKNOWN.value,
    category: Category? = null,
    @Transient var description: String,
    toggled: Boolean = false,
) {

    /**
     * Map containing all settings for the module,
     * where the key is the name of the setting.
     *
     * Since the map is a [LinkedHashMap], order is preserved.
     */
    val settings: LinkedHashMap<String, Setting<*>> = linkedMapOf()

    /**
     * Category for this module.
     */
    @Transient
    val category: Category = category ?: getCategoryFromPackage(this::class.java)

    /**
     * Flag for if the module is enabled/disabled.
     *
     * When true, it is registered to the [EventBus].
     * When false, it is unregistered, unless the module has the [AlwaysActive] annotation.
     */
    var enabled: Boolean by mutableStateOf(toggled)
        private set

    protected inline val mc get() = FeetMod.mc

    /**
     * Indicates if the module has the annotation [AlwaysActive],
     * which keeps the module registered to the eventbus, even if disabled
     */
    @Transient
    val alwaysActive = this::class.hasAnnotation<AlwaysActive>()

    @Transient
    val isDevModule = this::class.hasAnnotation<DevModule>()

    /**
     * Areas this module works in, shown as a badge in the Click GUI (the row dims elsewhere).
     * Empty = works anywhere.
     */
    open val areas: Set<Island> get() = emptySet()

    init {
        if (alwaysActive) {
            @Suppress("LeakingThis")
            EventBus.subscribe(this)
        }
    }

    /**
     * Invoked when module is enabled.
     *
     * It is recommended to call super so it can properly subscribe to the eventbus
     */
    open fun onEnable() {
        if (!alwaysActive) EventBus.subscribe(this)
    }

    /**
     * Invoked when module is disabled.
     *
     * It is recommended to call super so it can properly subscribe to the eventbus
     */
    open fun onDisable() {
        if (!alwaysActive) EventBus.unsubscribe(this)
    }

    /**
     * Invoked when the main keybind is pressed.
     *
     * By default, it toggles the module.
     */
    open fun onKeybind() {
        toggle()
        when (ClickGUIModule.toggleNotification) {
            ClickGUIModule.ToggleNotification.TOAST ->
                Toasts.show(name, name, if (enabled) "Enabled" else "Disabled", if (enabled) Tokens.SUCCESS else Tokens.TEXT_MUTED)
            ClickGUIModule.ToggleNotification.CHAT -> modMessage("$name ${if (enabled) "§aenabled" else "§cdisabled"}.")
            ClickGUIModule.ToggleNotification.OFF -> Unit
        }
    }

    /**
     * Toggles the module and invokes [onEnable]/[onDisable].
     */
    fun toggle() {
        enabled = !enabled
        if (enabled) onEnable()
        else onDisable()
    }

    /**
     * Registers a [Setting] to this module and returns itself.
     */
    fun <K : Setting<*>> registerSetting(setting: K): K {
        settings[setting.name] = setting
        return setting
    }

    operator fun <K : Setting<*>> K.unaryPlus(): K = registerSetting(this)

    @Suppress("FunctionName")
    fun HUD(
        name: String,
        desc: String,
        toggleable: Boolean = true,
        x: Int = 10,
        y: Int = 10,
        scale: Float = 1f,
        block: GuiGraphicsExtractor.(example: Boolean) -> Pair<Int, Int>
    ): HUDSetting {
        val element = HudElement(x, y, scale, !toggleable)
        return HUDSetting(name, element, toggleable, desc, this, block) { example -> HudLayer.DrawnHudContent(element, example, block) }
    }

    private companion object {
        private fun getCategoryFromPackage(clazz: Class<out Module>): Category {
            val packageName = clazz.packageName
            return when {
                packageName.contains("dungeon") -> Category.DUNGEON
                packageName.contains("boss") -> Category.BOSS
                packageName.contains("nether") -> Category.KUUDRA
                packageName.contains("render") -> Category.RENDER
                packageName.contains("skyblock") -> Category.SKYBLOCK
                packageName.contains("rift") -> Category.RIFT
                else -> throw IllegalStateException(
                    "Module ${clazz.name} failed to get category from the package it is in." +
                            "Either manually assign a category," +
                            " or put it under any valid package (dungeon, boss, nether, render, skyblock, rift))"
                )
            }
        }
    }
}
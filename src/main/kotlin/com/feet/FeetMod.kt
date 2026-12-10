package com.feet

import com.feet.utils.skyblock.PartyUtils
import com.feet.commands.mainCommand
import com.feet.commands.navigationCommand
import com.feet.events.EventDispatcher
import com.feet.events.core.EventBus
import com.feet.features.ModuleManager
import com.feet.utils.IrisCompatability
import com.feet.utils.ServerUtils
import com.feet.utils.handlers.TickTasks
import com.feet.utils.render.ItemStateRenderer
import com.feet.utils.render.NoDepthFeatureRenderer
import com.feet.utils.skyblock.SkyblockProfile
import com.feet.utils.ui.widget.CustomGUIImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.rendering.v1.FeatureRendererRegistry
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.loader.api.Version
import net.minecraft.client.Minecraft
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Logger
import java.io.File
import kotlin.coroutines.EmptyCoroutineContext

object FeetMod : ClientModInitializer {

    val logger: Logger = LogManager.getLogger("Feet")

    @JvmStatic
    val mc: Minecraft = Minecraft.getInstance()

    /**
     * Main config file location.
     * @see com.feet.config.ModuleConfig
     */
    val configFile: File = File(mc.gameDirectory, "config/feet/").apply {
        try {
            if (isFile) delete() // Delete old bugged files that prevent creating the directory
            if (!exists()) {
                // One-time migration from the old "Fet" name: copy config/fet/ and rename its main config file.
                val legacy = File(mc.gameDirectory, "config/fet/")
                if (legacy.isDirectory) {
                    legacy.copyRecursively(this, overwrite = false)
                    File(this, "fet-config.json").takeIf { it.exists() }?.renameTo(File(this, "feet-config.json"))
                }
            }
            if (!exists()) mkdirs()
        } catch (e: Exception) {
            println("Error initializing module config\n${e.message}")
            logger.error("Error initializing module config", e)
        }
    }

    const val MOD_ID = "feet"

    val version: Version by lazy { FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().metadata.version }
    val scope = CoroutineScope(SupervisorJob() + EmptyCoroutineContext)

    override fun onInitializeClient() {
        FeatureRendererRegistry.register(NoDepthFeatureRenderer.TYPE) { NoDepthFeatureRenderer() }

        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            mainCommand.register(dispatcher)
            navigationCommand.register(dispatcher)
        }

        listOf(
            this, TickTasks, ServerUtils, EventDispatcher,
            IrisCompatability, ModuleManager, CustomGUIImpl, SkyblockProfile, PartyUtils,
        ).forEach { EventBus.subscribe(it) }
        // Dungeon trackers (LocationUtils, DungeonState, WorldScan, OdinWaypointReader) are started
        // on demand by DungeonTracking while a feature that needs them is enabled.

        PictureInPictureRendererRegistry.register { ItemStateRenderer() }
    }
}
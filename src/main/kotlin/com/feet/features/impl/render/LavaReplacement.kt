// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.features.impl.render

import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.events.LocationChangeEvent
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.clickgui.settings.AlwaysActive
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.client.renderer.block.FluidModel
import net.minecraft.client.renderer.chunk.ChunkSectionLayer
import net.minecraft.world.level.material.Fluid
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids

/**
 * Draws lava with the (opaque) water texture so lava-heavy areas are easier to see through.
 * Hooked from [com.feet.mixin.mixins.FluidStateModelSetMixin]; chunks are rebuilt whenever it switches on or off.
 */
@AlwaysActive
object LavaReplacement : Module(
    name = "Lava Replacement",
    description = "Replaces the lava texture with the water texture.",
) {
    private val everywhere by BooleanSetting("Replace Everywhere", true, desc = "Replace lava on every island, ignoring the island toggles below.")
    private val inKuudra by BooleanSetting("Kuudra", false, desc = "Replace lava in Kuudra.").withDependency { !everywhere }
    private val inDungeons by BooleanSetting("Dungeons", false, desc = "Replace lava in dungeons.").withDependency { !everywhere }
    private val inCrimson by BooleanSetting("Crimson Isle", false, desc = "Replace lava on the Crimson Isle.").withDependency { !everywhere }

    init {
        on<LocationChangeEvent> { update() }
        // Settings changes and enable/disable are caught here (cheap: only acts when the state flips).
        on<TickEvent.End> { update() }
    }

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        super.onDisable()
        DungeonTracking.release(this)
    }

    private fun update() {
        val now = shouldReplace()
        if (now == LavaModels.active) return
        LavaModels.active = now
        mc.execute { mc.levelExtractor.allChanged() }
    }

    private fun shouldReplace(): Boolean {
        if (!enabled || mc.level == null) return false
        if (everywhere) return true
        return (inKuudra && LocationUtils.isCurrentArea(Island.Kuudra)) ||
            (inDungeons && LocationUtils.isCurrentArea(Island.Dungeon)) ||
            (inCrimson && LocationUtils.isCurrentArea(Island.CrimsonIsle))
    }
}

/**
 * Fluid model hooks for [FluidStateModelSetMixin][com.feet.mixin.mixins.FluidStateModelSetMixin]. Kept out of the
 * module object so resource loading at startup doesn't initialize the module early.
 */
object LavaModels {
    @Volatile
    @JvmStatic
    var active = false

    private var opaqueWaterModel: FluidModel? = null

    @JvmStatic
    fun onModelsBaked(models: Map<Fluid, FluidModel>) {
        opaqueWaterModel = models[Fluids.WATER]?.let {
            FluidModel(ChunkSectionLayer.SOLID, it.stillMaterial(), it.flowingMaterial(), it.overlayMaterial(), it.tintSource())
        }
    }

    @JvmStatic
    fun getReplacementModel(state: FluidState, original: FluidModel): FluidModel {
        if (!active) return original
        return when (state.type) {
            Fluids.LAVA, Fluids.FLOWING_LAVA -> opaqueWaterModel ?: original
            else -> original
        }
    }
}

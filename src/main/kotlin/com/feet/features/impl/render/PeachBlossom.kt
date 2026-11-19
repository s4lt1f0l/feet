package com.feet.features.impl.render

import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.events.TickEvent
import com.feet.events.core.on
import com.feet.features.Module
import net.minecraft.core.particles.ParticleTypes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object PeachBlossom : Module(
    name = "Peach Blossom",
    description = "Makes peach blossom petals rain around you. Client-side only."
) {
    private val density by NumberSetting("Density", 8, 1..60, 1, desc = "Petals spawned per tick.")
    private val radius by NumberSetting("Radius", 12, 2..32, 1, desc = "How far around you petals spawn.", unit = " blocks")
    private val height by NumberSetting("Height", 8, 2..24, 1, desc = "How high above you petals start falling.", unit = " blocks")

    init {
        on<TickEvent.End> {
            val player = mc.player ?: return@on
            if (mc.isPaused) return@on

            repeat(density) {
                // Uniform point in a disk around the player.
                val r = radius * sqrt(Random.nextDouble())
                val angle = Random.nextDouble() * 2 * PI
                val x = player.x + r * cos(angle)
                val z = player.z + r * sin(angle)
                val y = player.y + height + Random.nextDouble(-1.0, 1.0)

                // overrideLimiter: respect the density slider regardless of the Particles video setting.
                // alwaysShow: don't cull petals spawned far from the camera.
                level.addParticle(ParticleTypes.CHERRY_LEAVES, true, true, x, y, z, 0.0, 0.0, 0.0)
            }
        }
    }
}

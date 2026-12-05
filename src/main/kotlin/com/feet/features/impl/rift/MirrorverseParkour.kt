package com.feet.features.impl.rift

// Ported from SkyHanni RiftLavaMazeParkour / RiftUpsideDownParkour / TubulatorParkour (LGPL-2.1, see licenses/).
// Course data: SkyHanni-REPO.
import com.feet.clickgui.settings.RenderableSetting.Companion.withDependency
import com.feet.clickgui.settings.impl.BooleanSetting
import com.feet.clickgui.settings.impl.ColorSetting
import com.feet.clickgui.settings.impl.NumberSetting
import com.feet.clickgui.settings.impl.SectionSetting
import com.feet.events.MessageEvent
import com.feet.events.RenderEntityCheckEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.Color
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/** Mirrorverse parkour courses: Lava Maze, Upside Down Parkour and the Tubulator. Shows the next platforms to jump on. */
object MirrorverseParkour : Module(
    name = "Mirrorverse Parkour",
    description = "Highlights the next platforms in the Mirrorverse Lava Maze, Upside Down Parkour and Tubulator. Hidden behind blocks."
) {
    override val areas = setOf(Island.Rift)

    override fun onEnable() {
        super.onEnable()
        DungeonTracking.acquire(this) // starts LocationUtils (island detection)
    }

    override fun onDisable() {
        DungeonTracking.release(this)
        super.onDisable()
    }

    private val lavaMaze by BooleanSetting("Lava Maze", true, desc = "Shows the Lava Maze path.")
    private val upsideDown by BooleanSetting("Upside Down Parkour", true, desc = "Shows the Upside Down Parkour path.")
    private val tubulator by BooleanSetting("Tubulator", true, desc = "Shows the Tubulator path (only inside the Tubulator room).")
    private val styleSection by SectionSetting("Style")
    private val lookAhead by NumberSetting("Look Ahead", 3, 1..30, 1, desc = "How many platforms ahead to show.")
    private val rainbow by BooleanSetting("Rainbow Color", true, desc = "Colors platforms in a rainbow instead of one color.")
    private val color by ColorSetting("Color", Color(0, 0, 255, 60 / 255f), true, desc = "Platform color when Rainbow is off.").withDependency { !rainbow }
    private val outline by BooleanSetting("Outline", true, desc = "Black outline around each platform.")
    private val hidePlayers by BooleanSetting("Hide Players", false, desc = "Hides other players while you're on a course.")

    private var lavaCourse: ParkourCourse? = null
    private var upsideDownCourse: ParkourCourse? = null
    private var tubulatorCourse: ParkourCourse? = null
    private val tubulatorRoom = AABB(-298.0, 0.0, -112.0, -309.0, 63.0, -101.0)

    init {
        ParkourCourse.load("RiftLavaMazeParkour", platformSize = 1.0, detectionRange = 1.0) { lavaCourse = it }
        // SkyHanni shifts this course by -1 on every axis (its repo data is offset).
        ParkourCourse.load("RiftUpsideDownParkour", Vec3(-1.0, -1.0, -1.0), platformSize = 2.0, detectionRange = 2.0) { upsideDownCourse = it }
        ParkourCourse.load("RiftTubulator", platformSize = 1.0, detectionRange = 2.0) { tubulatorCourse = it }

        on<MessageEvent.Chat> {
            when (message) {
                "EEK! THE LAVA OOFED YOU!" -> lavaCourse?.reset()
                "OH NO! THE LAVA OOFED YOU BACK TO THE START!" -> upsideDownCourse?.reset()
            }
        }

        on<RenderExtractEvent> {
            for (course in active()) course.render(this, lookAhead, rainbow, color, outline)
        }

        on<RenderEntityCheckEvent> {
            if (hidePlayers && RiftUtils.isRealPlayer(entity) && active().any { it.inParkour() }) cancel()
        }
    }

    private fun active(): List<ParkourCourse> {
        if (!LocationUtils.isCurrentArea(Island.Rift)) return emptyList()
        val inTubulator = mc.player?.let { tubulatorRoom.contains(it.position()) } == true
        return listOfNotNull(
            lavaCourse.takeIf { lavaMaze },
            upsideDownCourse.takeIf { upsideDown },
            tubulatorCourse.takeIf { tubulator && inTubulator },
        )
    }
}

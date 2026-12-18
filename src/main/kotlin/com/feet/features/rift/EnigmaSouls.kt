package com.feet.features.rift

// Ported from SkyHanni EnigmaSoulWaypoints (LGPL-2.1, see licenses/). Soul positions: SkyHanni-REPO EnigmaSouls.
import com.feet.ui.settings.ColorSetting
import com.feet.events.GuiEvent
import com.feet.events.MessageEvent
import com.feet.events.RenderExtractEvent
import com.feet.events.core.on
import com.feet.features.Module
import com.feet.utils.render.Color
import com.feet.utils.skyblock.SkyHanniRepo
import com.feet.utils.skyblock.loreString
import com.feet.utils.modMessage
import com.feet.utils.noControlCodes
import com.feet.utils.render.BoxStyle
import com.feet.utils.render.drawBeaconBeam
import com.feet.utils.render.drawStyledBox
import com.feet.utils.render.drawText
import com.feet.utils.skyblock.Island
import com.feet.utils.skyblock.LocationUtils
import com.feet.utils.skyblock.dungeon.DungeonTracking
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * Click an Enigma Soul in the Rift Guide's Enigma Souls menu to track it: box + beacon + name at its spot (hidden behind
 * blocks). Clicking it again, or finding the soul, stops tracking.
 */
object EnigmaSouls : Module(
    name = "Enigma Souls",
    description = "Click a soul in Rift Guide → Enigma Souls to show a waypoint for it. Hidden behind blocks."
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

    private val color by ColorSetting("Color", Color(219, 27, 198, 245 / 255f), true, desc = "Waypoint color.")

    private val titleRegex = Regex("""^(?:✔ )?Enigma: (.+)$""")
    private val areaRegex = Regex("""^To Rift Guide ➜ (.+)$""")
    private val foundRegex = Regex("""^(?:SOUL! You unlocked an Enigma Soul!|You have already found that Enigma Soul!)$""")

    /** area → soul name → position */
    private var soulLocations = mapOf<String, Map<String, Vec3>>()
    /** Tracked souls as area to name. */
    private val tracked = LinkedHashSet<Pair<String, String>>()

    init {
        SkyHanniRepo.load("EnigmaSouls") { json ->
            soulLocations = json.asJsonObject.getAsJsonObject("areas").entrySet().associate { (area, souls) ->
                area to souls.asJsonArray.associate { s ->
                    val o = s.asJsonObject
                    o["name"].asString to SkyHanniRepo.vec(o["position"].asString)
                }
            }
        }

        on<GuiEvent.SlotClick> {
            val screen = screen as? AbstractContainerScreen<*> ?: return@on
            if (!screen.title.string.noControlCodes.endsWith("Enigma Souls")) return@on
            val stack = screen.menu.slots.getOrNull(slotIndex)?.item ?: return@on
            val name = titleRegex.find(stack.hoverName.string.noControlCodes)?.groupValues?.get(1) ?: return@on
            val area = selectedArea(screen) ?: return@on
            if (soulLocations[area]?.containsKey(name) != true) return@on
            if (tracked.remove(area to name)) modMessage("§5No longer tracking the $name Enigma Soul!")
            else {
                tracked += area to name
                modMessage("§5Tracking the $name Enigma Soul!")
            }
        }

        on<GuiEvent.RenderSlot> {
            val screen = screen as? AbstractContainerScreen<*> ?: return@on
            if (tracked.isEmpty() || !screen.title.string.noControlCodes.endsWith("Enigma Souls")) return@on
            val name = titleRegex.find(slot.item.hoverName.string.noControlCodes)?.groupValues?.get(1) ?: return@on
            val area = selectedArea(screen) ?: return@on
            if ((area to name) in tracked) guiGraphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xAA5500AA.toInt())
        }

        on<MessageEvent.Chat> {
            if (tracked.isEmpty() || !foundRegex.matches(message.trim())) return@on
            hideClosestSoul()
        }

        on<RenderExtractEvent> {
            if (!LocationUtils.isCurrentArea(Island.Rift)) return@on
            for ((area, name) in tracked) {
                val pos = soulLocations[area]?.get(name) ?: continue
                val block = BlockPos.containing(pos)
                drawStyledBox(AABB(block), color, BoxStyle.FILLED_OUTLINE, depth = true)
                drawBeaconBeam(block, color)
                drawText("§5${name.removeSuffix(" Soul")} Soul", Vec3.atCenterOf(block).add(0.0, 1.5, 0.0), 1.5f, depth = true)
            }
        }
    }

    /** The menu's "To Rift Guide ➜ <area>" back button tells which area page is open. */
    private fun selectedArea(screen: AbstractContainerScreen<*>): String? =
        screen.menu.slots.firstNotNullOfOrNull { slot ->
            slot.item.loreString.firstOrNull()?.noControlCodes?.let { areaRegex.find(it)?.groupValues?.get(1) }
        }

    private fun hideClosestSoul() {
        val player = mc.player ?: return
        val closest = soulLocations.flatMap { (area, souls) -> souls.map { (name, pos) -> Triple(area, name, pos.distanceTo(player.position())) } }
            .filter { it.third < 8.0 }.minByOrNull { it.third } ?: return
        if (tracked.remove(closest.first to closest.second)) modMessage("§5Found the ${closest.second} Enigma Soul!")
    }
}

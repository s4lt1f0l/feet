package com.feet.commands

import com.github.stivais.commodore.Commodore
import com.github.stivais.commodore.utils.SyntaxException
import com.feet.FeetMod.mc
import com.feet.clickgui.ClickGUI
import com.feet.clickgui.ClickGUIModule
import com.feet.clickgui.HudManager
import com.feet.features.ModuleManager
import com.feet.utils.modMessage
import com.feet.utils.skyblock.dungeon.OdinWaypointReader
import com.feet.features.impl.dungeon.EtherwarpAim
import com.feet.features.impl.dungeon.RouteGuide
import com.feet.features.impl.render.CpsCounter

val mainCommand = Commodore("feet") {
    runs {
        mc.schedule { mc.setScreenAndShow(ClickGUI) }
    }

    literal("edithud").runs {
        mc.schedule { mc.setScreenAndShow(HudManager) }
    }

    literal("reloadwaypoints").runs {
        OdinWaypointReader.reload(announce = true)
    }

    literal("ewdebug").runs {
        (EtherwarpAim.debugLines() + RouteGuide.debugLines()).forEach { modMessage(it) }
    }

    literal("toggle") {
        literal("module").executable {
            param("moduleName") {
                suggests { ModuleManager.modules.keys.map { it.replace(" ", "_") } }
            }

            runs { moduleName: String ->
                val module = ModuleManager.modules[moduleName.replace("_", " ")] ?: throw SyntaxException("Module not found.")
                module.toggle()
                modMessage("§aModule §f${module.name} §ahas been ${if (module.enabled) "enabled" else "disabled"}.")
            }
        }
    }

    literal("cps") {
        literal("reset").runs {
            CpsCounter.reset()
            modMessage("Reset CPS max and average.")
        }
    }

    literal("reset") {
        literal("module").executable {
            param("moduleName") {
                suggests { ModuleManager.modules.keys.map { it.replace(" ", "_") } }
            }

            runs { moduleName: String ->
                val module = ModuleManager.modules[moduleName.replace("_", " ")]
                    ?: throw SyntaxException("Module not found.")

                module.settings.forEach { (_, setting) -> setting.reset() }
                modMessage("§aSettings for module §f${module.name} §ahas been reset to default values.")
            }
        }

        literal("clickgui").runs {
            ClickGUI.resetWindowState()
            modMessage("Reset click gui window state.")
        }
        literal("hud").runs {
            HudManager.resetHUDS()
            modMessage("Reset HUD positions.")
        }
    }
}

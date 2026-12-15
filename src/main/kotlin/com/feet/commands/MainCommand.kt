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
import com.feet.features.impl.render.CpsCounter
import com.feet.features.impl.rift.TimecharmGuide
import com.feet.features.impl.rift.TimecharmScreen
import com.feet.features.impl.skyblock.DyePreview
import com.feet.features.impl.skyblock.PartyCommands

val mainCommand = Commodore("feet") {
    runs {
        mc.schedule { mc.setScreenAndShow(ClickGUI) }
    }

    literal("edithud").runs {
        mc.schedule { mc.setScreenAndShow(HudManager) }
    }

    literal("dye").runs {
        mc.schedule { DyePreview.openScreen() }
    }

    literal("timecharm").runs {
        if (TimecharmGuide.enabled) mc.schedule { mc.setScreenAndShow(TimecharmScreen()) }
        else modMessage("§cEnable the §fTimecharm Guide §cmodule first (/feet).")
    }

    literal("reloadwaypoints").runs {
        OdinWaypointReader.reload(announce = true)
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

    literal("pcmd") {
        runs { modMessage(PartyCommands.describe()) }
        literal("run").runs { PartyCommands.runNewest() }
        literal("clear").runs { PartyCommands.clearPending() }
        literal("blacklist") {
            runs {
                val list = PartyCommands.blacklist
                modMessage(if (list.isEmpty()) "§7Party command blacklist is empty." else "§7Blacklist: §f" + list.sorted().joinToString(", "))
            }
            literal("add").executable {
                param("name")
                runs { name: String ->
                    if (name.length !in 1..16) throw SyntaxException("Name must be 1-16 characters.")
                    modMessage(if (PartyCommands.setBlacklisted(name, true)) "§aBlacklisted §f$name§a: their ! commands are ignored." else "§7$name is already blacklisted.")
                }
            }
            literal("remove").executable {
                param("name") { suggests { PartyCommands.blacklist.toList() } }
                runs { name: String ->
                    modMessage(if (PartyCommands.setBlacklisted(name, false)) "§aRemoved §f$name §afrom the blacklist." else "§7$name is not blacklisted.")
                }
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

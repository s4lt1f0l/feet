# Feet

Client-side Fabric mod for Hypixel SkyBlock (Minecraft 26.3). Features are visual or informational: Feet never moves
or clicks for you. Two optional features send chat on their own, which is a Hypixel ban risk; both are off by default:
the **Party Commands** module and Hit Indicator's **Last Breath Party Chat** setting.

Open the Click GUI with Right Shift or `/feet`; `/feet edithud` opens the HUD editor.

## Features

**Dungeons**
- **Etherwarp Aim**: shows where to look to Etherwarp onto your dungeon waypoints (read from the Odin mod, if installed).
- **Route Guide**: walks you through each room's waypoints as a numbered route.

**Kuudra**
- **P5 Timer**: countdown until the lair teleport; in P5 a tracer to Kuudra, a danger ground timer and the last
  survivor's solo DPS.
- **Hit Indicator**: timers for your Ice Spray freeze and Twilight Arrow Poison hits, Last Breath hit messages.
- **Reminders**: swap-to-Hollow reminder when supplies are done, line to the 2nd supply safespot.
- **Armor Stacks**: Hydra Strike (Terror) and Spirit (Hollow) stack count, ahead of the delayed action bar.

**SkyBlock**
- **Item List**: searchable item list next to inventories, with recipes (R) and usages (U).
- **Magical Power**: cheapest Magical Power to buy or craft next, beside the Accessory Bag.
- **Croesus Profit**: profit of each dungeon / Kuudra reward chest before you open it, with a big-profit alert.
- **Sack Value**: instant-sell value of a sack's contents.
- **Dye Preview**: `/feet dye` tries dyes and helmet skins on your armor. Only you see it.
- **Party Commands**: reacts to `!commands` in party chat, auto requeue. Sends chat automatically.
- **Navigation**: `/feetnav <place>` draws a path to NPCs, areas and more.
- **Send Coords**: key to send the block you look at to party, all or guild chat.
- **Ultra Rare Book Alert**: alert when Superpairs uncovers an ultra-rare book or item.
- **Clock**: time stamp on chat messages.

**Rift**
- **Vampire Slayer**, **Dance Room Helper**, **Mirrorverse Parkour**, **Enigma Souls**, **Crux Talisman**.
- **Timecharm Guide**: next step to all 8 Timecharms, with HUD, marker and checklist (`/feet timecharm`).

**Render**
- **Armor HUD**, **Mob Health Bars**, **CPS Counter**, **Lava Replacement**, **Peach Blossom**.

All commands are listed in `COMMANDS.md`.

## Build

Needs a full JDK 25. `./gradlew build` → `build/libs/Feet-<version>.jar`.

## Credits and licenses

Feet is BSD 3-Clause (see `LICENSE`). Its Click GUI / HUD framework and event system started as a fork of
[Odin](https://github.com/odtheking/Odin) by odtheking (BSD 3-Clause); Odin's features were removed and Feet's own
are built on top. Navigation and Lava Replacement are adapted from SkyHanni (LGPL 2.1) and the Kuudra safespot
coordinates come from IQ (Apache 2.0). Item data is downloaded from NEU-REPO; accessory soulbound and family data comes
from the Hypixel SkyBlock Wiki. See `licenses/NOTICE.txt` for details.

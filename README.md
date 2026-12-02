# Feet

Client-side Fabric mod for Hypixel SkyBlock (Minecraft 26.3). Features are visual or informational: Feet never moves,
clicks or sends packets for you.

Open the Click GUI with Right Shift or `/feet`; `/feet edithud` opens the HUD editor.

## Features

**Dungeons**
- **Etherwarp Aim**: shows where to look to Etherwarp onto your dungeon waypoints (read from the Odin mod, if installed).
- **Route Guide**: walks you through each room's waypoints as a numbered route.

**Kuudra**
- **Kuudra P5 Timer**: countdown until the lair teleport, a tracer to Kuudra during P5, and a TNT fuse timer for the
  TNT below you.
- **Kuudra Hit Indicator**: timers for your Ice Spray freeze and Twilight Arrow Poison hits.
- **Kuudra Reminders**: swap-to-Hollow reminder when supplies are done, line to the 2nd supply safespot.
- **Kuudra Recorder**: research logger for Kuudra runs.

**SkyBlock**
- **Croesus Profit**: profit of each dungeon / Kuudra reward chest before you open it, with a big-profit alert.
- **Navigation**: `/feetnav <place>` draws a path to NPCs, areas and more.
- **Send Coords**: key to send the block you look at to party, all or guild chat.
- **Clock**: time stamp on chat messages.

**Render**
- **Mob Health Bars**, **CPS Counter**, **Lava Replacement**, **Peach Blossom**.

## Build

Needs a full JDK 25. `./gradlew build` → `build/libs/Feet-<version>.jar`.

## Credits and licenses

Feet is BSD 3-Clause (see `LICENSE`). Its Click GUI / HUD framework and event system started as a fork of
[Odin](https://github.com/odtheking/Odin) by odtheking (BSD 3-Clause); Odin's features were removed and Feet's own
are built on top. Navigation and Lava Replacement are adapted from SkyHanni (LGPL 2.1) and the Kuudra safespot
coordinates come from IQ (Apache 2.0). See `licenses/NOTICE.txt` for details.

# Feet

Client-side Fabric mod for Hypixel SkyBlock (Minecraft 26.3). Features are visual or informational: Feet never moves
or clicks for you. Three optional features send chat on their own, which is a Hypixel ban risk; all are off by default:
the **Party Commands** module, Hit Indicator's **Last Breath Party Chat** setting, and Ragnarock's **Announce in Party** setting.

Open the Click GUI with Right Shift or `/feet`; `/feet edithud` opens the HUD editor.

## Features

**Dungeons**
- **Etherwarp Aim**: shows where to look to Etherwarp onto your dungeon waypoints (read from the Odin mod, if installed).
- **Route Guide**: walks you through each room's waypoints as a numbered route.

**Kuudra**
- **P5 Timer**: movable countdown HUD until the lair teleport; in P5 a tracer to Kuudra, a danger ground timer and the last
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
- **Ragnarock**: gained-Strength message in local (and optional party) chat, Cast and Cancel alerts.
- **Clock**: time stamp on chat messages.

**Rift**
- **Vampire Slayer**, **Dance Room Helper**, **Mirrorverse Parkour**, **Enigma Souls**, **Crux Talisman**.
- **Timecharm Guide**: next step to all 8 Timecharms, with HUD, marker and checklist (`/feet timecharm`).

**Render**
- **Armor HUD**, **Mob Health Bars**, **CPS Counter**, **Lava Replacement**, **Peach Blossom**.

## Commands

Module names with spaces take `_` instead (e.g. `Kuudra_P5_Timer`); tab completes them.

### /feet

| Command | What it does |
|---|---|
| `/feet` | Opens the Click GUI (same as Right Shift). |
| `/feet edithud` | Opens the HUD editor. |
| `/feet dye` | Opens Dye Preview: try Hypixel dyes and helmet skins on your own armor. Only you see it. |
| `/feet timecharm` | Opens the Timecharm Guide checklist. Left-click a step for a path, right-click to mark it done. Needs the module on. |
| `/feet toggle module <name>` | Turns a module on or off. |
| `/feet reset module <name>` | Resets all settings of a module to default. |
| `/feet reset clickgui` | Resets the Click GUI window state (open sections, scroll). |
| `/feet reset hud` | Resets all HUD positions. |
| `/feet cps reset` | Resets the CPS Counter's max and average. |
| `/feet reloadwaypoints` | Reloads dungeon waypoints from the Odin mod (Etherwarp Aim, Route Guide). |
| `/feet pcmd` | Party Commands: shows mode and enabled `!` commands. |
| `/feet pcmd run` | Runs the newest waiting `!pt` / `!w` / `!kick` (same as Run Key). |
| `/feet pcmd clear` | Drops all waiting party commands. |
| `/feet pcmd blacklist` | Lists players whose `!` commands are ignored. |
| `/feet pcmd blacklist add <name>` | Ignores that player's `!` commands, except `!dt`. |
| `/feet pcmd blacklist remove <name>` | Un-ignores a player. |

### Party chat `!` commands (Party Commands module)

Typed in party chat by anyone not blacklisted (you included); `!dt` works for blacklisted players too. **Leader** = only acts while you lead the party. **Click** = in Confirm mode waits for [Run] / Run Key; everything else is sent automatically (Hypixel ban risk).

| Command | Action |
|---|---|
| `!coords` `!fps` `!ping` `!tps` `!location` `!holding` `!time` `!help` | Replies in party chat. |
| `!cf` `!dice` `!8ball` | Coin flip / dice / 8-ball reply. `!boop <name>` boops. |
| `!warp` / `!w` | `/p warp` — Leader, Click. |
| `!pt [name]` / `!ptme` | `/p transfer` (sender if no name) — Leader, Click. |
| `!kick <name>` / `!k` | `/p kick` — Leader, Click. |
| `!allinv`, `!promote [name]`, `!demote [name]`, `!ko`, `!inv <name>`, `!reinvite` | Party management — Leader. |
| `!e` `!f1`-`!f7` `!m1`-`!m7` `!t1`-`!t5` | `/joininstance` — Leader. Within Join Cooldown (30 s) of the party entering an instance: replies `Queue cooldown: Xs` instead. |
| `!dt [reason]` | Skips the next auto requeue and shows a downtime reminder when the run ends; clears itself after that one run. |

### /feetnav (alias /fnav)

Needs the Navigation module enabled.

| Command | What it does |
|---|---|
| `/fnav` | Lists every navigation target on this island. |
| `/fnav <search>` | Lists targets matching the search (NPCs, areas, …); click one to navigate. |
| `/fnav <x> <y> <z>` | Navigates to coordinates. Also accepts `10, 127, -938`, `x: 10, y: 127, z: -938`, or a full pasted chat line with coordinates. |
| `/fnav all <type>` | Navigates through every target of a type (e.g. fairy souls). |
| `/fnav clipboard` | Navigates through coordinates copied to the clipboard, shortest order (same as `optimized`). |
| `/fnav clipboard ordered` | Same, in the order they were copied. |
| `/fnav skip` | Skips the current target of a multi-target route. |
| `/fnav undo` | Goes back to the previous target of a multi-target route. |
| `/fnav stop` | Stops navigating. |

`/fnav action <token>` is used internally by clickable chat buttons; you don't type it.

## Build

Needs a full JDK 25. `./gradlew build` → `build/libs/Feet-<version>.jar`.

## Credits and licenses

Feet is BSD 3-Clause (see `LICENSE`). Its Click GUI / HUD framework and event system started as a fork of
[Odin](https://github.com/odtheking/Odin) by odtheking (BSD 3-Clause); Odin's features were removed and Feet's own
are built on top. Navigation and Lava Replacement are adapted from SkyHanni (LGPL 2.1) and the Kuudra safespot
coordinates come from IQ (Apache 2.0). Item data is downloaded from NEU-REPO; accessory soulbound and family data comes
from the Hypixel SkyBlock Wiki. See `licenses/NOTICE.txt` for details.

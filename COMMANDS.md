### THIS FILE LISTS INGAME COMMAND THAT THE MOD ADDS

Feet 0.28.9. Module names with spaces take `_` instead (e.g. `Kuudra_P5_Timer`); tab completes them.

## /feet

| Command | What it does |
|---|---|
| `/feet` | Opens the Click GUI (same as Right Shift). |
| `/feet edithud` | Opens the HUD editor. |
| `/feet dye` | Opens Dye Preview: try Hypixel dyes and helmet skins on your own armor. Only you see it. |
| `/feet toggle module <name>` | Turns a module on or off. |
| `/feet reset module <name>` | Resets all settings of a module to default. |
| `/feet reset clickgui` | Resets the Click GUI window state (open sections, scroll). |
| `/feet reset hud` | Resets all HUD positions. |
| `/feet cps reset` | Resets the CPS Counter's max and average. |
| `/feet reloadwaypoints` | Reloads dungeon waypoints from the Odin mod (Etherwarp Aim, Route Guide). |

## /feetnav (alias /fnav)

Needs the Navigation module enabled.

| Command | What it does |
|---|---|
| `/fnav` | Lists every navigation target on this island. |
| `/fnav <search>` | Lists targets matching the search (NPCs, areas, …); click one to navigate. |
| `/fnav <x> <y> <z>` | Navigates to coordinates. Also accepts `10, 127, -938` and `x: 10, y: 127, z: -938`. |
| `/fnav all <type>` | Navigates through every target of a type (e.g. fairy souls). |
| `/fnav clipboard` | Navigates through coordinates copied to the clipboard, shortest order (same as `optimized`). |
| `/fnav clipboard ordered` | Same, in the order they were copied. |
| `/fnav skip` | Skips the current target of a multi-target route. |
| `/fnav undo` | Goes back to the previous target of a multi-target route. |
| `/fnav stop` | Stops navigating. |

`/fnav action <token>` is used internally by clickable chat buttons; you don't type it.

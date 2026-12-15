### THIS FILE LISTS INGAME COMMAND THAT THE MOD ADDS

Feet 0.36.1. Module names with spaces take `_` instead (e.g. `Kuudra_P5_Timer`); tab completes them.

## /feet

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

## Party chat `!` commands (Party Commands module)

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

## /feetnav (alias /fnav)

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

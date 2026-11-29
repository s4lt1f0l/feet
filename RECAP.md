# Feet Mod recap

## Before 2026-11-29 (summary)

- **Route Guide** (v0.6–0.7): file-order waypoints from nearest red, revisit/sub-route/end waypoints, yellow = TELEPORT step, Skip Ahead, grouped undo, HUD name + distance. Open: purple waypoint pairing rule not done.
- **Bonzo Launch** (v0.8–0.10.6): logger + predictor (calibrated, ~84% launch agreement). Fully removed 2026-11-29.
- **Mob Health Bars** (v0.11–0.13): HP bar/numbers from SkyBlock nametags; Twilight (`ᛤ`) / Shuriken (aqua `✯`) glyph colors.
- **Java crashes**: C2 JIT in Microsoft OpenJDK 25.0.1 → use Temurin 25.0.5.8.
- **Kuudra research** (logs, 2026-11-26/27): Hypixel sends no Kuudra debuff info → Ice Spray hit only by cone geometry, Twilight hit by arrow vanishing at Kuudra. Ice Spray dummy test: 30° half-angle from feet, ~7.5 blocks (7.28 hit / 7.62 miss), freeze 5s, ~5s cooldown. Twilight 20s, counts only with Twilight Arrow Poison in inventory. Kuudra Logger + Ice Spray Logger built for this (both removed 2026-11-29).
- **Kuudra Hit Indicator** (v0.15): HUD timers Freeze / Twilight with ✔/✘ flash; logs `kuudra-hits-log.jsonl`.
- **Kuudra P5 Timer** (v0.14 → 0.18.1): zero = lair teleport. Anchor = boss bar 25%; target from drop teleport +100 ticks → Kuudra rise +96 → bar +100 (est.). End On Detect, "Server-Side Zero" option.
- **Chest profit** (v0.17–0.18): SkyHanni tracker framework (LGPL, `utils/tracker/`, licenses in `licenses/`), Dungeon + Kuudra chest profit trackers → merged into Croesus Profit 2026-11-29.
- **SkyHanni 26.3 port check**: full port unrealistic; copy features selectively (LGPL OK by user).
- **GUI rework v0.19.0** (decided 2026-11-28): single centered window (sidebar / module list / settings pane), tokens (`clickgui/theme/Tokens.kt`), widget kit (`clickgui/ui/kit/`), Kuudra category, location badges, toasts for keybind toggles ("Toggle Notifications"), collapsible SectionSetting, popovers (color picker, long selectors), search over modules + settings, keyboard nav. Phases 1–4 done 2026-11-28; 5–6 below.

## 2026-11-29 (full)

### **27. GUI rework phase 5: HUD editor rework (2026-11-29)**
- Asked user: snap = **screen + other HUDs** (Shift = free move); scale = **corner handle + keep scroll/±**; toolbar = **Done + Snap toggle only** (no undo, no reset buttons, no selected-info panel); hidden HUDs = **toggled-off toggleable HUDs shown as ghosts** (disabled modules' HUDs stay hidden).
- `HudLayer.kt` rewritten: `selected` (click HUD to select, click empty space or Esc deselects), `active`/`scaling` interaction state. Drag snaps left/center/right + top/center/bottom to screen edges/center and other shown HUDs within 4px; accent guide lines (`guideX/guideY`) drawn while dragging. Shift while dragging = no snap. Selected HUD: accent outline + 6px corner scale handle (top-left fixed, 0.05 steps, capped so HUD stays on screen). Scroll scaling kept (`setScale`). Right-click toggleable HUD = show/hide; ghost = dark scrim + muted outline. Toolbar (top center, OVERLAY + shadow): Done (primary → back to Click GUI, saves config), Snap switch, "Shift: free move" hint.
- `HudManager.kt`: tooltip restyled (OVERLAY box, name, wrapped desc, hint "Right-click to hide"/"Hidden · right-click to show"; flips left if no room); "125%" scale label while handle-scaling or 0.9s after scroll/± change; keys now via `unhandledKey` and act on selected (else hovered) HUD; **Esc = deselect, then back to Click GUI** (was close to game).
- `ClickGUIModule`: new `HUD Snap` BooleanSetting (default on, also toggled by toolbar). `HUDSetting.toggleable` now public.
- Build OK, installed Feet-0.18.1.jar to Prism mods (old one replaced). **Untested in game.** Next: phase 6 (remove old Panel/ModuleView/GuiTheme, `Panel Data` → `Window State`, bump 0.19.0).

### **28. GUI rework phase 6: cleanup + Window State + v0.19.0 (2026-11-29)**
- Deleted old Odin GUI: `clickgui/ui/Panel.kt`, `ModuleView.kt`, `Components.kt`, `clickgui/GuiTheme.kt`, unused texture `movementicon.png`. `Icon()` moved into `ui/kit/Kit.kt` (only survivor of Components.kt). `ui/Animation.kt` kept (used by kit/window).
- `Category` lost panel x/y (`custom(name)` only).
- `ClickGUIModule`: "Panel Data" MapSetting + `resetPositions()` **replaced** by "Window State" `MapSetting<String,String>` (keys `category`, `module`). Old "Panel Data" key in config ignored.
- `ClickGUI`: selection saved to Window State on every category/module select; on first open (nothing in memory) restores saved module (lookup lowercase name; must be Click GUI or in a visible category) or saved category, else first category. New `resetWindowState()`.
- `/feet clickgui` command now resets window state ("Reset click gui window state.").
- Version bumped **0.18.1 → 0.19.0** (gradle.properties). Build OK; removed 0.18.1 jars from build/libs and Prism mods, installed **Feet-0.19.0.jar**. **GUI rework v0.19.0 complete; whole rework untested in game.**

### **29. Fullscreen Click GUI + text overlap fixes (2026-11-29)**
- Asked user: fullscreen = **window fills screen** (12px margin, keeps rounded/shadow); extra width = **settings pane grows most**; **setting, default on**.
- `ClickGUIModule`: new `Fullscreen` BooleanSetting (default true; off = old fixed 460x280).
- `Window.kt`: constants → `WindowLayout(width, height, listWidth)` from `windowLayout()` (reads `ClickGUI.screenSize` state + Fullscreen). Sidebar fixed 108; list = 176 + extra/4, max 240; pane = rest; setting rows = pane − 24, **max 320**, now left-aligned at 12px (was centered). Header/search/HUD button, sidebar "Settings" item, list, pane all follow layout. `ClickGUI.screenSize` set in `init()` (runs on open + window resize).
- **Overlap check + fixes** (new shared `truncate()` with "…", `boldTruncate()` for §l titles):
  - Setting row label (`KitRow`) ran under right-side controls when long (e.g. color row `#RRGGBBAA` + swatch, number value field, chips) → label truncated to space left of controls.
  - Module row name could run under the switch → truncated (badge still only drawn if it fits).
  - Settings pane title could run under the enable switch → truncated.
  - Module list header title + count, sidebar labels → truncated to fit.
  - Checked OK, no change: toasts (width from text), section headers, selector segmented (already checks label space), hints/popovers (clamped), HUD editor tooltip, description lines.
- Build OK. Prism mods: delete failed (game running) but cp overwrote Feet-0.19.0.jar, verified identical. Restart game to load. **Untested in game.**

### **30. v0.20.0: Bonzo Launch removed, Croesus Profit = Dungeon + Kuudra chest profit (2026-11-29)**
- Asked user: **one HUD with Dungeon/Kuudra switch**, category **Skyblock**, Bonzo wipe = **code + log files**, **one log file** `croesus-chest-log.jsonl`.
- **Bonzo Launch wiped**: deleted `features/impl/skyblock/BonzoLaunch.kt`, `utils/BonzoSim.kt`, unregistered; deleted Prism `config/feet/bonzo-log.json` + 3 `bonzo-log-*-backup.json`. Old settings key in feet-config.json ignored. (Sections 2+ of recap about Bonzo now history only.)
- **New `features/impl/skyblock/CroesusProfit.kt`** ("Croesus Profit", Skyblock category, area badges Dungeon/Hub/Kuudra/Crimson) replaces `DungeonChestProfit` + `KuudraChestProfit` (both deleted). Two trackers inside (dungeon per Floor, Kuudra per tier; same stats/cost logic as before; tracker files `dungeon_chest_profit`/`kuudra_chest_profit` kept — no saved data existed anyway). One HUD "Croesus Profit": mode follows area (Dungeon/Dungeon Hub → Dungeon, Kuudra/Crimson Isle → Kuudra), else last mode; title line "Croesus Profit · Dungeon/Kuudra" clickable (inventory open) to switch. Settings: Items Shown, **Only In Areas** (all 4 areas), Claim Message, Record, Refresh Prices, Reset Total (resets tracker currently shown, double click). Detection unchanged (dungeon chest titles + CHEST click; "Paid Chest" + open button; rerolls; fail-chat cancel; 20-tick commit). Log entries tagged `source` dungeon/kuudra.
- Version **0.19.0 → 0.20.0**. Build OK, removed 0.19.0 from build/libs + Prism mods, installed Feet-0.20.0.jar. **Untested in game.**

### **31. Croesus Profit → per-chest profit preview (2026-11-29)**
- User: profit of **each chest**, not total gained. Asked: goal = **per-chest preview** (no claim tracking), where = **Croesus run menu + inside chest GUI + end-of-run chests**, format = **side list + slot highlight**, Kuudra = **Free + Paid chest**.
- `CroesusProfit.kt` rewritten (tracker, HUD, claim detection, kismet counting removed):
  - **Croesus run menu** (title `(Master )?Catacombs - Entrance|Floor N`): each chest item (name Wood..Bedrock) → lore section after "Contents" until blank/"Cost" parsed per line; cost = `X Coins` + "Dungeon Chest Key"; opened = lore "already opened"/"No more chests". List sorted by profit (opened last, gray), best unopened = ★ + slot fill.
  - **Chest GUI** (dungeon `Wood..Bedrock( Chest)?` end-of-run or via Croesus; Kuudra `Free Chest`/`Paid Chest`): items via `ChestRewards.readRewards`, cost from open button lore (coins, Dungeon Chest Key, Kuudra key tier by name). List: items by value, Cost, Key, Profit. Open button slot filled green (profit) / red (loss).
  - Unpriced items count 0 and mark "§c?" + note. Snapshot rebuilt every 10 frames (contents arrive late). List drawn right of GUI (left if no room), dark bg.
  - Settings now: Show List, Highlight Best, Profit Color, Loss Color, Count Key Cost, Record (logs each GUI once with raw lore to `croesus-chest-log.jsonl`), Refresh Prices. Old Croesus Profit setting keys ignored.
- `ChestRewards.parseLine(text)`: essence `X Essence xN`, `Enchanted Book (Name IV)` → `ENCHANTMENT_NAME_4` or `ENCHANTMENT_ULTIMATE_NAME_4` (whichever has a price), shards, `Name xN` amount suffix, replacements map, uppercase-underscore id guess.
- `utils/tracker/` framework now only used for `shortFormat` (rest unused, LGPL files kept).
- Build OK (version stays 0.20.0), installed Feet-0.20.0.jar. **Untested in game** — Croesus lore format ("Contents"/"Cost"/"already opened") and slot highlight position (RenderSlot assumes slot-relative pose) are guesses; check `croesus-chest-log.jsonl` after visiting Croesus.

### **32. Croesus Profit: Big Profit Alert (2026-11-29)**
- Asked user: trigger = Croesus main menu scan → I explained main menu hover text likely has no contents; user chose **log main menu first, decide later**. Keep list + highlight, alert is extra. Styles **Flashy Ad + Big Profit** (selector). Threshold **setting 20M**, **once per chest per GUI open**.
- New `utils/render/ScreenAlert.kt`: one huge center-screen alert, 3s, pop-in (0→1.25→1), 0.3s fade. **Flashy Ad**: rainbow per-letter bold title, pulse + shake + wobble + letter hop, flashing hue band with white stripes, 10 orbiting ✦/★ sparkles, gold subtitle. **Big Profit**: "BIG PROFIT!!!" gold/red flashing, bouncing, zoom pulse, tilt, black outline, flashing screen edges, white subtitle + green chest/profit line. Sound = 3 rising level-up dings (toggle). Drawn by `ModuleManager.render` (HUD) when no container screen, by CroesusProfit `DrawTooltip` above container GUIs.
- `CroesusProfit`: sections Preview / Big Profit Alert / Data. New settings: Big Profit Alert (on), Alert Threshold 20M (1..500), Alert Style, Alert Sound, Test Alert button. `checkAlert` on each snapshot rebuild: unopened chests with profit ≥ threshold not yet alerted in this GUI → alert the biggest ("BEDROCK +32.5M!!!", subtitle "M7 · Bedrock Chest"). Chest GUI alert skipped if same chest alerted ≤30s ago (Croesus run → click into chest). Needs prices loaded.
- Croesus main menu (title "Croesus"): logs every non-pane item name + lore once to `croesus-chest-log.jsonl` (`type: croesus_menu`) → **user: open Croesus once, then I check if contents are visible there**.
- Build OK (0.20.0), installed. **Untested in game.**

### **33. Alert as movable HUD + loggers wiped (2026-11-29)**
- User: alert was not in HUD editor. `ScreenAlert` now draws in a 300x100 local box (band/sparkles/frame inside box, not screen-wide); new `renderPreview` loops the animation for the editor. `CroesusProfit` HUD **"Big Profit Alert"** (move/scale in HUD editor, preview uses current Alert Style); default unplaced (x=y=-10000) → centered on first draw, then saved. Over container GUIs drawn via `drawAtHud` in DrawTooltip; HUD lambda draws it elsewhere. ModuleManager ScreenAlert hook removed.
- User: **wipe Ice Spray Logger + Kuudra Logger** → deleted `features/impl/skyblock/IceSprayLogger.kt`, `features/impl/nether/KuudraLogger.kt`, unregistered. Log files `ice-spray-log.jsonl` (129MB) + `kuudra-log.jsonl` (85MB) **deleted on user request**.
- Build OK (0.20.0). Game running: mods jar delete failed but cp overwrite verified identical. Restart game. **Untested in game.**
- Log check (`croesus-chest-log.jsonl`): only old-tracker entries + 1 new `chest` entry (Kuudra Paid Chest, already opened). Open button lore = `Contents` list + `Already opened!` (no cost lines once opened) → matches Croesus lore guess. Fix: chest GUI preview now sets `opened` from button lore "already opened" (no alert / no highlight for opened chests). Open question: "Reroll Shard" (id WHEEL_OF_FATE) counted as loot. No `croesus_menu` entry yet. Rebuilt + installed.

### **34. Hardcoded sneak eye height, Kuudra hit durations + detection (2026-11-29)**
- `EtherwarpAim`: "Sneak Eye Height" setting removed → always `EtherwarpSim.SNEAK_EYE_HEIGHT` (1.27). Advanced dropdown (now empty) removed.
- `KuudraHitIndicator`: Timers + Detection sections removed. Hardcoded: freeze **5s**, Twilight **20s** (user-confirmed), Ice Spray cone **30° half-angle from feet, 7.5 blocks** (section 14 findings), arrow hit margin **3.0 blocks** (kuudra-hits-log: 342 arrow_end, 297 at ≤2.61 from Kuudra box, gap, 45 at ≥4.46), ping compensation always on (ping/2). Spray rays now start at feet (were eyes, 8 blocks). Settings left: Only In Kuudra, Record. Log spray_cast now has `feet` instead of range/angle.
- Note: the later Ice Spray logger data (bigger mob, 7.3-7.6 block casts) was in ice-spray-log.jsonl, deleted in section 33 before analysis → Kuudra-size cone behaviour unverified.
- Build OK (0.20.0), installed. **Untested in game.**

### **35. Q: does Kuudra Hit Indicator show a screen title? (2026-11-29)** — no code change.
- Answer: no. Only the movable "Kuudra Hits" HUD (Freeze/Twilight countdowns + short ✔/✘/(failed)/(no poison) flash). No title, no sound. Offered to add one.

### **36. Kuudra Hit Indicator title alerts (2026-11-29)**
- User: add all offered alerts (hit titles, ending warnings, movable alert, sound).
- `ScreenAlert` object → **class** (each module own instance; Croesus uses `private val alert = ScreenAlert()`). New `showCallout(title, subtitle, color, 1500ms)`: one-color bold title, black outline, pop-in, white flash first 600ms, shake first 400ms, subtitle; `renderCalloutPreview` for editor.
- `KuudraHitIndicator`: new HUD **"Kuudra Hit Alerts"** (movable, default scale 0.6, centered x, 22% screen height). Titles: **FROZEN!** (aqua, "Ice Spray · 5s", orb pickup pitch 1.4) on spray hit; **SPRAY FAILED** (red, fail chat as subtitle, bass) when a hit cast is undone by fail chat; **POISONED!** (purple, "Twilight · 20s", orb pitch 0.8) on poisoned arrow hit; **FREEZE ENDING** at ≤1s left, **POISON ENDING** at ≤3s left (orange, pling) once per timer. Settings: Hit Alert, Ending Warning, Alert Sound (all on).
- Build OK (0.20.0), installed. **Untested in game.**

### **37. Q: how is an Ice Spray hit on Kuudra detected? (2026-11-29)** — no code change, explained current logic (click → cooldown/fail filters → 9x9 ray cone from feet, 30°, 7.5 blocks vs Kuudra bbox; no server confirmation).

### **38. Q: sure about 7.5 spray range? (2026-11-29)** — no code change.
- Answer: no. Evidence = 20 stationary casts on one small dummy: cutoff somewhere 7.28..7.62 horizontal feet→mob-feet; 7.5 = midpoint guess. Code applies 7.5 as ray length to hitbox **surface** (3D) — different metric, fine for small mob, wrong-ish for huge Kuudra if server uses entity position. No Kuudra ground truth (bigger-mob data deleted). Offered: log packed_ice armor stands near Kuudra (the hit marker seen on dummy) as real confirmation, or test runs.

### **39. Send Coords module (2026-11-29)**
- Asked user: send **looked-at block** (raycast, nothing sent if no block), format **`x: 12, y: 70, z: -340`** (waypoint-mod parsable), **one keybind + Chat selector**, **everywhere, Skyblock category**.
- New `features/impl/skyblock/SendCoords.kt` ("Send Coords", registered): settings Chat (Party/All/Guild → /pc /ac /gc), Max Distance 100 (5..300), Send Key (unbound by default; works only while module enabled, no screen open). `player.pick(maxDistance, 1f, false)` → BlockHitResult → `sendCommand("pc x: X, y: Y, z: Z")`. No block → chat note "No block within N blocks." 1s cooldown. Module main keybind still toggles module.
- Build OK (0.20.0), installed. **Untested in game.**

### **40. v0.21.0: SkyHanni navigation (/feetnav) + Lava Replacement (2026-11-29)**
- Re-cloned SkyHanni (commit 50a057d, 2026-11-29) + sparse SkyHanni-REPO `constants/island_graphs` (21 islands, ~5MB, **MIT**). Asked user: data = **download + cache**, command **/feetnav alias /fnav**, scope **everything** (core + navall + clipboard + area features), lava = **copy SkyHanni options**.
- **Lava Replacement** (`features/impl/render/LavaReplacement.kt`, @AlwaysActive): Replace Everywhere (on) or per-island Kuudra / Dungeons / Crimson Isle. New mixin `FluidStateModelSetMixin` (bake → `LavaModels.onModelsBaked`, get → opaque water model for lava). Model hooks in plain `LavaModels` object (so resource load at startup does not init the module). Toggle → `mc.levelExtractor.allChanged()`.
- **Navigation** (`utils/navigation/`): `Graph.kt` (GraphNode/Graph/JSON reader/DijkstraTree/GraphNodeTag with § colors, single vs multi navigation tag sets), `GraphUtils.kt` (dijkstra, shortestPath, TSP route greedy+2-opt), `PathRenderer.kt` (Catmull-Rom path, bezier lead-in from eye/feet, water peek, see-through target box), `IslandGraphs.kt` (Island→graph file map incl. Glacite Tunnels via sidebar ⏣ area, download from raw.githubusercontent SkyHanni-REPO main → `config/feet/graphs/<NAME>.json`, 24h cache, validated tmp file; navigation state, rerouting, reach/stop, progress feedback None/Chat/GUI), `NavigateAll.kt` (/fnav all <type>, skip/undo/stop, clipboard ordered/optimized with Manual left-click advance, unreachable warning, waypoint numbers), `IslandAreas.kt` (area nodes by path distance, current area, in-world names, "Entered X!" title), `NavigationSearch.kt` (paged clickable chat list, instant nav on exact/single match), `ChatActions.kt` (clickable lines via hidden `/feetnav action <token>`, replaceable chat lines by insertion tag; access widener: ChatComponent.allMessages + refreshTrimmedMessages).
- Module **Navigation** (`features/impl/skyblock/Navigation.kt`): Path Finding (Feedback Mode, Chat Update Interval, Start From Eye, Allow Instant Navigation), Areas (Show In World, Title On Enter, Small Areas, Areas List, Show List Always, Current Area, Area Path Color), Data (Redownload Graphs). HUDs "Navigation Progress" + "Island Areas" (clickable in own inventory). Acquires DungeonTracking. Commands require module enabled.
- Command `NavigationCommand.kt`: `/fnav`, `/fnav <search>`, `/fnav x y z`, `stop`, `skip`, `undo`, `all <type>`, `clipboard [optimized|ordered]`, `action <token>`.
- Added `Island.Galatea`. NOTICE (licenses + resources) lists new LGPL files + REPO MIT attribution. Not ported: /shreportlocation, area list search box, IslandGraphSettings ignored islands, MAIN_LOBBY graph, graph editor.
- Version 0.20.0 → **0.21.0**. Build OK, old jars removed, installed. **Untested in game.**

### **41. Recap cleaned (2026-11-29)**
- Sections before 2026-11-29 condensed into the summary at top; 2026-11-29 sections kept in full.

### **42. Q: is /fnav for NPCs live? (2026-11-29)** — no code change.
- Answer: not live tracking. NPC targets = fixed node positions from SkyHanni-REPO graph (downloaded/cached, refreshed every 24h). No entity scan. Works now if Navigation module enabled (untested in game).

### **43. Fix: /fnav "No navigation data" (2026-11-29)**
- User: Navigation enabled, `/fnav odger` → "No navigation data for this island". Cause: download OK (`CRIMSON_ISLE.json.tmp` 906KB) but validation `Graph.read(tmp.reader())` never closed the file → Windows `renameTo` failed silently → no `.json` in cache → graph null.
- Fix (`IslandGraphs`): parse downloaded body from memory (StringReader) and use it directly; cache via `Files.move(REPLACE_EXISTING)` (failure only logged); fall back to cached file if download fails; new `loading` / `loadError`. `/fnav` no-data message now says loading / island not detected / load error + reason. Deleted stale .tmp. Data check: all 21 graphs match parser schema; Crimson Isle has `Odger` (npc) + `Odger's Hut` (small_area).
- Brigadier log warns about literal vs greedy-search ambiguity (harmless, literals win).
- Build OK (0.21.0), installed. **Retest in game.**

### **44. Q: what decides the mod font? (2026-11-29)** — no code change.
- Answer: Feet has no custom font (no .ttf/.otf, no font Identifier); all text uses `mc.font` = Minecraft default font. Changed by resource packs (minecraft/font/default.json), Force Unicode Font option, language. Size = GUI scale / Click GUI Size / HUD scale. Offered: bundle custom font.

### **45. Inter font for menus + middle column header overlap fix (2026-11-29)**
- Asked user: font **Inter**, scope **Click GUI + HUD editor only** (HUDs/alerts/world text keep Minecraft font), **setting, default Inter**.
- Inter 4.1 Medium (official rsms/inter release, OFL 1.1) → `assets/feet/font/inter.ttf` + `inter.json` (ttf provider size 9, oversample 4, shift [0,0.5], fallback reference minecraft:default for missing glyphs like ✔). License `licenses/Inter-OFL-1.1.txt` (+ resources copy), NOTICE updated.
- New `utils/ui/GuiFont.kt`: `FontChoice` (Inter/Minecraft), `GuiFont.width/split/component` + `guiText()` draw helpers; all menu text in HudLayer, HudManager, ColorSetting, SelectorSetting, Kit, SettingKit, Window now measured + drawn through it (fixes measure/draw mismatch). `truncate()` now font-aware loop. New `GuiText` composable (kit) replaces `Text` in menus. `ClickGUIModule` "Font" setting (default Inter; reopen GUI after change). Text fields (EditBox: search, typed values) stay Minecraft font (EditBox cursor math is plain-font).
- User: middle column "Render 3" overlapping. Cause: count drawn right after bold title using measured width → any measure/draw mismatch (resource pack font, Unicode, fractional GUI scale, upcoming TTF) overlaps. Fix: count pinned to right edge of list header, title truncated to space before it. Plus GuiFont makes measure + draw use same font.
- Build OK (0.21.0), installed. **Untested in game** — Inter vertical alignment (size/shift) may need tuning.

### **46. Q: which branch would a commit go to? (2026-11-29)** — no code change.
- Answer: `feet-base` (HEAD 253c90a "Feet 0.4.0"), no upstream set; remote origin = github s4lt1f0l/fet. 60 changed/untracked paths incl. `replay_pid1712.log` (JVM crash log, should not be committed).

# Feet Mod recap

Current version **0.26.10** (installed; branch `feet-base`; last commit `2cbd39a` "Feet 0.26.3", local only, no upstream; remote origin = github s4lt1f0l/fet). Almost everything since 0.18 is **untested in game**.

Commits: `253c90a` 0.4.0 (2026-11-19) · `501842a` 0.21.0 (2026-11-29) · `3e67ae1` 0.22.0 (2026-11-29) · `026ffbb` 0.25.1 (2026-11-30, all untested) · `2cbd39a` 0.26.3 (2026-12-02, all untested).

Each feature below lists changes oldest → newest.

## Base / project

- **2026-11-30 CLAUDE.md**: cut corrupted UTF-16 tail (PowerShell `Invoke-WebRequest` output); added Coding Guidelines (Karpathy, + note: no test suite → verify = compile + in game) and **Hypixel Rules** section (official link only; through-wall/hidden-info features = gray area → ask user first).
- **2026-11-30 plans**: `docs/plans/` Tentacle Zones + P5 Peek Tracer — **deleted** in `2cbd39a` (user choice); findings live in Kuudra section. Tentacle Zones not built.
- `TODO.txt` (user's list, **never commit**, user 2026-11-30): items 1–2 done in Kuudra Reminders; 3 "change text for croesus profit", 4 "mute specific player" open.
- **2026-11-19 (v0.4.0)**: Odin stripped to a base (ClickGUI/HUD framework kept, BSD 3-Clause LICENSE kept).
- **Java crashes**: C2 JIT bug in Microsoft OpenJDK 25.0.1 → use Temurin 25.0.5.8.
- **SkyHanni**: full port to 26.3 unrealistic; copy features selectively (LGPL OK by user, licenses in `licenses/` + NOTICE).
- `.gitignore` excludes `replay_pid*.log`, `hs_err_pid*.log`.
- **2026-12-01 crashes**: `hs_err_pid*`/`replay_pid*` = JVM crash dumps; nearly all "insufficient memory" from Windows commit limit (no pagefile; game -Xmx6016m + Gradle + IDE). Advised fixed 8 GB pagefile. Explains builds needing `--no-daemon` while game runs.
- While the game is running the mods jar is locked ("Device or resource busy") → install after closing the game.

## Click GUI / HUD editor

- **v0.19.0 rework**: single centered window (sidebar / module list / settings pane), tokens (`clickgui/theme/Tokens.kt`), widget kit (`clickgui/ui/kit/`), Kuudra category, location badges, toggle toasts, collapsible sections, popovers, search, keyboard nav. Old Odin Panel/ModuleView/GuiTheme deleted.
- "Window State" map (category/module) replaces "Panel Data"; `/feet clickgui` resets it.
- **Fullscreen** setting (default on): window fills the screen with a 12px margin, settings pane gets most of the extra width. Rows max 320 wide. Labels/titles truncated with "…" (`truncate`/`boldTruncate`) so text no longer runs under controls.
- **HUD editor**: snaps to screen + other HUDs (Shift = free move, "HUD Snap" setting), corner scale handle + scroll/±, Done + Snap toolbar. Toggled-off HUDs show as ghosts (right-click = show/hide). Esc = deselect, then back to Click GUI. Only HUDs of enabled modules shown.
- **2026-11-29 (v0.21.0)**: GUI rework committed.
- **2026-11-29 (v0.22.0) Font**: Click GUI + HUD editor use **Inter 4.1 Medium** (OFL) via `utils/ui/GuiFont.kt`. "Font" setting (Inter/Minecraft). Files `inter_1..6.json` (oversample 1–6) picked by real pixel scale → fixes hollow letters. Text fields stay Minecraft font. Middle column header count pinned right (overlap fix).
- **2026-12-02 (v0.26.1) Font → Noto Sans Bold** (replaces Inter; menus only, HUDs stay Minecraft font). `noto_sans_bold.ttf` (notofonts hinted) + `noto_sans_bold_1..6.json`; `FontChoice.NOTO_SANS`; license `licenses/NotoSans-OFL-1.1.txt` + NOTICE. Old saved "INTER" falls back to default.

## Etherwarp Aim

- **2026-11-19 (v0.4.0)**: added.
- Sneak eye height fixed at 1.27.

## Route Guide

- **2026-11-19 (v0.4.0)**: added.
- **v0.6–0.7**: waypoints in file order, starting from nearest red one. Revisit, sub-route and end waypoints; yellow = TELEPORT step; Skip Ahead; grouped undo; HUD shows name + distance.
- Open: purple waypoint pairing rule not done.

## Bonzo Launch (removed)

- **v0.8–0.10.6**: logger + predictor (~84% agreement).
- **2026-11-29**: removed (code + log files).

## Mob Health Bars
(still doesnt work on shuriken)
- **v0.11–0.13**: HP bar/numbers from SkyBlock nametags; Twilight (`ᛤ`) / Shuriken (aqua `✯`) glyph colors.

## Kuudra

- **2026-11-26/27 research**: Hypixel sends no debuff info. Ice Spray hit = cone geometry only; Twilight hit = arrow vanishing at Kuudra. Dummy test: 30° half-angle from feet, ~7.5 blocks (7.28 hit / 7.62 miss; 7.5 is a midpoint guess, unverified on huge Kuudra), freeze 5s, ~5s cooldown. Twilight lasts 20s, counts only with Twilight Arrow Poison in inventory.
- **2026-11-29 (v0.21.0) Kuudra Hit Indicator**: "Kuudra Hits" HUD (Freeze 5s / Twilight 20s countdowns, ✔/✘) + "Kuudra Hit Alerts" HUD: callouts FROZEN!, SPRAY FAILED, POISONED!, FREEZE ENDING (≤1s), POISON ENDING (≤3s), with sounds. Hardcoded: spray cone 30° from feet, 7.5 blocks; arrow hit margin 3.0; ping compensation on. Settings: Only In Kuudra, Record, Hit Alert, Ending Warning, Alert Sound.
- **2026-11-29 (v0.21.0) Kuudra P5 Timer**: zero = lair teleport, anchor = boss bar 25%. Timing hardcoded from 77 logged runs: DROP 100, RISE 97, BAR 110 ticks; server-side zero off. Settings: End On Detect, Show Title, Record, Chat Summary.
- **2026-11-29**: Kuudra Logger + Ice Spray Logger deleted (with their logs).
- **2026-11-30 (v0.23.0) Kuudra Recorder** (`features/impl/nether/KuudraRecorder.kt`): research logger for planned Tentacle Zones + P5 Peek Tracer (`docs/plans/`). Records the whole Kuudra instance to `config/feet/kuudra-research-log.jsonl`: chat, action bar (deduped), title/subtitle, sidebar (on change, every 5s), entity spawn (≤64 blocks) / remove, first-sight entity details (type, name, size, maxHp, invisible, bbox, head/hand item, vehicle), scan of entities ≤32 blocks every 5 ticks, big magma cubes (size ≥20: pos, hp, invisible) every 2 ticks, own knockback packets, pos jumps >2, hurt, vehicle/passenger changes. **Mark Grab** keybind (unbound by default) writes a `mark` + scan. Untested in game.
- **2026-11-30 (v0.24.0) Kuudra Reminders** (`features/impl/nether/KuudraReminders.kt`, from TODO.txt): on Elle chat "Great work collecting my supplies" (build phase start, all tiers) shows callout "SWAP TO HOLLOW!" (orange, 3s, pling sound) in movable HUD "Kuudra Reminder Alerts", once per run, skipped if all 4 armor slots have ids containing `HOLLOW_`. Settings: Hollow Armor, Alert Sound. Visual only. Untested in game; Elle line + Hollow ids assumed (Recorder logs will confirm).
- **2026-11-30 (v0.25.0) Kuudra Reminders: 2nd Supply Line** (TODO.txt item 2): party message from IQ's Second Supply Alert (`Party > …: [IQ] Shop|X Cannon|Square x: …`, only in Kuudra) → through-wall tracer + wireframe box + name label to IQ's safespot waypoint: Shop → Shop Safe (-87.5, 78, -127.5), X Cannon (-129.5, 78, -114.5), Square (-139.5, 78, -90.5). Cleared when within Hide Distance (horizontal), on Elle build-start line, world change, or after Max Duration. Settings: 2nd Supply Line, Line Color (default pink), **Hide Distance** slider (1–10 blocks, step 0.5, default 3), **Max Duration** slider (5–120s, step 5, default 60) — sliders added v0.25.1.
- **2026-11-30 (v0.25.2) 2nd Supply Line rework**: user saw no line on 0.25.1. Recorder log: user (swfet) is always on Equals pre; no IQ 2nd-supply message was posted in those runs (IQ only sends it for Triangle/X/Slash pre players), and an earlier run had 3 IQ msgs at once (one per player) → old code took the last. Now: supply window = Elle "Head over to the main platform" → "Great work collecting"; pre spot = first IQ PreSpot area you stand in (locked); missing pile from party "No/Missing <pile>" (IQ NoPreMessageParser aliases); destination = IQ Crate Priority default table (e.g. Equals + No Equals/Square/X Cannon → Shop, else → Square). Own IQ 2nd-supply msg (sender = your name) also sets it; others' ignored. Replay over the recorder log: line would fire in 33 of 35 recorded runs (run 35: no missing-pre call; run 32: no supply phase logged). Confirmed from logs: Elle build-start line exact text; party format `Party > [MVP+] name: msg`. Coords from IQ (Apache-2.0): `licenses/IQ-Apache-2.0.txt` + NOTICE entry. Untested in game; party chat prefix format assumed.
- **2026-12-01 Recorder findings** (63 runs, logs since deleted): P5 Kuudra = same MagmaCube as P4 (size 30, maxHp 100000). Peek is NOT a Y rise: Kuudra appears at one of 4 holes around lair center ≈ (-102.5, -105): E (-75, 12, -104), N (-98, 13, -136), W (-132, 9, -105), S (-105, 11, -76.5); sits ~2–4s, then slides outward.
- **2026-12-01 (v0.26.0) Peek Tracer** (in Kuudra P5 Timer, section "Peek Tracer": on, color orange, thickness 3): while in lair (set by lair teleport), depth-tested line to Kuudra when ≤ 33 blocks horizontal from (-103.5, -106.25). PEEK_RADIUS 33 = guess, tune from new `cubes` logs. Recorder fixes: `cubeSize()` handles MagmaCube → `cubes` log works; entity type key `type` → `etype`.
- **2026-12-02 (v0.26.2–0.26.3) Hollow reminder**: trigger = 6th supply placed (chat `recovered.*?\(6/6\)`, IQ SUPPLY_PLACE_PATTERN), Elle build-start line = fallback, once per run. Style = static panel (`ScreenAlert.showPanel`: dark bg, 3px orange border, no animation, off after 3s). `showCallout` still used by Hit Indicator.
- **IQ reference (build-start countdown)**: on `(6/6)` IQ starts 6200 ms countdown; per tick, if gap − 50ms > 120ms push end by lag (cap 1500ms). Build phase = Elle "OMG! Great work collecting my supplies!". Not built in Feet (user chose no timer).

## Croesus Profit (`features/impl/skyblock/CroesusProfit.kt`)

Per-chest profit preview (no claim tracking).

- **2026-11-29 (v0.21.0)**: added.
  - Croesus run menu: each chest's "Contents"/"Cost" lore, sorted by profit, best = ★ + slot fill. Chest GUI (dungeon Wood..Bedrock, Kuudra Free/Paid): items from slots, cost from open button. Open button slot turns green or red. Opened chests come from "already opened".
  - HUD **"Profit List"** (movable; toggled by "Show List"; drawn above chest GUI). HUD **"Big Profit Alert"** (`utils/render/ScreenAlert`, styles Flashy Ad / Big Profit, threshold 20M, sound, once per chest per GUI).
  - Reroll buttons skipped (Kismet Feather reroll + Kuudra "Reroll Shard"/WHEEL_OF_FATE). Unpriced items count as 0, marked "§c?".
  - Record → `croesus-chest-log.jsonl` (chest GUIs incl. `sidebarArea` + `info49` lore for tier checks, Croesus main menu).
- **2026-11-29**: IQ (github.com/iqaddons/IQ, Apache-2.0) chest profit logic read as reference (essence = qty × (1 + pet% + attribute%), armor BIN or salvage 108 + floor(Σ(20+5s) × 0.63), NoFrills price API).
- **2026-11-29 (v0.22.0) pricing fixes**:
  - `utils/ItemPrices.kt`: bazaar (Hypixel) → else **Coflnet** live lowest BIN per item (`sky.coflnet.com/api/item/price/<ID>/bin`, async, cached 5 min, "?" until loaded). moulberry lowestbin down (HTTP 525) → removed. `exists(id)` (bazaar + Hypixel `resources/skyblock/items` ids) validates guessed ids without network.
  - SkyBlock ids carry no stars → **Kuudra armor = lowest BIN, stars ignored**; `ChestRewards.stripStars()` removes ✪ / ➊..➎. Salvage logic + `kuudra-salvage.json` deleted.
  - **Kuudra keys** (Co-op Soulbound) priced at shop cost: coins + Enchanted Mycelium + 2 Corrupted Nether Star (bazaar). Basic 155,200 + 2, Hot 310,400 + 4, Burning 582,000 + 16, Fiery 1,164,000 + 40, **Infernal 2,328,000 + 80** (user-given; others = IQ coins × 0.97). Tier order: open button Cost lore → GUI info item lore (slot 49, then slots 18+, line with "Kuudra" + tier word, IQ method) → **Default Kuudra Key** setting (Infernal). Needed because opened chests (e.g. at Croesus in Dungeon Hub) drop Cost lines. Dungeon Chest Key from bazaar.
  - **Crimson Essence bonus** (Kuudra chests only; chest shows base): Kuudra pet Rare 15% / Epic 20% / Legendary 20% + Lava Leech level × 1% (setting, default 10). Pet = best Kuudra pet on selected profile (perk works unsummoned), via Odin's Hypixel proxy `hypixel.odtheking.com/get/<uuid>` (`KuudraPetLookup`, UUID from `mc.user.profileId`, Tier Boost +1 rarity), fetched once per session on first Kuudra chest; SkyCrypt blocked by Cloudflare. Fallback setting "Kuudra Pet" (Epic). List shows boosted amount + "Essence bonus: +X% (… pet: profile|setting …)".
  - Books labelled `Enchanted Book (<enchant> <level>)`, name from open button's Contents lore (`STRONG_MANA` = "Strong Vitality"). Fallback: lore line with roman numeral, else enchant key.
- **2026-11-29 (v0.22.1) alert in Kuudra run menu**:
  - Request: flashy alert as soon as Croesus chests are listed, not only after opening a chest.
  - Found: Croesus main menu lore has no contents (only tier/players/expiry) → can't alert there. Dungeon run menu already alerted; **Kuudra run menu not recognized** (`croesusRunRegex` matched Catacombs only), so Kuudra alerted only inside Paid Chest GUI.
  - Fix: `build()` fallback — any other GUI with chest items (Wood..Bedrock / Free / Paid Chest) having "Contents" lore = run menu (title-agnostic). `croesusChests` reads Kuudra chests: `kuudra` flag (essence bonus), key tier from Cost lore → info item → Default Kuudra Key setting. Alert subtitle "Kuudra · Paid Chest". 30s dedupe stops 2nd alert when clicking into the chest.
  - Untested: Kuudra run-menu title/lore assumed to match dungeon format (user said hover shows contents). Record logs it as type `croesus` for checking.
  - Built + installed `Feet-0.22.1.jar` (uncommitted).

## Navigation (`utils/navigation/`)

- **2026-11-29 (v0.21.0)**: SkyHanni port. `/feetnav` alias `/fnav` (search, coords, stop/skip/undo, `all <type>`, clipboard). Island graphs downloaded from SkyHanni-REPO (MIT) into `config/feet/graphs/`, 24h cache. NPC targets = fixed graph nodes (not live). HUDs Navigation Progress + Island Areas.
- Fixed: unclosed reader blocked cache rename → "No navigation data".
- **2026-11-30 (v0.25.3)**: `/fnav <x> <y> <z>` fell through to search when the coords were copied with U+202F (narrow no-break space) separators (`\s` doesn't match it). New `parseCoords()` in `NavigationCommand.kt`: exactly 3 numbers, separated by any Unicode space (`\p{Z}`), commas, or `x:`/`y:`/`z:` labels (e.g. `x: 10, y: 127, z: -938`). Untested in game.

## Send Coords

- **2026-11-29 (v0.21.0)**: key sends looked-at block `x: X, y: Y, z: Z` to Party/All/Guild chat (Max Distance 100, 1s cooldown).

## Lava Replacement

- **2026-11-29 (v0.21.0)**: lava drawn as opaque water (everywhere or per island) via `FluidStateModelSetMixin`.

## CPS Counter

- **2026-11-29 (v0.22.0)**: HUD "CPS" shows left | right CPS, Max, Avg (only seconds with clicks count). Counts in game only. Resets on world change + `/feet cps reset`.

## Log

- **#62–63 (2026-11-29)**: commit `3e67ae1` 0.22.0; Croesus Kuudra run-menu alert (0.22.1).
- **#64–73 (2026-11-30)**: RECAP restructured per feature; CLAUDE.md fixed + guidelines + Hypixel rules; plans for Tentacle Zones + P5 Peek Tracer.
- **#70, 74–76 (2026-11-30)**: Kuudra Recorder (0.23.0), Kuudra Reminders Hollow (0.24.0) + 2nd Supply Line (0.25.0) + sliders (0.25.1). Builds need `--no-daemon` while the game runs (daemon OOM).
- **#77 (2026-11-30)**: commit `026ffbb` "Feet 0.25.1" (all untested; TODO.txt left out); log entries #62–76 condensed.
- **Pending**: play Infernal runs with Kuudra Recorder on → tune Peek Tracer PEEK_RADIUS; test 0.26.x features in game (font, Hollow panel at 6/6, Peek Tracer, 2nd Supply Line).
- **#78–82 (2026-11-30/12-01)**: 2nd Supply Line rework (0.25.2), `/fnav` U+202F coords fix (0.25.3); Q&A on `/fnav` coords and Odin waypoints (`/odw`). Install was blocked by running game.
- **#83–84 (2026-12-01)**: Peek Tracer analysis + build (0.26.0), Recorder fixes; installed.
- **#85–88 (2026-12-01)**: crash-log/pagefile Q&A; deleted `kuudra-research-log.jsonl` (241 MB) + `kuudra-p5-log.jsonl`. Kept `kuudra-hits-log.jsonl` + `croesus-chest-log.jsonl` (never analyzed; settings still on, logs grow).
- **#89–92 (2026-12-02)**: Noto Sans Bold font (0.26.1); IQ 6/6 logic read; Hollow reminder on 6/6 (0.26.2) as static panel (0.26.3).
- **#93 (2026-12-02)**: commit `2cbd39a` "Feet 0.26.3" (all untested; TODO.txt left out). Font license moved to `licenses/`, Inter-OFL removed, NOTICE updated. Rebuilt jar could not be installed (game running, jar locked); installed 0.26.3 differs only by license file location. Log #78–92 condensed.
- **#94 (2026-12-02)**: User: "Click GUI Size has an issue" (symptom not given) → code search, no change yet. Size = `ClickGUIModule.clickGuiScale` (1–4, step 0.25, default 2); `ClickGUI.scale = clickGuiScale / mc.window.guiScale`. Candidates:
  1. **No live update**: `scale` computed only in `ClickGUI.init()` (open/resize) → slider moves but GUI stays same size until reopen. But `GuiFont.pixelScale()` reads `clickGuiScale` live → text oversample changes immediately while geometry doesn't → blurry/hollow text until reopen.
  2. **Overflow at big sizes / small windows**: layout min 460x280 (+12 margin each side fullscreen = 484x304 virtual). Virtual = window px / size. Overflow when height < 304×size px: 1080p > 3.55, 900p > 2.96, 768p > 2.53, 720p > 2.37; un-maximized window (e.g. 854x480) overflows even at default 2. Window offset `coerceAtLeast(0)` → pinned top-left, bottom/right cut off, no scroll.
  3. **Fractional sizes (x.25/x.5/x.75)**: GUI pixel = non-integer device px → 1px lines/outlines uneven or vanish; font oversample `Math.round` (2.5→3, 2.25→2) mismatches real scale → blurry/hollow glyphs (the exact problem GuiFont's oversample sets were made to avoid).
  4. **Scissor snapping**: `transformOutward` floors/ceils in GUI-scaled units, not device px → with scale ≠ 1 clip edges off by up to guiScale−1 device px (content bleeds/cuts at scroll edges).
  Asked user which symptom they see.
- **#95 (2026-12-02)**: User confirmed all 4 Click GUI Size symptoms + value label shows ".x" instead of "x.x". User picks: apply on release, auto-shrink to fit, whole numbers only. **v0.26.4**:
  - Label cause: `KitValueField` width measured with `GuiFont.width` (Noto) but vanilla `EditBox` draws Minecraft font (wider) → overflow → EditBox scrolls to cursor end, hides leading digit. Fix: width via `mc.font.width` (all number/value fields).
  - Click GUI Size step 0.25 → 1 (1–4); saved fractional values round to nearest.
  - `ClickGUI.pixelSize` = setting shrunk to largest whole size where screen ≥ 484×304 virtual px (window 460×280 + 12 margin); `applySize()` sets scale + screenSize. Re-applied each frame when it differs and left mouse not held (`mc.mouseHandler.isLeftPressed`) → slider release / typed value / arrows / resize. `GuiFont.pixelScale()` uses `ClickGUI.pixelSize` (font oversample always matches).
  - Scissor (`pushScissor`) rounds to nearest GUI px instead of outward (`transformOutward(nearest = true)`; RoundedRectRenderer bounds keep outward). Residual edge error ≤ half a GUI px; exact when video GUI Scale = Click GUI Size.
  - Kotlin daemon incremental-cache error during build again (fell back; jar verified). Built, 0.26.3 removed, installed `Feet-0.26.4.jar`. Untested in game.
- **#96 (2026-12-02)**: **v0.26.5 menu font Noto Sans Bold → Noto Sans Regular** (user request). `noto_sans_bold.ttf` → `noto_sans.ttf` (notofonts hinted Regular), `noto_sans_bold_N.json` → `noto_sans_N.json` (git mv). Enum stays `NOTO_SANS` (saved config unaffected), label "Noto Sans". NOTICE updated (same OFL file). Built, 0.26.4 removed, installed `Feet-0.26.5.jar`. Untested in game.
- **#97 (2026-12-02)**: User: GUI size not updated on slider release. Cause (javap of 26.3 `MouseHandler.onButton`): when a screen is open and `mouseClicked`/`mouseReleased` returns true, it returns early before `isLeftPressed = …` → flag only changes on presses the screen does NOT consume → can stay stale `true` (e.g. click empty spot, release consumed) → `applySize()` never ran. LWJGL GLFW not on compile classpath (can't poll directly). **v0.26.6**: `ClickGUI.leftHeld` set/cleared in its own `mouseClicked`/`mouseReleased` (left button), reset in `init()`; apply condition uses it. Other reason size may look stuck: auto-shrink (e.g. 1080p max 3, 720p max 2). Built, 0.26.5 removed, installed `Feet-0.26.6.jar`. Untested in game.
- **#98 (2026-12-02)**: Q: why sizes 3 and 4 look the same → auto-shrink: size N needs 484N×304N screen px; 1080p fits max 3 (size 4 needs 1936×1216). User picked: show applied size. **v0.26.7**: `NumberSetting` new optional `note: () -> String?` → value field shows `display (note)`; typed commit parses text before `(`. Click GUI Size note = `ClickGUI.maxFittingSize()` when below setting → shows "4 (3)"; description explains the cap. `clickGuiScale` needs explicit `: Float` (self-reference in delegate → Kotlin recursive type error). Built, 0.26.6 removed from build/libs; install blocked (game running, 0.26.6 jar locked). Untested in game.
- **#99 (2026-12-02)**: **v0.26.8 Hollow panel colors** (user picked: all four separately). `KuudraReminders` settings (shown when Hollow Armor on): Hollow Title Color (orange 255,170,0), Hollow Border Color (orange), Hollow Background (16,16,16 @ 0.8 alpha, alpha allowed), Hollow Subtitle Color (white). `ScreenAlert.PanelColors(title, border, background, subtitle)` ARGB; `showPanel` takes a `() -> PanelColors` read every frame (changes apply live); HUD preview uses current settings. `HOLLOW_COLOR` const removed. Built, 0.26.7 removed from build/libs; install blocked (game running, 0.26.6 locked). Untested in game.
- **#100 (2026-12-02)**: **v0.26.9 Route Step HUD only when Route Guide enabled + in dungeon**. HudLayer already hid it when the module was off; outside dungeons "Show Status" printed "Route: not in a dungeon". HUD lambda now returns 0×0 when `!showHud || !enabled || !DungeonState.inDungeons` (boss room still counts as dungeon; editor preview unaffected). Show Status desc updated. `statusText()` "not in a dungeon" line now unreachable from HUD (left as is). Built, 0.26.8 removed from build/libs; install blocked (game running, 0.26.6 locked). Untested in game.
- **#101 (2026-12-02)**: Q: are the pid logs used? No. `hs_err_pid*` / `replay_pid*` = JVM crash dumps, written once at crash, never read by Feet/Gradle/Minecraft (only useful for diagnosing that crash; already done in #85). Project folder: 3 hs_err + 4 replay (~13.6 MB, git-ignored); instance folder: 11 hs_err + 10 replay (~71 MB). Newest 2026-11-30 → no JVM crash since. Safe to delete; asked user before deleting. No change.
- **#102 (2026-12-02)**: Deleted all `hs_err_pid*.log` + `replay_pid*.log` (project folder 7 files, Prism instance folder 21 files, ~85 MB) on user request.
- **#103 (2026-12-02)**: **v0.26.10 Hollow panel = title only** ("SWAP TO HOLLOW!", user kept "!"). Subtitle removed (empty string → `drawPanel` centers title alone); `remindHollow()` no reason arg; 4/4-Hollow skip kept. "Hollow Subtitle Color" setting removed (user OK); `PanelColors.subtitle` now defaults to white. First build attempt failed with no compile error (transient), retry OK. Installed `Feet-0.26.10.jar` (game closed → 0.26.6 replaced; includes 0.26.7–0.26.9). Untested in game.
- **#104 (2026-12-02)**: Q: P5 Peek Tracer "doesn't work most of the time" — inspected with today's logs (`kuudra-research-log.jsonl` 37 runs / 24 reached lair, `kuudra-p5-log.jsonl` 23 runs, Feet 0.26.0–0.26.6). **Logic chain verified OK in every lair run**: lair teleport detected (`lair` flag, player to (-101.5, 6, -105.7)); P5 Kuudra = MagmaCube size 30, base maxHp 100000 (matches `findKuudra`; a 2nd size-30 cube with maxHp Double.MAX exists → correctly excluded); cached `kuudra` follows him after lair (entity re-sent ~20 ticks after lair, re-found); no Feet exceptions in game logs; config: module on, Peek Tracer on, cyan, thickness 4. **Kuudra P5 path (cubes log)**: drops from y≈61 at d≈38 from center, slides in to d≈29–30 at hole (E/N/W/S as before), **sits ~100 ticks (5 s)**, slides back out to d≈50, rises to y≈61, hops to next hole. ~60% of lair samples within 33 → radius OK. So conditions to draw are met; suspected cause = presentation: tracer starts 1 block in front of camera (crosshair) and is depth-tested (`RenderTypes.LINES`, vanilla fog applies). While you look/hit at him the line points straight away from you → shrinks to a dot at the crosshair, and its far part (to bbox center, ~y 19, behind hole walls/his own model) is hidden. Unconfirmed — asked user what they see. No code change.
- **#105 (2026-12-02)**: #104 follow-up. User: tracer "sometimes shows, sometimes not" = it vanishes while Kuudra moves between holes (PEEK_RADIUS 33 gate, ~40% of P5). User wants it always on in P5 → **v0.26.11** removed radius gate + `LAIR_CENTER_X/Z`, `PEEK_RADIUS`; tracer now draws whenever `inLair` and Kuudra found. Still depth-tested (hidden behind walls while he is outside the holes; kept, see Hypixel rules on through-wall render). Desc updated. Build OK. Installed 0.26.11 but game was running → `Feet-0.26.10.jar` locked, still in mods folder; must delete before next launch. Untested in game. Also this session: statusLine set to model | dir | branch | ctx% (`~/.claude/statusline-command.ps1`), replaced caveman badge.
- **#106 (2026-12-02)**: **v0.26.12 P5 TNT Timer** (TODO.txt item) in Kuudra P5 Timer, section "TNT Timer": movable HUD "P5 TNT Timer" (user chose: fuse per TNT, HUD). While `inLair`, lists primed TNT (`PrimedTnt`) grouped by spawn tick (`tickCount`), soonest first, max 4 lines: "TNT 2.3s x3". Remaining = `TNT_FUSE_TICKS` 91 − tickCount; 91 measured from research log (990 lair TNT spawn→remove, mostly 91, range 90-93; Y 5-14). Uses own fuse constant, not `PrimedTnt.fuse` (unsure Hypixel syncs it). Build: 1st attempt Kotlin daemon crash (bogus "Unresolved reference" errors), retry OK. Installed 0.26.12; game running → `Feet-0.26.11.jar` locked, still in mods (0.26.10 gone). Delete 0.26.11 before next launch. Untested in game.
- **#107 (2026-12-02)**: Q: what text covers SWAP TO HOLLOW? Research log: no server title/subtitle at that moment. User: another mod showing "6/6" (supply count; likely IQ etc., fires on same 6/6 chat as our trigger). Fix options offered (move HUD / shift default / delay / disable other mod), user skipped; open.
- **#108 (2026-12-02)**: **v0.26.13 TNT timer = only TNT under you** (user request). HUD now one line `TNT 2.3s`, shown only when in lair AND first non-air block straight below player X/Z (works mid-air) is a warning block; time = nearest (horizontal) `PrimedTnt` fuse (91 − tickCount). Warning blocks per user: ground goes green→yellow→orange→red→explode, "concrete I think" → `TNT_WARNING_BLOCKS` = lime/green/yellow/orange/red of `Blocks.CONCRETE`/`WOOL`/`DYED_TERRACOTTA` (26.3 = `ColorCollection.pick(DyeColor)`, no `RED_CONCRETE` fields). Block type unconfirmed. Gray area (danger zone) flagged, user said build. Build tip: Kotlin daemon flaky → use `-Pkotlin.compiler.execution.strategy=in-process`. Untested in game.
- **#109 (2026-12-02)**: **v0.26.14 GIF on Croesus Flashy Ad** (user: GIF from config folder, both sides of title, no file = ad as before). New `utils/render/GifTexture.kt`: reads `config/feet/profit.gif` via ImageIO (composites partial frames, restoreToBackgroundColor disposal, delay 1/100 s, 0-1 → 100 ms, max 200 frames), one `DynamicTexture` per frame (`feet:gif/<name>/<i>`), re-checks file lastModified ~1/s (hot swap / delete). `ScreenAlert.sideGif` (Flashy Ad only): GIF height = band height × pop, width ≤ ¼ box, at x=4 and right edge, faded with tint via `roundedTexture`; title fit width shrinks to the gap. CroesusProfit sets it; Alert Style desc mentions the path. Test: put GIF, press "Test Alert". Untested in game.
- **#110 (2026-12-02)**: Q: did GIF work? No: user file was `config/feet/vernight.gif`, code wants `profit.gif` (no GIF warnings in latest.log). Renamed to `profit.gif` on user OK. Still untested in game.
- **#111 (2026-12-02)**: **v0.26.15 Flashy Ad GIF fits band** (user picked "band wraps GIFs"): GIFs now flush inside the flashing band: y = band top+2 .. bottom−2 (between white stripes), x = 0 and w−gw (band ends), no pop scaling; title gap 6px. Build: incremental Kotlin output corrupted ("Failed to create MD5 hash ... ModuleConfig$Companion.class") → deleted build/classes/kotlin + build/kotlin, rebuild OK. Untested in game.
- **#112 (2026-12-02)**: Crash check. No MC crash report since 11-29; 2 JVM crashes `hs_err_pid21360/10632` at 22:20 (~30 s after launch, twice) = native OOM ("malloc failed ... Chunk::new", C2 compiler thread), not Feet code. Cause: Windows commit limit = RAM (31.6 GB, **no page file**); free commit ~8.8 GB while Gradle/Kotlin daemons from builds (~5 GB) + VS Code Java (~1 GB) + game -Xmx6016m. Ran `gradlew --stop` (2 daemons). Advised: enable page file (system-managed) — user action, needs admin.

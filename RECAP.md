# Feet Mod recap

Current version **0.25.3** (built, NOT installed yet: game running with 0.25.1 locked) (branch `feet-base`; last commit `026ffbb` "Feet 0.25.1", local only, no upstream; remote origin = github s4lt1f0l/fet). Almost everything since 0.18 is **untested in game**.

Commits: `253c90a` 0.4.0 (2026-11-19) · `501842a` 0.21.0 (2026-11-29) · `3e67ae1` 0.22.0 (2026-11-29) · `026ffbb` 0.25.1 (2026-11-30, all untested).

Each feature below lists changes oldest → newest.

## Base / project

- **2026-11-30 CLAUDE.md**: cut corrupted UTF-16 tail (PowerShell `Invoke-WebRequest` output); added Coding Guidelines (Karpathy, + note: no test suite → verify = compile + in game) and **Hypixel Rules** section (official link only; through-wall/hidden-info features = gray area → ask user first).
- **2026-11-30 plans**: `docs/plans/kuudra-tentacle-zones.md`, `docs/plans/kuudra-p5-peek-tracer.md` (Phase 0 = Kuudra Recorder done; Phase 1 needs user's Infernal run logs).
- `TODO.txt` (user's list, **never commit**, user 2026-11-30): items 1–2 done in Kuudra Reminders; 3 "change text for croesus profit", 4 "mute specific player" open.
- **2026-11-19 (v0.4.0)**: Odin stripped to a base (ClickGUI/HUD framework kept, BSD 3-Clause LICENSE kept).
- **Java crashes**: C2 JIT bug in Microsoft OpenJDK 25.0.1 → use Temurin 25.0.5.8.
- **SkyHanni**: full port to 26.3 unrealistic; copy features selectively (LGPL OK by user, licenses in `licenses/` + NOTICE).
- `.gitignore` excludes `replay_pid*.log`, `hs_err_pid*.log`.
- While the game is running the mods jar is locked ("Device or resource busy") → install after closing the game.

## Click GUI / HUD editor

- **v0.19.0 rework**: single centered window (sidebar / module list / settings pane), tokens (`clickgui/theme/Tokens.kt`), widget kit (`clickgui/ui/kit/`), Kuudra category, location badges, toggle toasts, collapsible sections, popovers, search, keyboard nav. Old Odin Panel/ModuleView/GuiTheme deleted.
- "Window State" map (category/module) replaces "Panel Data"; `/feet clickgui` resets it.
- **Fullscreen** setting (default on): window fills the screen with a 12px margin, settings pane gets most of the extra width. Rows max 320 wide. Labels/titles truncated with "…" (`truncate`/`boldTruncate`) so text no longer runs under controls.
- **HUD editor**: snaps to screen + other HUDs (Shift = free move, "HUD Snap" setting), corner scale handle + scroll/±, Done + Snap toolbar. Toggled-off HUDs show as ghosts (right-click = show/hide). Esc = deselect, then back to Click GUI. Only HUDs of enabled modules shown.
- **2026-11-29 (v0.21.0)**: GUI rework committed.
- **2026-11-29 (v0.22.0) Font**: Click GUI + HUD editor use **Inter 4.1 Medium** (OFL) via `utils/ui/GuiFont.kt`. "Font" setting (Inter/Minecraft). Files `inter_1..6.json` (oversample 1–6) picked by real pixel scale → fixes hollow letters. Text fields stay Minecraft font. Middle column header count pinned right (overlap fix).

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
- **Pending**: install 0.25.1 (game had `Feet-0.23.0.jar` locked); user to play Infernal runs with Kuudra Recorder on.
- **#78 (2026-11-30)**: 2nd Supply Line rework (0.25.2, see Kuudra section). Built (Kotlin daemon failed, fell back OK; jar verified), 0.25.1 removed from `build/libs`. Install blocked: game running with `Feet-0.25.1.jar` locked. Untested in game.
- **#79 (2026-11-30)**: Q: can /fnav guide to coords? Yes: `/fnav <x> <y> <z>` (Custom Goal, needs island graph data) and `/fnav clipboard [optimized|ordered]`. No code change.
- **#80 (2026-11-30)**: `/fnav` coords fix (0.25.3, see Navigation). Cause found in latest.log: input had U+202F between numbers. Built, 0.25.2 removed from `build/libs`; install blocked (game running, 0.25.1 locked).
- **#81 (2026-11-30)**: Q: how to add a waypoint in Odin? Answered from Odin source at fork point `c3dbd12` (2026-11-11): `/odw` (alias `/odwaypoint`, `/waypoints`) GUI, `/odw addtemp [name] [x y z]`, `/odw share`, Temporary Waypoints from chat `x: X, y: Y, z: Z`, Dungeon Waypoints (`/dwp`, Allow Edits). No code change.
- **#82 (2026-12-01)**: User: `/fnav -373 82 -880` still "No locations found". latest.log bytes: U+202F separators again (same as #80). Cause: mods folder still `Feet-0.25.1.jar` — 0.25.3 never installed (game running, jar locked; install retried, still locked). No code change. Pending: close game → swap jar → retest.
- **#83 (2026-12-01)**: Double-check of P5 Peek Tracer (plan `docs/plans/kuudra-p5-peek-tracer.md` — **deleted on disk, unstaged; still in HEAD**). Status: only Phase 0 (Recorder) exists; no tracer code. Analysis of `kuudra-research-log.jsonl` (241 MB, 63 runs) found:
  - **Recorder bug 1**: big-cube log (`cubes`) never fired — `e is Slime` false for `MagmaCube` in this MC version → no `size` either. Kuudra traces only from `scan` (≤32 blocks from player).
  - **Recorder bug 2**: `spawn`/`entity` records overwrite event `"type"` with the entity type (key collision).
  - P5 Kuudra = same entity as P4 (MagmaCube, w 15.6 = size 30, maxHp 100000; a 2nd size-30 cube with maxHp Double.MAX exists only in P4). Never removed during P5.
  - **Plan assumption wrong**: peek is NOT a Y rise. Kuudra Y constant per spot. It appears at one of 4 holes around lair center ≈ (-102.5, -105): E (-75, 12, -104), N (-98, 13, -136), W (-132, 9, -105), S (-105, 11, -76.5); sits ~2–4s, then slides straight outward and leaves scan range. Peek = Kuudra within ~30 blocks (horizontal) of center; exact hide distance unknown (scan range limit).
  - No code change. Asked user how to proceed.
- **#84 (2026-12-01)**: User picked: build now, depth-tested line, keep plan files deleted, default settings. **v0.26.0**:
  - **Kuudra P5 Timer → Peek Tracer** (new section "Peek Tracer": Peek Tracer on, Tracer Color orange (255,170,0), Tracer Thickness 3, 1–10). `inLair` set by the lair teleport (independent of the 3s timer run), cleared on world change. While in lair: line to Kuudra's bounding-box center when Kuudra is ≤ 33 blocks (horizontal) from lair center (-103.5, -106.25). Depth-tested (hidden behind blocks). No tier check (lair = Infernal only). 33 = first guess, needs tuning.
  - **Kuudra Recorder fixes**: `cubeSize()` checks `MagmaCube` and `Slime` → `cubes` log (size ≥ 20, every 2 ticks, any distance) and `size` in entity details now work. Entity type key renamed `type` → `etype` in `spawn`/`entity`/`vehicle` records (no more overwrite of the event type).
  - Built, old 0.25.3 removed from `build/libs`, installed `Feet-0.26.0.jar` (replaces 0.25.1 → `/fnav` coords fix now installed too). Untested in game. Next: play Infernal runs with Recorder on → tune PEEK_RADIUS from `cubes` traces.
- **#85 (2026-12-01)**: Q: what are the `*pid*` log files? `hs_err_pid<N>.log` = JVM crash reports, `replay_pid<N>.log` = JIT compiler replay data from the same crash. Project folder: 3 (Gradle daemon 11-30 ×2, IDE Java language server 11-30). Instance folder: 11 (Minecraft, 11-13 → 11-30). All but one = "insufficient memory": Windows **commit limit** hit (AvailPageFile 4–8 MB) while ~10 GB physical RAM was still free. Cause: **no pagefile** (commit limit = 31.6 GB RAM, no system-managed pagefile); game -Xmx6016m commits ~8.9 GB, plus Gradle/IDE/browser. Other one (11-23, MC) = EXCEPTION_ACCESS_VIOLATION, likely driver. Explains the earlier "builds need `--no-daemon` while the game runs". Files are safe to delete. Suggested: enable a system-managed pagefile. No changes made.
- **#86 (2026-12-01)**: Q: page file effects → advised fixed 8 GB custom pagefile (C: only 17.4 GB free; auto-managed could grow too much). Q: what is `kuudra-research-log.jsonl` for → explained (Kuudra Recorder output, research data for P5 Peek Tracer tuning + planned Tentacle Zones; 241 MB / 63 runs; safe to delete or turn Recorder off once done). No code change.
- **#87 (2026-12-01)**: Deleted `config/feet/kuudra-research-log.jsonl` (241 MB, 63 runs) on user request — already used for 2nd Supply Line rework (0.25.2) and Peek Tracer (0.26.0); findings kept in RECAP. Kuudra Recorder still on → new runs write a fresh file (with the fixed `cubes` data for tuning PEEK_RADIUS).
- **#88 (2026-12-01)**: Log audit. Deleted `kuudra-p5-log.jsonl` (9.7 MB; already used for P5 Timer DROP/RISE/BAR constants). Kept `kuudra-hits-log.jsonl` (1072 lines, never analyzed; Hit Indicator constants came from dummy test) and `croesus-chest-log.jsonl` (417 lines, never analyzed; meant to confirm Kuudra run-menu format). P5 Timer + Hit Indicator + Croesus Record settings still on (default true) → logs keep growing.
- **#89 (2026-12-02)**: **v0.26.1 menu font Inter → Noto Sans Bold** (user picked: replace Inter, menus only). `assets/feet/font/inter*.{ttf,json}` deleted (git rm); added `noto_sans_bold.ttf` (notofonts hinted TTF) + `noto_sans_bold_1..6.json` (same oversample/shift as before); license `licenses/NotoSans-OFL-1.1.txt` + NOTICE (replaced Inter-OFL). `FontChoice.INTER` → `NOTO_SANS` ("Noto Sans Bold"), default in ClickGUIModule. Old saved "INTER" doesn't match → falls back to default (Noto); "MINECRAFT" still loads. HUDs/world text unchanged (Minecraft font). Built, 0.26.0 removed from `build/libs`, installed `Feet-0.26.1.jar` (replaced 0.26.0 in mods). Untested in game (check glyph weight/spacing at each GUI scale).
- **#90 (2026-12-02)**: Q: how does IQ detect the 6th supply placed → build-start countdown? Read IQ source (`BuildProgressWidget`, `SupplyDetector`, `IQConstants`, `BuildProgressOverlayUtil`, `CountdownLagCompensationUtil`): chat regex `SUPPLY_PLACE_PATTERN = "(.+?) recovered.*?\((\d)/6\)"` → `SupplyPlaceEvent(currentSupply)`; widget starts countdown when `currentSupply >= 6` (setting `buildStartCountdownOverlay`): end = now + `BUILD_START_COUNTDOWN_MS` 6200 ms. Lag compensation per client tick: if tick gap − 50ms > 120ms, push end forward by the lag (cap 1500ms/tick). Countdown shown while SUPPLIES or BUILD; phase BUILD itself starts on chat "[NPC] Elle: OMG! Great work collecting my supplies!". No code change.
- **#91 (2026-12-02)**: **v0.26.2 Hollow reminder trigger → 6th supply placed** (IQ logic from #90; user picked: plain alert at 6/6, no timer; keep Elle line as fallback). `KuudraReminders.kt`: chat regex `recovered.*?\(6/6\)` → `remindHollow("Supplies done")`; Elle "Great work collecting my supplies" → `remindHollow("Build phase started")` (fallback). Once per run (`remindedThisRun`), same 3s callout + sound, skipped if 4/4 Hollow. HUD preview subtitle "Supplies done". Built, 0.26.1 removed from `build/libs`, installed `Feet-0.26.2.jar`. Untested in game (6/6 message text assumed from IQ regex).
- **#92 (2026-12-02)**: **v0.26.3 Hollow reminder = static panel** (user: no flashy callout, instant pop-up; picked boxed panel + instant off after 3s). `ScreenAlert.showPanel()` / `renderPanelPreview()` / `drawPanel()`: dark bg (0x101010, 80%), 3px border in alert color, bold title (color, scale fit 1.5–4) + white subtitle, vertically centered; full size on first frame, no pop/flash/shake/fade, gone after duration. `KuudraReminders` uses it (sound unchanged). `showCallout` kept for Kuudra Hit Indicator (FROZEN!). Built, 0.26.2 removed, installed `Feet-0.26.3.jar`. Untested in game.

# Feet Mod recap

Current version **0.25.1** (built, NOT installed yet: game running, mods folder still has 0.23.0) (branch `feet-base`; last commit `3e67ae1` "Feet 0.22.0", local only, no upstream; remote origin = github s4lt1f0l/fet). Almost everything since 0.18 is **untested in game**.

Commits: `253c90a` 0.4.0 (2026-11-19) · `501842a` 0.21.0 (2026-11-29) · `3e67ae1` 0.22.0 (2026-11-29).

Each feature below lists changes oldest → newest.

## Base / project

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
- **2026-11-30 (v0.25.0) Kuudra Reminders: 2nd Supply Line** (TODO.txt item 2): party message from IQ's Second Supply Alert (`Party > …: [IQ] Shop|X Cannon|Square x: …`, only in Kuudra) → through-wall tracer + wireframe box + name label to IQ's safespot waypoint: Shop → Shop Safe (-87.5, 78, -127.5), X Cannon (-129.5, 78, -114.5), Square (-139.5, 78, -90.5). Cleared when within Hide Distance (horizontal), on Elle build-start line, world change, or after Max Duration. Settings: 2nd Supply Line, Line Color (default pink), **Hide Distance** slider (1–10 blocks, step 0.5, default 3), **Max Duration** slider (5–120s, step 5, default 60) — sliders added v0.25.1. Coords from IQ (Apache-2.0): `licenses/IQ-Apache-2.0.txt` + NOTICE entry. Untested in game; party chat prefix format assumed.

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

## Send Coords

- **2026-11-29 (v0.21.0)**: key sends looked-at block `x: X, y: Y, z: Z` to Party/All/Guild chat (Max Distance 100, 1s cooldown).

## Lava Replacement

- **2026-11-29 (v0.21.0)**: lava drawn as opaque water (everywhere or per island) via `FluidStateModelSetMixin`.

## CPS Counter

- **2026-11-29 (v0.22.0)**: HUD "CPS" shows left | right CPS, Max, Avg (only seconds with clicks count). Counts in game only. Resets on world change + `/feet cps reset`.

## Log

- **2026-11-29 #62**: commit `3e67ae1` "Feet 0.22.0" on `feet-base` (local, not pushed); entries 56–61 condensed.
- **2026-11-29 #63**: Croesus Profit Kuudra run-menu alert, v0.22.1 (see Croesus Profit).
- **2026-11-30 #64**: RECAP rewritten into per-feature sections, each ordered by date (no code change).
- **2026-11-30 #65**: Checked CLAUDE.md. Lines 1–45 are fine. Lines 46+ are junk: PowerShell `Invoke-WebRequest` output appended as UTF-16, and its NUL bytes block Edit/Write. User chose to cut the junk: CLAUDE.md now has only lines 1–45, clean UTF-8 (CRLF line endings).
- **2026-11-30 #66**: Added user-pasted Karpathy coding guidelines to CLAUDE.md as "## Coding Guidelines" (sections 1–4 as ### subheads, text verbatim, top "# CLAUDE.md" title dropped).
- **2026-11-30 #67**: Added a note to Coding Guidelines §4: no test suite, so "verify" = compile + check in game; say clearly when something is untested in game.
- **2026-11-30 #68**: Planned new feature **Kuudra Tentacle Zones** → `docs/plans/kuudra-tentacle-zones.md`. User: tentacles = visible entities; output = live danger zones (world render + warning alert); Infernal only. Phase 0 logger (incl. Mark Grab keybind) → Phase 1 log analysis (entity filter, reach R, supply-phase Elle lines, tier) → Phase 2 feature. Checked: existing `kuudra-p5-log.jsonl` has no supply-phase Elle lines (only late-phase ones; corrected in #69). No code yet.
- **2026-11-30 #69**: Planned **Kuudra P5 Peek Tracer** → `docs/plans/kuudra-p5-peek-tracer.md`. User: straight tracer to Kuudra, shown from peek until it hides, inside `KuudraP5Timer`, Infernal only. Found: P5 log (223 runs) stops 3s after lair teleport, so there is no peek data → Phase 0 extends Record through P5 (`p5_tick` Kuudra Y/invisible, big magma cube spawns) → Phase 1 `PEEK_Y` threshold with hysteresis → Phase 2 `drawTracer` (exists in `RenderUtils.kt`) + settings Peek Tracer / Tracer Color / Tracer Thickness. Also fixed the tentacle plan: the log does have Elle lines, but only late-phase ones.
- **2026-11-30 #70**: Built Phase 0 for both plans as one new module **Kuudra Recorder** (registered in `ModuleManager`), instead of a logger inside Tentacle Zones + an extended P5 Timer Record; P5 Timer unchanged. Version 0.22.1 → 0.23.0. Build OK (first try failed on a jar manifest temp-file lock, retry fine). Old 0.22.1 jars removed from `build/libs`. Install failed: Prism mods jar locked (game running), so the new jar was not copied.
- **2026-11-30 #71**: User asked why grabs need a manual key. Answer: the mod doesn't know yet what a grab looks like client-side. The recorder logs the candidate signals (knockback, pos jump, hurt, vehicle, chat, title); Mark Grab is only ground truth to pick the right one. Once known, detection is automatic. Mark key optional. Asked user what a grab looks like. No code change.
- **2026-11-30 #72**: Added "## Hypixel Rules (Allowed Modifications)" to CLAUDE.md: principle, allowed categories, disallowed list, how to apply in Feet (visual only, no automation/packets, key-press-only chat, through-wall/hidden-info = gray area → ask user first). Official support.hypixel.net page and fandom wiki refused fetch (403/402); summary from the alts.cool paraphrase. Checked Etherwarp Aim: visual only, OK. Flagged planned P5 tracer + Tentacle Zones as gray area.
- **2026-11-30 #73**: User asked to remove 2nd/3rd sources: dropped the alts.cool mention from the CLAUDE.md Hypixel Rules section (only the official support.hypixel.net link remains; the fandom wiki was never in the file).
- **2026-11-30 #74**: Implemented TODO.txt item 1 as new module **Kuudra Reminders** (user picked: Elle supplies line trigger, big callout + sound, skip if wearing 4 Hollow, new module, all tiers). Registered in `ModuleManager`; 0.23.0 → 0.24.0. Build issues: Kotlin recursive HUD type (fixed by moving centering into `centerAlertHud()`, like Hit Indicator); then Gradle daemon out of native memory (game running) → `--stop` + `--no-daemon` build OK. Removed 0.23.0 from `build/libs`. Install blocked: game has `Feet-0.23.0.jar` locked; a copied 0.24.0 was removed again so two Feet jars don't clash. TODO.txt left unchanged.
- **2026-11-30 #75**: Implemented TODO.txt item 2 (2nd supply pathline) inside **Kuudra Reminders**. Read IQ source (cloned to scratchpad): Second Supply Alert posts `[IQ] <Shop|X Cannon|Square> x: X, y: 75, z: Z` to party (only for Triangle/X/Slash pre players); Crate Priority (no-pre calls) not used. User picked: IQ party msg trigger, IQ safespot target, tracer through walls; accepted Hypixel gray-area risk + IQ attribution. Fixed missing `withDependency` import. 0.24.0 → 0.25.0, build OK (`--no-daemon`), 0.24.0 removed from `build/libs`. Install blocked again: game still running with 0.23.0 locked (nothing copied).
- **2026-11-30 #76**: 2nd Supply Line hide distance + duration → sliders `Hide Distance` / `Max Duration` (replaced `ARRIVE_DIST` / `LINE_TIMEOUT_MS` consts). 0.25.0 → 0.25.1, build OK, 0.25.0 removed from `build/libs`. Install blocked: game still running with 0.23.0 locked.

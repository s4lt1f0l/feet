# Feet Mod recap

Current version **0.26.16** (installed; branch `feet-base`, pushed, tracks `origin/feet-base`; last commit `378650a` "Feet 0.26.16"; origin = github s4lt1f0l/fet, GitHub says moved to s4lt1f0l/feet, redirect works, remote URL unchanged). Almost everything since 0.18 is **untested in game**.

Commits: `253c90a` 0.4.0 (2026-11-19) · `501842a` 0.21.0 (2026-11-29) · `3e67ae1` 0.22.0 (2026-11-29) · `026ffbb` 0.25.1 (2026-11-30, all untested) · `2cbd39a` 0.26.3 (2026-12-02, all untested) · `82ab8f1` 0.26.15 (2026-12-02, all untested) · `378650a` 0.26.16 (2026-12-02, untested).

Each feature below lists findings oldest → newest.

## Base / project

- **CLAUDE.md**: Coding Guidelines (Karpathy; no test suite → verify = compile + in game) + **Hypixel Rules** (through-wall/hidden-info/danger-zone features = gray area → ask user first).
- `TODO.txt` (user's list, **never commit**): open items: "change text for croesus profit", "mute specific player", shuriken on mob HP bar. Hollow reminder, 2nd supply line, P5 TNT timer done.
- **2026-11-19 (v0.4.0)**: Odin stripped to a base (ClickGUI/HUD framework kept, BSD 3-Clause LICENSE kept).
- **Java crashes**: C2 JIT bug in Microsoft OpenJDK 25.0.1 → use Temurin 25.0.5.8.
- **SkyHanni**: full port to 26.3 unrealistic; copy features selectively (LGPL OK by user, licenses in `licenses/` + NOTICE).
- `.gitignore` excludes `replay_pid*.log`, `hs_err_pid*.log`. These JVM crash dumps are never read by anything; safe to delete.
- **Game JVM crashes** (11-30, 12-02 22:20): "insufficient memory ... malloc failed" = Windows commit limit hit. PC has **no page file** (commit limit = 31.6 GB RAM); game -Xmx6016m + leftover Gradle/Kotlin daemons (~5 GB) + VS Code Java + apps. Not Feet code. Advised: enable system-managed page file (user action, admin; 102 GB free on C). Run `gradlew --stop` after builds while the page file is off.
- **Build quirks**: Kotlin daemon flaky (bogus "Unresolved reference" / "Daemon compilation failed") → build with `-Pkotlin.compiler.execution.strategy=in-process`. Corrupted incremental output ("Failed to create MD5 hash ... .class") → delete `build/classes/kotlin` + `build/kotlin`. PowerShell `Set-Content -Encoding utf8` adds a BOM → write `gradle.properties` with `[IO.File]::WriteAllText`. Multi-line commit messages: use `git commit -F <file>` (PS 5.1 mangles here-strings to native args).
- While the game runs the mods jar is locked → old jar can't be deleted; never leave two Feet jars in mods.
- 26.3 API: dyed blocks are `ColorCollection` (`Blocks.CONCRETE/WOOL/DYED_TERRACOTTA.pick(DyeColor.X)`), no `RED_CONCRETE` fields. MC jar for javap: `~/.gradle/caches/fabric-loom/26.3/minecraft-merged.jar`.
- Claude Code statusLine: `~/.claude/statusline-command.ps1` (model | dir | branch | ctx%), replaced the caveman badge.

## Click GUI / HUD editor

- **v0.19.0 rework**: single centered window (sidebar / module list / settings pane), tokens (`clickgui/theme/Tokens.kt`), widget kit (`clickgui/ui/kit/`), Kuudra category, location badges, toggle toasts, collapsible sections, popovers, search, keyboard nav. "Window State" map; `/feet clickgui` resets it.
- **Fullscreen** setting (default on): 12px margin, rows max 320 wide, labels truncated with "…".
- **HUD editor**: snaps to screen + other HUDs (Shift = free move), corner scale handle, ghosts for toggled-off HUDs, Esc = deselect then back. Only HUDs of enabled modules shown.
- **Font**: Inter (0.22) → Noto Sans Bold (0.26.1) → Noto Sans Regular (0.26.5) → **0.26.16: Minecraft font only** (user). Font setting, `FontChoice`, Noto TTF/json + OFL license + NOTICE entry removed; `utils/ui/GuiFont.kt` kept as thin Minecraft-font wrapper (all menu text calls go through it). Old TTF lesson: Minecraft draws TTF bitmaps unsmoothed → needed one oversample per pixel scale.
- **Click GUI Size (0.26.4–0.26.7)**: whole numbers 1–4 (fractional sizes broke 1px lines + font oversample). Applied on slider release via own `ClickGUI.leftHeld` (vanilla `MouseHandler.isLeftPressed` goes stale when the screen consumes clicks). Auto-shrinks to the largest size where screen ≥ 484×304 virtual px (1080p max 3, 720p max 2); value field shows "4 (3)" via `NumberSetting.note`. Value fields measured with `mc.font` (EditBox draws Minecraft font). Scissor rounds to nearest GUI px.

## Etherwarp Aim

- **2026-11-19 (v0.4.0)**: added. Sneak eye height fixed at 1.27.

## Route Guide

- **v0.4–0.7**: waypoints in file order from nearest red; revisit/sub-route/end waypoints; yellow = TELEPORT; Skip Ahead; grouped undo; HUD name + distance.
- **0.26.9**: Route Step HUD only when module enabled + in dungeon.
- Open: purple waypoint pairing rule not done.

## Mob Health Bars
(still doesnt work on shuriken)
- **v0.11–0.13**: HP bar/numbers from SkyBlock nametags; Twilight (`ᛤ`) / Shuriken (aqua `✯`) glyph colors.

## Kuudra

- **Research (11-26/27)**: Hypixel sends no debuff info. Ice Spray hit = cone geometry only (30° half-angle from feet, ~7.5 blocks, unverified on Kuudra), freeze 5s, ~5s cooldown. Twilight hit = arrow vanishing at Kuudra, lasts 20s, needs Twilight Arrow Poison in inventory.
- **Kuudra Hit Indicator (0.21.0)**: "Kuudra Hits" HUD (Freeze/Twilight countdowns) + "Kuudra Hit Alerts" callouts with sounds.
- **Kuudra P5 Timer (0.21.0)**: zero = lair teleport (player to ≈(-101.5, 6, -105.7)). From 77 runs: drop +100, Kuudra rise +97, boss bar 25% +110 ticks.
- **Kuudra Recorder (0.23.0)**: whole-instance research log `config/feet/kuudra-research-log.jsonl` (chat, titles, sidebar, entity spawn/remove with `etype`, scans, big cubes, knockback, Mark Grab key). Grows huge (~240 MB); delete when done.
- **P5 findings (logs)**: P5 Kuudra = same MagmaCube as P4 (size 30, base maxHp 100000; a 2nd size-30 cube with maxHp Double.MAX is excluded). He appears at 4 holes around center ≈(-103.5, -106.25): E (-75, 12, -104), N (-98, 13, -136), W (-132, 9, -105), S (-105, 11, -76.5); drops from y≈61 at d≈38, slides in to d≈29–30, sits ~100 ticks (5 s), slides out to d≈50, rises, hops to next hole.
- **Peek Tracer**: 0.26.0 drew only within 33 blocks of center → user saw it "sometimes" (gone while he moves, ~40% of P5). **0.26.11: drawn the whole time in lair.** Still depth-tested (hidden behind walls; kept for Hypixel rules).
- **Lair TNT (logs)**: primed TNT spawns at holes, Y 5–14; spawn→remove mostly **91 ticks** (90–93, 990 TNT). User: ground under TNT turns green→yellow→orange→red→explode ("concrete I think", unconfirmed).
- **P5 TNT Timer (0.26.12 → 0.26.13)**: HUD "P5 TNT Timer" shows `TNT 2.3s` only while in lair and the first non-air block straight below you (works mid-air) is lime/green/yellow/orange/red concrete/wool/terracotta; time = nearest (horizontal) `PrimedTnt`, 91 − `tickCount` (own constant; unsure Hypixel syncs `fuse`). Danger-zone gray area flagged; user said build. If HUD never shows over a zone → warning block type is different (log it).
- **Kuudra Reminders (0.24–0.26.10)**: "SWAP TO HOLLOW!" static panel (title only, colors configurable: title/border/background), trigger = 6th supply placed (chat `recovered.*?\(6/6\)`, IQ pattern), Elle "OMG! Great work collecting my supplies!" = fallback; skipped if all 4 armor ids contain `HOLLOW_`. **Open**: another mod's "6/6" text overlaps it (same trigger); options offered: move HUD, shift default, delay ~2s, disable other mod's text — user undecided.
- **2nd Supply Line (0.25.x)**: tracer to IQ safespot (Shop (-87.5, 78, -127.5), X Cannon (-129.5, 78, -114.5), Square (-139.5, 78, -90.5)); destination from own pre spot + party "No <pile>" call via IQ Crate Priority table. IQ only posts 2nd-supply messages for Triangle/X/Slash pre players. Party format `Party > [MVP+] name: msg`. IQ coords Apache-2.0 (`licenses/IQ-Apache-2.0.txt`).
- **IQ reference (build-start countdown)**: on `(6/6)` IQ starts 6200 ms countdown with lag compensation. Not built (user chose no timer).

## Croesus Profit (`features/impl/skyblock/CroesusProfit.kt`)

Per-chest profit preview (no claim tracking).

- Run menu + chest GUIs: profit per chest from "Contents"/"Cost" lore or slots, best = ★, open button green/red. Reroll buttons skipped; unpriced items = 0, "§c?". Croesus main menu lore has no contents → can't alert there. Kuudra run menu recognized title-agnostically (any GUI with chest items + "Contents" lore); 30s dedupe.
- HUDs "Profit List" and "Big Profit Alert" (`utils/render/ScreenAlert`, Flashy Ad / Big Profit, threshold 20M).
- **Pricing** (`utils/ItemPrices.kt`): bazaar → Coflnet lowest BIN (`sky.coflnet.com/api/item/price/<ID>/bin`, 5 min cache); moulberry down. Kuudra armor = lowest BIN, stars ignored. Kuudra keys at shop cost (Infernal 2,328,000 + 80 Corrupted Nether Star equiv., user-given); tier from Cost lore → GUI info item → Default Kuudra Key setting. Crimson Essence bonus: Kuudra pet (Rare 15 / Epic 20 / Legendary 20%, via Odin proxy `hypixel.odtheking.com/get/<uuid>`) + Lava Leech level × 1%. Books named from open button lore.
- **Flashy Ad GIF (0.26.14–0.26.15)**: `utils/render/GifTexture.kt` loads `config/feet/profit.gif` (ImageIO, partial frames composited, max 200 frames, one `DynamicTexture` per frame, file re-checked ~1/s → hot swap). Drawn on both ends of the flashing band, flush between its stripes; title shrinks to fit; no file = old look. User's GIF was named `vernight.gif` → renamed to `profit.gif`. Untested in game.
- Logs `croesus-chest-log.jsonl` and `kuudra-hits-log.jsonl` never analyzed; settings still on, logs grow.

## Navigation (`utils/navigation/`)

- SkyHanni port: `/feetnav` (`/fnav`) search, coords, stop/skip/undo; island graphs from SkyHanni-REPO (MIT) in `config/feet/graphs/`, 24h cache. `/fnav x y z` accepts any Unicode space (U+202F), commas, `x:` labels.

## Send Coords

- Key sends looked-at block `x: X, y: Y, z: Z` to Party/All/Guild chat (Max Distance 100, 1s cooldown).

## Lava Replacement

- Lava drawn as opaque water (everywhere or per island) via `FluidStateModelSetMixin`.

## CPS Counter

- HUD "CPS": left | right, Max, Avg (only seconds with clicks). Resets on world change + `/feet cps reset`.

## Log

- **Pending**: test 0.26.x in game (GUI size, Minecraft font, Hollow panel at 6/6, Peek Tracer whole P5, P5 TNT Timer + warning block type, Flashy Ad GIF, 2nd Supply Line). Decide Hollow vs "6/6" overlap fix. Enable page file.
- **#113–116 (2026-12-02)**: commits `82ab8f1` 0.26.15 + `378650a` 0.26.16 (Minecraft font only, README rewrite crediting Odin as framework origin), pushed. RECAP condensed. TODO.txt left out.
- **#117 (2026-12-02)**: User: SWAP TO HOLLOW text "a little out of box" = shifted right a little. Cause (`ScreenAlert.drawScaled`): x offset `-font.width(text) / 2` counts the 1px gap after the last letter + integer halving → letters ~1–3 screen px right at title scale. **v0.26.17**: offset `-(width − 1) / 2f` (float, visible letters centered); vertical unchanged. Affects every ScreenAlert text (panel, callouts, ads). Built, installed, daemons stopped. Untested in game.
- **#118 (2026-12-02)**: User: white border around Flashy Ad GIF. Cause: `profit.gif` (320×293, 10 frames) has an opaque white background (edges ~96% pure white), not Feet. User picked "erase bg + crop". **v0.26.18** `GifTexture`: per frame, flood fill from the edges over near-white (R,G,B ≥ 230) or clear pixels → transparent (white inside the picture kept), then crop all frames to the union box of visible pixels (width/height updated). Offline check on frame 1: 52,110 of 93,760 px cleared, content 247×278. Light anti-alias fringe may remain (threshold 230). Built, installed, daemons stopped. Untested in game.
- **#119 (2026-12-02)**: **v0.26.19 Kuudra Recorder removed** (user: "remove detect tentacle grab logger"; picked whole module). `KuudraRecorder.kt` deleted (git rm), unregistered in ModuleManager, README entry removed. `config/feet/kuudra-research-log.jsonl` deleted on user OK. Kuudra P5 Timer keeps its own `kuudra-p5-log.jsonl`. Tentacle Zones research ends here (never built). Future TNT warning-block or P5 research needs a new logger. Built, installed, daemons stopped.
- **#120 (2026-12-02)**: **v0.26.20 lair block logger** in Kuudra P5 Timer (under "Record", on): while `inLair`, every `ClientboundBlockUpdatePacket` / `SectionBlocksUpdate` → `{"type":"lair_block",t,tick,pos,block}` and TNT spawns (`ClientboundAddEntityPacket`, `EntityTypes.TNT` — 26.3 constants live in `EntityTypes`, not `EntityType`) → `lair_tnt`; queued on netty thread, appended to `kuudra-p5-log.jsonl` on world change or every 500 lines. Build tripped once (EntityType.TNT) after old jar was already removed → mods briefly had no Feet; fixed + installed 0.26.20. Lesson: only delete old jar after build succeeds.
- **#121 (2026-12-02)**: User: tentacle slam also colors the ground → wants a **danger detector** (TNT + slam), not TNT-only. User picks: **log first, then build**; HUD shows **time left** ("DANGER 1.2s", from measured color-phase timings); **sound** when stepping onto danger ground. Next: user plays 1+ Infernal run, then analyse `lair_block` color sequences (block ids, phase durations, footprint size, link to `lair_tnt`) and replace the TNT-only HUD.

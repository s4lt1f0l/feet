# Feet Mod recap

Current version **0.28.8** (installed; branch `feet-base`, pushed, tracks `origin/feet-base`; last commit `aaf997e` "Feet 0.26.30"; origin = github s4lt1f0l/fet, GitHub says moved to s4lt1f0l/feet, redirect works, remote URL unchanged). Almost everything since 0.18 is **untested in game**.

Commits: `253c90a` 0.4.0 (2026-11-19) · `501842a` 0.21.0 (2026-11-29) · `3e67ae1` 0.22.0 (2026-11-29) · `026ffbb` 0.25.1 (2026-11-30) · `2cbd39a` 0.26.3 (2026-12-02) · `82ab8f1` 0.26.15 (2026-12-02) · `378650a` 0.26.16 (2026-12-02) · `a9b0481` 0.26.20 (2026-12-02) · `aaf997e` 0.26.30 (2026-12-05). All untested in game since 0.25.1.

Each feature below lists findings oldest → newest.

## Base / project

- **CLAUDE.md**: Coding Guidelines (Karpathy; no test suite → verify = compile + in game) + **Hypixel Rules** (through-wall/hidden-info/danger-zone features = gray area → ask user first).
- `TODO.txt` (user's list, **never commit**): open items: "change text for croesus profit", "mute specific player", shuriken on mob HP bar. Hollow reminder, 2nd supply line, P5 TNT timer done.
- **2026-11-19 (v0.4.0)**: Odin stripped to a base (ClickGUI/HUD framework kept, BSD 3-Clause LICENSE kept).
- **Java crashes**: C2 JIT bug in Microsoft OpenJDK 25.0.1 → use Temurin 25.0.5.8.
- **SkyHanni**: full port to 26.3 unrealistic; copy features selectively (LGPL OK by user, licenses in `licenses/` + NOTICE).
- `.gitignore` excludes `replay_pid*.log`, `hs_err_pid*.log`. These JVM crash dumps are never read by anything; safe to delete.
- **2026-12-05**: installed Claude Code plugin `ui-ux-pro-max@ui-ux-pro-max-skill` (user scope, marketplace `nextlevelbuilder/ui-ux-pro-max-skill`). Tooling only, no mod change.
- **Game JVM crashes** (11-30, 12-02 22:20): "insufficient memory ... malloc failed" = Windows commit limit hit. PC has **no page file** (commit limit = 31.6 GB RAM); game -Xmx6016m + leftover Gradle/Kotlin daemons (~5 GB) + VS Code Java + apps. Not Feet code. Advised: enable system-managed page file (user action, admin; 102 GB free on C). Run `gradlew --stop` after builds while the page file is off.
- **Build quirks**: Kotlin daemon flaky (bogus "Unresolved reference" / "Daemon compilation failed") → build with `-Pkotlin.compiler.execution.strategy=in-process`. Corrupted incremental output ("Failed to create MD5 hash ... .class") → delete `build/classes/kotlin` + `build/kotlin`. PowerShell `Set-Content -Encoding utf8` adds a BOM → write `gradle.properties` with `[IO.File]::WriteAllText`. Multi-line commit messages: use `git commit -F <file>` (PS 5.1 mangles here-strings to native args).
- While the game runs the mods jar is locked → old jar can't be deleted; never leave two Feet jars in mods.
- 26.3 API: dyed blocks are `ColorCollection` (`Blocks.CONCRETE/WOOL/DYED_TERRACOTTA.pick(DyeColor.X)`), no `RED_CONCRETE` fields. MC jar for javap: `~/.gradle/caches/fabric-loom/26.3/minecraft-merged.jar`.
- Kotlin incremental cache breaks almost every build → `rm -rf build/classes/kotlin build/kotlin` first. "Unable to delete file build/libs/Feet-x.jar" = stale Gradle daemon → `gradlew --stop`.
- `COMMANDS.md` = in-game command list (/feet, /feetnav=/fnav); update before every push. `/feet ewdebug` removed (0.26.21).
- Claude Code statusLine: `~/.claude/statusline-command.ps1` (model | dir | branch | ctx%), replaced the caveman badge.

## Click GUI / HUD editor

- **v0.19.0 rework**: single centered window (sidebar / module list / settings pane), tokens (`clickgui/theme/Tokens.kt`), widget kit (`clickgui/ui/kit/`), Kuudra category, location badges, toggle toasts, collapsible sections, popovers, search, keyboard nav. "Window State" map; `/feet clickgui` resets it.
- **Fullscreen** setting (default on): 12px margin, rows max 320 wide, labels truncated with "…".
- **HUD editor**: snaps to screen + other HUDs (Shift = free move), corner scale handle, ghosts for toggled-off HUDs, Esc = deselect then back. Only HUDs of enabled modules shown.
- **Font**: Inter (0.22) → Noto Sans Bold (0.26.1) → Noto Sans Regular (0.26.5) → **0.26.16: Minecraft font only** (user). Font setting, `FontChoice`, Noto TTF/json + OFL license + NOTICE entry removed; `utils/ui/GuiFont.kt` kept as thin Minecraft-font wrapper (all menu text calls go through it). Old TTF lesson: Minecraft draws TTF bitmaps unsmoothed → needed one oversample per pixel scale.
- **Click GUI Size (0.26.4–0.26.7)**: whole numbers 1–4 (fractional sizes broke 1px lines + font oversample). Applied on slider release via own `ClickGUI.leftHeld` (vanilla `MouseHandler.isLeftPressed` goes stale when the screen consumes clicks). Auto-shrinks to the largest size where screen ≥ 484×304 virtual px (1080p max 3, 720p max 2); value field shows "4 (3)" via `NumberSetting.note`. Value fields measured with `mc.font` (EditBox draws Minecraft font). Scissor rounds to nearest GUI px.
- **Click GUI 2 redesign plan (2026-12-05, not built)**: `GUI_REDESIGN_PLAN.md` + interactive mockup canvas https://claude.ai/artifact/EzUUYaTk9BnNwqUX5SQeUT (Main = mockup at GUI Size 2, Plan = plan). Ideas: Here now (area-aware view), Starred, inline list toggles, changed-setting dots + reset (`Setting.default`/`reset()` exist), search into settings, area chip/dimming, HUD rows with preview + Move, status bar, pixel visual pass (1 GUI px lines, square knobs, 8x8 icons), new header. 5 phases. Open questions: mint accent default?, open on Here now?, `/feet clickgui` clears stars?, reset-all confirm vs undo toast. ui-ux-pro-max suggested 3D/neon gaming style: rejected (Minecraft font, flat render).

## Etherwarp Aim

- **2026-11-19 (v0.4.0)**: added. Sneak eye height fixed at 1.27.

## Route Guide

- **v0.4–0.7**: waypoints in file order from nearest red; revisit/sub-route/end waypoints; yellow = TELEPORT; Skip Ahead; grouped undo; HUD name + distance.
- **0.26.9**: Route Step HUD only when module enabled + in dungeon.
- Open: purple waypoint pairing rule not done.

## Mob Health Bars
- Invisible mobs: bar hidden only when invisible AND no HP nametag (`MobHealthBars.kt:79`, "Show Invisible" default off). User 12-05: keep it that way (TODO item = done).
(still doesnt work on shuriken)
- **v0.11–0.13**: HP bar/numbers from SkyBlock nametags; Twilight (`ᛤ`) / Shuriken (aqua `✯`) glyph colors.

## Kuudra

- **Research (11-26/27)**: Hypixel sends no debuff info. Ice Spray hit = cone geometry only (30° half-angle from feet, ~7.5 blocks, unverified on Kuudra), freeze 5s, ~5s cooldown. Twilight hit = arrow vanishing at Kuudra, lasts 20s, needs Twilight Arrow Poison in inventory.
- **Kuudra Hit Indicator (0.21.0)**: "Kuudra Hits" HUD (Freeze/Twilight countdowns) + "Kuudra Hit Alerts" callouts with sounds. Record logging removed 0.26.30.
- **Hits log analysis + Record removed (12-05, v0.26.30)**: 8 days, 1526 lines. "hit" = Feet's own guess (cone / arrow vanish), not server truth → log can't prove accuracy. Ice Spray: 980 casts, 294 guessed hits (30%), all hits < 8 blocks (36/36 < 4, 114/116 at 4–6, 144/251 at 6–8, 0 beyond); median 7.4 s between casts; failure chat: "on cooldown for Ns" (29), "mystical force in this chamber" (4, lair), "blocks in the way" (3). Twilight: only Spirit Bow (right click 166, left 1); 297/342 arrows guessed hits (290 with poison), median flight 8 ticks, misses median 14 blocks away. Ping median 224 ms. Record setting + log code + log file deleted (user).
- **Kuudra P5 Timer (0.21.0)**: "End On Detect" hard-coded on (0.26.30: lair teleport → "P5!" immediately). **0.26.31**: Record setting + all JSON logging removed (elle/title/respawn/teleport/jump/tick events); Chat Summary kept. Old `kuudra-p5-log.jsonl` deleted (user). Zero = lair teleport (player to ≈(-101.5, 6, -105.7)). From 77 runs: drop +100, Kuudra rise +97, boss bar 25% +110 ticks.
- **Kuudra Recorder (0.23.0 → removed 0.26.19)**: whole-instance research logger; findings below. Removed on user request with its log; tentacle-grab data never analysed, Tentacle Zones never built.
- **P5 findings (logs)**: P5 Kuudra = same MagmaCube as P4 (size 30, base maxHp 100000; a 2nd size-30 cube with maxHp Double.MAX is excluded). He appears at 4 holes around center ≈(-103.5, -106.25): E (-75, 12, -104), N (-98, 13, -136), W (-132, 9, -105), S (-105, 11, -76.5); drops from y≈61 at d≈38, slides in to d≈29–30, sits ~100 ticks (5 s), slides out to d≈50, rises, hops to next hole.
- **Peek Tracer**: 0.26.0 drew only within 33 blocks of center → user saw it "sometimes" (gone while he moves, ~40% of P5). **0.26.11: drawn the whole time in lair.** Still depth-tested (hidden behind walls; kept for Hypixel rules).
- **Lair TNT (logs)**: primed TNT spawns at holes, Y 5–14; spawn→remove mostly **91 ticks** (90–93, 990 TNT). User: ground under TNT turns green→yellow→orange→red→explode ("concrete I think", unconfirmed).
- **P5 Danger HUD (0.26.22)** replaced the TNT timer (TNT not linked to zones): HUD "P5 Danger" `DANGER 1.2s` from block packets in lair (y < 30): per block phase + server tick; time left = 79 − 16×phase − elapsed; first non-air block below you; "Danger Sound" bass note on stepping onto/appearing danger. Danger-zone gray area accepted by user. P5 Record off, lair logging code removed.
- **Lair log analysis (12-03, 33 lair runs)**: warning blocks are **terracotta**: green → lime → yellow → orange → red, **~16 ticks each**, red → reset after 15 ticks ⇒ zone ≈ **79 ticks (~4 s)**. Reset = original floor (nether_bricks 62%, coal_block 20%, black_terracotta 18%). Overlaps restart a block or set it mid-sequence. Zones y 3–5, median 7.4 blocks from center; lines 2–3 wide (tentacle slams) + discs 5×5–9×9. Primed TNT spawns at holes y 10–14, spawn→remove 91 ticks, **not linked** to zones (only 29/1081 zones have TNT within 4 blocks). y 74–80 updates = arena above, ignore.
- **IQ Kuudra side alert** is IQ's own movable HUD, not a vanilla title; Feet cancels no HUD/packets in Kuudra → only possible conflict is visual overlap with P5 title/Danger HUD.
- **Hits log analysis (12-05, deleted)**: 8 days. "hit" = Feet's own guess, not server truth. Ice Spray 980 casts, 30% guessed hits, all < 8 blocks (100% < 4, 98% 4–6, 57% 6–8, 0 beyond); median 7.4 s between casts; failure chat: "on cooldown for Ns", "mystical force in this chamber" (lair), "blocks in the way". Twilight: Spirit Bow only (right click), 297/342 arrows guessed hits, flight median 8 ticks, misses median 14 blocks away. Ping median 224 ms.
- **Kuudra Reminders (0.24–0.26.23)**: Hollow panel border 1 px, "Hollow Show Border"/"Hollow Show Background" toggles (color 0 = skip fill). "SWAP TO HOLLOW!" static panel (title only, colors configurable: title/border/background), trigger = 6th supply placed (chat `recovered.*?\(6/6\)`, IQ pattern), Elle "OMG! Great work collecting my supplies!" = fallback; skipped if all 4 armor ids contain `HOLLOW_`. **Open**: another mod's "6/6" text overlaps it (same trigger); options offered: move HUD, shift default, delay ~2s, disable other mod's text — user undecided. **0.26.24**: `mc.font.width("§l…")` returns the PLAIN width in game (mod/pack, FruitFul 32x) → `ScreenAlert.textWidth` = stripped width + 1 per letter when §l. **0.26.17**: `ScreenAlert.drawScaled` centers visible letters (`-(width−1)/2f`; old int halving + trailing 1px gap put text slightly right).
- **Build Pile Waypoints (0.26.24 → 0.26.29)**: from 6/6 chat for 6.2 s (IQ build-start countdown) only, box + beam + "Build Here" at IQ pile spot (y 78.4), depth-tested; no pre → nothing. IQ pile coords (`PileConfigLoader`): Shop (-98.5,-113.5), Triangle (-94.5,-106.5), Equals (-106.5,-99.5), Slash (-98.5,-99.5), X Cannon (-110.5,-106.5), X (-106.5,-113.5); ballista center (-102.5,-106.5); hexagon with E/W vertices. **User's build map** (YouTube thumbnail fGdtfVjeWDI, left = east, top = south): each pre builds its **nearest** pile: Equals → IQ "Slash", Tri → IQ "Shop", Slash → IQ "Equals", X → IQ "X"; arrows then converge on the side's middle pile (=/Tri → IQ "Triangle", //X → IQ "X Cannon"), not a rotation (follow-up not built, user choice). IQ's naming pre ↔ same-named pile is wrong for Equals/Tri. IQ's own BuildWaypoints: ArmorStands `PROGRESS:\s*(?:§.)?(\d+)%` ("PROGRESS: COMPLETE" when done), hideable in IQ config Phase Two → "Build Helper".
- **Record Build (0.26.29, default on)**: from 6/6 for 180 s → `config/feet/kuudra-build-log.jsonl`: `start` (pre, pile, own pos), `elle` lines, `stand` (named ArmorStands ≤ 20 blocks from center, on name/pos change, nearest IQ pile + dist), `stand_gone`. **Waiting on** user's run → verify real pile coords vs IQ.
- **2nd Supply Line (0.25.x)**: tracer to IQ safespot (Shop (-87.5, 78, -127.5), X Cannon (-129.5, 78, -114.5), Square (-139.5, 78, -90.5)); destination from own pre spot + party "No <pile>" call via IQ Crate Priority table. IQ only posts 2nd-supply messages for Triangle/X/Slash pre players. Party format `Party > [MVP+] name: msg`. IQ coords Apache-2.0 (`licenses/IQ-Apache-2.0.txt`). Compared with IQ source: priority table, no-pre parser, PreSpot centers/radii, first-spot lock all match. 0.26.27: a call for your own pre locks (later calls ignored, fixed "Equals pre → Square" case); own `[IQ] Shop/X Cannon/Square x:` message (IQ SecondSupplyAlert = where a giant landed, not the priority destination) used only if nobody called; "Debug 2nd Supply" toggle. Feet reads no-pre calls from party chat only, IQ from all chat.
- **IQ reference (build-start countdown)**: on `(6/6)` IQ starts 6200 ms countdown with lag compensation. Not built (user chose no timer).

## Croesus Profit (`features/impl/skyblock/CroesusProfit.kt`)

Per-chest profit preview (no claim tracking).

- Run menu + chest GUIs: profit per chest from "Contents"/"Cost" lore or slots, best = ★, open button green/red. Reroll buttons skipped; unpriced items = 0, "§c?". Croesus main menu lore has no contents → can't alert there. Kuudra run menu recognized title-agnostically (any GUI with chest items + "Contents" lore); 30s dedupe.
- HUDs "Profit List" and "Big Profit Alert" (`utils/render/ScreenAlert`, Flashy Ad / Big Profit, threshold 20M).
- **Pricing** (`utils/ItemPrices.kt`): bazaar → Coflnet lowest BIN (`sky.coflnet.com/api/item/price/<ID>/bin`, 5 min cache); moulberry down. Kuudra armor = lowest BIN, stars ignored. Kuudra keys at shop cost (Infernal 2,328,000 + 80 Corrupted Nether Star equiv., user-given); tier from Cost lore → GUI info item → Default Kuudra Key setting. Crimson Essence bonus: Kuudra pet (Rare 15 / Epic 20 / Legendary 20%, via Odin proxy `hypixel.odtheking.com/get/<uuid>`) + Lava Leech level × 1%. Books named from open button lore.
- **Flashy Ad GIF (0.26.14–0.26.15)**: `utils/render/GifTexture.kt` loads `config/feet/profit.gif` (ImageIO, partial frames composited, max 200 frames, one `DynamicTexture` per frame, file re-checked ~1/s → hot swap). Drawn on both ends of the flashing band, flush between its stripes; title shrinks to fit; no file = old look. User's GIF was named `vernight.gif` → renamed to `profit.gif`. Untested in game. **0.26.18**: white background touching the edges (R,G,B ≥ 230) flood-filled to transparent, then frames cropped to visible content (user's GIF has opaque white bg; frame 1: 56% cleared → 247×278).
- **Alert styles (0.26.28)**: MONEY_RAIN (number counts up 0.8 s), GLITCH, NEON (pink #FF4FD8 / cyan #4FE8FF), RANDOM (no repeat); "Alert Sound Type" (`AlertSound` enum); title = top item of the triggering chest (max unitPrice×amount), number = chest profit, fallback chest name.
- Log `croesus-chest-log.jsonl` never analyzed; setting still on, log grows.

## Navigation (`utils/navigation/`)

- SkyHanni port: `/feetnav` (`/fnav`) search, coords, stop/skip/undo; island graphs from SkyHanni-REPO (MIT) in `config/feet/graphs/`, 24h cache. `/fnav x y z` accepts any Unicode space (U+202F), commas, `x:` labels.

## Send Coords

- Key sends looked-at block `x: X, y: Y, z: Z` to Party/All/Guild chat (Max Distance 100, 1s cooldown).

## Lava Replacement

- Lava drawn as opaque water (everywhere or per island) via `FluidStateModelSetMixin`.

## CPS Counter

- HUD "CPS": left | right, Max, Avg (only seconds with clicks). Resets on world change + `/feet cps reset`.

## Log

- **Pending**: user plays a Kuudra run with Record Build → analyse `kuudra-build-log.jsonl` (pile coords). Test 0.26.x in game (GUI size, font, Hollow panel, Peek Tracer, P5 Danger HUD, Flashy Ad GIF, profit alert styles, 2nd Supply Line, Build Pile Waypoints). Decide Hollow vs "6/6" overlap fix. Enable page file.
- **#139 (2026-12-05)**: commit `aaf997e` 0.26.30 pushed (0.26.21–0.26.30). COMMANDS.md committed. RECAP condensed. TODO.txt and .vscode/ left out.

## Rift (0.27.0, ported from SkyHanni, all untested in game)

- New **Rift** category (package `features/impl/rift`). Data from SkyHanni-REPO constants via `utils/SkyHanniRepo.kt` (cache `config/feet/repo/`, 24h, loaded once per session). NOTICE updated. User choices: separate modules, everything **depth-tested** (no through-wall), repo download.
- **Dance Room Helper**: room AABB (-260..-267, 32..40, -110..-102); success sound `block.note_block.bass` pitch 0.6984127/0.52380955 vol 1 → next move + 1s countdown; failure = burp vol 0.8 or levelup pitch 1.8412699 → reset. Hide Players / Hide Original Title (cancels title packets).
- **Mirrorverse Parkour**: Lava Maze (size 1, det 1), Upside Down (offset -1,-1,-1, size 2, det 2), Tubulator (size 1, det 2, only in room AABB). Reset chats "EEK! THE LAVA OOFED YOU!" / "OH NO! THE LAVA OOFED YOU BACK TO THE START!". `ParkourCourse` = port of SkyHanni ParkourHelper.
- **Hide players**: new `RenderEntityCheckEvent` + `EntityRenderDispatcherMixin` (shouldRender HEAD). Real player = RemotePlayer with UUID v4.
- **Crux Talisman**: HUD from `CRUX_TALISMAN*` lore every 2s, hidden in Mirrorverse (scoreboard area).
- **Enigma Souls**: click soul in "…Enigma Souls" menu to track (area from "To Rift Guide ➜ <area>" lore); untrack on "SOUL! You unlocked…" within 8 blocks. Not ported: slot-31 "Toggle Missing" item, pathfinder.
- **Vampire Slayer**: only in Stillgore Château/Oubliette; boss tracked on `ServerboundAttackPacket` (player name "Bloodfiend …"); steak = nametag `Bloodfiend .* n/n❤ ҉`; TWINCLAWS stand within 5 → title (5s cooldown, delay setting); Ichor/Spring = head skull texture hashes (c0340923… / 77f7a7bc…); wither spawn sound deduped per server tick. Boss "highlight" = box (SkyHanni tints the entity).

## Volcano Alert (0.27.0, untested)

- `features/impl/skyblock/VolcanoAlert.kt`: Crimson Isle, reads tab line `Volcano Explosivity: <level>` each second; ScreenAlert callout "CATACLYSMIC!" + explosion sound on join if already cataclysmic and on change. Tab text format assumed (user confirmed name), not verified in game.

## Reference: SkyBlock Item List search (OperationPotato/ItemList, 12-05)

- Query lowercased; `|` = OR, `&` = AND, `#ID` = SkyBlock id prefix, leading `@category ` (Attributes/Enchants/Items/Mobs/NPCs/Pets/Potions/Runes/All/Custom) = category filter. Text part = substring of name OR joined lore, or every word anywhere in name+lore; optional fuzzy (Levenshtein, 1 typo ≤5 chars, 2 above). For "Cubism VI": `@enchants cubism vi`. No Feet code change.
- REI search (shedaniel/RoughlyEnoughItems `Argument.java`): split on `|` (OR), then terms by spaces or `"quoted phrase"` (AND); prefixes `@`mod `#`tooltip `$`tag `*`id, `-` negates, `r/regex/`; plain term matches name, and tooltip too by default (tooltip mode ALWAYS). Phrase with space: `"cubism vi"`; prefix goes inside quotes (`"#cubism vi"`).

## Item List (0.28.0, untested in game)

- User: NEU-REPO data, panel + REI search + recipes, price on hover. ItemList (OperationPotato) has **no license** → not copied; REI search (MIT) + NEU-REPO (MIT) credited in NOTICE.
- `utils/itemlist/NeuRepo.kt`: GitHub master zip (~22 MB, 9010 items) cached `config/feet/neu-repo/repo.zip`, sha check (api.github.com commits, `Accept: application/vnd.github.sha`) at most every 6h; parses `*/items/*.json` from zip. Recipe types: crafting grid A1..C3 (letter = row, assumed), forge, npc_shop (on NPC item), trade, drops (mob items), katgrade. Indexes recipesFor/usagesOf.
- `NeuStacks`: modern item from nbt `ItemModel:"minecraft:x"` (7177 items); `hypixel_skyblock:` models (1333) only applied if the resource pack provides `items/<path>.json`; else 1.8 id+damage mapping (skull:3 → player_head etc.); skull texture from `Value:"..."`, glint from `ench:[`, leather color.
- `ItemSearch` (REI grammar): `|` OR, spaces AND, `"phrase"`, `#` lore, `@` rarity/type line (REI's @mod repurposed), `*` id, `r/regex/` on name, `-` negate (excluded if field contains; REI's own quirk not copied). Enchanted books searchable by enchant line ("Cubism VI").
- `ItemList` module (Skyblock): panel right of container screens (not creative), EditBox via Fabric `Screens.getWidgets`; focused box swallows keys (stops E closing inventory); scroll/header arrows page; left-click recipe, right-click usages; R/U keys on hovered panel item or inventory slot (`itemId`). `RecipeScreen`: one recipe per page, Esc/Backspace back, arrows/scroll page. Opening RecipeScreen over a chest replaces the screen without close packet (returns to same screen object).
- Build quirk again: Kotlin daemon "BuildToolsApiCompilationWork" failure → `gradlew --stop` + delete build/classes/kotlin, build/kotlin.
- **Crash 12-05 16:46 (0.28.0, startup)**: `EntityRenderDispatcherMixin` Invalid descriptor: `shouldRender(E, Frustum, double, double, double, float)` has a trailing float (partialTick) the handler lacked. Fixed 0.28.1. Lesson: copy the full javap signature into @Inject handlers.
- **0.28.2 (user feedback: no hover tooltip, can't search inventory, can't set per-row count)**: tooltip queued in Fabric `ScreenEvents.beforeExtract` (setTooltipForNextFrame in afterExtract is too late — the screen consumes the deferred tooltip at the end of its own extract). New "Search Inventory" (dims non-matching slots, `ItemSearch.matchesStack`) and "Columns" (0 = fill) settings. In game 0.28.1: panel + repo download + clicks worked (log shows recipe lookups).
- **Code review 12-05 (0.28.2; items 1-5 fixed in 0.28.3, 6-8 left as is by user)**: (1) R/U keys swallow typing in other text fields (anvil rename) while hovering an item; (2) Fabric `afterExtract` wraps the whole `extractRenderStateWithTooltipAndSubtitles` call (GuiMixin) → panel icons + inventory dimming drawn on top of tooltips (likely; unverified in game); (3) parallel NEU loads (Reload Repo during first load) share `repo.zip.tmp`; (4) failed NEU load never retried until Reload; (5) `SkyHanniRepo.requested` HashSet touched from IO + client threads; (6) Crux % = sum kills/(n·100), wrong for cruxes not needing 100 (SkyHanni quirk); (7) Search box width fixed at screen init (Columns change needs reopen); (8) RecipeScreen from a chest swaps screen without close packet, stale if server closes the chest meanwhile. Layout overflow checked: max drops 26, forge 7, npc cost 8, kat 4 → fits.
- **0.28.3 fixes**: R/U skipped when the screen's focused widget is an EditBox (anvil); panel drawn in Fabric `afterBackground` (under container + tooltips), slot dimming via new `GuiEvent.RenderSlotPost` (mixin TAIL of `extractSlot`, slot-local coords); NEU load guarded by AtomicBoolean + retry 60s after failure; `SkyHanniRepo.requested` concurrent set.
- **0.28.4** (built, NOT installed: game locked 0.28.3): Item List panel + search bar right-aligned to the screen edge; ⚙ inside the bar's right end opens ClickGUI on Item List (`ClickGUI.selectModule` + new `ClickGUI.returnTo` → closing goes back to the inventory). Gear tooltip queued in beforeExtract.
- **Lava maze "shows nothing" (12-05)**: config saved 17:12:35 (after entering Mirrorverse) has `Mirrorverse Parkour` **enabled: false** → module was off. User's chat "OH NO! THE LAVA OOFED YOU BACK TO THE START!" = SkyHanni's **Upside Down Parkour** reset text, not Lava Maze ("EEK! THE LAVA OOFED YOU!"). Path only starts when standing on the first platform (within 1–2 blocks, on ground), like SkyHanni.

## Last Breath Alert (0.28.5, untested in game)

- `features/impl/nether/LastBreathAlert.kt` (Kuudra category). User choices 12-05: **local chat only** (`modMessage`, nothing sent; auto-send on event = against Hypixel rules), Kuudra only, hit + miss messages, running hit count `x1, x2, ...` reset after "Reset After" seconds idle (default 10, setting 1–60).
- Shot = `ServerboundPlayerActionPacket` RELEASE_USE_ITEM while main hand itemId contains `LAST_BREATH` (id assumed, unverified). Arrow = arrow entity spawned ≤4 blocks from eyes within 6 ticks of release (one arrow per shot). Hit = arrow removed within 3 blocks of Kuudra hitbox (same guess as Twilight); removed farther or not removed within 5 s = miss.
- Messages: "§aLast Breath hit Kuudra §fx N" / "§cLast Breath missed".
- **0.28.6 Record (default on)**: `config/feet/last-breath-log.jsonl`, Kuudra only, window = Last Breath packet (item id contains `LAST_BREATH` OR name contains "Last Breath") until 40 ticks / 20 ticks after its arrows are gone. Types: `packet` (USE_ITEM / PUNCH / player action + itemId + name), `arrow_spawn` (≤6 blocks, ≤10 ticks after packet; `data` vs `player` id = owner check, dt, speed), `arrow_remove` (flight, last pos, speed, kuudraDist), `arrow_lost`, `sound` / `sound_entity` (all sounds in window; user: **ferocity proc makes a sound on hit** → candidate hit signal), `stand` (named armor stands ≤6 from Kuudra box or arrow), `boss` (bar progress), `chat`, `result`. **Waiting on** user's runs → analyse.
- Log does not depend on the fero sound: records ALL sound packets in the shot window. Muted Minecraft volume still logs (packets arrive); a Hypixel-side sound toggle would stop them being sent.
- **0.28.7 Party Chat** (default off): user chose auto-send to party despite Hypixel rule (warned, ban risk accepted). `pc Last Breath hit Kuudra xN` / `pc Last Breath missed xN` (miss streak, resets on hit; counters keep text unique since Hypixel blocks identical consecutive messages), max 1 per second (extra dropped). Local message also shows miss streak.
- 0.28.7 Party Chat included in 0.28.8 (installed).
- **P5 Danger HUD edge fix (0.28.8)**: user: standing at the edge of a danger block showed no HUD. Cause: `dangerTicksLeft` checked only the column under the player center. Now checks every column under the hitbox (0.6 wide → up to 4 columns, 1e-3 inset so flush edges do not count the neighbor), lowest time left wins. Danger Sound uses the same check. Untested in game.
- **0.28.9 (user)**: misses ignored: no local/party message, no miss counter; only hits shown/sent (`x N`, reset after idle). Misses still written to the log as `result hit:false`. Built, NOT installed: game running locked 0.28.8.

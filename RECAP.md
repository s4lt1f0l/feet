# Feet Mod — Project Memory

- **Current Version**: **0.28.33** (built + installed; almost everything since 0.25.1 is **untested in game**)
- **Repo / Branch**: `feet-base` → `origin/feet-base` (`github.com/s4lt1f0l/feet`), last commit `5cff24b` (0.28.9, 2026-12-05)
- **User TODOs** (`TODO.txt`, **never commit**): change text for Croesus profit, mute specific player, shuriken on mob HP bar

---

## Base, Environment & Build Rules

- **Guidelines (`CLAUDE.md`)**:
  - Verification = compile + in-game test.
  - **Hypixel Rules**: Through-wall, hidden-info, or danger-zone features are gray-area → **ask user first**.
  - Never commit `TODO.txt` or `.vscode/`. Update `COMMANDS.md` before every push.
  - Forked from Odin (BSD 3-Clause). Selective ports credited in `licenses/` + `NOTICE`: SkyHanni (LGPL, `SkyHanniStudios/SkyHanni(-REPO)`), IQ (Apache-2.0), NEU-REPO / REI (MIT), SkyOcean (`meowdding/SkyOcean`, MIT code only; `meowdding-repo` MIT).
- **JDK & JVM Memory**:
  - Use **Temurin 25.0.5.8** (Microsoft OpenJDK 25.0.1 has a C2 JIT crash).
  - PC has no page file (31.6 GB commit limit) and game uses `-Xmx6016m` → always run `gradlew --stop` after builds.
  - Running Minecraft locks the mod jar → close game before installing; never leave two Feet jars in `mods/`.
- **Gradle / Kotlin Workarounds**:
  - MD5 hash error / Internal Compiler Error / stale incremental cache (`Unresolved reference`) → `gradlew --stop`, delete `build/classes` + `build/kotlin`, rebuild with `--no-daemon` (or `-Pkotlin.compiler.execution.strategy=in-process`).
  - PowerShell UTF-8 without BOM: `[IO.File]::WriteAllText(...)`. Multi-line commit: `git commit -F <file>`.
- **MC 26.3 API Quirks**:
  - Dyed blocks: `ColorCollection` (`Blocks.CONCRETE.pick(DyeColor.X)`).
  - Dyeable items: `ItemTags.DYEABLE` removed → use `CAULDRON_CAN_REMOVE_DYE`.
  - MC jar for `javap`: `~/.gradle/caches/fabric-loom/26.3/minecraft-merged.jar` — always copy full `javap` signatures for Mixins.
  - Custom `Screen` widgets: `super.extractRenderState` draws widgets; always draw custom panel backgrounds **before** calling `super.extractRenderState` or widgets (e.g., `EditBox`) will be hidden.

---

## Click GUI & HUD Editor

- **Core Architecture**: Single centered window (460×280 GUI px; `Tokens.kt`, `clickgui/ui/kit/`, `Window.kt`), **Minecraft font only** (`GuiFont.kt`), fullscreen default on, `/feet reset clickgui`, `ClickGUI.returnTo` (used by Item List ⚙).
- **GUI Size**: Integers 1–4, applied on mouse release via custom `leftHeld` (vanilla `isLeftPressed` goes stale); auto-shrinks below 484×304 virtual px per step.
- **HUD Editor**: Snaps to screen and other HUDs (`Shift` = free), corner scale handle, ghosts for disabled HUDs (enabled modules only).
- **HUD Preview Pose Stack Fix (0.28.11)**:
  - `Matrix3x2fStack` max depth is **16** (nested `UiNode`s + fractional 0.5x `pushPixelSnap` + `ScreenAlert` overflows it → permanent screen freeze).
  - Always draw HUD previews via `Overlay.defer` after the UI tree with `scissorStack.peek()` clip and `try/finally` pose push/pop. Size from the preview's own draw (`previewWidth/Height`), not live `hud.width`.
- **Click GUI 2 Redesign (`GUI_REDESIGN_PLAN.md`, mockup `EzUUYaTk9BnNwqUX5SQeUT`)**:
  - 0.29.0–0.29.1 reverted to `5cff24b`. If rebuilt, implement ideas **10 (header), 9 (pixel visual pass — NO pixel icons except Settings), 5 (search in settings), 3 (inline toggle), 7 (HUD rows)** using flat rendering and Minecraft font.

---

## Features & Current Implementation State

### Kuudra
- **Module Renames & Merge (0.28.15)**: Dropped "Kuudra" prefix → **Hit Indicator**, **P5 Timer**, **Reminders** (`ModuleConfig.RENAMED` migrates old saves). Last Breath merged into Hit Indicator (`Last Breath`, `Last Breath Reset After`, `Last Breath Party Chat`, `Last Breath Text` default `Last Breath hit Kuudra x{n}`).
- **Hit Indicator (0.28.21–0.28.23)**:
  - Ice Spray: ~7.5 block cone guess, 5s freeze. Twilight: Spirit Bow arrow vanishing at Kuudra, 20s.
  - Last Breath: Creates `LbShot` on `RELEASE_USE_ITEM`; tracks all arrows spawning 0–14 ticks after release within 4 blocks of eye (filters out other players via `ClientboundAddEntityPacket.getData()`). Hit = last pos ≤3 blocks from Kuudra box OR `box.clip(prev→pos)` OR `box.clip(pos→pos+vel×2)` (max 1 hit/shot). Party messages queued in `lbPartyQueue` (1s spacing).
- **Record Hitbox (0.28.16, default on)**: Logs lair sounds, attacks/swings (`ServerboundAttackPacket` / `ServerboundPunchPacket`), and Kuudra box to `config/feet/kuudra-hitbox-log.jsonl` to verify Last Breath hit detection (previous 41 runs had 0 `LAST_BREATH` rows).
- **P5 Timer & Danger HUD (0.28.8)**:
  - Zero = lair teleport `(-101.5, 6, -105.7)` (drop +100t, rise +97t, 25% boss bar +110t).
  - Kuudra MagmaCube: size 30, maxHp `100000` (ignore `Double.MAX` cube). Holes: E `(-75,12,-104)`, N `(-98,13,-136)`, W `(-132,9,-105)`, S `(-105,11,-76.5)`.
  - Danger HUD: Terracotta cycle ~79 ticks (16t/color, y 3–5), checks all columns under player hitbox + Danger Sound.
- **Reminders & Build Pile Waypoints (0.28.14)**:
  - `SWAP TO HOLLOW` panel on chat `recovered.*?\(6/6\)` (skipped if wearing Hollow).
  - Build waypoints appear 6.2s after `6/6` at verified stand coords (y 78.15): Shop `(-98, -112.93)`, Slash `(-98, -99.07)`, X `(-106, -112.93)`, Equals `(-106, -99.07)`, Triangle `(-94, -106)`, X Cannon `(-110, -106)`.
  - 2nd Supply Line: Tracer to IQ safespots (`Shop (-87.5,78,-127.5)`, `X Cannon (-129.5,78,-114.5)`, `Square (-139.5,78,-90.5)`) via crate priority table, party chat only.

### Croesus Profit (0.28.11–0.28.12)
- Profit calculated from Contents/Cost lore (best = `★`), Bazaar → Coflnet LBIN (5m cache), Kuudra pet + Lava Leech essence bonus, Flashy Ad GIF (`config/feet/profit.gif`).
- Key cost parsed strictly from chest Cost lore (opened chests = 0 cost).
- Fixes in 0.28.12: `stripStars` for single armor items (`✪✪✪✪✪`), Vitality books mapped to old bazaar IDs (`MANA_VAMPIRE`, `STRONG_MANA`, `HARDENED_MANA`, `FEROCIOUS_MANA`), Dusty Travel Scroll mapped to `NETHER_FORTRESS_BOSS_TRAVEL_SCROLL`, profit waits until reward slots ≥ `ChestRewards.contentsCount`.

### Skyblock, SkyOcean Ports & Item List
- **Lore Info (0.28.24)**: Adds tooltip lines for `baseStatBoostPercentage` (`Item Quality: N/50`), `item_tier` (`Tier: N/10`), and hidden `DYED_COLOR` (`█ Color: #RRGGBB`).
- **Dye Preview (0.28.25–0.28.28)**: `/feet dye`. Uses SkyOcean `dyes.json` (31 animated, 42 static) + NEU helmet skins (~160 skins, filtered by worn/selected helmet via lore target parsing).
  - Mixins: `HumanoidMobRendererMixin` (`getEquipmentIfRenderable`) & `LivingEntityRendererMixin` (`extractRenderState`).
  - Rules: Dyes apply only to `CAULDRON_CAN_REMOVE_DYE`; skinned helmets cannot take dye (picking a skin clears helmet dye, dye grid locks on skinned helmet, "Apply to full set" skips skinned helmet).
- **Ultra Rare Book Alert (0.28.19)**: Scans `Superpairs (<tier>)` slots for `ULTRA-RARE BOOK!` or `ExperimentationTable.json` `ultra_rare_rewards` → purple callout over GUI + title + dragon growl + local chat.
- **Item List (NEU-REPO)**:
  - REI search syntax; double-clicking (<250ms) search bar toggles `Search Inventory` (yellow outline); inventory search also matches dungeon quality/tier (must quote, e.g. `"quality: 50"`).
  - Tooltips (0.28.17 / 0.28.20): Bazaar Buy Order (`sell_summary[0]`) + Sell Order (`buy_summary[0]`), or Coflnet LBIN; `Pet Prices` adds Lvl 1 & Lvl 100 LBINs.
- **Mob Health Bars (0.28.15 / 0.28.18)**: Twilight `ᛤ` / Shuriken `✯` always on; invisible mobs hidden unless HP nametag exists. **Record Nametags** (default on) logs nametag segments + Shuriken throws to `config/feet/nametag-log.jsonl`.
- **Dungeon / Rift / Misc**:
  - Etherwarp Aim (sneak eye height `1.27`), Route Guide (file order from nearest red, yellow = TELEPORT, Skip Ahead, dungeon-only HUD).
  - `/feetnav` (`/fnav`, SkyHanni-REPO graphs), Send Coords, Lava Replacement (`FluidStateModelSetMixin`), CPS Counter, Volcano Alert (`CATACLYSMIC`).
  - Rift: Dance Room, Mirrorverse Parkour, Hide Players (UUID v4 `RemotePlayer`), Crux Talisman HUD, Enigma Souls, Vampire Slayer.

---

## Pending & Open Items

1. **In-game testing**: Verify 0.26–0.28.28 changes (HUD preview fix, Pile Waypoints, module renames/LB merge, Croesus fixes, Superpairs Ultra Rare Alert, Pet Prices, Lore Info, Dye Preview search box & skin filtering).
2. **Data collection**:
   - Run Kuudra with `LAST_BREATH` → analyze `config/feet/kuudra-hitbox-log.jsonl` to validate LB hit accuracy.
   - Hit mobs with Shuriken → analyze `config/feet/nametag-log.jsonl` to fix Shuriken indicator glyph/color matching.
3. **Open decisions**:
   - Decide how to handle Kuudra Reminders `SWAP TO HOLLOW` overlapping another mod's `"6/6"` HUD text.
   - Route Guide purple waypoint pairing.
   - Enable Windows page file to prevent JVM out-of-memory crashes.
4. **RECAP audit (12-07)**: vs committed RECAP (HEAD `5cff24b`, 27 KB) the current one (9 KB) keeps ~40–45% of facts. Lost, worth restoring: user's Hypixel-risk decisions (LB party auto-send accepted, P5 danger zone accepted, Rift depth-tested only), Peek Tracer, IQ pile naming wrong for Equals/Tri, tooltip must be queued in `ScreenEvents.beforeExtract`, ItemList (OperationPotato) has no license, code-review items 6–8 left as-is, Kuudra key shop cost, LB miss messages off (0.28.9). Old text: `git show 5cff24b:RECAP.md`.
## Last Breath far-shot fix (0.28.29–0.28.30, 12-07, built + installed, untested)
- User: far LB shots not detected. Hitbox log had no arrow data (sounds only, lair only; 112 lines with LB held) → couldn't confirm cause from data.
- Likely causes: (a) remove packet arrives ~ping after server hit, client arrow has flown past Kuudra → last-pos check fails; (b) server stops tracking far arrows → removed far away.
- Geometry now: hit if client arrow crossed box (inflate 0.5) on ANY tick, or last pos ≤3 from box, or forward sim (drag 0.99, grav 0.05, stops at blocks) reaches box within ping/50+3 ticks (60 ticks if removed >40 blocks from you).
- **Fero sound (user idea, user: below 100 fero, chose sound OR geometry)**: hit if `entity.iron_golem.attack` or `entity.zombie.break_wooden_door` (pitch ~1.33) plays ≤3 blocks from your feet while a LB arrow of the latest shot is flying or ≤10 ticks after one vanished. Log: iron_golem.attack 22,680 rows, ~73% within 3 blocks of feet, pitch 1.4–1.6.
- Logging (Record Hitbox, now public `KuudraP5Timer.recordHitbox`): `lbArrow` line per removed LB arrow (result/ticks/pos/vel/distPlayer/distBox/crossed/ping), `lbFero` line per sound hit → check after runs.

## Lore Info merged into Item List (0.28.31, installed in 0.28.32; untested)
- `LoreInfo.kt` deleted; settings `Dungeon Quality` / `Dye Hex` + tooltip code now in `ItemList` (show only while Item List enabled). `ModuleConfig.load` migrates saved "lore info": copies both setting values; if Lore Info was off, both set false; never touches Item List's on/off.

## Record Hitbox log findings (12-07; 154,372 sound rows, 12-05 23:51 → 12-07 10:07, ~7 sessions)
- No `lbArrow`/`lbFero` rows yet (0.28.30 not played). Only 112 rows with LAST_BREATH held → no LB data.
- Client Kuudra box always 15.6×15.6 (half-width 7.8).
- `entity.arrow.hit` (38,589; every player's arrows): 10,310 inside client box, mostly 2–6 blocks deep; within 12 blocks of center, hit points cluster at radius 0–6 (median 4.6) and 3–8 blocks above his feet, dropping at r 6–8. If real hits were on the client box surface they'd cluster at r 6–7.8 → server hit area looks **smaller** than the client box (or Hypixel plays the sound deeper). Not proven. Outside the box no peak near the surface (0.5–6 flat ~400–650 per 0.5) → no sign of a bigger hitbox.
- Implication: LB "crossed"/"near" checks use the full client box (+0.5 / +3) → grazing shots on the outer edge may count as false hits.
- Fero (`iron_golem.attack`) 1,660 rows within 10 ticks of an attack packet on Kuudra, 98% Terminator; eyeToBox median 1.4, p90 4.3 (measured at sound time, Kuudra moves). Melee/left-click needs client raytrace, so it can't reveal a larger hitbox.
- **Suggestions given (12-07)**: (1) collect LB runs on 0.28.30+ then calibrate; (2) shrink LB/Twilight hit test to measured region after data; (3) cut Record Hitbox to LB lines + arrow.hit near Kuudra (log 101 MB, ~50 MB/day); (4) use fero `lbFero` as ground truth to tune geometry. Waiting on user choice.
- **0.28.32 built + installed (untested)**: (#4) Record Hitbox now logs only `entity.arrow.hit` within 12 blocks (horizontal) / y −3..+19 of Kuudra in P5, plus LB lines; old 101 MB log trimmed to those rows (13,560 rows, 9 MB; other sounds deleted, findings above). (#2) new `lbShot` line per LB shot: `arrows`, `geo` (first arrow-check reason or null), `fero` (sound/dist/ticks/flying or null), `counted`, `ping`; fero now recorded even if geometry already counted the hit. Written when all arrows gone + 10 ticks, at 100 ticks, or on next shot. Dye Preview "Preview only…" header note removed.
- **Next**: after LB runs, compare `geo` vs `fero` per shot: fero but geo null → arrow check too strict (far shots); geo but never fero on edge shots → too loose → shrink hit area (#3).
- **Startup break (0.28.32, 12-07)**: game stuck loading: "Couldn't find source for FRAGMENT shader (feet:core/round_rect_textured)" → resource packs reset, no screen. Source file fine; stale Gradle `build/resources` missed it, so jar lacked it. Fix: `rm -rf build/resources` + rebuild (verified in jar). Lesson: after a startup shader/asset error, check jar contents vs src. Fixed jar installed. Resource packs restored in options.txt (FruitFul 32x JASJ + Clear GUI's, from previous log's ResourceManager list); backup `options.txt.bak-feet`.
- **0.28.33 (12-07, installed, untested)**: Hit Indicator new HUD "Arrow Poisons": Twilight (`TWILIGHT_ARROW_POISON`) + Toxic (`TOXIC_ARROW_POISON`) counts from inventory slots 0–35, icon rows (NEU stack icons, 0 = greyed), yellow outline + ▶ on the one the next arrow uses. User rule: first in inventory order (hotbar 1–9, then main inv) — unverified Hypixel behaviour. Kuudra only via existing "Only In Kuudra". Build again hit bogus "Unresolved reference" → clean build/classes/kotlin + build/kotlin + build/resources (always verify shaders in jar).

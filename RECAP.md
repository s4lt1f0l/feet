# Feet Mod — Project Memory

- **Current Version**: **0.36.2** (built + installed 2026-12-15, not committed: Timecharm Guide stage 3). Last commit 0.36.1 (`d8f4bac`; 0.36.0 and 0.36.1 not pushed). Almost everything since 0.25.1 is **untested in game**.
- **Repo / Branch**: `feet-base` → `origin/feet-base` (`github.com/s4lt1f0l/feet`); pushed up to `3050f6e` (0.35.2, 2026-12-15). Update `COMMANDS.md` before a push.
- **User TODOs** (`TODO.txt`, **never commit**): mute specific player.
- Older detail (stats, coords, history): `git show 5cff24b:RECAP.md`, `git show 6359de1:RECAP.md`, `git show 62ae1ce:RECAP.md`

---

## Base, Environment & Build Rules

- **Versioning**: PATCH +1 per installed build; MINOR +1 (PATCH 0) for new module / merge / rename / rework / config migration; 1.0 after core modules tested. 0.29.0–0.29.1 numbers reused (reverted GUI redesign never committed).
- **Rules**: verify = compile + in game. Hypixel: through-wall / hidden-info / danger-zone = gray area → ask first. Never commit `TODO.txt` / `.vscode/`. Update `COMMANDS.md` before every push.
- **Agent config**: root `AGENTS.md` (auto-loaded from CWD up to repo root; files in `agents/` are not). `agy` CLI (`~/.gemini/antigravity-cli/settings.json`, protected from agent edits, or `/config`): `"toolPermission": "always-proceed"` confirmed official; `"colorScheme"` presets only (`"terminal"` inherits host terminal foreground/ANSI colors, plus `"dark"`, `"tokyo night"`, `"solarized dark"`, etc. — no per-role custom hex). `cavecrew` plugin specs live in `~/.gemini/antigravity-cli/plugins/caveman/agents/cavecrew-{investigator,builder,reviewer}.md` (register via `define_subagent` when `/caveman:cavecrew` is active).
- **Skills (global, 2026-12-15)**: `brainstorming` + `writing-plans` (`obra/superpowers`) for new modules; their test / auto-commit / subagent steps yield to `AGENTS.md`. Timecharm guide plan = `docs/TIMECHARM_GUIDE_PLAN.md` (rewritten 2026-12-15, see Pending).
- **User's Hypixel-risk decisions**: Last Breath party auto-send accepted (default off); P5 danger zone HUD accepted; Rift features depth-tested only; Party Commands auto replies + auto requeue accepted.
- **Licenses**: Odin (BSD 3-Clause). Credited in `licenses/` + `NOTICE`: SkyHanni (LGPL), IQ (Apache-2.0), NEU-REPO / REI (MIT), SkyOcean (MIT code only; `meowdding-repo` MIT). ItemList (OperationPotato) has **no license** → never copy its code. Devonian (Synnerz) is **GPL-3** → ideas only, no code.
- **JDK / memory / install**: Temurin 25.0.5.8 (MS OpenJDK 25.0.1 C2 JIT crash). No page file (31.6 GB commit limit), game `-Xmx6016m` → `gradlew --stop` after builds. Running game locks the mods jar → test lock via PowerShell `[IO.File]::Open(path,'Open','ReadWrite','None')` (`tasklist` window-title grep misses the game); never leave two Feet jars in `mods/`, build only while locked and install when closed/asked.
- **Startup crashes**:
  - Never build `ItemStack` in a module's field init (`Components not bound yet` NPE in `ModuleManager.<clinit>`) → use `by lazy`.
  - Non-Feet startup race: NoammAddons `AutoMixinDiscovery` can hit `ClassCircularityError kotlin/text/StringsKt` when packdisabler's `HypixelPackLoader` loads classes concurrently (no Feet frames → relaunch).
- **Build quirks**: bogus "Unresolved reference" / "Daemon compilation failed" / MD5 / FileNotFound `.class` → `gradlew --stop`, delete `build/classes/kotlin` + `build/kotlin` (+ `build/resources`), rebuild `--no-daemon`. Kotlin incremental-cache close errors after compile are harmless if `.class` is in jar. Leftover `build/libs/*.tmp` → remove jars + tmp. Stale `build/resources` once dropped `round_rect_textured.fsh` → **check 3 `.fsh` in jar after clean builds**. PS UTF-8 no BOM: `[IO.File]::WriteAllText`. Multi-line commit: `git commit -F`.
- **Resource packs** (if MC resets them): `options.txt` `resourcePacks:["vanilla","fabric","file/! §3FruitFul §8[§f32x§8] [26.3] JASJ.zip","file/Clear GUI's.zip"]`. `mc.font.width("§l…")` ignores bold with FruitFul → +1 per bold letter.
- **MC 26.3**: mouse buttons 1-based (`InputConstants.MOUSE_BUTTON_LEFT = 1`…), use constants. Dyed blocks via `ColorCollection`; `ItemTags.DYEABLE` gone → `CAULDRON_CAN_REMOVE_DYE`. javap jar: `~/.gradle/caches/fabric-loom/26.3/minecraft-merged.jar`. `Screen.extractRenderState` only draws widgets → custom panels first, then `super`. Container-screen tooltips queued in `ScreenEvents.beforeExtract`. MixinExtras available. `AbstractContainerScreen.extractSlot`: first `Slot.getItem()` = render stack.
- **Hypixel server pack** puts private-use glyphs (U+E000–F8FF) in container titles → strip before matching; anchored `^…` title regexes can fail.

---

## Click GUI & HUD Editor

- Single centered window (460×280 GUI px; `Tokens.kt`, `clickgui/ui/kit/`, `Window.kt`), Minecraft font only, `/feet reset clickgui`, `ClickGUI.returnTo` (Item List ⚙). GUI Size 1–4 applied on mouse release via own `leftHeld`.
- HUD editor: snaps (Shift = free), corner scale handle, ghosts for disabled HUDs. `Matrix3x2fStack` max depth **16** → HUD previews via `Overlay.defer` with scissor clip + try/finally pose.
- Unported HTML mockups: `VF7GhfjLQVX3gLeKkUByz2`, `EzUUYaTk9BnNwqUX5SQeUT`.

---

## Kuudra

- Modules **Hit Indicator**, **P5 Timer**, **Reminders** (`ModuleConfig.RENAMED`). Last Breath Alert merged into Hit Indicator.
- **Ice Spray / Twilight**: no debuff info from Hypixel → guesses (Ice Spray cone ~7.5, 5s; Twilight = Spirit Bow arrow vanishing ≤3 blocks from box, 20s, needs Twilight poison in inv). Arrow Poisons HUD: "first in inventory order" rule unverified.
- **Kuudra entity & HP** (confirmed vs IQ `4277476`): size-30 MagmaCube, maxHp 100000, synced `MagmaCube.getHealth()`. Client box 15.6×15.6, but arrow-hit sounds cluster 0–6 from center, 3–8 above feet (server hit area likely smaller). In supplies + build, each arrow hit or fero proc = **1 Kuudra HP** (2 arrows + fero = 3); P5 display `hp/100` → "xM/240M".
- **Last Breath mechanics & HP-based detection**:
  - Active from first `[NPC] Elle` line until `"Ballista is finally ready"`. ~35% of `RELEASE_USE_ITEM` events fire no arrow (charge 0–2 releases fire nothing).
  - LB volley = **2 arrows**: 1st has synced owner == `player.id` (speed 1.5–3, often spawns **4–12 blocks** from eye due to latency); 2nd spawns 0–10 ticks later (mostly 2–4) at the same spot, **no shooter** (owner = its own entity id), speed 0.
  - Arrow matching (`lbArrowOf`, 0.35.2): owner == self → own at `dist <= 16`, 0–14 ticks after release (never added to `otherArrows`); 2nd arrow = not another player's, `<= 0.5` block from the 1st arrow's spawn, `<= 12` ticks after it; max 2 per shot. No more "any ownerless arrow within 4 blocks of the eye". Replay on the old log: 515/515 exact-spot arrows caught (old rule 511), exactly one per 1st arrow; loses the 1 case in 512 where no 1st arrow was seen.
  - Hit = Kuudra `health` drop matched to own LB arrow vanishing `<= 5` from box within `±2` ticks (far arrows >40 blocks: forward-sim arrival `±5`, drag 0.99, grav 0.05), **strict** (blocked if another player's arrow vanished `<= 5` in `±2` ticks), OR fero sound (`iron_golem.attack` / `zombie.break_wooden_door` pitch ~1.33, `<= 3` from feet ~73% of procs), oldest open shot first. Geometry alone never counts.
  - **Final log findings (Record Hitbox, 2026-12-05 → 12-15, 76.5k lines; setting, code and log removed in 0.35.1)**:
    - 2nd LB arrow has **no shooter**: spawn data = **its own entity id** (never the 1st arrow's id), speed 0, at **exactly** the 1st arrow's spawn spot (511/511 at 0.00 blocks), 2–4 ticks later (94%); 511 of 525 own 1st arrows had one. The old rule missed 4 more at 0.00 blocks (time limits) → rule tightened in 0.35.2.
    - Release → 1st arrow spawn 5–6 ticks (ping p50 216 ms). 6 of 525 spawned 17–30 ticks later, outside the 14-tick window (missed).
    - Charge ≥ 8 ticks: 534 of 552 releases fired (97%); charge 0–2: 15 of 93. Fired shots counted as hits: 498 of 550 (91%); ferocity on 190 of 498 (38%). 30 shots looked like hits by geometry but weren't counted (strict party rule or no HP drop).
    - Of 2443 Kuudra HP drops while LB shots were tracked, 1454 had no own arrow and 1264 of those no tracked arrow at all → much damage comes from non-arrow / untracked sources, so HP drops alone can't prove a hit.
    - `entity.arrow.hit` is only heard ≤ ~17 blocks from you, so LB hits on a far Kuudra make no usable sound (0 of 372 sounds within 3 blocks of him).
    - P5 (64.9k arrow-hit sounds, everyone's arrows): hits are dense within **~6 blocks** horizontally of his center, beyond that flat background (walls / ground), vs the client box's 7.8. Height 3–12 above his feet, median 6.6; 90% on the side facing the lair middle, median 2.2 blocks toward it.
  - Open unknown: `ClientboundDamageEventPacket` source ids via ViaVersion.
- **P5 & Reminders**:
  - P5 zero = `(-101.5, 6, -105.7)`. Holes: E `(-75,12,-104)`, N `(-98,13,-136)`, W `(-132,9,-105)`, S `(-105,11,-76.5)`. Danger zones terracotta green→red, 16t each, y 3–5. Peek Tracer depth-tested.
  - `SWAP TO HOLLOW` on `recovered.*?\(6/6\)`. Build piles (y 78.15): Shop `(-98,-112.93)`, Slash `(-98,-99.07)`, X `(-106,-112.93)`, Equals `(-106,-99.07)`, Triangle `(-94,-106)`, X Cannon `(-110,-106)` (IQ naming wrong for Equals/Triangle). Safespots: Shop `(-87.5,78,-127.5)`, X Cannon `(-129.5,78,-114.5)`, Square `(-139.5,78,-90.5)`. Elle chat: `"Head over to the main platform"` = supplies, `"Great work collecting my supplies"` = build, `"Ballista is finally ready"` = build done, `"Click HERE to re-queue into Kuudra's Hollow!"` = reliable run end (Elle `"Good job"` only appeared in 1/6 runs).
- **Solo DPS (P5 Timer HUD `Solo DPS`, 0.33.17)**: from 2026-12 chat logs (`logs/*.log.gz`, 671 runs with final kills):
  - Kuudra ghosts **respawn** in P1–P3 (same player dies again 2–45 s later, no respawn chat line). P4/P5 deaths print `<name> was FINAL KILLED by Kuudra!` (own name, not "You") = permanent; the **last** player's death prints only the ghost line (run fails). 118 runs reached 3 final kills (solo).
  - Ghost lines: `☠ <name|You> <died|was killed by X|burned to death|were digested by Kuudra|disconnected> and became a ghost.`, `☠ <name> reconnected.` (alive again).
  - `[NPC] Elle: What's happening? Why isn't he dying?` = Infernal only, ~10 s before Elle's lair line (lair line can be missing if P5 ends fast).
  - Team = visible v4-UUID players seen since run start + names in death lines; dead = FINAL KILLED ∪ ghost after "Why isn't he dying?" ∪ disconnected (until reconnected). DPS = Kuudra health loss × 9600 ÷ server ticks/20, clock from own lair teleport or first P5 HP drop (or going solo mid-P5); HUD holds 5 s after `KUUDRA DOWN!` / survivor death. Unverified: ghost entity visibility, Kuudra HP steady between "Why isn't he dying?" and lair, Kuudra entity loaded when you're a dead ghost.
- **Armor Stacks (`ArmorStacks.kt`, 0.35.0, untested in game)**: HUD number only for Hydra Strike `⁑` (Terror) and Spirit `⚶` (Hollow), needs ≥2 pieces worn, any island. User choices: Hydra gain on hit sound, Spirit follows action bar, loss predicted for both, no countdown / max alert / hiding of game's number.
  - Lore: Hydra 1 stack per 0.2s of arrow hits, 10 = +2 arrows; Spirit every 3s from up to 5 nearby players, max in lore (Infernal 40, set by weakest piece); both lose 1 after 4s without a gain. Action bar format `§6(§l)?<n><symbol>` (others: Crimson `ᝐ`, Aurora `Ѫ`, Fervor `҉`).
  - Own-hit ding = `entity.arrow.hit_player` (Devonian / NoammAddons count M7 dragon hits with it); `entity.arrow.hit` is heard from everyone's arrows → unusable.
  - Counted in server ticks; raw `ClientboundSystemChatPacket` overlay read (other mods rewrite the bar); action bar ignored for 20 ticks after a prediction unless it rose above the count. Assumed, to check in game: ding on Kuudra / all mobs, hits at 10 refresh the 4s, later losses also 1 per 4s, bar lag ≤1s.
- **NoammAddons sound swap (reference)**: `SoundManager.play` HEAD cancellable → play replacement `SimpleSoundInstance.forUI`, return `NOT_STARTED` (skip own sound); volume via `AbstractSoundInstance.getVolume` RETURN.

---

## SkyBlock / Item List / Magical Power / Party Commands

- **Item List (`NeuRepo`, `LoreFixes`)**: pulls NEU-REPO master zip (`config/feet/neu-repo/repo.zip`, 6h SHA check). REI search syntax (`"quality: 50"` quoted); double-click search toggles Search Inventory; Lore Info merged in; `Calculator.kt` requires whole expression + ≥1 binary op (result yellow, green on hover = click to copy). `LoreFixes.kt` self-disables per item once NEU updates stale 0.27.3 Magic Find lore (Legion I–V 0.1–0.5% Combat, MF Potions II–IV, Entropy Suppressor, Megalodon, Grandma Wolf, Chance/Luck). `hypixel.net` blocks headless fetches/Cloudflare → ask user to paste patch text.
- **Magical Power (`MagicalPower.kt`, `config/feet/accessory-bag.json`)**:
  - Title `(1/6) Accessory Bag` (plain `Accessory Bag` trusted only if saved `pageCount <= 1`). `trackMoves` tracks inventory↔bag moves onto virtual page 0 until the target page is opened.
  - MP values: C3 U5 R8 E12 L16 M22, `SPECIAL`/`VERY_SPECIAL` = 0 (0.27.3), `HEGEMONY_ARTIFACT` ×2. Header prefers Hypixel's total from the bag stats item (`totals` per profile, covering Abicase contacts / Rift Prism); owned items store lore `Accessory Power: +N` (`Owned.mp`, `-1` → rarity math).
  - Families = NEU `talisman_upgrades` ∪ non-Trade recipe accessory inputs (catches Haste, Fish Affinity, Crux, Wolf Ring→Artifact). Skips ids missing from `NeuRepo.items` (filters unreleased Hypixel API placeholders like `ARGOFAY_TRINKET`).
  - NEU `constants/misc.json` has `"POWDER_OF_THE_PEOPLE": ["POWDER_OF_THE_FEW", "POWDER_OF_THE_MANY"]` backwards (only backwards entry in `misc.json`) and no recipe on `POWDER_OF_THE_PEOPLE.json` (only `"Upgraded by applying {item:...}"` accessory in Hypixel API) → self-disabling `talisman_upgrades` fix + `NeuRecipe.Anvil` (`POWDER_OF_THE_MANY` + `DIVAN_POWDER_COATING`) + `>=` base-MP guard on higher-tier skip.
  - Cost = `min(bazaar / bulk LBIN lb.tricked.pro, recursive recipe <= 6 deep)`; 1 owned lower-tier family copy free; NEU `Trade` recipes used only when no market price exists; collection/HotM reqs and recomb carryover on unowned upgrades not modeled.
- **MP panel fixes (0.33.18–19)**: user rule: an upgrade **inherits the recomb** of your owned recombobulated lower tier (crafted, bought or earned) and can't take a 2nd recomb.
  - Owned best tier recombed + target `canRecomb` → target counted one rarity up (row label "(keeps recomb)" removed 0.33.21 on user request), no Recombobulator cost (0.33.18's `consumes()` / "+ Recomb" path removed in 0.33.19). Fixes Organ Donor Artifact (ring recombed RARE 8 → artifact EPIC 12, +4, Not Buyable; old code: base RARE 8 → `gain <= 0` drop).
  - Family pruning (user chose "hide"): priced row dropped if same-family row has more gain and ≤ coins/MP (Ender Artifact vs cheaper Ender Relic). Owned Recomb rows added after pruning.
  - Bat Person Talisman/Ring showing despite owned ring = stale bag pages; gone after opening all pages (user confirmed), no fix.
- **Wiki accessory data (0.33.20–21)**: `src/main/resources/assets/feet/accessories.json` = `{soulbound: {id: Solo|Coop}, families: [[low..high]]}` generated by `scripts/accessory_wiki.py <wiki_raw.json> <NEU items dir>`. MP panel: wiki-soulbound → always Not Buyable (no price), even with NEU `npc_shop` price (Odger's teeth 100k–2.5M from Odger, PhD's Grimoire 1M from Researcher Ribery — the old bug); wiki families merged into `ups` (NEU `talisman_upgrades`), lowest tier first.
  - Fetch: wiki blocks curl / headless (Cloudflare "Just a moment") → `agent-browser --headed` passes; then in-page `fetch('/api.php?...')`: `list=embeddedin&eititle=Template:Infobox/Accessory` ∪ NEU accessory `info` wiki URLs (some pages use `Infobox/Item`: Abicases, Campfire Badge, Satelite), `prop=revisions&rvslots=main` 50 titles/request, `redirects=1`.
  - Infobox format: unsuffixed params = tab 1, `id2`/`soulbound2`… per tab; `id` can list several ids with `<br>` (Campfire tiers, Ring of Love 0–9, Abicases = variants, not upgradeable); `upgrades_from/to` or `lower_tier/higher_tier`; some pages have no id or a name in `id` (Four-leaf Clover, Ethologist Artifact) → matched by NEU name.
  - Soulbound fallback (user OK'd, 0.33.21): wiki page with **no** `soulbound` field → NEU lore `* Soulbound *` / `* Co-op Soulbound *` (only Soul Campfire Badge 1–29 today).
  - 2026-12-14 run: 377 pages, 460 accessories, 119 soulbound, 94 families, all NEU accessories covered. Ring of Love = Co-op soulbound on wiki, NEU lore silent (kept).
- **Croesus Profit**: Contents/Cost lore, bazaar → Coflnet LBIN (5 min cache), Kuudra pet + Lava Leech bonus, Infernal key 2,328,000 + 80 Corrupted Nether Star equiv; `stripStars`, Vitality→Mana book ids, Dusty Travel Scroll→`NETHER_FORTRESS_BOSS_TRAVEL_SCROLL`, waits for `ChestRewards.contentsCount`.
- **Sack Value**: `Stored: N/…` lore, instant-sell → LBIN fallback, `sack-cache.json` per `SkyblockProfile` (`config/feet/profile.txt`); Gemstone sack unsupported; `[Sacks]` chat delta sync still awaiting user design answers.
- **Dye Preview (`/feet dye`)**: SkyOcean `dyes.json` + NEU helmet skins + `constants/animatedskulls.json` (48 skins; 8 newer skins missing from NEU); Stay mode slot icons.
- **Mob Health Bars**: Twilight = `ᛤ` (`AA00AA`); Shuriken = aqua (`55FFFF`) `\uE01A` after `❤ ` (white/rainbow `✯N✯`/`✧N✧` are damage numbers).
- **Armor HUD**: Vertical (`Align` Left/Right icon column, default Right) / Horizontal, Show Names, Background; empty slot keeps gap.
- **Party Commands (`PartyCommands.kt`, `PartyUtils.kt`, `/feet pcmd`)**:
  - Party chat only, module default off; Confirm mode gates `!pt`/`!w`/`!kick` (`ChatActions` → `/feetnav action` or Run Key), Auto runs all; outbox ≥1 s gap.
  - Leader tracked from chat: `"party finder"` + `"dungeon finder"` queue lines, invite/transfer/`/p list`, and `X entered Kuudra's Hollow / The Catacombs` (only leader enters). `HypixelModAPI` `ClientboundPartyInfoPacket` is an unused fallback option.
  - `!dt` bypasses `config/feet/party-blacklist.json`, applies for one run only (cleared at run end; `!dt` during Requeue Delay window applies to next run), `!undt` removed.
  - Auto Requeue (`/instancerequeue` after `> EXTRA STATS <` / Kuudra re-queue line) skipped on `!dt`, member leave (`Stop On Leave`), or non-leader.
- **Navigation (`/fnav`, `NavigationCommand.kt`)**: `/fnav <text>` parses `X/Y/Z`-labeled coordinates anywhere in a pasted chat line (`LABELED_COORDS`), plain 3-number coords (`parsePlainCoords`), or unlabeled 3-number coordinate runs after a `sender: ` prefix (`CHAT_BODY` + `NUMBER_RUN`), ignoring timestamps/level tags (`[18:14]`, `[469]`) and keeping target name `"Custom Goal"`.
- **Dice (findings only, Dice Tracker 0.34.0–0.34.2 removed in 0.34.3 on user request)**: chat `Your (High Class )?Archfiend Dice rolled a N! [Nice! ]Bonus: ±N`. Lore: Archfiend 666.7k/roll, 6 → 15M + dice lost; High Class 6.7M/roll, 6 → 100M + dice lost; 7 → Archfiend Dye + dice lost (~1/6,666 Archfiend). EV High Class (user: 1/16 six, 30M dice): −2.33M/roll, −37.2M/dice, break-even 1/10.45; never profitable. User's data was 65 Archfiend rolls, 3 sixes, −5.84M.
- **Loadout swap research (2026-12-15, nothing built, user chose to leave it)**: Odin `LoadoutKeybinds` (source `git show 253c90a^:src/main/kotlin/com/odtheking/odin/features/impl/skyblock/LoadoutKeybinds.kt`; 0.4.2 bytecode same logic) = title `(\d/\d) Loadout` → one `PICKUP` click on the slot (14–16/23–25/32–34/41–43, next 44, prev 17) on key press. **No delay code**; works only once the menu is open.
  - Slack: keys pressed before the menu opens are lost (and change hotbar slot, same keys); held key = OS repeat → `Screen.keyPressed` for GLFW action 2 → repeated clicks. Floor = 2 round trips (open + click), user's ping p50 216 ms / p90 237 ms → ~430 ms + reaction.
  - IQ 1.0.5 `LoadoutsFeature` (enabled too): slot key within 1.5 s after its own Open Loadouts key (`/loadouts`, unbound) is queued and clicked when the menu opens. Overlapping 1/2/3 binds don't double click (Odin cancels first; 12 of 1861 repeats ≤1 s for loadouts 1–3). Noamm / NoFrills / Devonian / Phantom loadout keybinds off.
  - Logs: 4558 equips; 143 switches to another loadout within 1 s → menu seems to stay open after an equip. Queue / one-key open+equip = automation, predicted-container click = forged packet → ask / advise against.
  - **Duplicate menu reopen (Prism profile inspected read-only, nothing changed, not reproduced in game)**: likely cause = the **server reopens the Loadouts menu after a pick** (PhantomAddons setting text: "instead of closing when the server reopens it", "if you see the menu reopen after closing") → closing within ~1 ping of the pick makes it pop up again. Second candidate: the only configured opener is Devonian Key Shortcuts `-96` (mouse button 4) → `/loadouts`, sent on every press while no screen is open, no debounce → 2 presses / switch bounce within the ~216 ms before the menu opens = 2 opens.
  - Ruled out: Odin / IQ / Phantom openers unbound, Phantom + Noamm + NoFrills + Devonian loadout modules off, Phantom reopen-closer unarmed, Devonian ignores key repeat / release / in-menu presses, single Fabric screen/key API loaded. Side clash: `T` = Odin Loadout 5 and Odin Pets command → early `T` sends `/pets`.
- **PhantomAddons config (2026-12-15, user request)**: `config/phantomaddons/phantomaddons.json` `cannonHitboxesEnabled` + `soloDetectorEnabled` → true. Solo Detector auto-sends `/pc [Phantom] SOLO!` (no key press); `soloNotifyEnabled` (on-screen SOLO!) and right cannon box left off.
- **Removed**: in 0.35.2 `utils/tracker/` (unused SkyHanni-based tracker, `git show 62ae1ce:src/main/kotlin/com/feet/utils/tracker/FeetTracker.kt`; `shortFormat` moved to `utils/Utils.kt`), P5 Timer Chat Summary, Reminders Debug 2nd Supply, Magical Power title log line; `dice.json` + `trackers/` recycled. Only debug output left: Click GUI Developer Message (dungeon room scan). Dice Tracker (never committed, code gone), Volcano Alert (`git show 6359de1:src/main/kotlin/com/feet/features/impl/skyblock/VolcanoAlert.kt`), Record Nametags logger.

---

## Pending & Open Items

1. **In-game testing**: almost everything since 0.25.1 (including 0.35.0 Armor Stacks, 0.33.20–21 wiki soulbound / families, 0.33.19 MP inherited recomb / family pruning, 0.33.17 Solo DPS HUD, 0.33.x LB HP/spawn matching, LoreFixes, MP lore/total/Powder Anvil, Party Finder leader & `!dt`, Armor HUD alignment).
2. **Timecharm Guide (stages 1–3 built: 0.36.0 core, 0.36.1 auto path + Rift Ender Chest, 0.36.2 Hypixel API; untested in game)**: plan + step tables + open in-game checks in `docs/TIMECHARM_GUIDE_PLAN.md` (`.old.md` = first draft, known mistakes). Next: 4 side panel (0.36.3), 5 Blood Effigies + Shen button numbers (0.36.4), 6 Rift Guide import (0.36.5, needs user screenshots of a finished + unfinished task). Not planned: live Rift Time vs gates, recipe clicks, Ubik, Breach.
   - Code: `features/impl/rift/Timecharm{Data,Guide,List,Screen,Api}.kt`, `utils/skyblock/HypixelProfiles.kt` (shared with `KuudraPetLookup`); `config/feet/timecharm-guide.json` per profile (`done` step ids, never rename; `chest` page title → id → count). `Progress` needs defaults on every parameter (Gson).
   - Owning a charm item ticks only up to the step that gives it (`1.elise` comes after). Auto path never replaces another route, once per step per world, skipped within 10 blocks. Chest scanned every tick while open (else items count twice).
   - Wiki facts: every area gate except Black Lagoon also needs an earlier Timecharm secured; each Walk of Fame room asks for its Timecharm; Stillgore effigies = +2 Rift Damage 20 min, not the Walk of Fame ones; effigy state = sidebar `Effigies: ⧯…` (gray standing, red broken). Eleanor I spot (wiki coords outside today's Deep Caverns) and VII spot to confirm in game.
   - API import: once per game start + profile on entering the Rift, only adds; chest stored as page `api` until a real page is opened. Parser tested outside the game with fake profiles (named / fallback profile, wrong types, real gzip NBT), no real profile yet. Proxy `hypixel.odtheking.com/get/<uuid>`: field names confirmed in `@zikeji/hypixel` 4.2.0 types (table in plan stage 3). Not confirmed: `objectives.rift_*`, `convinced[]` spelling, meaning of `shania_stage` / `bughunter_step` / `elise_step`. It's `dreadfarm` (hypixel-api-reborn's `dreamfarm` is wrong).
   - Wiki access: `agent-browser --headed` + in-page `/api.php` fetch.
3. **Open decisions / data**: Kuudra instance-enter exact chat line (for 30 s Join Cooldown); Sack Value `[Sacks]` chat live update design; Hollow panel vs other mod `"6/6"` overlap; Route Guide waypoint pairing; Windows page file.

---

## Resource pack idea (asked 2026-12-14, not started)

- Feasible locally: vanilla 26.3 assets in `~/.gradle/caches/fabric-loom/26.3/minecraft-client.jar`, Python + Pillow for pixel art. Aesthetic packs are allowed on Hypixel, see-through textures are not. Open: scope, art style / resolution, SkyBlock item coverage, standalone or bundled.

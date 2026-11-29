# Feet Mod recap

Current version **0.22.0** (branch `feet-base`; last commit `501842a` "Feet 0.21.0", local only, no upstream; remote origin = github s4lt1f0l/fet). Almost everything since 0.18 is **untested in game**.

## History before 2026-11-29

- **Route Guide** (v0.6–0.7): waypoints in file order, starting from the nearest red one. Revisit, sub-route and end waypoints; yellow = TELEPORT step; Skip Ahead; grouped undo; HUD shows name + distance. Open: purple waypoint pairing rule not done.
- **Bonzo Launch** (v0.8–0.10.6): logger + predictor (~84% agreement). **Removed 2026-11-29** (code + log files).
- **Mob Health Bars** (v0.11–0.13): HP bar/numbers from SkyBlock nametags; Twilight (`ᛤ`) / Shuriken (aqua `✯`) glyph colors.
- **Java crashes**: C2 JIT bug in Microsoft OpenJDK 25.0.1 → use Temurin 25.0.5.8.
- **Kuudra research** (2026-11-26/27): Hypixel sends no debuff info. Ice Spray hit = cone geometry only; Twilight hit = arrow vanishing at Kuudra. Dummy test: 30° half-angle from feet, ~7.5 blocks (7.28 hit / 7.62 miss; 7.5 is a midpoint guess, unverified on huge Kuudra), freeze 5s, ~5s cooldown. Twilight lasts 20s and counts only with Twilight Arrow Poison in the inventory. The loggers used for this were deleted (with their logs) 2026-11-29.
- **SkyHanni**: full port to 26.3 unrealistic; copy features selectively (LGPL OK by user, licenses in `licenses/` + NOTICE).

## State after 2026-11-29 (entries 27–55 condensed)

**GUI (v0.19.0 rework)**
- Single centered window (sidebar / module list / settings pane), tokens (`clickgui/theme/Tokens.kt`), widget kit (`clickgui/ui/kit/`), Kuudra category, location badges, toggle toasts, collapsible sections, popovers, search, keyboard nav. Old Odin Panel/ModuleView/GuiTheme deleted.
- "Window State" map (category/module) replaces "Panel Data"; `/feet clickgui` resets it.
- **Fullscreen** setting (default on): window fills the screen with a 12px margin, and the settings pane gets most of the extra width. Rows max 320 wide. Labels/titles truncated with "…" (`truncate`/`boldTruncate`) so text no longer runs under the controls.
- **HUD editor**: snaps to screen + other HUDs (Shift = free move, "HUD Snap" setting), corner scale handle + scroll/±, Done + Snap toolbar. Toggled-off HUDs show as ghosts (right-click = show/hide). Esc = deselect, then back to Click GUI. Only HUDs of enabled modules shown.
- **Font**: Click GUI + HUD editor use **Inter 4.1 Medium** (OFL) via `utils/ui/GuiFont.kt`. "Font" setting (Inter/Minecraft). Files `inter_1..6.json` (oversample 1–6) are picked by the real pixel scale, which fixes hollow letters. Text fields stay in the Minecraft font. Middle column header count pinned right (overlap fix).

**Croesus Profit** (`features/impl/skyblock/CroesusProfit.kt`, Skyblock): per-chest profit preview (no claim tracking)
- Croesus run menu: each chest's "Contents"/"Cost" lore, sorted by profit, best = ★ + slot fill. Chest GUI (dungeon Wood..Bedrock, Kuudra Free/Paid): items from slots, cost from the open button. Open button slot turns green or red. Opened chests come from "already opened".
- HUD **"Profit List"** (movable; toggled by "Show List"; drawn above the chest GUI). HUD **"Big Profit Alert"** (`utils/render/ScreenAlert`, styles Flashy Ad / Big Profit, threshold 20M, sound, once per chest per GUI).
- Pricing: bazaar / moulberry lowest BIN (`ItemPrices`). Kuudra armor = max(BIN, learned salvage essence × Crimson Essence price) (`utils/skyblock/KuudraSalvage.kt` learns from the Salvage GUI → `config/feet/kuudra-salvage.json`; GUI format is a guess). Dungeon Chest Key from bazaar.
- **Kuudra keys** are soulbound, so they are priced at shop cost: **Infernal = 2,328,000 coins + 80 Enchanted Mycelium + 2 Corrupted Nether Star** (user-given). Other tiers' costs unknown → "(no price)".
- Books are labelled `Enchanted Book (<enchant> <level>)`, with the name taken from the open button's Contents lore (`STRONG_MANA` = "Strong Vitality"). Fallback: a lore line with a roman numeral, else the enchant key.
- Reroll buttons are skipped (Kismet Feather reroll + Kuudra "Reroll Shard"/WHEEL_OF_FATE). Unpriced items count as 0 and are marked "§c?".
- Record → `croesus-chest-log.jsonl` (chest GUIs, Croesus main menu, salvage GUI).

**Kuudra**
- **Kuudra Hit Indicator**: "Kuudra Hits" HUD (Freeze 5s / Twilight 20s countdowns, ✔/✘) + "Kuudra Hit Alerts" HUD: callouts FROZEN!, SPRAY FAILED, POISONED!, FREEZE ENDING (≤1s), POISON ENDING (≤3s), with sounds. Hardcoded: spray cone 30° from the feet, 7.5 blocks; arrow hit margin 3.0; ping compensation on. Settings: Only In Kuudra, Record, Hit Alert, Ending Warning, Alert Sound.
- **Kuudra P5 Timer**: zero = lair teleport, anchor = boss bar 25%. Timing hardcoded from 77 logged runs: DROP 100, RISE 97, BAR 110 ticks; server-side zero off. Settings: End On Detect, Show Title, Record, Chat Summary.

**Other modules**
- **Etherwarp Aim**: sneak eye height fixed at 1.27.
- **Send Coords**: key sends the looked-at block `x: X, y: Y, z: Z` to Party/All/Guild chat (Max Distance 100, 1s cooldown).
- **Navigation** (v0.21.0, SkyHanni port, `utils/navigation/`): `/feetnav` alias `/fnav` (search, coords, stop/skip/undo, `all <type>`, clipboard). Island graphs are downloaded from SkyHanni-REPO (MIT) into `config/feet/graphs/` with a 24h cache. Fixed: the unclosed reader blocked the cache rename, which caused "No navigation data". NPC targets are fixed graph nodes (not live). HUDs Navigation Progress + Island Areas.
- **Lava Replacement**: lava drawn as opaque water (everywhere or per island) via `FluidStateModelSetMixin`.
- **CPS Counter** (v0.22.0): HUD "CPS" shows left | right CPS, Max, Avg (only seconds with clicks count). Counts in game only. Resets on world change + `/feet cps reset`.

**Notes**
- When the game is running, the mods jar is locked ("Device or resource busy") → install after closing the game.
- `.gitignore` excludes `replay_pid*.log`, `hs_err_pid*.log`.

## Entries

### **56. Recap summarized (2026-11-29)**
- Entries 27–55 condensed into "State after 2026-11-29" above. New entries continue from here.

### **57. Crimson Essence bonus: Kuudra pet + Lava Leech (2026-11-29)**
- User: Kuudra pet gives +X% Crimson Essence by rarity; Lava Leech shard +1%/level (user lvl 10). Asked: chest shows **base** (bonus added after) → apply to **Kuudra chest essence only** (not salvage); pet = **auto-detect + setting fallback**; % = **Rare 15, Epic 20, Legendary 20** (below Rare none); Lava Leech = **setting default 10**. User pet now **Epic**.
- `CroesusProfit`: section "Crimson Essence Bonus": `Kuudra Pet` selector (None/Rare/Epic/Legendary, default Epic, used when not detected) + `Lava Leech Level` 0..10 (default 10). Detection: tab list line `[Lvl N] Kuudra` (rarity from name text color, every 5s) + chat "You summoned your / Autopet equipped your … Kuudra" / "You despawned your" (other pet → no bonus). `ChestPreview.kuudra` flag; `amountOf()` = ESSENCE_CRIMSON × (1 + bonus%) for Kuudra chests; list shows boosted amount + "(+30%)".
- Build OK (0.22.0). **Install failed: jar locked (game running)** — copy after closing game. **Untested in game** — tab pet line format / colors are a guess.

### **58. Kuudra pet from profile lookup (2026-11-29)**
- User: read pet from SkyCrypt, else fallback. SkyCrypt blocks non-browser clients (Cloudflare 403 on /api/v2/profile, /api/profile, /stats). Used **Odin's Hypixel proxy** `hypixel.odtheking.com/get/<uuid>` instead (same Hypixel data, no key; verified 200, 4MB, selected profile → members[uuid].pets_data.pets with type/tier). Asked user: **use proxy**; pet = **best Kuudra pet owned** (perk works unsummoned); priority **profile > setting** (tab/chat detection removed); fetch **once per session on first Kuudra chest open**.
- New `utils/skyblock/KuudraPetLookup.kt`: UUID from `mc.user.profileId` (no name lookup), best KUUDRA tier (Tier Boost held item +1), `bestTier`/`failed`. `CroesusProfit`: `profilePet()` (Rare 15, Epic 20, Legendary/Mythic 20, else 0) ?: `Kuudra Pet` setting. Kuudra chest list shows "Essence bonus: +X% (Epic pet: profile|setting[, lookup failed], Lava Leech N)".
- Build OK (0.22.0). Installed. **Untested in game.**

### **59. Opened Kuudra Paid Chest: key cost missing (2026-11-29)**
- User: only item value shown, key not deducted. Log 16:51: Paid Chest `opened: true`, `key: null` — opened chest button lore = Contents + "Already opened!" (no Cost lines) → no key found.
- Fix (`CroesusProfit.openChest`): Kuudra Paid Chest without key in lore → key from sidebar tier (`⏣ Kuudra's Hollow (T1..T5)` via `IslandGraphs.scoreboardArea()` → Basic..Infernal), else last key seen on an unopened Paid Chest (`lastKuudraKey`).
- Build OK (0.22.0). **Install failed: jar locked (game running)** — copy after closing game. **Untested in game.**

### **60. Kuudra armor = lowest BIN only, stars ignored; Coflnet prices (2026-11-29)**
- User: Kuudra armor still not ignoring stars; wants lowest BIN of the item name without stars (✪ upgrade stars, ➊..➎ master stars). Found: `moulberry.codes/lowestbin.json` **down (HTTP 525)** → no BIN for any AH item → armor fell back to salvage (star-based). Asked: **remove salvage**, armor BIN = **Coflnet live lowest**, other AH items = **Coflnet per item**.
- `ItemPrices` rewritten: bazaar (Hypixel) → else Coflnet `sky.coflnet.com/api/item/price/<ID>/bin` `lowest` per item, async on first use, cached 5 min (failures retry after 1 min), null meanwhile ("?"). Moulberry removed. New `exists(id)` (bazaar or Hypixel `resources/skyblock/items` id list, 5691 ids) used by `ChestRewards` id guesses / enchant probe so guesses never hit Coflnet. Refresh Prices also clears the auction cache. Live check: Crimson Boots lowest 650K (Odin 7-day avg was 1.29M).
- `ChestRewards.stripStars()` removes ✪/➊-➎ from item names (slots + Croesus lore lines). Deleted `KuudraSalvage.kt` + `config/feet/kuudra-salvage.json`; "(salvage)" tag gone.
- Build OK (0.22.0). **Install failed: jar locked (game running)** — copy after closing game. **Untested in game.**

### **61. Kuudra key tier like IQ + all key costs (2026-11-29)**
- User: opened Paid Chest still no key cost; asked current logic; Paid Chest was opened **at Croesus in Dungeon Hub** (no Kuudra sidebar → 2a failed). Then: read github.com/iqaddons/IQ (Apache-2.0, commit f3c9926) and inspect logic.
- IQ findings: tier from GUI **slot 49 info item** lore (line with "kuudra" + infernal/fiery/burning/hot/basic); free chest = slot 31 lore "free"; key cost = base coins (160K/320K/600K/1.2M/2.4M) + 2/4/16/40/80 faction material (Mage Mycelium / Barbarian Red Sand) + 2 × `NETHER_STAR` (not a bazaar id → 0 in IQ); essence = qty × (1 + (pet 0..20 + attribute 0..15.6)/100); armor = BIN or salvage (108 + floor(sum(20+5s) × 0.63)); auction prices from whatyouth.ing (NoFrills API).
- Asked user: order **button Cost lore → info item (slot 49, then slots 18+) → "Default Kuudra Key" setting (Infernal)**; costs **Infernal 2,328,000 (user), others IQ coins × 0.97**; materials 2/4/16/40/80 Ench. Mycelium + 2 Corrupted Nether Star; nothing else copied.
- `CroesusProfit`: `KuudraKey` enum now has coins/material/tierWord + `price`; `keyPriceOf` uses it (no Coflnet call for keys). Sidebar/last-key fallback removed. New setting **Default Kuudra Key**. Chest log now has `sidebarArea` + `info49` (slot 49 name + lore) to verify.
- Build OK (0.22.0). Installed. **Untested in game.**

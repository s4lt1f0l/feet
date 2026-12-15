# 8/8 Rift Timecharm Guide — Implementation Plan

- **Target Mod Version**: `Feet 0.36.0` (new module under `features/impl/rift/` → `MINOR + 1`, `PATCH → 0` in `gradle.properties`)
- **Module Name**: `Timecharm Guide` (`Category.RIFT`)
- **Status**: Planned (no implementation written yet)

---

## 1. Overview & Confirmed Design Choices

1. **UI & Controls**
   - **Movable HUD** (via `Module.HUD`): Shows current Timecharm progress (`[N/8]`), active step, live required item counts (from inventory + Rift Ender Chest), remaining Rift Time / Motes gate status, and contextual dialogue/quiz cheatsheets (Barry protestors, Soma tax math, Ubik's games, Eleanor's Overworld gear checklists).
   - **Clickable Checklist Panel**: Rendered to the left of the **Rift Guide** or **Inventory** screen while in the Rift (following the pattern in `MagicalPower.kt`), plus a standalone screen opened via `/feet timecharm`.
     - Left-click any Timecharm or step to focus and navigate to it.
     - Click `[✓]` on any step to manually toggle skip/unskip.
     - Click any craftable ingredient/reward item to open `RecipeScreen` (`utils/itemlist/RecipeScreen.kt`).
   - **Commands (`/feet timecharm ...` in `MainCommand.kt`)**:
     - `/feet timecharm` or `/feet timecharm open` — Open the standalone Checklist GUI.
     - `/feet timecharm sync` — Force re-fetch Hypixel API baseline for the active profile.
     - `/feet timecharm skip` — Mark the current active step manually skipped and advance.
     - `/feet timecharm back` — Step back / unskip the previous manually skipped step.
     - `/feet timecharm reset` — Clear manual skip/focus overrides for the current profile.
     - `/feet timecharm <1-8>` — Jump focus directly to Timecharm `#1`–`#8`.

2. **Progress Reading & Auto-Skipping**
   - **Hypixel API Baseline**: Fetch `https://hypixel.odtheking.com/get/<uuid>` (same Odin proxy pattern as `KuudraPetLookup.kt`) with a 5-minute cooldown, matching `cute_name` against `SkyblockProfile.name` (fallback `selected == true`).
   - **Base64 GZIP NBT Decoding**: Decode `rift.inventory.{inv_contents, ender_chest_contents, inv_armor, equipment_contents}` using `NbtIo.readCompressed(..., NbtAccounter.unlimitedHeap())` so owned Rift items & Rift Ender Chest materials are known immediately on login before opening chests.
   - **Live In-Game Sync**:
     - Continuously read Rift player inventory, armor/equipment, scoreboard area/effigies, and remaining Rift Time (`ф`).
     - Scan Rift Ender Chest pages when opened.
     - Scan Rift Guide main & area sub-pages (`To Rift Guide ➜ <Area>`, checking `✔` vs `✖ Not completed yet!`, matching `EnigmaSouls.kt`).
     - Listen to live chat triggers (Timecharm secured, Barry protestors convinced, Eleanor's `"You sense a watchful presence..."`, boss kills).
   - **Persistence**: Per-profile JSON at `config/feet/rift-guide.json` keyed by `SkyblockProfile.name`.

3. **Navigation & 3D World Helpers**
   - **Auto-Pathfinding**: Drive `IslandGraphs` automatically (`THE_RIFT.json` inside the Rift, plus Overworld island graphs during Madame Eleanor's 5 Overworld reflections).
   - **Depth-Tested 3D Markers (`depth = true`, hidden behind blocks)**:
     - Active step target box/beacon/label.
     - Stillgore Château **Blood Effigies** (`#1`–`#6` from `SkyHanniRepo` `RiftEffigies.json` + scoreboard `Effigies: ⧯`).
     - Cerebral Citadel **Shen's Puzzle** wall (`STONE_BUTTON` 1–7 left-to-right + 2 wooden buttons scanned from loaded chunks).

4. **Route Scope**
   - Includes all mandatory Timecharm quests, recipes, and boss kills **plus** essential gear checkpoints (e.g., `Wyld Sword`, `Leech Sword`, `Disinfestor Gloves` kept for `Shen's Ringalia`, `Berberis Blowgun`, `Self-Recursive Pickaxe`, `Frozen Water Pungi`, `Steak Stake`, `Healing Melon` / `Juicy Healing Melon`, `Anti-Sentient Pickaxe`, `Time Gun`, `Eon Pickaxe`, `Chrono Pickaxe`) and **Rift-Time gate warnings** (`10:00` Barrier Street, `9:00` Mountaintop).
   - All checkpoints auto-skip if already satisfied or superseded by a higher-tier item.

---

## 2. Architecture & File Layout

### New Files (`src/main/kotlin/com/feet/features/impl/rift/`)
- **`TimecharmGuide.kt`**: `object TimecharmGuide : Module(...)` (needs Overworld activation support when an Eleanor Overworld step is active, e.g., `@AlwaysActive` gated by `enabled` + active island/step, or subscribing `DungeonTracking.acquire(this)` while active). Manages settings, HUD rendering, 3D `RenderExtractEvent` markers, and `IslandGraphs` auto-navigation updates.
- **`TimecharmData.kt`**: Declarative definitions for Intro (`0`) + Timecharms `1`–`8`, ordered `Step` entries, target `Island` + `Vec3` / graph node labels, required item IDs & quantities, auto-completion predicates against `RiftProgress.State`, and static cheatsheet blocks.
- **`RiftProgress.kt`**: Profile-keyed progress store (`config/feet/rift-guide.json`), Odin proxy HTTP client, GZIP Base64 NBT decoder for `rift.inventory.*`, live container/inventory/chat/scoreboard listeners, higher-tier item inheritance helpers, and manual override state.
- **`TimecharmPanel.kt`**: Left-side container overlay panel (attached via `ScreenEvents.AFTER_INIT` on Rift Guide & Rift Inventory screens) and standalone `FeetScreen` / `Screen` opened by `/feet timecharm`, including scroll, step click-to-focus, `[✓]` skip toggle, and `NeuStacks` item icon clicks → `RecipeScreen.open(...)`.

### Modified Files
- `src/main/kotlin/com/feet/features/ModuleManager.kt`: Register `TimecharmGuide` in `registerModules(...)`.
- `src/main/kotlin/com/feet/features/impl/skyblock/Navigation.kt` & `src/main/kotlin/com/feet/utils/navigation/IslandGraphs.kt`: Allow `TimecharmGuide` to tick/render `IslandGraphs` (`checkIsland`, `onTick`, `onRender`, `onWorldChange`) when the `Navigation` module is off, while guarding against double-ticking in the same tick/frame when both `Navigation` and `TimecharmGuide` are enabled.
- `src/main/kotlin/com/feet/commands/MainCommand.kt`: Add `/feet timecharm` subcommand tree (`open`, `sync`, `skip`, `back`, `reset`, `1`–`8`).
- `gradle.properties`: Bump `mod_version` from `0.35.3` to `0.36.0`.
- `README.md`, `COMMANDS.md`, `RECAP.md`: Update feature list, command table, and project memory.

---

## 3. Progress-Reading & Auto-Skip Schema

### 3.1 Hypixel API (`member` JSON under selected/matching profile)
- **Secured Timecharms (`member.rift.gallery.secured_trophies[].type`)**:
  1. `wyldly_supreme` — Supreme Timecharm (`RIFT_TROPHY_WYLDLY_SUPREME`)
  2. `mirrored` — mrahcemiT esrevrorriM (`RIFT_TROPHY_MIRRORED`)
  3. `chicken_n_egg` — Chicken N Egg Timecharm (`RIFT_TROPHY_CHICKEN_N_EGG`)
  4. `citizen` — SkyBlock Citizen Timecharm (`RIFT_TROPHY_CITIZEN`)
  5. `lazy_living` — Living Timecharm (`RIFT_TROPHY_LAZY_LIVING`)
  6. `slime` — Globulate Timecharm (`RIFT_TROPHY_SLIME`)
  7. `vampiric` — Vampiric Timecharm (`RIFT_TROPHY_VAMPIRIC`)
  8. `mountain` — Celestial Timecharm (`RIFT_TROPHY_MOUNTAIN`)
- **Purchased Zone Boundaries (`member.rift.lifetime_purchased_boundaries`)**:
  - `black_lagoon`, `west_village`, `mirrorverse`, `village_plaza`, `living_cave`, `colosseum`, `barrier_street`, `mountaintop`
- **Zone & Quest Sub-Objects (`member.rift.*`)**:
  - `wizard_tower.wizard_quest_step` (`>= 4` = intro complete)
  - `enigma.bought_cloak` (Boolean), `enigma.found_souls` (list of soul IDs)
  - `gallery.elise_step` (`>= 1` after claiming Rift Necklace)
  - `wyld_woods.talked_threebrothers` (`3` entries), `wyld_woods.bughunter_step`
  - `black_lagoon.talked_to_edwin`, `received_science_paper`, `delivered_science_paper`, `completed_step`
  - `west_village.mirrorverse.visited_rooms` (list matching `'four levers'`, `'lava maze'`, `'crafting room'`, `'upside-down parkour'`, `'red-green puzzle'`, `'dance room'`, `'tubulator'`, `'reward room'`), `claimed_reward`
  - `dreadfarm.shania_stage` (`>= 2` = Proto-Chicken obtained)
  - `village_plaza.barry_center.first_talk_to_barry`, `convinced` (`['creed', 'violetta', 'dust', 'frankie', 'soma', 'stain', 'harriette']`), `received_reward`
  - `castle.unlocked_pathway_skip`
- **Stats, Slayer & Objectives (`member.*`)**:
  - `player_stats.rift.lagoon_leech_supreme_killed`, `colosseum_bacte_defeated`
  - `slayer.slayer_bosses.vampire.xp` (`>= 240` = Vampire Slayer Level 3; `claimed_levels.level_3`)
  - `objectives` (completed objective keys):
    - `rift_cave_1_craft_pickaxe`, `rift_cave_2_juice_piece`, `rift_cave_3_max_suit`, `rift_cave_4_craft_timecharm`
    - `rift_obtain_healing_melon`
    - `rift_mountain_unlock_timite`, `rift_mountain_ubik_averages`, `rift_mountain_ubik_boxes`, `rift_mountain_ubik_tats`
    - `rift_mountain_eleanor_0` .. `rift_mountain_eleanor_4`
    - `rift_mountain_walk_of_fame_wall`, `rift_find_shen`, `rift_mountain_wizardman_trials`, `rift_mountain_close_breach`
- **Inventory & Storage (`member.rift.inventory.*`)**:
  - Decode `inv_contents`, `inv_armor`, `equipment_contents`, `ender_chest_contents` (GZIP Base64 NBT `i` list → `tag.ExtraAttributes.id` & `Count`).

### 3.2 Live Sync & Higher-Tier Inheritance Rules
- **Monotonic Flag Merging**: API and live triggers only advance quest booleans (`api || live`), while item counts (`inv + armor + equip + riftEnderChest`) refresh dynamically (live in-game scans overwrite the API inventory snapshot once observed).
- **Rift Guide Menu Parsing**: When a screen whose back button (`lore` first line) matches `^To Rift Guide ➜ (.+)$` or main `Rift Guide` is opened, mark tasks whose lore does not end with `✖ Not completed yet!` as complete.
- **Tool / Item Inheritance (skip earlier gear if a higher tier or output is already owned)**:
  - `SELF_RECURSIVE_PICKAXE` → marks `WYLD_SWORD` and `LEECH_SWORD` checkpoints complete.
  - `CHRONO_PICKAXE` → marks `EON_PICKAXE` and `ANTI_SENTIENT_PICKAXE` complete.
  - `EON_PICKAXE` → marks `ANTI_SENTIENT_PICKAXE` complete.
  - `TIME_GUN` → marks `BERBERIS_BLOWGUN` complete.
  - `SHENS_RINGALIA` (or `rift_find_shen`) → marks `DISINFESTOR_GLOVES`, `Eleanor 0..4`, and Ringalia resource gathering complete.
  - `PROTOCHICKEN` (or `shania_stage >= 2`) → reduces Dreadfarm crop bunch requirements from `4× Wilted Berberis Bunch, 3× Caducous Stem Bunch, 3× Agaricus Cap Bunch` down to Timecharm-craft-only amounts (`2× Wilted Berberis Bunch, 1× Caducous Stem Bunch, 1× Agaricus Cap Bunch`).
  - `RIFT_TROPHY_<X>` in inventory/Ender Chest → skips gathering/crafting steps and points directly to securing it at the **Rift Gallery** `(14, 56, 79)`.
  - `secured_trophies` contains `<type>` → marks the entire Timecharm section `[✓]` complete.

---

## 4. Complete 8/8 Timecharm Walkthrough, Recipes, Coordinates & Cheatsheets

Coordinates below are sourced from `THE_RIFT.json` (and NEU-REPO NPCs); recipes and item IDs are verified against NEU-REPO (`items/*.json`).

### Section 0: Intro & Basics
- **0.1 Wizard Tower Intro**: Complete the Wizard Tower opening sequence (`wizard_quest_step >= 4`). Warp/spawn at `(-45, 123, 69)`.
- **0.2 Enigma's Cloak**: Visit **Enigma's Crib** `(-48, 72, 90)` and obtain the Enigma Cloak (`enigma.bought_cloak`) for +Rift Time and Enigma Soul tracking.

---

### Timecharm 1/8: Supreme Timecharm (`RIFT_TROPHY_WYLDLY_SUPREME` / `wyldly_supreme`)
- **1.1 Wyld Woods Gear**:
  - Talk to all 3 **Argofay Threebrothers**: `#1 (-135, 76, 113)`, `#2 (-100, 77, 152)`, `#3 (-92, 77, 108)` (`wyld_woods.talked_threebrothers.size >= 3`).
  - Buy **Wyld Sword** (`WYLD_SWORD`: `333 Motes + 3 Shy Crux`) and **Wyld Armor** pieces from Argofay Traffickers (`Boots (-137, 89, 113)` `50 Motes`, `Leggings (-91, 91, 105)` `1,000 Motes`, `Chestplate (-138, 98, 113)` `2,000 Motes`, `Helmet (-151, 113, 114)` `1,000 Motes`).
- **1.2 Bottled Odonata (`4× BOTTLED_ODONATA`)**:
  - Visit **Argofay Bugshopper** `(-95, 111, 95)` & **Argofay Bughunter** `(-86, 109, 97)`.
  - Buy **Larva Hook** (`LARVA_HOOK`: `6 Shy Crux`), catch `6× Larva Silk` (`LARVA_SILK`), craft/buy **Silkwire** (`SILKWIRE_STICK`), buy `4× Empty Odonata Bottle` (`EMPTY_ODONATA_BOTTLE`: `2 Shy Crux + 400 Motes` each), and bottle **`4× Bottled Odonata`**.
- **1.3 Black Lagoon & Deadgehog Spines (`24× DEADGEHOG_SPINE`)**:
  - Unlock **Black Lagoon** `(-117, 70, 51)` (`black_lagoon` boundary).
  - Hunt **Deadgehogs** `(-118, 70, 38)` for **`24× Deadgehog Spine`** (`+16` more if crafting `LEECH_SWORD`; optional `NOT_DEADGEHOG_MASK`: `10× Deadgehog Spine + Wyld Helmet`).
- **1.4 Lagoon Leeches & Dr. Edwin's Quest (`32× LIL_PAD`)**:
  - Pull/kill **Lagoon Leeches** for **`32× Lil' Pad`**.
  - Talk to **Dr. Edwin** `(-79, 74, 9)` → pick up Science Paper from **Kay** at Lagoon Hut `(-192, 69, 59)` → return to Dr. Edwin (`delivered_science_paper`) to unlock **Leeches Lair** `(-151, 37, 22)`.
- **1.5 Leech Supreme (`4× LEECH_SUPREME_FRAGMENT`)**:
  - Defeat **Leech Supreme** `(-151, 34, 52)` (`8` fragments per kill) for **`4× Leech Supreme Fragment`** (plus `+4` if crafting **Leech Sword**: `12× Deadgehog Spine + 4× Leech Supreme Fragment + Wyld Sword` — recommended for `Self-Recursive Pickaxe` in #5).
- **1.6 Craft & Secure**:
  - Craft **Supreme Timecharm** (`4× BOTTLED_ODONATA` + `32× LIL_PAD` + `24× DEADGEHOG_SPINE` + `4× LEECH_SUPREME_FRAGMENT`).
  - Place in **Rift Gallery** `(14, 56, 79)` and talk to **Elise** `(9, 56, 76)` to claim the **Rift Necklace**.

---

### Timecharm 2/8: mrahcemiT esrevrorriM (`RIFT_TROPHY_MIRRORED` / `mirrored`)
- **2.1 West Village & Disinfestor Gloves Checkpoint**:
  - Unlock **West Village** `(-84, 73, -14)` (`west_village` boundary).
  - **Gear Checkpoint**: Vacuum Vermin in Infested House `(-39, 70, -86)` → talk to **Kat** `(-34, 71, -91)` for **Disinfestor Gloves** (`DISINFESTOR_GLOVES`: `12× Shadow Crux + 4× Fly + 4× Spider + 4× Silverfish`) — **keep for #8 Shen's Ringalia**!
  - *(Optional Rift Time checkpoints: Gunther's Race `(-70, 72, -62)` / Seymour `(-28, 72, -45)`, Unhinged Kloon terminals `(-57, 80, -15)`).*
- **2.2 Mirrorverse Currency**:
  - Farm **`10× Shadow Crux`** (`SHADOW_CRUX` from Shadows `(-61, 70, -48)`) and **`10,000 Motes`**.
- **2.3 Clear Mirrorverse Rooms 1–7** (`(-83, 65, -118)`, auto-skipped per `mirrorverse.visited_rooms`):
  1. **Four Levers #1** `(-83, 65, -114)`: Match lever orientations to the mirror reflection.
  2. **Lava Maze #2** `(-83, 53, -112)`: Assisted by Feet's `MirrorverseParkour`.
  3. **Crafting Room #3** `(-109, 53, -113)`: Kill mirrored Baby Zombies (Oak Planks), Cave Spiders (String), Slimes (Slimeballs) → craft **`remmaH yniT`** mirrored → break barrier.
  4. **Upside-Down Parkour #4** `(-119, 40, -108)`: Assisted by Feet's `MirrorverseParkour`.
  5. **Red-Green Puzzle #5** `(-226, 44, -107)`: Green glass mirrors movement onto pressure plates; click red/green glass to freeze clones on plates.
  6. **Dance Room #6** `(-261, 34, -107)`: Assisted by Feet's `DanceRoomHelper`.
  7. **Tubulator #7** `(-300, 2, -107)`: Assisted by Feet's `MirrorverseParkour`.
- **2.4 Buy & Secure**:
  - In **Reward Room #8** `(-296, 57, -91)`, buy **mrahcemiT esrevrorriM** from **ttemme .rD** `(-293, 56, -87)` for `10,000 Motes + 10× Shadow Crux`.
  - Secure in **Rift Gallery** `(14, 56, 79)`.

---

### Timecharm 3/8: Chicken N Egg Timecharm (`RIFT_TROPHY_CHICKEN_N_EGG` / `chicken_n_egg`)
- **3.1 Dreadfarm & Berberis Blowgun**:
  - Enter **Dreadfarm** `(-34, 71, -119)`, harvest **`60× Wilted Berberis`** `(-63, 72, -139)` → craft **Berberis Blowgun** (`BERBERIS_BLOWGUN`).
- **3.2 Harvest Crop Bunches**:
  - **`4× Wilted Berberis Bunch`** (`WILTED_BERBERIS_BUNCH`: `20× Wilted Berberis` each; `2` for Shania + `2` for Timecharm).
  - **`3× Caducous Stem Bunch`** (`CADUCOUS_STEM_BUNCH`: `20× Caducous Stem` each, harvest top-to-bottom; `2` for Shania + `1` for Timecharm).
  - **`3× Agaricus Cap Bunch`** (`AGARICUS_CAP_BUNCH`: `20× Agaricus Cap` each, click red mushroom when popped; `2` for Shania + `1` for Timecharm).
  - *(Auto-reduced to `2 / 1 / 1` once `PROTOCHICKEN` is obtained.)*
- **3.3 Shania & Proto-Chicken**:
  - Speak to **Shania** `(-49, 73, -161)` and deliver `2` of each bunch to obtain **`Proto-Chicken`** (`PROTOCHICKEN`, `shania_stage >= 2`).
- **3.4 Metaphoric Eggs (`8× METAPHORIC_EGG`)**:
  - Shoot **Not Chickens** `(-49, 73, -153)` with the **Berberis Blowgun** to collect **`8× Metaphoric Egg`**.
- **3.5 Craft & Secure**:
  - Craft **Chicken N Egg Timecharm** (`1× CADUCOUS_STEM_BUNCH + 1× AGARICUS_CAP_BUNCH + 2× WILTED_BERBERIS_BUNCH + 8× METAPHORIC_EGG + 1× PROTOCHICKEN`).
  - Secure in **Rift Gallery** `(14, 56, 79)`.

---

### Timecharm 4/8: SkyBlock Citizen Timecharm (`RIFT_TROPHY_CITIZEN` / `citizen`)
- **4.1 Village Plaza & Barry Center**:
  - Unlock **Village Plaza** `(-38, 70, -52)` (`village_plaza` boundary).
  - Talk to **Barry** in **Barry Center** `(-10, 71, -93)` (`barry_center.first_talk_to_barry`).
- **4.2 Convince All 7 Protestors** (HUD dynamically hides protestors already in `barry_center.convinced` and displays exact answers):
  - **Creed**: Pay **`300 Motes`**.
  - **Dust**: `"Patience comes to those who wait."`
  - **Frankie**: `"You might be on a bad proxy."`
  - **Harriette**: `"Barry said the Rift Herald is bought and paid for by the mob."`
  - **Stain**: `"Berry said that his name is Barry."`
  - **Violetta**: `"10 years"`
  - **Soma** (4-question tax quiz):
    1. Brackets count: **`5`**
    2. Brackets: **`0 to 20k, then 40k, 70k, and finally 100k+`**
    3. Rates: **`10%, 20%, 30%, 40% and 50%`**
    4. Amount paid on 110k Motes: **`32,000`**
- **4.3 Barry's Montgray Pen & Scribe Cruxes**:
  - Return to Barry to receive **`Barry's Montgray Pen`** (`BARRY_PEN`, `barry_center.received_reward`).
  - Kill **Scribes** `(2, 71, -90)` for **`16× Scribe Crux`** (`SCRIBE_CRUX`).
- **4.4 Claim & Secure**:
  - Interact with the **Old Election Box** inside Barry HQ `(-68, 57, -150)` (`OLD_ELECTION_BOX_RIFT_NPC`: `1× BARRY_PEN + 16× SCRIBE_CRUX` → `RIFT_TROPHY_CITIZEN`).
  - Secure in **Rift Gallery** `(14, 56, 79)`.

---

### Timecharm 5/8: Living Timecharm (`RIFT_TROPHY_LAZY_LIVING` / `lazy_living`)
- **5.1 Living Cave & Self-Recursive Pickaxe**:
  - Enter **Living Cave** `(14, 72, -150)` via Déjà Vu Alley `(-4, 69, -123)` (`living_cave` boundary).
  - Kill **Autonulls** for `6× Nullified Metal` (`NULLIFIED_METAL`) + gather `24× Wilted Berberis` + **`Leech Sword`** (or `Tactician's Murder Weapon`) → craft **Self-Recursive Pickaxe** (`SELF_RECURSIVE_PICKAXE`, `rift_cave_1_craft_pickaxe`).
- **5.2 Frozen Water Pungi**:
  - Collect `128× Frozen Water` (`FROZEN_WATER`) + `8× Nullified Metal` → craft **Frozen Water Pungi** (`FROZEN_WATER_PUNGI`) — **keep for #8 Walk of Fame**.
- **5.3 Living Stillness (`160× LIVING_METAL`, `20× FROSTY_CRUX`)**:
  - Descend into **Living Stillness** `(14, 48, -197)` (optional Living Metal Suit checkpoint for cold resistance).
  - Use **Frozen Water Pungi** + **Self-Recursive Pickaxe** on Living Metal Snakes/ore for **`160× Living Metal`** (`LIVING_METAL`) and kill Frosties for **`20× Frosty Crux`** (`FROSTY_CRUX`).
- **5.4 Craft & Secure**:
  - Craft **Living Timecharm** (`160× LIVING_METAL + 20× FROSTY_CRUX`).
  - Secure in **Rift Gallery** `(14, 56, 79)`.

---

### Timecharm 6/8: Globulate Timecharm (`RIFT_TROPHY_SLIME` / `slime`)
- **6.1 Colosseum & Bacte (`8× BACTE_FRAGMENT`)**:
  - Unlock **Colosseum** `(-87, 71, -63)` (`colosseum` boundary).
  - Defeat **Bacte** `(-135, 70, -52)` (`8× Bacte Fragment` per kill) for **`8× Bacte Fragment`** (HUD notes **`12` additional fragments** are needed later if crafting all 6 `Bloodbadge`s in #7).
- **6.2 Shy Cruxes (`20× SHAME_CRUX`)**:
  - Farm **`20× Shy Crux`** (`SHAME_CRUX`) from Shys in Wyld Woods `(-81, 70, 112)`.
- **6.3 Craft & Secure**:
  - Craft **Globulate Timecharm** (`8× BACTE_FRAGMENT + 20× SHAME_CRUX`).
  - Secure in **Rift Gallery** `(14, 56, 79)`.

---

### Timecharm 7/8: Vampiric Timecharm (`RIFT_TROPHY_VAMPIRIC` / `vampiric`)
- **7.1 Barrier Street Gate & Stillgore Château**:
  - **Rift Time Gate Warning**: Needs **≥ 10:00 Rift Time remaining** to enter **Barrier Street** `(20, 72, -91)` (`barrier_street` boundary).
  - Cross **Photon Pathway** `(58, 71, -94)` (`castle.unlocked_pathway_skip` once unlocked) into **Stillgore Château** `(168, 77, 80)`.
- **7.2 Vampire Slayer Gear Checkpoints**:
  - Craft **Healing Melon** (`HEALING_MELON`: `14× Vampiric Melon`) → **Juicy Healing Melon** (`JUICY_HEALING_MELON`: `Healing Melon + 16× Coven Seal`), **Steak Stake** (`STEAK_STAKE`: `24× Coven Seal + 3× Wilted Berberis Bunch`), and optional **Anti-Bite Scarf** (`ANTI_BITE_SCARF`: `32× Coven Seal + Detransfigured Mask` from Seraphine).
- **7.3 Blood Effigies & Vampire Slayer Level 3**:
  - Break inactive **Blood Effigies** (`#1`–`#6` from `RiftEffigies.json` + scoreboard `Effigies: ⧯`; `depth = true` 3D markers).
  - Talk to **Maddox the Slayer** `(203, 78, 45)` and reach **Vampire Slayer Level 3 (`240 XP`)** (assisted by Feet's `VampireSlayer`).
- **7.4 Bloodbadges (`6× BLOODBADGE`) & Berberis**:
  - Gather/craft **`6× Bloodbadge`** (`BLOODBADGE` recipe: `64× Coven Seal + 2× Bacte Fragment + 2× Cruxmotion + 2× Leech Supreme Fragment`, or Vampire Slayer drops) + **`3× Wilted Berberis Bunch`**.
- **7.5 Craft & Secure**:
  - Craft **Vampiric Timecharm** (`6× BLOODBADGE + 3× WILTED_BERBERIS_BUNCH`).
  - Secure in **Rift Gallery** `(14, 56, 79)`.

---

### Timecharm 8/8: Celestial Timecharm (`RIFT_TROPHY_MOUNTAIN` / `mountain`)
- **8.1 Mountaintop Gate & Oruo The Almighty**:
  - **Rift Time Gate Warning**: Requires **Vampiric Timecharm** secured + **≥ 9:00 Rift Time remaining** to enter **Mountaintop** `(38, 90, 20)` (`mountaintop` boundary).
  - Defeat **Oruo The Almighty** `(38, 90, 17)` (HUD tip: keep hit combo high to scale damage).
- **8.2 Mining Progression, Ringalia Materials & Ubik**:
  - Talk to **Old Timer** `(17, 98, 18)` (`rift_mountain_unlock_timite`), buy **Anti-Sentient Pickaxe** (`ANTI_SENTIENT_PICKAXE`: `24,999 Motes`) from **Chipper McPickaxe** `(17, 102, 27)`.
  - Mine Youngite → craft **Time Gun** (`TIME_GUN`: `32× Youngite + Berberis Blowgun`) & **Eon Pickaxe** (`EON_PICKAXE`: `32× Youngite + Anti-Sentient Pickaxe`) → age Youngite to Timite → craft **Chrono Pickaxe** (`CHRONO_PICKAXE`: `64× Timite + Eon Pickaxe`).
  - Gather **Shen's Ringalia** materials: **`20× Youngite`**, **`20× Timite`**, **`20× Obsolite`**, **`64× Puff Crux`**, **`25,000 Motes`**, **`1× Disinfestor Gloves`**.
  - *(Optional/when near Ubik `(20, 108, 53)` / `(36, 133, 18)` / `(-20, 136, 42)` — HUD cheatsheet for Ubik's 3 games: Monty Hall = always switch `"Because it increases the odds!"`; Averages = guess within 10% of 1–100; Split or Steal = alternate/counter Ubik's pattern).*
- **8.3 Madame Eleanor's 5 Overworld Reflections** (`rift_mountain_eleanor_0..4` — talk to each Eleanor in Mountaintop with `"They definitely look like me."`, then switch to Overworld with live HUD gear/pet/tool checklists & `IslandGraphs` auto-navigation):
  1. **I (Mining)** — Rift `(0, 115, 36)` → **Deep Caverns Slimehill** `(42, 68, 15)` (`32..52, 64..75, 3..27`):
     - Armor: Full **Heat**, **Flamebreaker**, **Sorrow**, or **Divan**.
     - Pet: Legendary+ **Armadillo**, **Mithril Golem**, **Scatha**, **Silverfish**, or **Snail**.
     - Tool: Any **Drill**.
     - Action: **Sneak twice within 1 second** → reward `Eleanor's Slippers`.
  2. **V (Farming)** — Rift `(5, 151, 21)` → **The Barn** `(128, 82, -286)` (`121..134, 81..88, -291..-282`):
     - Armor: Full **Cropie**, **Squash**, or **Fermento**.
     - Pet: Legendary+ **Elephant** or **Mooshroom Cow**.
     - Tool: Any **Math Hoe** (`Euclid's Wheat`, `Gauss Carrot`, `Turing Sugar Cane`, `Newton Nether Warts`, `Pythagorean Potato`).
     - Action: Send **`Eleanor is the best!`** in chat (HUD displays/copies text on click; never auto-sent) → reward `Eleanor's Cap`.
  3. **VII (Foraging)** — Rift `(9, 180, 37)` → **The Park (Jungle Island)** `(-401, 131, -118)` (`-407..-395, 128..138, -125..-112`):
     - Armor: Full **Golden**, **Gold Hunter**, **Diver's Mask**, or **Helmet of Divan** set.
     - Pet: Legendary+ **Ocelot**.
     - Tool: **Treecapitator**.
     - Action: **Mine Jungle Wood logs** → reward `Eleanor's Trousers`.
  4. **IX (Fishing)** — Rift `(36, 129, 40)` → **Dwarven Mines (Upper Mines Lake)** `(-151, 200, -72)` (`-172..-130, 195..214, -94..-49`):
     - Armor: Full **Sponge**, **Gold Hunter**, **Thunder**, **Shark Scale**, **Diver's**, **Diamond Hunter**, **Magma Lord**, or **Nutcracker**.
     - Pet: Legendary+ **Flying Fish** or **Ammonite**.
     - Tool: Any **Water Fishing Rod** (no lava/crimson rods).
     - Action: **Splash yourself with a splash potion** right before casting/swapping to rod → reward `Eleanor's Tunic`.
  5. **X (Combat)** — Rift `(23, 155, 41)` (requires all 4 Eleanor armor pieces) → **Spider's Den (Arachne's Sanctuary)**:
     - Armor: Full set of Dragon (**Young/Wise/Protector/Old/Unstable/Strong/Superior**), **Rampart**, **Perfect T12**, **Berserker**, **Rekindled Ember**, **Frozen Blaze**, **Reaper**, **Final Destination**, Kuudra (**Aurora/Fervor/Hollow/Terror/Crimson**), **Necromancer Lord**, or Wither (**Wither/Necron/Storm/Goldor/Maxor**).
     - Pet: Legendary+ **Wolf**, **Ender Dragon**, **Golden Dragon**, **Enderman**, **Kuudra**, **Phoenix**, or **Tiger**.
     - Weapon: **Aspect of the Dragons**, **Livid Dagger**, **Shadow Fury**, **Flower of Truth**, **Wither Cloak Sword**, **Florid Zombie Sword**, **Reaper Scythe**, **Atomsplit Katana**, **Midas' Sword**, **Yeti Sword**, **Silk-Edge Sword**, **Pigman Sword**, **Soul Whip**, **Halberd of the Shredded**, **Enrager**, or **Gemstone Gauntlet**.
     - Action: Fight/hit mobs in Arachne's Sanctuary.
- **8.4 Shen's Ringalia**:
  - Return to **Madame Eleanor Q. Goldsworth X** `(24, 155, 43)` and purchase **`Shen's Ringalia`** (`SHENS_RINGALIA`: `25,000 Motes + 64× Puff Crux + 20× Youngite + 20× Timite + 20× Obsolite + 1× Disinfestor Gloves`). Right-click to equip.
- **8.5 Walk of Fame**:
  - Speak to **Argofay Doorholder** `(-6, 181, 25)` → enter **Walk of Fame** `(-224, 20, 118)` and clear Tribute Rooms 1–6 up to `(-229, 22, -64)`:
    1. **West Village**: Trace heart with Warding Diamathame → **Roosterzilla** `(-224, 18, 97)` (needs Chicken N Egg).
    2. **Mirrorverse**: Mirror-reflection platform jumps → **Lost Wizard** (needs mrahcemiT esrevrorriM).
    3. **Village Plaza**: Temporal Pillars → **Noway** `(-224, 18, 42)` (needs SkyBlock Citizen).
    4. **Living Stillness**: **Frozen Water Pungi** + Pickaxe on Living Metal Snake → **Autonull** `(-223, 18, 4)` (needs Living Timecharm).
    5. **Colosseum**: Hit slime sprites → **Blobbercyst** `(-223, 18, -12)` (needs Globulate Timecharm).
    6. **Stillgore Château**: Break 2 Blood Effigies within 1m 30s → **Spike** `(-223, 18, -50)` / **Obo** `(-228, 22, -63)` / **Madame Eleanor II** `(-223, 18, -75)` (needs Vampiric Timecharm).
- **8.6 Cerebral Citadel & Celestial Timecharm**:
  - Enter **Cerebral Citadel** `(-232, 22, -64)` → **Shen Chaos** `(-260, 19, -68)` with `Shen's Ringalia`.
  - Scan loaded `STONE_BUTTON`s (`1..7` left-to-right) & 2 wooden buttons (left = Reset, right = Cycle/Start) and draw `depth = true` highlights for each sequence:
    - **Seq 1 (Shen Chaos)**: Light remaining lamps (`2, 3, 4, 5, 6, 7` / unlit toggles).
    - **Seq 2 (Shen Albedo)**: Stone buttons **`2, 4, 6`**.
    - **Seq 3 (Shen Citrinitas — rewards `Celestial Timecharm`)**: Stone buttons **`2, 5, 6, 7`**.
    - *(Optional Golden Belt bonus: Seq 4 Rubedo `3, 4, 7`, Seq 5 Magnum Opus `3, 5, 6, 7`).*
- **8.7 Secure 8/8 (+ Optional Breach Finale)**:
  - Secure **Celestial Timecharm** in **Rift Gallery** `(14, 56, 79)` → **8/8 Timecharms complete!**
  - *(Optional finale note: **Wizardman Bureau** `(-223, 18, -81)` → say `Help Wizardman!` → defeat **Defunct Wizardman** `(-12, 187, 33)` in Temporal Race, Brawl, and QuadLink Legacy [Connect 4] → **Close the Breach**).*

---

## 5. Hypixel Compliance & Startup Safety

- **100% Visual & Informational**: Never auto-send chat messages (`Eleanor is the best!`, `Help Wizardman!`), never auto-click dialogue/menus/buttons, and never rotate camera or move the player.
- **Depth-Tested World Rendering**: All 3D waypoints, Stillgore Blood Effigy boxes, and Cerebral Citadel button highlights use `depth = true` (hidden behind blocks), consistent with `EnigmaSouls.kt`, `MirrorverseParkour.kt`, and `VampireSlayer.kt`.
- **MC 26.3 Startup Safety**: Never construct `ItemStack`s during module field initialization (`ModuleManager.<clinit>`); build all `NeuStacks.stack(...)` lazily on the client render thread.

---

## 6. Verification & Build Plan

1. Implement `RiftProgress`, `TimecharmData`, `TimecharmPanel`, `TimecharmGuide`, `/feet timecharm`, and shared `IslandGraphs` driving.
2. Run `./gradlew build` → verify `build/libs/Feet-0.36.0.jar` compiles cleanly and retains all 3 `.fsh` shaders in the jar; clean older `build/libs/*.jar`.
3. Check jar lock on `%APPDATA%\PrismLauncher\instances\dungeon 26.3\minecraft\mods\`, delete old `Feet-*.jar`, and copy `Feet-0.36.0.jar`.
4. Update `COMMANDS.md`, `README.md`, and `RECAP.md` (clearly noting in-game verification pending until tested on Hypixel).

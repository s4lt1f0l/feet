# Timecharm Guide Implementation Plan

> **For agentic workers:** implement stage by stage, task by task; steps use checkboxes (`- [ ]`). `AGENTS.md` overrides any skill: no test suite, no commits unless the user asks, no subagents unless the user asks.

**Goal:** A module that leads you through all 8 Rift Timecharms: HUD, marker, checklist, paths, and progress that ticks itself off where it can.

**Architecture:** All steps are plain data (`TimecharmData`). The module (`TimecharmGuide`) decides which are done and which is current. One list component (`TimecharmList`) is drawn both by the `/feet timecharm` screen and by the panel beside the inventory. Paths use the existing `IslandGraphs`.

**Tech Stack:** Kotlin, Fabric 26.3, Feet's own event bus / HUD / `IslandGraphs`.

**Sources:** hypixelskyblock.minecraft.wiki (read 2026-12-15), NEU-REPO items, SkyHanni graphs, `RiftEffigies.json` and `RiftBloodEffigies.kt`. API fields: `@zikeji/hypixel` 4.2.0, `hypixel-api-reborn` 12, SkyCrypt and NEU source. First draft: `docs/TIMECHARM_GUIDE_PLAN.old.md` (has known mistakes, see the end).

## Stages

Every stage is a working, installed build. Start the next one when the user has tried the last one or says to go on.

| Stage | Version | Adds | Needs from the user |
|---|---|---|---|
| 1. Core guide | 0.36.0 | Steps, progress, HUD, marker, `/feet timecharm` checklist with click-to-path | Nothing |
| 2. Less manual work | 0.36.1 | Automatic path, Rift Ender Chest items | Nothing |
| 3. Hypixel API | 0.36.2 | Imports secured Timecharms, some quests and Rift Ender Chest contents | Nothing |
| 4. Side panel | 0.36.3 | Checklist beside the inventory and Rift Guide | Nothing |
| 5. Highlights | 0.36.4 | Blood Effigies, Shen button numbers | Nothing |
| 6. Rift Guide import | 0.36.7 | Ticks finished quests the API doesn't show clearly | Screenshots of one finished and one unfinished Rift Guide task, tooltip showing |

Stage 6 is last only because it waits for screenshots; it depends on stage 1 alone and can move up.

## Global Constraints

- Visual only: never click, move, rotate, send chat or packets. `Eleanor is the best!` is only shown as text.
- All world rendering uses `depth = true` (user's decision for Rift features).
- No `ItemStack` in field initializers (crashes at startup).
- Never replace a route the user started, except when they click a step.
- No changes to `Navigation.kt` or `IslandGraphs.kt`.
- Network: only the profile request in stage 3 (same proxy `KuudraPetLookup` already uses) and `SkyHanniRepo.load("RiftEffigies")` in stage 5.
- Step ids are saved to disk: never rename one after stage 1 ships.
- Fabric `ScreenEvents` callbacks run even while a module is off: check `enabled` in each.
- Every stage ends with the **Release steps** below.

### Release steps (end of every stage)

- [ ] Set `mod_version`; update README, CHANGELOG and RECAP.
- [ ] `./gradlew build`. Expected: `BUILD SUCCESSFUL`, 3 `.fsh` files in the jar.
- [ ] Install as in `AGENTS.md` (only while the game is closed), remove old jars from `build/libs`, run `./gradlew --stop`.
- [ ] Tell the user which in-game checks are open.

## Review Focus

1. Player already has some Timecharms → must be importable, not stuck at 0/8 (stage 1, check 4; stage 3, check 1).
2. Materials are used up by crafting → a finished step stays finished (stage 1, check 2).
3. Another player secures a Timecharm (the message goes to the whole lobby) → must not count for you (stage 1, check 3).
4. Eleanor's steps are outside the Rift → HUD, marker and path must work there (stage 1, check 6; stage 2, check 4).
5. You have your own `/fnav` route → automatic paths must wait (stage 2, check 2).

## File Structure

New files are in `src/main/kotlin/com/feet/features/rift/timecharm/` unless a path is given.

| File | Stage | Responsibility |
|---|---|---|
| Create `TimecharmData.kt` | 1 (map added in 6) | Step model, step tables, Rift Guide task map |
| Create `TimecharmGuide.kt` | 1, extended in 2, 3, 4, 6 | Module: settings, progress, saving, HUD, marker, paths |
| Create `TimecharmList.kt` | 1 | Draws the checklist into any rectangle, handles clicks and scrolling |
| Create `TimecharmScreen.kt` | 1 | `/feet timecharm` screen around `TimecharmList` |
| Create `TimecharmHighlights.kt` | 5 | Blood Effigies and Shen buttons |
| Create `TimecharmApi.kt` | 3 | Reads progress out of the Hypixel profile |
| Create `utils/skyblock/HypixelProfiles.kt` | 3 | Profile request, moved out of `KuudraPetLookup` |
| Modify `utils/skyblock/KuudraPetLookup.kt` | 3 | Uses `HypixelProfiles` |
| Modify `features/ModuleManager.kt`, `commands/MainCommand.kt` | 1 | Register module, add command |

---

## Stage 1: Core guide (0.36.0) — built 2026-12-15, in-game checks open

### Task 1.1: Step data

**Files:** Create `TimecharmData.kt`

**Produces:**

```kotlin
class Need(val id: String, val name: String, val count: Int = 1)
class Step(
    val id: String,                       // unique, saved to disk
    val title: String,
    val pos: Vec3? = null,
    val island: Island = Island.Rift,
    val needs: List<Need> = emptyList(),  // done when you have all of them at once
    val doneChat: String? = null,         // done when this chat line appears
    val tip: String? = null,              // lines split by \n
)
class Charm(val itemId: String, val name: String, val gate: String, val steps: List<Step>)
object TimecharmData { val charms: List<Charm> }
```

- [x] **Step 1:** Write the model and the tables in "Step tables". `gate` is the text after "gate:" in each heading.
- [x] **Step 2:** Append to every charm a last step `"<n>.secure"`: title `Secure it in the Rift Gallery`, pos `(14, 56, 79)`. It isn't repeated in the tables.
- [x] **Step 3:** `doneChat` is plain text, matched with `in` on the message without color codes.
- [x] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`.

### Task 1.2: Module, progress, HUD and marker

**Files:** Create `TimecharmGuide.kt`; modify `ModuleManager.kt`

**Consumes:** `TimecharmData.charms`

**Produces:**

```kotlin
fun isDone(step: Step): Boolean
fun isSecured(charm: Charm): Boolean
fun current(): Pair<Charm, Step>?
fun toggle(step: Step)
fun toggleSecured(charm: Charm)
fun goTo(step: Step)               // select it and start a path (Task 1.3)
fun owned(id: String): Int         // inventory; stage 2 adds the Ender Chest
```

- [x] **Step 1:** `object TimecharmGuide : Module("Timecharm Guide", "Shows the next step to all 8 Rift Timecharms: HUD, marker and checklist (/feet timecharm).")`. Acquire / release `DungeonTracking` in `onEnable` / `onDisable` like `EnigmaSouls`. Don't override `areas` and don't use `@AlwaysActive`: an enabled module already gets events on every island.
- [x] **Step 2:** Progress is `MutableMap<String, Progress>` keyed by `SkyblockProfile.name`, with `class Progress(val done: MutableSet<String> = mutableSetOf())` holding step ids and secured charm item ids. A class, not a bare set, so stage 2 can add a field without breaking saved files. File `config/feet/timecharm-guide.json`, loaded lazily, saved on change, like `SackValue.cache`.
- [x] **Step 3:** Every 20 client ticks count inventory items by `itemId`. Mark a step of the **current charm** done when all its `needs` are met. Done stays done.
- [x] **Step 4:** If a charm's `itemId` is owned, mark its steps up to the one that gives it as done (so `1.elise` and `secure` stay open).
- [x] **Step 5:** Chat:
  - For unfinished steps of the current charm, a `doneChat` match marks the first matching step whose `island` is the current island.
  - `^RIFTASTIC! (?:\[[^]]+] )?(\w+) has secured (.+) into their gallery!`, only if group 1 is your own name: secures the charm named in group 2.
  - `^This is the (.+)!$` (clicking a filled Gallery slot): secures that charm. This imports existing progress.
- [x] **Step 6:** `current()` = the selected step while it isn't done, else the first undone step of the first unsecured charm in table order.
- [x] **Step 7:** HUD `Timecharm Guide`: `Timecharms 3/8`, charm name, step title, one `have/need name` line per need (green when met), the charm's `gate`, then the tips. Hidden when all 8 are secured, or when you're on neither the Rift nor the step's island.
- [x] **Step 8:** Marker on `RenderExtractEvent` when `LocationUtils.isCurrentArea(step.island)` and `pos != null`: box, beam and text like `EnigmaSouls`, `depth = true`. Settings `ColorSetting("Color", ...)`, `BooleanSetting("Marker", true)`.
- [x] **Step 9:** Register in `ModuleManager`. `./gradlew compileKotlin compileJava`. Expected: `BUILD SUCCESSFUL`.

### Task 1.3: Checklist and command

**Files:** Create `TimecharmList.kt`, `TimecharmScreen.kt`; modify `TimecharmGuide.kt`, `MainCommand.kt`

**Consumes:** Task 1.2's functions, `Navigation.ensureEnabled()`, `IslandGraphs.pathFind`

**Produces:**

```kotlin
class TimecharmList {
    fun draw(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int)
    fun click(mouseX: Int, mouseY: Int, button: Int): Boolean   // true = inside the list
    fun scroll(mouseX: Int, mouseY: Int, amount: Double): Boolean
}
```

- [x] **Step 1:** `TimecharmList`: 8 charm rows, steps listed under the opened charm (the current one at first). Left-click a charm opens or closes it, left-click a step calls `goTo(step)`. Right-click a step calls `toggle(step)`, right-click a charm calls `toggleSecured(charm)`. Last line: `Left-click: go there · Right-click: mark done`.
- [x] **Step 2:** `goTo(step)` selects the step. If it has a `pos` on the current island and `Navigation.ensureEnabled()`, it also calls `IslandGraphs.pathFind(pos, title, condition = { current()?.second === step })`. The condition ends the route once the step is done. For a step that's already done, only start the path, without selecting it or passing a condition.
- [x] **Step 3:** `class TimecharmScreen : Screen`: centered panel styled like `RecipeScreen`, filled by one `TimecharmList`; `isPauseScreen() = false`.
- [x] **Step 4:** `/feet timecharm` opens it with `mc.schedule { mc.setScreenAndShow(TimecharmScreen()) }`; with the module off it says to enable it. No subcommands.
- [x] **Step 5:** `./gradlew compileKotlin compileJava`. Expected: `BUILD SUCCESSFUL`. Then the Release steps.

**In-game checks, stage 1:**
1. Fresh progress: HUD shows `0/8` and step 1.1 with a marker.
2. Hold a step's items, then craft or drop them: the step stays done.
3. Someone else's `RIFTASTIC!` message changes nothing.
4. Click a filled Gallery slot: that charm becomes secured.
5. Restart the game: progress is kept.
6. During an Eleanor step, HUD and marker show on that island.
7. Click a step: HUD, marker and path change to it. With Navigation off you get its usual "Enable the Navigation module" message.

---

## Stage 2: Less manual work (0.36.1) — built 2026-12-15, in-game checks open

### Task 2.1: Automatic path

**Files:** Modify `TimecharmGuide.kt`

**Consumes:** `goTo`'s `pathFind` call, `IslandGraphs.isNavigating`, `IslandGraphs.currentIslandGraph`, `NavigateAll.currentlyNavigating`

- [x] **Step 1:** `BooleanSetting("Auto Path", true, desc = "Starts a path to the next step when you have no other path. Needs the Navigation module.")`.
- [x] **Step 2:** In the 20-tick check, start the path to the current step when all are true: setting on, `Navigation.enabled` (no chat message if off), step has a `pos` on the current island, `currentIslandGraph != null`, nothing is navigating, and this step hasn't had a path since the last world load. Within 10 blocks of the spot, count it as done instead: several steps share a spot.
- [x] **Step 3:** Remember the step id when a path starts, from here or from `goTo`; clear it on `LevelEvent.Load`. So a path you cancel doesn't come back, and your own route always finishes first.
- [x] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`.

### Task 2.2: Rift Ender Chest

**Files:** Modify `TimecharmGuide.kt`

- [x] **Step 1:** Add `val chest: MutableMap<String, Map<String, Int>> = mutableMapOf()` to `Progress`: container title → item id → count, so several pages add up. Keep a default for every constructor parameter so stage 1 files still load.
- [x] **Step 2:** Every tick (not every 20: an item moved out just before closing would count twice), while on the Rift with a container open whose title contains `Ender Chest`, save the counts of its own slots (not the player inventory's), only for ids used by some `Need` or charm. Skip while all its slots are empty: the contents haven't arrived yet.
- [x] **Step 3:** `owned(id)` = inventory + all chest pages. The HUD adds `§8(N in Ender Chest)` to a need when N > 0, so you know to fetch them.
- [x] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`. Then the Release steps.

**In-game checks, stage 2:**
1. Finish a step: the path to the next one starts by itself.
2. With your own `/fnav` route running, nothing replaces it; the guide's path starts after it ends.
3. Cancel the guide's path: it doesn't restart until the next step or world change.
4. Arrive on an Eleanor island: the path starts there.
5. Open the Rift Ender Chest, close it: its items count. Move items out: the total stays the same.
6. Stage 1 progress is still there.

---

## Stage 3: Hypixel API (0.36.2) — built 2026-12-15, in-game checks open

### Task 3.1: Shared profile request

**Files:** Create `utils/skyblock/HypixelProfiles.kt`; modify `KuudraPetLookup.kt`

**Produces:** `object HypixelProfiles { fun fetch(uuid: String): JsonArray }` (blocking, throws on any failure)

- [x] **Step 1:** Move the request from `KuudraPetLookup.read` into `fetch`: proxy URL, client, timeouts, `User-Agent: Feet`, status and `success` checks. Returns `profiles`.
- [x] **Step 2:** `KuudraPetLookup.read` calls it and is otherwise unchanged.
- [x] **Step 3:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`.

### Task 3.2: Import progress

**Files:** Create `TimecharmApi.kt`; modify `TimecharmGuide.kt`

**Consumes:** `HypixelProfiles.fetch`, `Progress.chest` (Task 2.2)

**Produces:**

```kotlin
object TimecharmApi {
    class Result(val secured: Set<String>, val done: Set<String>, val chest: Map<String, Int>)
    fun read(profiles: JsonArray, uuid: String, profileName: String): Result   // no network, testable outside the game
}
```

- [x] **Step 1:** `BooleanSetting("Hypixel API", true, desc = "Imports your progress once per game start. Sends your UUID to hypixel.odtheking.com, like the Kuudra pet lookup.")`.
- [x] **Step 2:** When you're on the Rift with the setting on, fetch once per game session and profile on `Dispatchers.IO`; apply the result with `mc.execute`. On failure log one line and don't retry; everything else keeps working.
- [x] **Step 3:** Pick the profile whose `cute_name` equals `profileName`, else the one with `selected == true`. Then `members[uuid]`.
- [x] **Step 4:** Read these. Every field can be missing (new player or API setting off): skip it silently.

| Field in `member` | Effect |
|---|---|
| `rift.gallery.secured_trophies[].type` | Charm with item id `RIFT_TROPHY_<TYPE>` (uppercase) is secured |
| `rift.black_lagoon.received_science_paper` | `1.paper` |
| `rift.black_lagoon.delivered_science_paper` | `1.edwin` |
| `rift.west_village.glyphs.claimed_wand` | `2.okron` |
| `rift.west_village.mirrorverse.claimed_reward` | `2.rooms` |
| `rift.village_plaza.barry_center.first_talk_to_barry` | `4.barry` |
| `rift.village_plaza.barry_center.convinced[]` | `4.<name>`, lowercase, only if that step exists |
| `slayer.slayer_bosses.vampire.claimed_levels.level_3` | `7.slayer` |
| `rift.inventory.ender_chest_contents.data` | Item counts, see step 5 |

- [x] **Step 5:** Decode the Ender Chest: Base64 → `NbtIo.readCompressed(stream, NbtAccounter.defaultQuota())` → list `i` → per item `tag.ExtraAttributes.id` and `Count`. Keep only ids used by some `Need` or charm. An unreadable chest is logged and skipped; the rest of the import stays.
- [x] **Step 6:** Only ever add to `done` and secured charms. Store the chest counts in `Progress.chest` under the key `api`, but only if no real page is stored; saving a real page removes `api`. Otherwise the same items would count twice.
- [x] **Step 7:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`. Then the Release steps.

The player inventory isn't read from the API: on the Rift the game already shows it, and newer.

**In-game checks, stage 3:**
1. With fresh progress, enter the Rift: Timecharms already in your Gallery show as secured within seconds.
2. Protestors you convinced earlier are ticked.
3. Ender Chest items count before you open it; opening it doesn't double them.
4. Setting off, or no internet: no chat errors, guide works as in stage 2.
5. Croesus still finds your Kuudra pet (its request code moved).

---

## Stage 4: Side panel (0.36.3) — built 2026-12-15, in-game checks open

### Task 4.1: Checklist beside the inventory

**Files:** Modify `TimecharmGuide.kt`

**Consumes:** `TimecharmList`

- [x] **Step 1:** `BooleanSetting("Side Panel", true, desc = "Checklist left of your inventory and the Rift Guide menu.")`.
- [x] **Step 2:** Show it on `InventoryScreen` and on containers whose title contains `Rift Guide`, under the same island rule as the HUD. Hook it like `MagicalPower`: `ScreenEvents.AFTER_INIT`, `afterBackground` to draw, `allowMouseScroll` to scroll, `ScreenEvent.MouseClick` to click and cancel. Cancel the matching `MouseRelease` too: vanilla drops a carried item on release. Hovering a step shows its full title and tip, since 230 px cuts long titles.
- [x] **Step 3:** Place it at x 4, y 4, width `minOf(leftPos - 8, 230)`, as high as its rows (at most the screen). Hide it below 140 wide, as `MagicalPower` does, and while `leftPos` isn't centered (recipe book open in that space).
- [x] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`. Then the Release steps.

**In-game checks, stage 4:**
1. Panel shows in the inventory and in `/riftguide`, with the same progress as `/feet timecharm`.
2. Clicking the panel never moves an item; clicking beside it works as before.
3. Navigation's Areas List uses the same side. With both on, one can be moved or turned off; clicks on the panel must not also start an area path.
4. Opening the recipe book hides the panel.
5. Clicking the panel while carrying an item keeps the item on the cursor.

---

## Stage 5: Highlights (0.36.4) — built 2026-12-15, in-game checks open

### Task 5.1: Blood Effigies

**Files:** Create `TimecharmHighlights.kt` (subscribed and drawn by `TimecharmGuide`'s events, no module of its own)

**Produces:** `object TimecharmHighlights { fun load(); fun update(); fun reset(); fun render(event: RenderExtractEvent) }`

These are the 6 effigies in Stillgore Château. Breaking one gives everyone there +2 Rift Damage for 20 minutes, which helps with the vampires of charm 7. They are not the two in the Walk of Fame, whose positions aren't known.

- [x] **Step 1:** Load the 6 positions with `SkyHanniRepo.load("RiftEffigies")` → `locations`, read by `SkyHanniRepo.vec`.
- [x] **Step 2:** Once per second read the sidebar line starting with `Effigies:` (team prefix + suffix with colors, only of lines the sidebar shows: other teams can hold old text). The nth `⧯` is effigy n: gray = standing, red = broken. No such line → draw nothing.
- [x] **Step 3:** Box and `Effigy #n` text at every standing one, `depth = true`. `BooleanSetting("Blood Effigies", true)`.
- [x] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`.

### Task 5.2: Shen button numbers

**Files:** Modify `TimecharmHighlights.kt`

Only numbers the buttons 1–7; the HUD tip already lists which to press, so the sequence you're on doesn't have to be tracked.

- [x] **Step 1:** While `8.shen` is the current step and you're within 25 blocks of `(-260, 19, -68)`, look once per second for wall stone buttons within 12 blocks sideways and 4 up or down of it. Stop looking once found, until the next world load.
- [x] **Step 2:** Accept only exactly 7 buttons facing the same way (other sides may have more). Sort them left to right as you see them: along `facing.opposite.clockWise`. Otherwise draw nothing.
- [x] **Step 3:** Draw `1`–`7` in front of each with `drawText`, `depth = true`. `BooleanSetting("Shen Buttons", true)`.
- [x] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`. Then the Release steps.

**In-game checks, stage 5:**
1. Standing effigies are marked; breaking one removes its mark within a second or two.
2. The marks are hidden behind walls.
3. Numbers show on the 7 stone buttons, and 2-4-6 then 2-5-6-7 solve sequences 2 and 3. If 2-4-6 works but 2-5-6-7 doesn't, the order is mirrored.

---

## Stage 6: Rift Guide import (0.36.7)

### Task 6.1: Read finished quests from the menu

**Files:** Modify `TimecharmData.kt`, `TimecharmGuide.kt`

**Blocked until** the user sends the screenshots. The task names below are from the wiki. The finished marker isn't known: the guide's Enigma Souls page puts `✔ ` before the name and `✖ Not completed yet!` in the tooltip, so the task pages probably do too.

- [ ] **Step 1:** Confirm the menu title, task names and finished marker from the screenshots. Correct the map if a name differs.
- [ ] **Step 2:** Add `val guideTasks: Map<String, List<String>>` (task name → step ids):

| Rift Guide task | Steps it finishes |
|---|---|
| Talk to the Threebrothers | `1.sword` |
| Help out Bughunter | `1.hook`, `1.silk` |
| Defeat the Leech Supreme | `1.paper`, `1.edwin` |
| Ward against the fireball | `2.okron` |
| Cleanup the Infested House | `2.gloves` |
| Complete the Mirrorverse | `2.rooms` |
| Harvest for Shania | `3.wand` |
| Barry, Premier Leader of SkyBlock | `4.barry`, `4.creed`, `4.dust`, `4.frankie`, `4.harriette`, `4.stain`, `4.violetta`, `4.soma` |
| Craft Self-Recursive Pickaxe | `5.pickaxe` |
| Max out your suit | `5.spawns`, `5.suit` |
| Reed's Boat: Living Anchor | `7.anchor` |
| Obtain Healing Melon | `7.melon` |
| Eleanor | all 15 `8.e…` steps |

Some of these also come from the API in stage 3; marking them twice does no harm. Steps that collect materials are left out on purpose: a finished quest doesn't mean you still have the items.

- [ ] **Step 3:** In the 20-tick check, while a container with `Rift Guide` in its title is open, mark the mapped steps of every finished task, for all charms. Never untick anything.
- [ ] **Step 4:** `./gradlew compileKotlin`. Expected: `BUILD SUCCESSFUL`. Then the Release steps.

**In-game checks, stage 6:**
1. Open each Rift Guide page: finished quests get ticked, unfinished ones don't.
2. Steps you ticked by hand stay ticked.

---

## Step tables

Positions are NPC or area coordinates. `needs` = `ITEM_ID ×count`. An empty Done column means the step is ticked by hand.

### 1. Supreme Timecharm — `RIFT_TROPHY_WYLDLY_SUPREME` — gate: Black Lagoon needs 4:00

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 1.sword | Talk to the 3 Argofay Threebrothers, buy a Wyld Sword | -93 77 109 | `WYLD_SWORD` | Others at -98 77 154 and -136 76 113. Costs 333 Motes + 3 Shy Crux |
| 1.hook | Talk to Bughunter, buy a Larva Hook from Bugshopper | -85 109 97 | `LARVA_HOOK` | Bugshopper: -95 111 95. Costs 6 Shy Crux |
| 1.silk | Bring Bughunter 1 Larva Silk, then 6 more | -85 109 97 | `SILKWIRE_STICK` | Hook larvae in the branches |
| 1.odonata | Catch 4 Bottled Odonata | -95 111 95 | `BOTTLED_ODONATA ×4` | Empty bottle: 2 Shy Crux + 400 Motes. Show one to Bughunter, then look at an Odonata within 3 blocks for 3s |
| 1.spine | Kill Deadgehogs for 24 Spines | -118 70 38 | `DEADGEHOG_SPINE ×24` | 12 more for the Leech Sword |
| 1.pad | Kill Lagoon Leeches for 32 Lil' Pads | -163 68 74 | `LIL_PAD ×32` | They spawn when you enter the water. Keep extra pads to cross to the Lagoon Hut |
| 1.paper | Ask Dr. Hibble, then get the paper from Kay | -191 69 59 | `VERY_SCIENTIFIC_PAPER` | Dr. Hibble: -79 74 10 |
| 1.edwin | Give the paper to Dr. Edwin | -79 74 10 | chat `Dr\. Edwin: I can send you to the Leeches Lair` | |
| 1.leech | Kill Leech Supreme | -79 74 10 | `LEECH_SUPREME_FRAGMENT ×8` | 8 per kill, respawns in 40s: 4 for the charm, 4 for the Leech Sword. 12 more needed for charm 7 |
| 1.leechsword | Craft a Leech Sword | | `LEECH_SWORD` | 12 Spines + 4 Fragments + Wyld Sword. Needed for charm 5 |
| 1.craft | Craft the Supreme Timecharm | | `RIFT_TROPHY_WYLDLY_SUPREME` | 4 Odonata, 32 Lil' Pads, 24 Spines, 4 Fragments |
| 1.elise | Show it to Elise in the Wizard Tower | -50 123 69 | chat `Elise: Use the warp to the gallery` | This opens the Rift Gallery. She gives the Rift Necklace after you secure it |

### 2. mrahcemiT esrevrorriM — `RIFT_TROPHY_MIRRORED` — gate: West Village and Mirrorverse need 3:00 and the Supreme Timecharm secured

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 2.okron | Get the Warding Diamathame from Sorcerer Okron | -52 71 -99 | `WAND_OF_WARDING` | Given at the start of the quest. Keep it: the Walk of Fame needs it |
| 2.gloves | Vacuum 4 flies, 4 spiders, 4 silverfish, buy Disinfestor Gloves from Kat | -34 71 -90 | `DISINFESTOR_GLOVES` | Costs 12 Shadow Crux. Keep them for Shen's Ringalia |
| 2.crux | Get 10 Shadow Crux and 10,000 Motes | -61 70 -48 | `SHADOW_CRUX ×10` | |
| 2.rooms | Clear the 7 Mirrorverse rooms | -83 65 -118 | | Rift Time is frozen inside. Feet's Mirrorverse Parkour and Dance Room Helper cover rooms 2, 4, 6, 7 |
| 2.buy | Buy it from ttemme .rD in the reward room | -293 56 -87 | `RIFT_TROPHY_MIRRORED` | |

### 3. Chicken N Egg Timecharm — `RIFT_TROPHY_CHICKEN_N_EGG` — gate: Dreadfarm needs the Supreme Timecharm secured

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 3.wand | Talk to Shania to get the Wand of Farming | -48 73 -161 | `FARMING_WAND` | Crops only drop with this wand |
| 3.blowgun | Harvest 60 Wilted Berberis, craft a Berberis Blowgun | -63 72 -139 | `BERBERIS_BLOWGUN` | Dead bushes with purple particles |
| 3.bunches | Craft 4 Berberis, 3 Caducous, 3 Agaricus bunches | -63 72 -139 | `WILTED_BERBERIS_BUNCH ×4`, `CADUCOUS_STEM_BUNCH ×3`, `AGARICUS_CAP_BUNCH ×3` | 20 crops each. Caducous: top to bottom. Agaricus: look at a brown mushroom until it turns red |
| 3.proto | Give Shania 2 of each bunch | -48 73 -161 | `PROTOCHICKEN` | |
| 3.eggs | Shoot chickens for 8 Metaphoric Eggs | -49 73 -153 | `METAPHORIC_EGG ×8` | Use the Berberis Blowgun |
| 3.craft | Craft the Chicken N Egg Timecharm | | `RIFT_TROPHY_CHICKEN_N_EGG` | 2 Berberis, 1 Caducous, 1 Agaricus bunch, 8 Eggs, Proto-Chicken |

### 4. SkyBlock Citizen Timecharm — `RIFT_TROPHY_CITIZEN` — gate: Village Plaza needs 8:00, and mrahcemiT esrevrorriM and Chicken N Egg secured

Order for every protestor: hear the complaint, report it to Barry, go back and answer.

Barry HQ isn't in SkyHanni's path map and is only reachable by the teleporter in Barry Center: outside, steps in there lead to the teleporter; inside, only the marker shows.

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 4.barry | Talk to Barry in Barry HQ | -45 55 -142 | chat `Barry: Go and hear a protestor's complaint` | |
| 4.creed | Creed | -16 74 -112 | chat `Creed: I'll support Barry` | Answer: Give 300 Motes |
| 4.dust | Dust | -12 72 -101 | chat `Dust: It's so simple, but so true` | Answer: Patience comes to those who wait. |
| 4.frankie | Frankie | -5 74 -112 | chat `Frankie: That fixed it` | Answer: You might be on a bad proxy. |
| 4.harriette | Harriette | -2 75 -109 | chat `Harriette: They should say so on the cover` | Answer: ...the Rift Herald is bought and paid for by the mob. |
| 4.stain | Stain | -7 72 -101 | chat `Stain: Barry, the famous wizard` | Answer: Berry said that his name is Barry. |
| 4.violetta | Violetta | -5 74 -106 | chat `Violetta: Incredible! How did you figure it out` | Answer: In 10 years. |
| 4.soma | Soma | -17 75 -108 | chat `Soma: It's not that bad after all` | Answers: highest bracket, but progressive → 5 → 20k, 40k, 70k, 100k+ → 10/20/30/40/50% → 32,000 |
| 4.pen | Get Barry's Montgray Pen from Barry | -45 55 -142 | `BARRY_PEN` | |
| 4.crux | Kill Scribes for 16 Scribe Crux | 2 71 -90 | `SCRIBE_CRUX ×16` | |
| 4.box | Trade at the Old Election Box in Barry HQ | -68 57 -150 | `RIFT_TROPHY_CITIZEN` | |

### 5. Living Timecharm — `RIFT_TROPHY_LAZY_LIVING` — gate: Living Cave needs 5:00 and SkyBlock Citizen secured

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 5.pickaxe | Craft a Self-Recursive Pickaxe | 14 72 -150 | `SELF_RECURSIVE_PICKAXE` | 6 Nullified Metal (Autonulls) + 24 Wilted Berberis + Leech Sword |
| 5.spawns | Mine 24 Living Metal, craft the 4 armor spawns | 14 69 -198 | `LM_EGG_CAP`, `LM_EGG_CHEST`, `LM_EGG_LEGS`, `LM_EGG_BOOTS` | Keep mining without a break: up to 5x |
| 5.suit | Use the spawns until your armor is 100% Living Metal | 14 69 -198 | | Required: without it Living Stillness takes 60s of Rift Time per second |
| 5.pungi | Craft a Frozen Water Pungi | 14 48 -197 | `FROZEN_WATER_PUNGI` | 128 Frozen Water (ice in Living Stillness) + 8 Nullified Metal. Keep it for the Walk of Fame |
| 5.metal | Mine 160 Living Metal | 14 48 -197 | `LIVING_METAL ×160` | Doubled in Living Stillness |
| 5.crux | Kill Frozilles for 20 Frosty Crux | 14 48 -197 | `FROSTY_CRUX ×20` | |
| 5.craft | Craft the Living Timecharm | | `RIFT_TROPHY_LAZY_LIVING` | 160 Living Metal + 20 Frosty Crux |

### 6. Globulate Timecharm — `RIFT_TROPHY_SLIME` — gate: Colosseum needs 15:00 and the Living Timecharm secured

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 6.bacte | Defeat Bacte for 8 Fragments | -135 70 -52 | `BACTE_FRAGMENT ×8` | 8 per kill. 28 needed in total (8 here, 8 for Reed, 12 for Bloodbadges) = 4 kills |
| 6.crux | Kill Shies for 20 Shy Crux | -81 70 112 | `SHAME_CRUX ×20` | |
| 6.craft | Craft the Globulate Timecharm | | `RIFT_TROPHY_SLIME` | |

### 7. Vampiric Timecharm — `RIFT_TROPHY_VAMPIRIC` — gate: Barrier Street needs 10:00 and the Globulate Timecharm secured

The Rift Boat is required to reach Stillgore Château.

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 7.anchor | Craft a Living Metal Anchor | 14 69 -198 | `LIVING_METAL_ANVIL` | 9 Living Metal Hearts (calm a snake with the Pungi, mine it to the head) + 128 Living Metal |
| 7.boat | Give Reed all 5 parts, buy the Rift Boat | -212 73 61 | `REED_BOAT` | In order: 16 Larva Silk, 64 Wilted Berberis, 128 Half-Eaten Carrot (Half-Eaten Cave, -10 70 2), Anchor, 8 Bacte Fragments. Then 25,000 Motes |
| 7.deer | Cross the Photon Pathway, talk to Deer | 139 71 -12 | | Or pay Phaser (60 71 -88) 150,000 Motes to skip. Have the Rift Boat in your inventory |
| 7.melon | Kill vampires, craft a Healing Melon | 168 77 80 | `HEALING_MELON` | 12 Vampiric Melons |
| 7.maddox | Show the Healing Melon to Maddox | 205 78 45 | chat `Maddox the Slayer: Very good` | Starts Vampire Slayer |
| 7.slayer | Reach Vampire Slayer 3 | 205 78 45 | | Needed to craft Bloodbadges. Steak Stake (level 2): 18 Coven Seals + 3 Berberis Bunches |
| 7.badges | Craft 6 Bloodbadges | | `BLOODBADGE ×6` | Total: 384 Coven Seal, 12 Bacte and 12 Leech Supreme Fragments, 12 each of Shy, Shadow, Volt, Scribe, Frosty, Splatter Crux |
| 7.bunch | Craft 3 Wilted Berberis Bunches | -63 72 -139 | `WILTED_BERBERIS_BUNCH ×3` | |
| 7.craft | Craft the Vampiric Timecharm | | `RIFT_TROPHY_VAMPIRIC` | |

### 8. Celestial Timecharm — `RIFT_TROPHY_MOUNTAIN` — gate: Mountaintop needs 9:00 and the Vampiric Timecharm secured

| Id | Title | Pos | Done when | Tips |
|---|---|---|---|---|
| 8.pickaxe | Buy an Anti-Sentient Pickaxe from Chipper McPickaxe | 17 102 27 | `ANTI_SENTIENT_PICKAXE` | 24,999 Motes. Old Timer (17 98 19) explains the ores |
| 8.gun | Mine 32 Youngite, craft a Time Gun | 17 102 27 | `TIME_GUN` | + Berberis Blowgun. Needs Timite collection 1 |
| 8.eon | Craft an Eon Pickaxe | | `EON_PICKAXE` | 32 Youngite + Anti-Sentient Pickaxe. Needed to mine Timite |
| 8.chrono | Craft a Chrono Pickaxe | | `CHRONO_PICKAXE` | 64 Timite + Eon Pickaxe. Needed to mine Obsolite. Time Gun: 2s per stage |
| 8.mats | Gather the Ringalia materials | | `YOUNGITE ×20`, `TIMITE ×20`, `OBSOLITE ×20`, `PUFF_CRUX ×64` | Puffs: 10% per kill, better when chained |
| 8.ringalia | Buy Shen's Ringalia from Eleanor X | 24 155 43 | `SHENS_RINGALIA` | After all 5 Eleanors. Also 25,000 Motes + Disinfestor Gloves |
| 8.fame1 | Walk of Fame 1: trace the heart with the Warding Diamathame | -224 18 97 | | Enter through Argofay Doorholder (-5 181 25). Each room's NPC asks for one of your Timecharms: here Chicken N Egg |
| 8.fame2 | Walk of Fame 2: jump where the mirror shows blocks | | | Asks for mrahcemiT esrevrorriM |
| 8.fame3 | Walk of Fame 3: pass the Temporal Pillars | -224 18 42 | | Asks for SkyBlock Citizen |
| 8.fame4 | Walk of Fame 4: calm the snake with the Pungi and mine it | -223 18 4 | | Asks for Living. Bring the Pungi and a pickaxe |
| 8.fame5 | Walk of Fame 5: hit the Globowls into B | -223 18 -12 | | Asks for Globulate |
| 8.fame6 | Walk of Fame 6: break both Blood Effigies within 1:30 | -223 18 -50 | chat `Spike: Fancy that` | Asks for Vampiric. One is up the tree to the right, one through the castle room on the left |
| 8.obo | Show Shen's Ringalia to Obo | -228 22 -63 | chat `Obo: You can go in` | |
| 8.shen | Solve 3 button sequences in the Cerebral Citadel | -260 19 -68 | `RIFT_TROPHY_MOUNTAIN` | Stone buttons, counted from the left: 1) light every lamp 2) 2-4-6 3) 2-5-6-7. Left wooden button resets, right one picks the sequence |

**Eleanors, inserted between `8.mats` and `8.ringalia`.** Three steps each, any order:
- `8.e<N>.talk`: pos in the Rift, done on chat `Goldsworth <N>: Confirm your identity for me`
- `8.e<N>.do`: pos and island below, done on chat `You sense a watchful presence`
- `8.e<N>.claim`: pos in the Rift, done on chat `Goldsworth <N>: You've proven your identity`

| N | Rift pos | Island, pos | Wear (full set) | Legendary+ pet | Hold | Then |
|---|---|---|---|---|---|---|
| I | 0 115 36 | `DeepCaverns` -29 42 -427 (Slimehill lift) | Heat, Flamebreaker, Sorrow, Divan | Armadillo, Mithril Golem, Scatha, Silverfish, Snail | Any drill | Sneak twice within 1s, in the right part of Slimehill |
| V | 6 151 23 | `FarmingIsland` 128 82 -286 | Cropie, Squash, Fermento, Helianthus | Elephant, Mooshroom Cow | Farming tool: Euclid's, Gauss, Turing, Newton, Pythagorean, Eclipse or an upgrade | Type `Eleanor is the best!` |
| VII | 8 180 38 | `ThePark` -467 127 -83 | Golden, Gold Hunter, Divan, Diver's | Ocelot | Any axe (shown: Treecapitator) | Break the jungle logs there |
| IX | 38 130 42 | `DwarvenMines` -151 200 -72 | Sponge, Shark Scale, Nutcracker, Gold / Diamond Hunter, Diver's, Abyssal, Thunder + Thunderbolt Necklace | Flying Fish, Ammonite | Any fishing rod | Splash yourself with a potion. Cave entrance: -121 205 -60 |
| X | 24 155 43 | `SpiderDen` no pos (Arachne's Burrow / Sanctuary) | Any dragon, Kuudra or Wither set, Necromancer Lord, Final Destination, Reaper, Frozen Blaze, others | Wolf, Ender Dragon, Golden Dragon, Enderman, Kuudra, Phoenix, Tiger | Hyperion and other Necron's Blades, Livid Dagger, Shadow Fury, Giant's Sword, Dark Claymore, AotD, others | Vanish: `/hub` or disconnect |

The HUD shows `Wear`, `Pet`, `Hold`, `Then` as tips on the `do` step.

## To confirm in game

- Eleanor I's exact spot. The wiki's `32 64 27` to `52 75 3` is about 400 blocks outside today's Deep Caverns (z -524 to -380 in SkyHanni's map), so it looks outdated. The guide points to the Slimehill lift.
- Eleanor VII's log spot (the first draft had -401 131 -118, about 75 blocks away; the wiki and SkyHanni's Jungle Island marker agree on this one).
- Whether X's `You sense a watchful presence` line arrives before you leave the island. If not, the step is ticked by hand.
- Whether the Walk of Fame accepts a secured Timecharm or wants the item.
- `This is the <Timecharm>!` appears when clicking your own filled Gallery slots.
- The Rift Ender Chest's title contains `Ender Chest`.
- Names inside `convinced` are the plain NPC names (from the first draft; a different spelling ticks nothing).
- Shen's buttons count from the left (the wiki gives numbers, not a direction).

## Not planned yet

- **More API fields** (`bughunter_step`, `shania_stage`, `elise_step`, `objectives.rift_*`): they exist, except that the `rift_*` objective names are unconfirmed, but nothing says which number means which step. Stage 6 covers the same quests.
- **Live Rift Time against the entry gates:** the display's exact format isn't known. The gate stays text.
- **Recipe clicks, Ubik games, Breach finale:** not needed to finish the Timecharms.

## What changed from the first draft

- **Missing:** Rift Boat quest (Reed, 5 parts), Wand of Farming first, Elise before the Gallery, reporting complaints to Barry, Soma's first answer, Warding Diamathame, Eleanor X's vanish step, most entry gates.
- **Wrong:** Barry's location, Eleanor I's and VII's locations, Healing Melon (12, not 14), Steak Stake (18, not 24), Pungi before Living Stillness, Living Metal suit marked optional, Oruo as a boss (he's an NPC; the wiki doesn't list Sun Gecko as needed), Ubik's tips.
- **Cut:** 6 subcommands, changes to Navigation, and what's under "Not planned yet".

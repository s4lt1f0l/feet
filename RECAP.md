# Feet Mod — Project Memory

- **Current Version**: **0.32.2** (installed; almost everything since 0.25.1 is **untested in game**)
- **Repo / Branch**: `feet-base` → `origin/feet-base` (`github.com/s4lt1f0l/feet`), last commit `6359de1` (0.30.11, 2026-12-09, not pushed)
- **User TODOs** (`TODO.txt`, **never commit**): change text for Croesus profit, mute specific player, shuriken on mob HP bar, maybe revert LB logic to pre-0.30.8
- Older detail (stats, coords, history): `git show 5cff24b:RECAP.md`, `git show 6359de1:RECAP.md`

---

## Base, Environment & Build Rules

- **Versioning**: PATCH +1 per installed build; MINOR +1 (PATCH 0) for new module / merge / rename / rework / config migration; 1.0 after core modules tested. 0.29.0–0.29.1 numbers reused (reverted GUI redesign never committed).
- **Rules**: verify = compile + in game. Hypixel: through-wall / hidden-info / danger-zone = gray area → ask first. Never commit `TODO.txt` / `.vscode/`. Update `COMMANDS.md` before every push.
- **User's Hypixel-risk decisions**: Last Breath party auto-send accepted (default off); P5 danger zone HUD accepted; Rift features depth-tested only.
- **Licenses**: Odin (BSD 3-Clause). Credited in `licenses/` + `NOTICE`: SkyHanni (LGPL), IQ (Apache-2.0), NEU-REPO / REI (MIT), SkyOcean (MIT code only; `meowdding-repo` MIT). ItemList (OperationPotato) has **no license** → never copy its code.
- **JDK / memory**: Temurin 25.0.5.8 (MS OpenJDK 25.0.1 C2 JIT crash). No page file (31.6 GB commit limit), game `-Xmx6016m` → `gradlew --stop` after builds. Running game locks the mods jar → can't swap; never leave two Feet jars in `mods/`. User rejects install attempts while playing → build only, install when asked/closed.
- **Startup crash rule**: never build `ItemStack` in a module's field init (`Components not bound yet` NPE in `ModuleManager.<clinit>`) → use `by lazy`. Hit in 0.32.0/0.32.1 ArmorHud `EXAMPLE`, fixed 0.32.2.
- **Build quirks**: bogus "Unresolved reference" / "Daemon compilation failed" / MD5 / FileNotFound `.class` → `gradlew --stop`, delete `build/classes/kotlin` + `build/kotlin` (+ `build/resources`), rebuild `--no-daemon`. Leftover `build/libs/*.tmp` → "Unable to delete file" → remove jars + tmp. Stale `build/resources` once dropped `round_rect_textured.fsh` → game hang + MC reset resource packs. **Check 3 `.fsh` in jar after clean builds.** Python heredocs turn `"\n"` in Kotlin strings into real newlines and can drop backslashes in regexes → check, fix with Edit. PS UTF-8 no BOM: `[IO.File]::WriteAllText`. Multi-line commit: `git commit -F`.
- **Resource packs** (if MC resets them): `options.txt` `resourcePacks:["vanilla","fabric","file/! §3FruitFul §8[§f32x§8] [26.3] JASJ.zip","file/Clear GUI's.zip"]`.
- **MC 26.3**: mouse buttons 1-based (`InputConstants.MOUSE_BUTTON_LEFT = 1`…), use constants. Dyed blocks via `ColorCollection`; `ItemTags.DYEABLE` gone → `CAULDRON_CAN_REMOVE_DYE`. javap jar: `~/.gradle/caches/fabric-loom/26.3/minecraft-merged.jar`. `Screen.extractRenderState` only draws widgets → custom panels first, then `super`. Container-screen tooltips queued in `ScreenEvents.beforeExtract`. MixinExtras available. `AbstractContainerScreen.extractSlot`: first `Slot.getItem()` = render stack.
- **Hypixel server pack** puts private-use glyphs (U+E000–F8FF) in container titles → strip before matching; anchored `^…` title regexes can fail.

---

## Click GUI & HUD Editor

- Single centered window (460×280 GUI px; `Tokens.kt`, `clickgui/ui/kit/`, `Window.kt`), Minecraft font only, `/feet reset clickgui`, `ClickGUI.returnTo` (Item List ⚙). GUI Size 1–4 applied on mouse release via own `leftHeld`.
- HUD editor: snaps (Shift = free), corner scale handle, ghosts for disabled HUDs.
- `Matrix3x2fStack` max depth **16** → nested nodes overflowed → freeze. HUD previews via `Overlay.defer` with scissor clip + try/finally pose.
- **HTML mockup** artifact `VF7GhfjLQVX3gLeKkUByz2` (current + modern look, motion per `emil-design-eng` skill: ease-out `cubic-bezier(0.23,1,0.32,1)`, press scale 0.97, enter 220ms/exit 160ms, tooltip 600ms then instant, hold-to-reset 2s). Not ported. Older redesign ideas (mockup `EzUUYaTk9BnNwqUX5SQeUT`): header, pixel pass, search in settings, inline toggle, HUD rows.

---

## Kuudra

- Modules **Hit Indicator**, **P5 Timer**, **Reminders** (`ModuleConfig.RENAMED`). Last Breath Alert merged into Hit Indicator.
- **Ice Spray / Twilight**: no debuff info from Hypixel → guesses (Ice Spray cone ~7.5, 5s; Twilight = Spirit Bow arrow vanishing ≤3 blocks from box, 20s, needs Twilight poison in inv).
- **Last Breath detection**: shot = `RELEASE_USE_ITEM` holding `LAST_BREATH`; arrows 0–14 ticks later ≤4 blocks from eye. Every shot tracked (`lbShots`) until its arrows land +10 ticks (15 if no arrow, max 100) — newest-only tracking dropped far-shot fero procs (far arrows fly 25–57 ticks; ~1/3 of releases fire no arrow). Hit if: path crossed box (inflate 0.5), last pos ≤3 from box, forward sim (drag 0.99, grav 0.05) reaches box within ping/50+3 ticks (60 if >40 blocks away), or **fero sound** (`iron_golem.attack` / `zombie.break_wooden_door` pitch ~1.33) ≤3 blocks from feet in window, matched to oldest open shot. Only active from first `[NPC] Elle` line until "Ballista is finally ready" (user request).
- **Record Hitbox** (`config/feet/kuudra-hitbox-log.jsonl`): `entity.arrow.hit` in P5 near Kuudra; `lbArrow`, `lbShot` (+`hitSounds`), `lbSound` (arrow-hit sounds while LB arrow flies, any phase, with distArrow to tell party arrows apart), `lbFero` (procs not counted: `far` / `noWindow`).
- **Findings**: client Kuudra box 15.6×15.6; arrow-hit sounds cluster 0–6 blocks from center, 3–8 above feet → server hit area likely **smaller** than client box. Fero sound ~73% within 3 blocks of feet. Old log: 0 of 417 LB arrows had arrow-hit sound rows (sounds logged only in lair, LB shots at y~87) → unknown if LB hits make that sound. Unconfirmed: far-shot procs at your feet; whether `ClientboundDamageEventPacket` (red flash) carries source ids through ViaVersion (offered logging, unanswered).
- **Arrow Poisons HUD**: Twilight / Toxic counts; "first in inventory order" rule unverified.
- **P5**: zero = lair teleport `(-101.5, 6, -105.7)`. Kuudra = MagmaCube size 30, maxHp 100000. Holes E `(-75,12,-104)`, N `(-98,13,-136)`, W `(-132,9,-105)`, S `(-105,11,-76.5)`. Danger zones terracotta green→red, 16t each, y 3–5. Peek Tracer depth-tested.
- **Reminders**: `SWAP TO HOLLOW` on `recovered.*?\(6/6\)`. Build piles (y 78.15): Shop `(-98,-112.93)`, Slash `(-98,-99.07)`, X `(-106,-112.93)`, Equals `(-106,-99.07)`, Triangle `(-94,-106)`, X Cannon `(-110,-106)`; each pre builds nearest pile (IQ naming wrong for Equals/Triangle). Safespots Shop `(-87.5,78,-127.5)`, X Cannon `(-129.5,78,-114.5)`, Square `(-139.5,78,-90.5)`. Elle chat: "Head over to the main platform" = supplies, "Great work collecting my supplies" = build, "Ballista is finally ready" = build done.
- `mc.font.width("§l…")` ignores bold with FruitFul → +1 per bold letter.
- **NoammAddons sound swap (reference)**: `SoundManager.play` HEAD cancellable → match `instance.identifier`, play replacement `SimpleSoundInstance.forUI`, return `NOT_STARTED`; skip own sound to avoid loop. Volume: `AbstractSoundInstance.getVolume` RETURN × mult. Never cancels the sound packet.

## Croesus Profit

- Profit from Contents/Cost lore, bazaar → Coflnet LBIN (5 min cache), Kuudra pet + Lava Leech bonus, GIF `config/feet/profit.gif`. Kuudra key: Infernal 2,328,000 + 80 Corrupted Nether Star equiv.
- Id fixes: `stripStars`; Vitality books → `MANA_VAMPIRE`, `STRONG_MANA`, `HARDENED_MANA`, `FEROCIOUS_MANA`; Dusty Travel Scroll → `NETHER_FORTRESS_BOSS_TRAVEL_SCROLL`; wait until reward slots ≥ `ChestRewards.contentsCount`.

## SkyBlock / Item List / Dye Preview

- **Item List (NEU-REPO)**: REI search syntax; double-click search bar toggles Search Inventory; quality/tier search must be quoted (`"quality: 50"`). Lore Info merged in (Dungeon Quality, Dye Hex). Review items 6–8 left as-is by user.
- **Calculator**: `utils/itemlist/Calculator.kt`; math only if whole text parses AND has ≥1 binary operator; k/m/b, `^ %`; click result copies.
- **Magical Power panel**: Hypixel title is **`(1/6) Accessory Bag`** (page in front); plain `Accessory Bag` screen only scanned if save has ≤1 page. Saved per profile `config/feet/accessory-bag.json` (user: 6 pages, 110 accessories). MP C3 U5 R8 E12 L16 M22 S3 VS5. Families = NEU `talisman_upgrades` ∪ recipe links (NEU misses Haste, Fish Affinity, Crux 1–7, Wolf Ring→Artifact). Cost = min(bazaar / bulk LBIN `https://lb.tricked.pro/lowestbins`, recursive recipe ≤6 deep). Upgrades need 4–9 copies of lower tier → only 1 owned copy free. NEU `trade` recipes bogus (Ender/Wither Artifact = 312 Ench Emerald vs 188M LBIN) → used only when no market price. Non-coin currencies unpriced; collection reqs not checked.
- **Sack Value**: sack menus, `Stored: N/…` lore, instant-sell price, LBIN fallback; All Sacks cache per profile `sack-cache.json`. Gemstone sack unsupported.
- **`SkyblockProfile`**: profile from `You are playing on profile: X`, `config/feet/profile.txt`.
- **Dye Preview (`/feet dye`)**: SkyOcean `dyes.json` + NEU helmet skins (target regex `This (?:helmet )?skin can be applied to …`). Skin variants from NEU `constants/animatedskulls.json` (key = skin id or `<skinId>_<SUFFIX>`, longest id owns key; 48 skins). Not in NEU: Helix Elven, Wither Goggles Kauson, Mutated Helianthus, Dragon Wyvern, Kitsune, Wisp, Shark Scale, Crown of Avarice. Slot icons show pick (Stay mode, icon only). Render hooks: `HumanoidMobRendererMixin`, `LivingEntityRendererMixin`, `AbstractContainerScreenMixin`.
- **Volcano Alert removed (0.31.0, user request)**: module + Lobby Visited HUD deleted. `volcano-lobbies.json` deleted and "Volcano Alert" entry + Click GUI Window State reference removed from `feet-config.json` (backup in session scratchpad). Old code: `git show 6359de1:src/main/kotlin/com/feet/features/impl/skyblock/VolcanoAlert.kt`.
- **Mob Health Bars**: Twilight `ᛤ` / Shuriken `✯` (Shuriken still not working; `nametag-log.jsonl`).
- **Armor HUD (0.32.0, new, render)**: `ArmorHud.kt`, icons + names (`hoverName`), Layout Vertical/Horizontal, Show Names, Background. Empty slot keeps gap. Untested in game.
- **MP add tracking (0.32.1)**: bag only learns a page when opened → user had to flip all pages. Now `trackMoves`: accessory leaving player inventory (+cursor) while bag open → saved as owned on page 0; returning to inventory → removed; real page scan containing it → removed from page 0. Removals into other pages still need that page opened; dropping an accessory with bag open falsely marks owned until… never (rare). Untested in game.
- **Sack Value live update (proposed, not built)**: parse `[Sacks]` chat hover deltas onto `sack-cache.json`; waiting on user answers (per-sack update? last-sync line?).
- Other modules: Ultra Rare Book Alert, Etherwarp Aim, Route Guide, `/fnav`, Send Coords, Lava Replacement, CPS Counter, Rift modules.

---

## Pending & Open Items

1. **In-game testing**: everything since 0.26.
2. **Data**: Kuudra runs → compare `lbShot` geo vs fero, check `lbFero` far rows and `lbSound`; maybe shrink hit area to measured region (r ≈6, y 2–10). Shuriken nametags.
3. **Open decisions**: Kuudra damage-packet logging (offered); Hollow panel vs other mod "6/6" overlap; Route Guide waypoint pairing; Windows page file.

## Session 2026-12-10: logger inventory (question only, no code change)
- Active data loggers (2, both default ON, append JSONL to `config/feet/`): **Record Hitbox** (P5 Timer setting, written by `KuudraP5Timer.kt:388` + `KuudraHitIndicator.kt:533` → `kuudra-hitbox-log.jsonl`) and **Record Nametags** (Mob Health Bars, `MobHealthBars.kt:77` → `nametag-log.jsonl`). Both files exist in Prism config. Lair block logger / `kuudra-p5-log.jsonl` writer no longer in code (only referenced in comments).
- Logger usage (local time +07): `kuudra-hitbox-log.jsonl` 25 MB, 39,468 rows, 2026-12-05 23:51 → 2026-12-10 09:01 (37,351 P5 arrow-hit, 1,062 lbArrow, 718 lbShot, 280 lbFero, 57 lbSound). `nametag-log.jsonl` **291 MB**, 375,367 rows, 2026-12-05 23:44 → 2026-12-10 16:55 (still writing every session); 0 Shuriken `use` rows, last `✯` nametag 2026-12-09 19:15 → huge file, little value.
- **Log analysis + Record Nametags removed (0.32.3)**:
  - **Shuriken mark FOUND** (live test 2026-12-10 16:57): after `FAKE_SHURIKEN` throw, mob HP stand gets trailing aqua (`55FFFF`) private-use glyph **`\ue01a`** after `❤ ` (e.g. `[Lv151] …Magma Cube 400k/400k❤ \ue01a`), ~0.8s after throw. Current `effectFlags` checks `✯` + aqua → never matches. 1 sample only. Fix not yet applied (asked user).
  - White/rainbow `✯N✯` / `✧N✧` stands = damage splash numbers (crit), NOT Shuriken. Twilight `ᛤ` = `AA00AA` between name and HP (128 rows). Mob nametags carry private-use icons `\ue07c` (AA0000), `\ue084` (00AA00, Kuudra Follower), `\ue076` etc. before name.
  - Hitbox log: 718 LB shots; 253 (35%) no arrow/uncounted; ~110 fero-confirmed shots, ~97% of them also geo-hit (crossed/near/predicted) → geo detection validated vs real procs (false-positive rate unknown). lbFero uncounted: 220 noWindow, 60 far; fero dist from feet p50 ~1.6, p90 3.7. 57 lbSound rows, all non-fero arrow.hit, mostly `crossed`.
  - Removed: `recordNametags` setting, `nametag-log.jsonl` writer, Shuriken `use` logging (`MobHealthBars.kt`). Log file deleted (old jar in running game may recreate it until restart). Built `Feet-0.32.3.jar`; **not installed** — game running (0.32.2 in mods).
- **0.32.4**: Shuriken detection now matches aqua `\uE01A` (`SHURIKEN_MARK`) instead of aqua `✯`; display glyph still `✯`. Clean build, installed (game closed, replaced 0.32.2). `nametag-log.jsonl` gone. Untested in game.

## Party Commands plan (2026-12-10, plan only)
- Plan: `PARTY_COMMANDS_PLAN.md`. Sources: Devonian `PartyCommands.kt` (**GPL-3 → ideas only, no code**), Odin `ChatCommands.kt` + `PartyUtils.kt` (BSD, portable). Feet has no PartyUtils (removed with Odin features); has `sendCommand`, `ServerUtils.currentPing/getTpsString`, `LocationUtils.currentArea`, Send Coords keybind pattern, `/fnav action` clickable pattern.
- **Rule conflict**: auto-reply to others' `!cmd` = auto-send on event → against Feet rule. Proposed Confirm mode (clickable [Run] / Run Key, one send per press) default, Auto opt-in. 6 open questions to user (mode, groups, channels, whitelist, own messages, queue slash cmds). Target 0.33.0.
- Party Commands answers: mode **both** (Confirm default); **party chat only**; **blacklist** (blacklisted sender ignored fully) instead of whitelist; **no** `/feet f7` slash cmds. Pending: which command groups (user asked "?"), own-message behavior (user asked to explain).
- Party Commands plan **final**: all groups; Confirm mode = only `!pt`/`!w`/`!kick` need [Run] (everyone incl. self), rest auto; Auto mode = all auto. User accepted auto-send ban risk. No DM `!invite`. Not built yet.
- Party Commands: queue cmds check Feet's own **Join Cooldown** (30 s default, user: believed Hypixel value, from last /joininstance sent; Hypixel's msg has no seconds); blocked → `/pc Queue cooldown: Xs`, no join.
- Explained to user: Queue (Leader) = any non-blacklisted member types !f7 etc.; Feet runs /joininstance only if YOU are leader (Hypixel lets only leader start instance).
- **Party Commands built (0.33.0)**: `features/impl/skyblock/PartyCommands.kt`, `utils/skyblock/PartyUtils.kt` (Odin port, subscribed in `FeetMod`, strips private-use glyphs via `PartyUtils.clean`), `/feet pcmd [run|clear|blacklist add|remove]` in `MainCommand.kt`, blacklist `config/feet/party-blacklist.json`. Buttons via `ChatActions` (`/feetnav action`). Sends go through an outbox (Delay ticks, ≥1 s gap); `lastJoin` also set by typed `/joininstance`/`/joindungeon` (`MessageSentEvent`). `!kick` needs a name; pt/kick never target self. Leader known only after a party chat line that names leader (invite/transfer/`/p list`) → if Feet loaded mid-party, run `/p list` once. Module default off. Installed; game was closed. Untested in game. COMMANDS.md updated.
- Auto requeue NOT in Feet. Odin `DungeonQueue`: Auto Requeue sends `/instancerequeue` N s after `> EXTRA STATS <` (off by default, disabled on party leave / !dt), Kuudra variant in Odin `nether/Misc.kt`. Odin also uses **30 s warp cooldown counted from `[RANK] X entered (MM) The Catacombs, Floor N!`** (instance enter, not join sent). Pure automation → flagged to user.
- **0.33.1**: Join Cooldown now starts at instance enter (regex `\w{1,16} entered (?:MM )?(?:The Catacombs|Kuudra)`, Odin's dungeon line; **Kuudra enter text unverified** → if it never matches, Kuudra queue has no cooldown). Duplicate queued join blocked while one waits in outbox. **Auto Requeue** dropdown in Party Commands: Requeue Dungeon / Requeue Kuudra (both default off), Delay 2 s, Stop On Leave (PartyUtils.lastLeave > runStart). Skips if any `!dt` pending, or in party but not leader. Sends `/instancerequeue`. Built + installed. Untested in game.

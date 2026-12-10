# Party Commands — implementation plan

Status: **built in Feet 0.33.0** (2026-12-10), untested in game. [Run]/[Ignore] buttons reuse `ChatActions` (`/feetnav action`), so no `/feet pcmd action`.

## Sources read (2026-12-10)

| Source | File | License | What we can take |
|---|---|---|---|
| Devonian (Synnerz) | `features/misc/chat/PartyCommands.kt` | **GPL-3.0** | Ideas only. **No code**: copying GPL code into Feet would force the whole mod to GPL. |
| Odin (odtheking) | `features/impl/skyblock/ChatCommands.kt`, `utils/skyblock/PartyUtils.kt` | BSD 3-Clause (already Feet's base) | May port code; keep Odin credit (already in `LICENSE`). |

### How they work

- **Devonian**: party chat message starting with `!` → runs a command next tick. Leader actions gated by a whitelist (`/dv pcmd <name>`). Info: `!coords`, `!fps`, `!ping`, `!tps`, `!location`. Queue: `!e`, `!f1-7`, `!m1-7`, `!t1-5`.
- **Odin**: regex for Party / Guild / DM / Co-op; per-channel and per-command toggles; `Delay` 0–20 ticks (default 6) against "Woah slow down"; reply in same channel. Party state from `PartyUtils` chat parsing. Partial-name match for `!pt`/`!kick` against party members.

## ⚠ Hypixel rule note (user decided 2026-12-10)

Auto replies to other players' `!` commands = automated chat on an event → against Feet's own rule ("never auto-send on events") and outside Hypixel's allowed categories. Ban risk accepted by user. Only `!pt`, `!w`, `!kick` keep a click in Confirm mode.

## Decisions

1. **Mode: both.** Confirm (default) and Auto.
2. **All command groups** built: Info, Fun, Party, Queue, Downtime.
3. **Party chat only** (no DM / Guild / Co-op).
4. **Blacklist** instead of whitelist: a blacklisted sender's `!` commands are ignored entirely. Everyone else (and you) can trigger everything.
5. **Confirmation rule, applies to everyone incl. you:**
   - Confirm mode: `!pt` (+ `!ptme`, `!transfer`), `!w` / `!warp`, `!kick` / `!k` show a **[Run] [Ignore]** chat line; nothing is sent until you click [Run] or press Run Key. **Every other command runs right away.**
   - Auto mode: everything runs right away, including `!pt` / `!w` / `!kick`.
6. **No** `/feet f7`-style queue slash commands.

## Commands (typed in party chat)

Prefix `!`, case-insensitive. Aliases after `/`. **Leader** = only acts while you are party leader. **Click** = needs [Run] in Confirm mode.

### Info (reply with `/pc`)

| Command | Reply |
|---|---|
| `!coords` / `!co` | `x: 12, y: 70, z: -340` (your position) |
| `!fps` | `FPS: 144` |
| `!ping` | `Ping: 45ms` (`ServerUtils.currentPing`) |
| `!tps` | `ServerUtils.getTpsString()` |
| `!location` / `!loc` | `Location: Crimson Isle` (`LocationUtils.currentArea`) |
| `!holding` | held item name |
| `!time` | your local time |
| `!help` / `!h` | list of enabled commands |

### Fun

| Command | Action |
|---|---|
| `!cf` | `/pc` heads / tails |
| `!dice` | `/pc` 1–6 |
| `!8ball` | `/pc` random 8-ball answer |
| `!boop <name>` | `/boop <name>` |

Dropped from Odin: `!odin` (Discord link), `!racism`.

### Party (Leader)

| Command | Runs | Click |
|---|---|---|
| `!warp` / `!w` | `/p warp` | **yes** |
| `!pt [name]` / `!ptme` / `!transfer` | `/p transfer <name or sender>` (partial name → member) | **yes** |
| `!kick <name>` / `!k` | `/p kick <name>` | **yes** |
| `!allinvite` / `!allinv` | `/p settings allinvite` | no |
| `!promote [name]` | `/p promote <name or sender>` | no |
| `!demote [name]` | `/p demote <name or sender>` | no |
| `!kickoffline` / `!ko` | `/p kickoffline` | no |
| `!inv <name>` | `/p invite <name>` | no |
| `!reinvite` / `!reinv` | `/p invite <sender>` after 5 s | no |

### Queue (Leader)

| Command | Runs |
|---|---|
| `!e` | `/joininstance catacombs_entrance` |
| `!f1`–`!f7` | `/joininstance catacombs_floor_one` … `catacombs_floor_seven` |
| `!m1`–`!m7` | `/joininstance master_catacombs_floor_one` … |
| `!t1`–`!t5` | `/joininstance kuudra_normal` / `_hot` / `_burning` / `_fiery` / `_infernal` |

**Join cooldown:** Hypixel only says an instance join is still on cooldown, without the seconds, so Feet keeps its own timer: **Join Cooldown** (default 30 s, believed Hypixel value) from the last `/joininstance` sent (by Party Commands or typed by you). A queue command during cooldown does **not** join; it replies `/pc Queue cooldown: 23s` instead.

### Downtime

| Command | Action |
|---|---|
| `!dt [reason]` / `!downtime` | Stores reminder for sender. At run end (dungeon `> EXTRA STATS <` or Kuudra Elle end line): title alert + chat list "Steve: food"; if you set one, `/pc Downtime needed: <reason>` (Odin behaviour). |
| `!undt` / `!undowntime` | Removes sender's reminder. |

## Feet slash commands (new)

| Command | What it does |
|---|---|
| `/feet pcmd` | Lists enabled `!` commands and current mode. |
| `/feet pcmd blacklist` | Lists blacklisted names. |
| `/feet pcmd blacklist add <name>` | Ignores that player's `!` commands (1–16 chars). |
| `/feet pcmd blacklist remove <name>` | Removes a name. |
| `/feet pcmd run` | Runs the newest pending `!pt`/`!w`/`!kick` (same as Run Key). |
| `/feet pcmd clear` | Drops all pending commands. |
| `/feet pcmd action <token>` | Internal, used by the [Run]/[Ignore] chat buttons (like `/fnav action`). |

All go into `COMMANDS.md` before push.

## Settings (module **Party Commands**, category skyblock)

- **Mode**: Confirm / Auto (default Confirm)
- **Run Key** (keybind), **Pending Timeout** (default 30 s), **Request Sound** (on)
- **Delay** (ticks, default 6) before any auto send
- **Join Cooldown** (seconds, default 30) for queue commands
- Dropdown **Commands**: toggle per group — Info, Fun, Warp, Transfer, Kick, Allinvite, Promote/Demote, Kick Offline, Invite, Reinvite, Queue, Downtime (all on).

## Code plan

1. **`utils/skyblock/PartyUtils.kt`** (port Odin, BSD): leader, members, inParty from chat (join/leave/kick/transfer/disband/`/p list`). `isLeader()`. Add to `FeetMod` subscribe list. → verify: compile; in game join/leave/transfer updates (dev message).
2. **Party chat parser**: `Party > [RANK] Name: msg`, strip rank, `ቾ ⚒` badges and Hypixel private-use glyphs (U+E000–F8FF). Skip if sender blacklisted. → verify: `devMessage` of parsed (name, msg).
3. **`features/impl/skyblock/PartyCommands.kt`**: `!cmd` → action. Click set (`pt`, `w`, `kick`) in Confirm mode → pending queue (max 5, timeout) + chat line `[Run]` / `[Ignore]` via `ClickEvent.RunCommand("/feet pcmd action <token>")`; Run Key / `/feet pcmd run` = newest. Everything else → send after `Delay`. Min 1 s between sends. Register in `ModuleManager`.
4. **`MainCommand.kt`**: `pcmd` subtree; blacklist saved to `config/feet/party-blacklist.json`.
5. Queue join cooldown: timestamp of last `/joininstance` (own sends + typed `/joininstance` via existing `MessageSentEvent` from `ChatScreenMixin`).
6. Downtime reminder (end-run regexes from Odin).
7. Docs: `COMMANDS.md`, CLAUDE.md module list, RECAP.
8. Version **0.33.0**. Build, install, test in a party: warp/pt/kick confirm, info replies, queue + cooldown reply, blacklist, downtime.

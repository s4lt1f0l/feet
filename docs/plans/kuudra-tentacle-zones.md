# Plan: Kuudra Tentacle Zones

Goal: during the **supply phase** of an **Infernal** Kuudra run, show where tentacles can grab you right now and warn you when you stand inside that area. Anywhere outside the red zones counts as safe.

Decisions (2026-11-30, from user):
- Tentacles are **visible entities** that rise from the lava.
- Output: **live danger zones** around each tentacle, drawn in the world, plus a **warning alert** when you are inside one.
- Tier: **Infernal only**.

Unknowns (Phase 0 answers these, so nothing below is guessed):
1. Entity type and filter for a tentacle (mob class, size, HP, name, equipment, armor stand parts?).
2. Grab reach: radius from the tentacle base, any height limit, wind-up time before a grab.
3. What a grab looks like client-side: velocity packet on the player, teleport, chat line, title?
4. Supply phase start/end signals (Elle chat lines). Existing `kuudra-p5-log.jsonl` only has late-phase Elle lines (e.g. "One last flail before admitting defeat, huh?"), no supply-phase ones, so they must be logged.
5. How to detect the Infernal tier (sidebar/scoreboard line or chat).

> **Done 2026-11-30 (v0.23.0):** Phase 0 is implemented as the shared `KuudraRecorder` module (one log, `config/feet/kuudra-research-log.jsonl`, for both plans).

## Phase 0: Research logger (ships first, collects data)

New module `KuudraTentacleZones` (`features/impl/nether/KuudraTentacleZones.kt`, `areas = setOf(Island.Kuudra)`), registered in `ModuleManager.kt`. First version = logger only.

Setting **Record** (default on) → `config/feet/kuudra-tentacle-log.jsonl`, same style as `KuudraP5Timer`:
- `chat`: every chat line in Kuudra (to find Elle phase lines and any grab message).
- `title`: titles and subtitles.
- `sidebar`: scoreboard lines once per run (to find the tier).
- `spawn` / `remove`: every non-player entity added or removed within 64 blocks (`ClientboundAddEntityPacket` / remove packet): id, type, pos, size (slime/magma cube), custom name, max HP, equipment, passengers/vehicle.
- `scan` every 5 ticks: player pos plus all non-player entities within 32 blocks (id, type, pos).
- `motion`: `ClientboundSetEntityMotionPacket` for the local player, and position jumps > 2 blocks per tick (candidate grab signals).
- **Mark Grab** keybind: writes a `mark` entry with pos, so you can tag "I just got grabbed" by hand as ground truth.

Verify: compile, build, install. Then **you** play 3–5 Infernal runs with Record on, pressing Mark Grab on each grab.

## Phase 1: Analyse logs → model

From the logs (scripted analysis, like the P5 timing work):
- Tentacle filter: the entity type/size/name shared by entities near each `mark`.
- Reach `R`: largest horizontal distance tentacle → player at grab time, versus closest distance with no grab. Set `R` = the boundary plus a small margin (same method as the Ice Spray 7.28/7.62 split).
- Supply phase window: the Elle chat lines at start and end.
- Tier detection line.
- Results go into `RECAP.md` and become hardcoded constants in the module (no guessed values).

## Phase 2: Feature

- **Phase gate**: active only in Kuudra, Infernal, between the supply start and end lines (reset on `LevelEvent.Load`).
- **Tracking**: each tick, collect live tentacle entities with the Phase 1 filter.
- **World render**: a red translucent ground circle (radius `R`) at each tentacle base, plus an outline. Settings: Show Zones, Zone Color.
- **Warning alert**: when your horizontal distance to any tentacle is < `R` + Safety Margin, show the callout "TENTACLE ZONE" with a sound. Reuse the `ScreenAlert`/callout path from `KuudraHitIndicator`. Rate-limited, repeats only after you leave and re-enter. Settings: Alert, Alert Sound, Safety Margin (default 0.5).
- Keep Record (now also logs alerts fired vs grabs, to tune `R`).

Verify: compile, build, install; in game on Infernal, check that alerts fire before real grabs and zones line up with tentacles. Any in-game check not done gets marked untested in `RECAP.md`.

## Risks

- The grab may be decided server-side with no visible tentacle near you (e.g. the tentacle model sits far from the grab point). Phase 1 will show this; if so, the zone has to come from a fixed offset/area, not entity distance.
- Ping: the server may grab before the client sees the tentacle. Safety Margin and Phase 1 timing data cover this.
- Only the Infernal tier is supported; other tiers may behave differently.

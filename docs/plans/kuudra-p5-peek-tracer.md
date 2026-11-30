# Plan: Kuudra P5 Peek Tracer

Goal: in **P5** (Kuudra's lair) on **Infernal**, each time Kuudra peeks out, draw a straight **tracer** line from you to Kuudra. It shows from the moment the peek is detected until Kuudra goes back under.

Decisions (2026-11-30, from user):
- Straight tracer to Kuudra's current position (no pathfinding, no fixed spots).
- Visible from peek until it hides.
- Lives **inside `KuudraP5Timer`** (it already finds the Kuudra entity and detects the lair teleport).
- Infernal only.

Existing pieces:
- `KuudraP5Timer`: Kuudra = `MagmaCube` with size 30 and max HP 100000 (`trackKuudra`); lair teleport is detected (`r.lairTick`); `RenderExtractEvent` hook already used for the title.
- `utils/render/RenderUtils.kt`: `RenderExtractEvent.drawTracer(to, color, depth, thickness)`, so no new render code is needed.
- `kuudra-p5-log.jsonl` (223 runs) stops **3s after the lair teleport** (`endClientTick = clientTick + 60`), so there is **no data on P5 peeks yet**.

Unknowns (Phase 0 answers them):
1. What a peek looks like client-side: does the Kuudra magma cube rise above a lava Y level, teleport between holes, or turn visible/invisible? Is it even the same entity as in P4?
2. Lava surface Y in the lair, and the Y threshold that separates "peeking" from "under".
3. Peek spots (to check the detection, not to draw).
4. Infernal tier detection (shared with Tentacle Zones).

> **Done 2026-11-30 (v0.23.0):** Phase 0 is implemented as the shared `KuudraRecorder` module (one log, `config/feet/kuudra-research-log.jsonl`, for both plans).

## Phase 0: Log P5 (extends existing Record)

In `KuudraP5Timer`, with Record on:
- After the lair teleport, keep a **P5 log** going until Kuudra dies/leaves (`LevelEvent.Load`, or Kuudra removed with no new one after 10s), instead of stopping after 3s.
- `p5_tick` every 2 ticks: player pos, Kuudra pos/Y, `isInvisible`, size, HP if available; also any other magma cube with size ≥ 20 (in case P5 Kuudra is a different entity).
- `p5_spawn` / `p5_remove` for big magma cubes.
- Elle chat and titles (already logged).

Verify: compile, build, install. **You** play 2–3 Infernal runs to P5 with Record on.

## Phase 1: Analyse → peek rule

- From the `p5_tick` Y traces: find the lava level and the peek threshold `PEEK_Y` (with hysteresis, e.g. up at `PEEK_Y`, down at `PEEK_Y - 1`, so it doesn't flicker).
- Confirm which entity to track in P5.
- Hardcode the constants (no guesses), and note them in `RECAP.md`.

## Phase 2: Feature

In `KuudraP5Timer`:
- State `peeking` = in lair (after lair teleport), Infernal, Kuudra Y ≥ `PEEK_Y` (with hysteresis). Reset on `LevelEvent.Load`.
- `on<RenderExtractEvent>`: if `peeking && peekTracer`, call `drawTracer(kuudraTargetPoint, color, depth = false, thickness)`. Target = center of Kuudra's bounding box (or its top, if the center sits below the lava; pick from Phase 1 data).
- Settings (new, keep existing names unchanged so the config stays valid): **Peek Tracer** (on), **Tracer Color**, **Tracer Thickness** (3).
- Record also logs `peek_start` / `peek_end` so detection can be checked against real peeks.

Verify: compile, build, install; on Infernal P5, the line appears on each peek and disappears when Kuudra hides. Mark as untested in `RECAP.md` until checked in game.

## Risks

- If Kuudra in P5 is invisible or not a magma cube client-side, the detection must use a different signal (spawn packets, particles, or sound); Phase 0 logs cover entity spawns to find this.
- A tracer drawn through walls is always on top; that's intended.

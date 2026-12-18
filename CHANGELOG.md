# Changelog

Newest first. One entry per installed build, starting with 0.36.0; for older versions see `git log`.

## 0.37.2 (2026-12-17)

- P5 Timer: removed the fixed `Show Title` setting so `P5 Countdown` is the only countdown (fixes duplicate countdown text and prevents overwriting Ragnarock's vanilla Title alert in Kuudra).
- HUD Editor: fixed HUDs scaled below 100% blocking clicks, hover tooltips, and scrolling on elements behind their invisible unscaled bounds.

## 0.37.1 (2026-12-17)

- P5 Timer: added a movable **P5 Countdown** HUD in `/feet edithud` alongside the existing `Show Title` option.
- Internal project folder cleanup (`mixin/`, `features/`, `ui/`, `utils/`) and deduplicated `licenses/` packaging (no gameplay or config changes).

## 0.37.0 (2026-12-17)

- New module **Ragnarock** (Skyblock): announces gained Strength (`1.5×` axe Strength) to local chat and optionally party chat (`Announce in Party`, default off), with preset message styles (`Odin`, `Compact`, `Detailed`, `Custom`), Cast & Cancel alerts (`Title`, `Callout`, `Neon`, `Glitch`, `Flashy` + `Ragnarock Alerts` HUD), and dual detection supporting Hypixel's updated wolf-howl sound plus an action-bar fallback.

## 0.36.6 (2026-12-15)

- Timecharm Guide: paths to Barry HQ now lead to the teleporter in Barry Center instead of through the ground.

## 0.36.5 (2026-12-15)

- Timecharm Guide: Barry's protestors (SkyBlock Citizen Timecharm) now show only the correct answer in chat (`Correct Answers` setting).

## 0.36.4 (2026-12-15)

- Timecharm Guide: marks the Blood Effigies in Stillgore Château that can be broken (`Blood Effigies` setting).
- Timecharm Guide: numbers Shen's stone buttons in the Cerebral Citadel 1–7 (`Shen Buttons` setting).

## 0.36.3 (2026-12-15)

- Timecharm Guide: checklist beside the inventory and the Rift Guide menu (`Side Panel` setting).
- Timecharm Guide: hovering a step shows its full title and tip; the list opens at your current step.

## 0.36.2 (2026-12-15)

- Timecharm Guide: imports secured Timecharms, some quests and Rift Ender Chest items from the Hypixel API (`Hypixel API` setting).

## 0.36.1 (2026-12-15)

- Timecharm Guide: automatic path to the next step (`Auto Path` setting).
- Timecharm Guide: items in the Rift Ender Chest count toward steps.

## 0.36.0 (2026-12-15)

- New module **Timecharm Guide**: next step to all 8 Rift Timecharms with HUD, marker and checklist (`/feet timecharm`).
- Item List: calculator result in the search bar is yellow.

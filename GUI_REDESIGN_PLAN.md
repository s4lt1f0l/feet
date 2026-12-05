# Click GUI 2 — redesign plan

Mockup: https://claude.ai/artifact/EzUUYaTk9BnNwqUX5SQeUT (interactive; drawn at Click GUI Size 2, Pixelify Sans stands in for the Minecraft font).

## Goals
1. Find and toggle a module faster (fewer clicks, no need to open a module to flip it).
2. Show what matters **where you are** (Kuudra, Dungeon, Rift…) first.
3. Show what you changed from default, and undo it in one click.
4. Stay pixel-crisp in game: Minecraft font, 1 GUI px lines, integer Click GUI Size.

## Constraints (keep)
- Minecraft font only (one size; hierarchy = color, bold, caps, 2x for the wordmark only).
- Window stays 460×280 GUI px (auto-shrink rule: screen ≥ 484×304 per size step). Fullscreen setting kept.
- Module / setting names unchanged (config keys). Click GUI settings stay under "Settings".
- Existing kit (`clickgui/ui/kit`, `Tokens.kt`, Compose runtime) — restyle, no new framework.
- Visual only; nothing here touches gameplay or packets.

## Ideas
| # | Idea | What the user sees | Code |
|---|------|--------------------|------|
| 1 | **Here now** view | Sidebar "FOR YOU › Here now": modules whose `areas` contain the current area, plus enabled area-less ones. GUI opens on it when in a known area. | `LocationUtils.peekArea()` + `Module.areas` (both exist) |
| 2 | **Starred** modules | ★ in settings pane header; "Starred" sidebar entry; ★ next to name in list. | New key in `ClickGUIModule.windowState` (comma list) |
| 3 | **Inline toggle** in list | Square switch on each row: click row = select, click switch = toggle. Enter still toggles. Toast confirms. | `ModuleList` row in `Window.kt`, reuse `Toasts` |
| 4 | **Changed settings** | Accent dot on module row + on each changed setting; hover ↺ resets one; header button "↺ Reset N changed". | `Setting.default` / `reset()` already exist |
| 5 | **Search into settings** | Row subtitle "Setting: Danger Sound" (accent), matching sections auto-open, matched label tinted. | Extends existing `matchingSetting` / `matchesSearch` |
| 6 | **Area chip** | Pane chip "Active here" (accent) or "Rift only · inactive here" (amber); list rows from other areas dimmed 70%. | Existing `areaLabel()` / `inArea()` |
| 7 | **HUD rows** | HUD setting shows a tiny live preview chip + "Move" button (opens HUD editor with that HUD selected). | `HUDSetting` row + `HudManager` select |
| 8 | **Status bar** | Bottom 16 GUI px: "N modules on · Config saved" + key hints. | New composable under the body |
| 9 | **Pixel visual pass** | 1 GUI px lines everywhere, square knobs, 8×8 pixel icons per category, radii 3/5 only, accent only for on / selected / changed. On-category counts "3/4". | `Tokens.kt`, `Kit.kt`, sidebar |
| 10 | **Header** | Wordmark at 2x, location chip, wide search with "Ctrl F" hint, labelled "HUD Editor" button. | `WindowHeader` |

## Layout (GUI px, window 460×280)
- Header 28 · status bar 16 · body 236.
- Sidebar 92 (sections FOR YOU / CATEGORIES / FEET) · module list 168 · settings pane 200.
- Module row 2 lines (name + description / match), 29 tall. Setting row 18 tall.

## Phases (each: compile → build → install → in-game check)
1. **Visual pass** (idea 9, 10, 8): tokens, icons, switch style, header, status bar. Check: GUI Size 1–4, Fullscreen on/off, 720p + 1080p fit.
2. **List** (3, 6): inline toggle, keybind chip, area dimming. Check: toggle without selecting, Enter, ↑↓.
3. **Here now + Starred** (1, 2): sidebar sections, window state save/restore, `/feet clickgui` reset clears stars? (ask).
4. **Settings pane** (4, 7): changed dots, reset one/all, HUD preview + Move.
5. **Search** (5): setting-match subtitle, auto-open sections.

## Risks
- Width: 460 px window, Minecraft font ~6 px/char → descriptions truncate hard; settings pane only 200 px (selectors with 3+ options may need a dropdown fallback).
- Reset-all is destructive: needs confirm (second click) or an undo toast.
- Colors with alpha / HUD settings must not count as "changed" wrongly (compare with `default` per type).
- More rows per screen → check Compose recomposition cost (already fine for ~25 modules).

## Open questions
- Default accent (mockup mint `#5EE0A0`) or keep current Click GUI color?
- Open on "Here now" automatically, or keep last-opened category?
- Should `/feet clickgui` reset also clear stars?
- Reset-all: confirm click or undo toast?

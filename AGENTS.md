# AGENTS.md

This file provides guidance to AI coding agents (Antigravity, etc.) when working with code in this repository.

## Project

Feet — client-side Fabric mod, Kotlin + Java mixins. Stripped-down base (forked from Odin, BSD 3-Clause — keep LICENSE): Odin's features were removed, keeping the ClickGUI/HUD framework; Feet's own features are built on top (dungeon, Kuudra, SkyBlock, Rift and render modules; see `README.md`). Minecraft/loader/dependency versions live in `gradle.properties`; mod metadata in `src/main/resources/fabric.mod.json` (placeholders expanded from gradle properties at `processResources`).

## Commands

- Build jar: `./gradlew build` → `build/libs/Feet-<version>.jar`
- Run dev client: `./gradlew runClient` (DevAuth enabled, account `main`; mixin debug export on)
- No test suite exists. Verify changes by compiling (`./gradlew compileKotlin compileJava`) and running the client.

## Versioning

`mod_version` in `gradle.properties`, format `MAJOR.MINOR.PATCH` (currently `0.x`):

- **PATCH +1**: every installed build (fix, tweak, new setting).
- **MINOR +1, PATCH → 0**: new module, module merged/renamed, GUI/HUD rework, or config migration (`ModuleConfig.RENAMED` / changed setting keys) — a downgrade past it may lose settings.
- **MAJOR → 1.0**: once the core modules are tested in game; after that, MAJOR +1 only when saved configs break.
- Commit message: `Feet X.Y.Z: feature, feature, fix`.

Toolchain targets Java 25 (Kotlin `jvmTarget = JVM_25`, mixin `compatibilityLevel: JAVA_25`). Kotlin compiles with `-Xlambdas=class`, required by Commodore (command DSL) — don't remove.

**JDK setup (Windows):** builds need a full JDK 25 (javac) — no toolchain auto-download is configured, so Gradle fails with "Cannot find a Java installation ... languageVersion=25" if none is installed. Machine `JAVA_HOME` = `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.8-hotspot\` (Temurin 25.0.5.8). If that folder is missing, reinstall it to the same path with `winget install --id EclipseAdoptium.Temurin.25.JDK --version 25.0.5.8 -e --silent --force` (`--force` needed: winget may still think it's installed). Prism's bundled Java 25 is a JRE only — fine for `compileKotlin`, not `compileJava`/`build`. Other JDKs (21) live in `~/.jdks`.

## Architecture

**Entrypoint** `FeetMod` (`src/main/kotlin/com/feet/FeetMod.kt`): registers Commodore commands and subscribes core singletons (utils, listeners, `ModuleManager`, etc.) to the `EventBus`. A new always-on utility object must be added to that subscribe list or its `on<...>` handlers never fire.

**Events** (`events/`, `events/core/`):
- Custom `EventBus`. Listeners register via `on<EventType> { ... }`, `onReceive<PacketType> { }`, `onSend<PacketType> { }` — normally inside an object's `init` block.
- Listeners are keyed by the subscriber's *class*; they only run while that object is subscribed (`EventBus.subscribe/unsubscribe`). Invokers are rebuilt on subscribe changes.
- Events are posted from Java mixins (`src/main/java/com/feet/mixin/mixins/`) and from `EventDispatcher` (Fabric API callbacks → Odin events). New mixins must be listed in `src/main/resources/feet.mixins.json`. Access widener: `src/main/resources/feet.accesswidener`.
- `CancellableEvent` + `postAndCatch()` lets handlers cancel vanilla behavior from mixins.

**Modules** (`features/`):
- Each feature is an `object X : Module(name, description, ...)` under `features/impl/<category>/`. Category is inferred from package name (dungeon/boss/render/skyblock/nether/rift) unless passed explicitly.
- Must be registered in the `registerModules(...)` list in `ModuleManager.kt` (`ClickGUIModule` lives in `clickgui/`, all others in `features/impl/`).
- Enabling subscribes module to EventBus, disabling unsubscribes. `@AlwaysActive` keeps it subscribed while disabled; `@DevModule` only loads in dev environment.
- Settings declared as delegated properties: `private val foo by BooleanSetting(...)` (`provideDelegate` auto-registers). Types in `clickgui/settings/impl/`. HUDs: `private val hud by HUD(name, desc, toggleable) { example -> ...; w to h }` — lambda returns drawn size; `example` = editor preview.
- Settings persist to `config/feet/feet-config.json` via `ModuleConfig` (keyed by lowercase module name / setting name — renaming either breaks saved configs).

**UI**: ClickGUI/HUD editor in `clickgui/`; custom UI framework in `utils/ui/` built on bundled Compose runtime (state via `mutableStateOf`, e.g. `Module.enabled`). Compose runtime is shaded via the `bundled` configuration.

Optional integrations**: ModMenu and Iris are `compileOnly` — guard usage (see `IrisCompatability`).
### MUST DO:
- BEFORE EACH PROMPT, READ RECAP, AFTER EACH PROMPT, RECAP YOUR FINDINGS AND ACTIONS , RECORD THEM INTO RECAP.md
- REMOVE the old builds in libs folder, keep latest build when remove
- AFTER EACH SUCCESSFUL BUILD, INSTALL IT: delete old `Feet-*.jar` from Prism instance mods folder
- `%APPDATA%\PrismLauncher\instances\dungeon 26.3\minecraft\mods\` and copy the new `build/libs/Feet-<version>.jar` there (not the -sources jar). Do it automatically, no need to ask.**
- YOU WILL HAVE TO ASK ME AS MANY QUESTIONS AS YOU NEED TO CLARIFY MY INTENTIONS
- AFTER EVERY COMMIT, SUMMARIZE RECAP.md ONCE, ONLY KEEP THE FINDINGS.
- UPDATE README.md BEFORE EVERY PUSH.
- ADD EVERY INSTALLED BUILD TO `CHANGELOG.md` (newest first, written for players).

## Hypixel Rules (Allowed Modifications)

Feet runs on Hypixel. Official policy: https://support.hypixel.net/hc/en-us/articles/6472550754962-Hypixel-Allowed-Modifications (blocks automated fetches; this is a summary from 2026-11-30, not Hypixel's exact wording; check the official page when in doubt).

**Principle:** a mod is allowed only if it clearly fits an allowed category; otherwise assume it is disallowed. All mod use is at your own risk. Hypixel publishes no full ban list and does not approve mods on request. A loaded mod can get you banned even if the offending feature is unused.

**Allowed categories:**
- Client performance: FPS/performance only, no gameplay change (e.g. OptiFine).
- Aesthetic: shaders, resource packs, cosmetic animations. They must not make blocks see-through or change perspective.
- Cosmetic HUD: restyle the HUD or show info you already have (own armor, own effects). No extra info.
- Brightness/gamma.
- Also allowed: Replay Mod (perspective change only in playback), F3+B hitboxes. Lunar/Badlion only if every included mod is allowed on its own.

**Not allowed:**
- Any **significant advantage** in any game.
- **Automation** of any gameplay action: auto/burst clicking, macros, auto-sprint, aim assist, scripts. This applies to mods, software and hardware alike.
- **Changing client–server communication**: mods must be client-side only (no extra, modified or forged packets).
- Info you wouldn't normally have: mini-maps, other players' health/armor, player distance/range displays, X-ray / see-through blocks.
- SkyBlock: automated actions, disallowed mods, gathering items/XP/coins with mods or software while AFK, multiboxing.

**How to apply in Feet:**
- Features stay **visual/informational**. Never rotate the camera, press keys, click, use items, move the player or send game packets on the player's behalf (Etherwarp Aim pattern: "Visual only").
- Chat/commands are sent only from an explicit user key press, one message per press (Send Coords pattern). Never auto-send on events.
- Reading packets and calling outside web APIs (prices, profiles) is fine. Never alter what the client sends to Hypixel.
- Through-wall rendering (ESP, tracers, highlights), hidden-info displays and danger zones are **outside every allowed category**. They are common in SkyBlock QoL mods, but they are a ban risk. Before building one, tell the user it's a gray area and let them decide.
- If a request would break these rules, say so **before** building and ask.

## Coding Guidelines

Behavioral guidelines to reduce common LLM coding mistakes. Merge with project-specific instructions as needed.

**Tradeoff:** These guidelines bias toward caution over speed. For trivial tasks, use judgment.

### 1. Think Before Coding

**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them - don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

### 2. Simplicity First

**Minimum code that solves the problem. Nothing speculative.**

- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

### 3. Surgical Changes

**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it - don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

### 4. Goal-Driven Execution

**Define success criteria. Loop until verified.**

Transform tasks into verifiable goals:
- "Add validation" → "Write tests for invalid inputs, then make them pass"
- "Fix the bug" → "Write a test that reproduces it, then make it pass"
- "Refactor X" → "Ensure tests pass before and after"

**This project has no test suite:** "verify" means compile (`./gradlew compileKotlin compileJava` or `./gradlew build`) and check in game via the installed jar or `./gradlew runClient`. Say clearly when something is untested in game.

For multi-step tasks, state a brief plan:
```
1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
```

Strong success criteria let you loop independently. Weak criteria ("make it work") require constant clarification.

---

**These guidelines are working if:** fewer unnecessary changes in diffs, fewer rewrites due to overcomplication, and clarifying questions come before implementation rather than after mistakes.

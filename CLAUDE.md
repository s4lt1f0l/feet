# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Feet — client-side Fabric mod, Kotlin + Java mixins. Stripped-down base (forked from Odin, BSD 3-Clause — keep LICENSE): only the ClickGUI/HUD framework remains, no features. Minecraft/loader/dependency versions live in `gradle.properties`; mod metadata in `src/main/resources/fabric.mod.json` (placeholders expanded from gradle properties at `processResources`).

## Commands

- Build jar: `./gradlew build` → `build/libs/Feet-<version>.jar`
- Run dev client: `./gradlew runClient` (DevAuth enabled, account `main`; mixin debug export on)
- No test suite exists. Verify changes by compiling (`./gradlew compileKotlin compileJava`) and running the client.

Toolchain targets Java 25 (Kotlin `jvmTarget = JVM_25`, mixin `compatibilityLevel: JAVA_25`). Kotlin compiles with `-Xlambdas=class`, required by Commodore (command DSL) — don't remove.

## Architecture

**Entrypoint** `FeetMod` (`src/main/kotlin/com/feet/FeetMod.kt`): registers Commodore commands and subscribes core singletons (utils, listeners, `ModuleManager`, etc.) to the `EventBus`. A new always-on utility object must be added to that subscribe list or its `on<...>` handlers never fire.

**Events** (`events/`, `events/core/`):
- Custom `EventBus`. Listeners register via `on<EventType> { ... }`, `onReceive<PacketType> { }`, `onSend<PacketType> { }` — normally inside an object's `init` block.
- Listeners are keyed by the subscriber's *class*; they only run while that object is subscribed (`EventBus.subscribe/unsubscribe`). Invokers are rebuilt on subscribe changes.
- Events are posted from Java mixins (`src/main/java/com/feet/mixin/mixins/`) and from `EventDispatcher` (Fabric API callbacks → Odin events). New mixins must be listed in `src/main/resources/feet.mixins.json`. Access widener: `src/main/resources/feet.accesswidener`.
- `CancellableEvent` + `postAndCatch()` lets handlers cancel vanilla behavior from mixins.

**Modules** (`features/`):
- Each feature is an `object X : Module(name, description, ...)` under `features/impl/<category>/`. Category is inferred from package name (dungeon/boss/render/skyblock/nether) unless passed explicitly.
- Must be registered in the `registerModules(...)` list in `ModuleManager.kt` (currently only `ClickGUIModule`, in `clickgui/`).
- Enabling subscribes module to EventBus, disabling unsubscribes. `@AlwaysActive` keeps it subscribed while disabled; `@DevModule` only loads in dev environment.
- Settings declared as delegated properties: `private val foo by BooleanSetting(...)` (`provideDelegate` auto-registers). Types in `clickgui/settings/impl/`. HUDs: `private val hud by HUD(name, desc, toggleable) { example -> ...; w to h }` — lambda returns drawn size; `example` = editor preview.
- Settings persist to `config/feet/feet-config.json` via `ModuleConfig` (keyed by lowercase module name / setting name — renaming either breaks saved configs).

**UI**: ClickGUI/HUD editor in `clickgui/`; custom UI framework in `utils/ui/` built on bundled Compose runtime (state via `mutableStateOf`, e.g. `Module.enabled`). Compose runtime is shaded via the `bundled` configuration.

**Optional integrations**: ModMenu and Iris are `compileOnly` — guard usage (see `IrisCompatability`).

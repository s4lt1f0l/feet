# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Feet — client-side Fabric mod, Kotlin + Java mixins. Stripped-down base (forked from Odin, BSD 3-Clause — keep LICENSE): Odin's features were removed, keeping the ClickGUI/HUD framework; Feet's own features are built on top (Etherwarp Aim, Route Guide, Clock, Peach Blossom). Minecraft/loader/dependency versions live in `gradle.properties`; mod metadata in `src/main/resources/fabric.mod.json` (placeholders expanded from gradle properties at `processResources`).

## Commands

- Build jar: `./gradlew build` → `build/libs/Feet-<version>.jar`
- Run dev client: `./gradlew runClient` (DevAuth enabled, account `main`; mixin debug export on)
- No test suite exists. Verify changes by compiling (`./gradlew compileKotlin compileJava`) and running the client.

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
- Each feature is an `object X : Module(name, description, ...)` under `features/impl/<category>/`. Category is inferred from package name (dungeon/boss/render/skyblock/nether) unless passed explicitly.
- Must be registered in the `registerModules(...)` list in `ModuleManager.kt` (currently `ClickGUIModule` in `clickgui/`, plus `Clock`, `PeachBlossom`, `EtherwarpAim`, `RouteGuide`).
- Enabling subscribes module to EventBus, disabling unsubscribes. `@AlwaysActive` keeps it subscribed while disabled; `@DevModule` only loads in dev environment.
- Settings declared as delegated properties: `private val foo by BooleanSetting(...)` (`provideDelegate` auto-registers). Types in `clickgui/settings/impl/`. HUDs: `private val hud by HUD(name, desc, toggleable) { example -> ...; w to h }` — lambda returns drawn size; `example` = editor preview.
- Settings persist to `config/feet/feet-config.json` via `ModuleConfig` (keyed by lowercase module name / setting name — renaming either breaks saved configs).

**UI**: ClickGUI/HUD editor in `clickgui/`; custom UI framework in `utils/ui/` built on bundled Compose runtime (state via `mutableStateOf`, e.g. `Module.enabled`). Compose runtime is shaded via the `bundled` configuration.

Optional integrations**: ModMenu and Iris are `compileOnly` — guard usage (see `IrisCompatability`).
### MUST DO:
- BEFORE EACH PROMPT, READ RECAP, AFTER EACH PROMPT, RECAP EVERYTHING YOU DID, RECORD THEM INTO RECAP.md
- REMOVE the old builds in libs folder, keep latest build when remove
- AFTER EACH SUCCESSFUL BUILD, INSTALL IT: delete old `Feet-*.jar` from Prism instance mods folder
- `%APPDATA%\PrismLauncher\instances\dungeon 26.3\minecraft\mods\` and copy the new `build/libs/Feet-<version>.jar` there (not the -sources jar). Do it automatically, no need to ask.**
- YOU WILL HAVE TO ASK ME AS MANY QUESTIONS AS YOU NEED TO CLARIFY MY INTENTIONS
- AFTER EVERY COMMIT, SUMMARIZE RECAP.md ONCE.

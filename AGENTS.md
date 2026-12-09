# AGENTS.md

## Project snapshot
- Corebound is a Paper 26.2 plugin (Java 25 toolchain, Gradle Kotlin DSL). Main class: `src/main/java/com/corebound/thecore/TheCorePlugin.java`; commands: `/is` and `/core` (`src/main/java/com/corebound/thecore/command/CoreCommand.java`, `src/main/resources/plugin.yml`).
- Hard dependency: FastAsyncWorldEdit (`plugin.yml` `depend`); soft dependency: PlaceholderAPI. `.schem` island pastes use WorldEdit/FAWE; `.nbt` uses Paper `StructureManager`.

## Commands
- Use `./gradlew ...` (or `.\gradlew.bat ...` on Windows).
- Tests: `./gradlew test` (JUnit 5 unit tests in `src/test/java`; no Paper server bootstrap).
- Build local beta jar: `./gradlew test jar "-PpluginVersion=0.1.0-beta.X"` (output: `build/libs/`).
- Run local Paper server: `./gradlew runServer` (Paper 26.2 in `run/`, downloads FAWE/PlaceholderAPI; accept EULA in `run/eula.txt` on first run).

## Layout / wiring
- Packages: `command/` (command dispatch), `island/` (grid/data/service), `incremental/` (Core/pylons/condensers/crop generators/batteries/essence/pickaxes), `gui/`, `listener/`, `message/`, `config/`, `placeholder/`, `world/`.
- `TheCorePlugin` is the composition root: loads/validates config, creates the void island world, constructs services/repositories, registers listeners/menus, initializes loaded entities, and flushes/saves data on disable.
- Runtime resources live in `src/main/resources/`: `config.yml`, `lang/EN_en.yml`, `lang/ES_es.yml`, `is/*.yml`, `core/*.yml`, `values.yml`, `schematics/default.schem`. `saveResourceIfMissing(...)` copies defaults only when absent.

## Config, data, and reload rules
- Persistent player/world state is stored under `plugins/Corebound/data/*.yml` (islands/cores/essences/pylons/condensers/crop_generators/batteries). Do not treat data files as reloadable config.
- `/core reload` (admin) reloads `config.yml`, language, sounds, menus, and service configs; it validates spacing/language and rejects `world.name` changes (restart required).
- Island spacing is constrained: `world.distance-between-islands` must be > `2 * (world.island-radius + radius.max-level * radius.increase-per-level)`. Grid distance cannot change once island data exists.
- Island placement is a square spiral (`IslandGrid`) keyed by reserved island index; location checks use grid/index math, not full scans.

## Implementation conventions
- Repositories persist YAML snapshots (`ConfigFiles.load` / Bukkit YAML). `IslandRepository` writes async when constructed with a plugin and synchronously in tests (`new IslandRepository(file)`); use/keep `flush()` semantics for shutdown paths.
- Messages use Paper's MiniMessage tags (for example `<green>`) and `%name%`/`<name>` placeholders (`message.Messages`); legacy `&` color codes are still accepted for compatibility with existing files. Supported languages are `EN_en` and `ES_es`. If you add/change user-facing text keys, update both lang files and any config-translation entries they rely on.
- Preserve existing behavior around island safety: protection/border/visit checks, async schematic paste, and main-thread/entity scheduling via Paper schedulers.

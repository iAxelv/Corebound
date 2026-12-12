# AGENTS.md

## Project snapshot
- Corebound is a Paper 26.2 plugin (Java 25 toolchain, Gradle Kotlin DSL). Main class: `src/main/java/com/corebound/thecore/TheCorePlugin.java`; commands: `/is` and `/core` (`src/main/java/com/corebound/thecore/command/CoreCommand.java`, `src/main/resources/plugin.yml`).
- Hard dependency: FastAsyncWorldEdit (`plugin.yml` `depend`); soft dependency: PlaceholderAPI. `.schem` island pastes use WorldEdit/FAWE; `.nbt` uses Paper `StructureManager`.

## Commands
- Use `./gradlew ...` (or `.\gradlew.bat ...` on Windows).
- Tests: `./gradlew test` (JUnit 5 unit tests in `src/test/java`; no Paper server bootstrap).
- Build local beta jar: `./gradlew test jar "-PpluginVersion=0.1.0-beta.X"` (output: `build/libs/`).
- Run local Paper server: `./gradlew runServer` (Paper 26.2 in `run/`, downloads FAWE/PlaceholderAPI; accept EULA in `run/eula.txt` on first run).

## Servidor local + SharkMCP (pruebas en juego)

Reglas globales del entorno de pruebas: `C:\Users\Xleid\.config\opencode\rules\local-test-server.md` (en textos, `~/.config/opencode/rules/local-test-server.md`). Esta sección no las reemplaza; solo describe el flujo de prueba dentro del juego.

### Requisitos
- Servidor local Paper 26.2 apagado o ya arrancado, mundo `world` (`level-name`), escuchando en `localhost:25565`.
- Cliente Lunar Client conectado a `localhost:25565` (el usuario lo controla).
- MCP `sharkmcp` disponible en OpenCode; el cliente Lunar debe tener el mod SharkMCP cargado y conectado al agente.
- El jar bajo prueba es `build/libs/Corebound-0.1.0.jar`; `runServer` lo inyecta y no se copia a `run/plugins` en este entorno.

### Mundo instalado
- `run/world` usa el build de Japanspawn como `overworld`; el backup está en `run/world-backup-2026-12-11`. No regenerar ni reemplazar `run/world` sin confirmación.

### Flujo de pruebas tras cambios de runtime
1. **Compilar y probar**: `.\gradlew.bat test` y luego `.\gradlew.bat jar "-PpluginVersion=0.1.0"`.
2. **Instalar el jar**: `runServer` (plugin `xyz.jpenilla.run-paper`) compila e inyecta automáticamente `build/libs/Corebound-0.1.0.jar`; normalmente **no** hay que copiar nada ni tocar `run/plugins` (copiarlo además puede cargar el plugin duplicado). Solo si se arranca un Paper standalone fuera de Gradle, copiar `build/libs/Corebound-0.1.0.jar` a `run/plugins/` con backup previo del jar anterior, avisando qué archivo se sobrescribe (y pidiendo confirmación si no se autorizó ya; ver reglas globales).
3. **Arrancar el servidor** en background con `.\gradlew.bat runServer`. No dormir a ciegas: leer `run/logs/latest.log` hasta encontrar `Done (` y confirmar que no hay excepciones de Corebound.
4. **Conectar SharkMCP**: `tools.sharkmcp.connect({address:"localhost:25565"})` y esperar a estar dentro (`tools.sharkmcp.get_state()` / `get_players()`).
5. **Probar**:
   - Comandos con `tools.sharkmcp.command({command:"..."})`, sin slash inicial (p. ej. `command({command:"spawn"})`).
   - Chat/mensajes con `tools.sharkmcp.chat({message:"..."})`; leer respuestas con `tools.sharkmcp.get_chat(...)`.
   - GUIs con `tools.sharkmcp.get_inventory(...)`: devuelve slots, lore y NBT exactos y es preferible a `screenshot`. Usar `detail:"full"` solo cuando haga falta NBT/tooltip.
   - Apariencia/layout con `tools.sharkmcp.screenshot(...)` (jpeg 1280x720; `hide_hud` si estorba).
6. **Cerrar de forma ordenada**: `tools.sharkmcp.command({command:"stop"})` (requiere OP) o `stop` en la consola del servidor; esperar a que el proceso termine y los datos se vuelquen. Volver a arrancar (`runServer`) y verificar que configuración y `plugins/Corebound/data/*.yml` persistieron.

### Seguridad (resumen de las reglas globales)
- Solo `localhost` / `127.0.0.1`; nunca hosts remotos, IPs públicas ni producción. Si SharkMCP no conecta, no reintentar contra otro host.
- No leer ni imprimir `ops.json`, `whitelist.json`, contraseñas, tokens ni `rcon.password`. RCON está deshabilitado en este entorno.
- Pedir confirmación antes de `stop`, `restart`, `reload`, `kick`, `ban`, `pardon`, `op`, `deop`, `whitelist off`, `difficulty`, borrar/regenerar mundos, borrar logs o datos, y antes de sobrescribir cualquier jar de `run/plugins`.
- No usar `gradlew clean`, borrados recursivos, `git reset --hard` ni `git clean` sin confirmación explícita.
- En el juego, evitar acciones destructivas sobre el mundo o los datos del usuario.

### Qué probar según el cambio
- **Mensajes/lang**: `/core reload` (con confirmación) y revisar el chat con `get_chat`/`chat`; comprobar ambos idiomas si se tocaron `EN_en.yml` y `ES_es.yml`.
- **GUIs/menús**: abrir el menú, confirmar `InventoryHolder` y clicks con `get_inventory` (`screenSlot`, lore) y una captura con `screenshot`.
- **Comandos/permisos**: probar con y sin OP, incluido tab-complete y mensajes de error; `list_commands` muestra lo que el cliente puede usar.
- **Spawn/islas/teletransportes**: usar `command` y verificar posición con `get_state`; no crear islas ni borrar datos sin confirmación.
- **Spawn global**: se guarda en `run/plugins/Corebound/config.yml` bajo `spawn.world/x/y/z/yaw/pitch`; `/spawn` teletransporta y `/setspawn` (permiso `thecore.admin`) lo actualiza, y también se espeja en el spawn vanilla del mundo. Si se borra la config, los jugadores nuevos pueden aparecer en el spawn vanilla del mundo (`level.dat`, actualmente 0,80,0).
- **Persistencia**: reiniciar de forma ordenada y comprobar que la configuración y los `data/*.yml` siguen aplicándose.

### Solución de problemas
- **SharkMCP no conecta**: verificar que el servidor escucha en `25565` y que el cliente está conectado o en el menú; revisar `run/logs/latest.log`. No probar otros hosts.
- **El servidor no arranca**: leer `run/logs/latest.log`, comprobar el jar instalado y que el puerto no esté ocupado. No borrar logs ni mundos para "arreglarlo".
- **Comandos sin efecto**: confirmar que se enviaron sin slash con `command` y que el jugador tiene permiso/OP.
- **No recompiles el jar con el servidor encendido**: el plugin se carga desde `build/libs/Corebound-0.1.0.jar`; si el archivo cambia en caliente, el classloader puede fallar al apagar con `NoClassDefFoundError` (por ejemplo `IslandRepository$Snapshot`). Detén el servidor, compila y arranca. Para pruebas con consola controlable se puede arrancar Paper con una copia estable (`run/Corebound-final.jar`) y `-add-plugin`, en lugar de exponer el jar de `build/libs`.
- **Inventario inesperado**: volver a llamar a `get_inventory` para refrescar `syncId`/`revision` antes de usar `move_item`/`click_slot`.

### Nota sobre Lunar Client
El usuario controla su propio Minecraft con Lunar Client. El agente puede mover la cámara (`tools.sharkmcp.look`), caminar (`tools.sharkmcp.move`), seleccionar hotbar (`hotbar`), abrir inventarios (`get_inventory`, `move_item`, `click_slot`) y capturar pantalla (`screenshot`), pero debe limitarse a observar y probar; evitar atacar, romper bloques o modificar el mundo salvo petición explícita.

## Rangos, permisos y beneficios
- **Fuente de verdad:** `docs/ranks-benefits.md`. Leerlo antes de tocar rangos, tienda, permisos, TAB o `homes.max-limit`.
- Orden de rangos: `Héroe < Elite < Legend < Titán < Dios < Zeus` (Zeus = suscripción mensual).
- Único beneficio de capacidad implementado y vendible hoy: **homes** (`thecore.homes.limit.<n>`). Base 1; Héroe 2, Elite 3, Legend 5, Titán 7, Dios 10, Zeus 15; `homes.max-limit: 15`.
- Permisos base (default `true`): `thecore.homes`, `thecore.spawn`, `thecore.tpa`, `thecore.island`, `thecore.economy.sell`. `/pay`, `/balance` y `/shop` no tienen permiso.
- **Nunca** conceder a un rango `thecore.*`, `thecore.admin`, `thecore.build` ni `thecore.bypass`; el wildcard arrastra permisos de staff. `thecore.economy.balance.others` es opcional y por defecto no se vende.
- No inventar permisos: si no existe una comprobación en código o una entrada en `plugin.yml`, no se concede. Los permisos nuevos deben implementarse, declararse/documentarse, añadirse a `docs/ranks-benefits.md` y probarse con una cuenta **no OP**.
- Si se cambia un límite de capacidad, actualizar `config.yml` (src y `run/`), el fallback del código, `docs/ranks-benefits.md` y `docs/commands.md`.
- El servidor de pruebas no tiene LuckPerms; los rangos se aplican con el plugin de permisos/tienda de producción.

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
- Player-facing text follows the Flora palette and message anatomy documented in `docs/configuration.md` and `docs/tool-ui-conventions.md` (hex palette, icons ✔ ✘ ⚠ ℹ, gradient headlines; no named colors such as `<green>`/`<gray>`). Messages and GUIs use `%name%`/`<name>` placeholders (`message.Messages`); legacy `&` codes are only accepted for compatibility. Supported languages are `EN_en` and `ES_es`. If you add/change user-facing text keys, update both lang files and any `config-translations` entries they rely on.
- Preserve existing behavior around island safety: protection/border/visit checks, async schematic paste, and main-thread/entity scheduling via Paper schedulers.

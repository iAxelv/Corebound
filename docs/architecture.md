# Arquitectura

## Paquetes

| Paquete (bajo `com.corebound.thecore`) | Responsabilidad | Clases representativas |
|---|---|---|
| raíz | Composición de dependencias y ciclo de vida Bukkit | `TheCorePlugin` |
| `command` | Despacho y autocompletado de comandos | `CoreCommand` |
| `island` | Modelo, grid, repositorio, permisos, settings, upgrades y servicios de isla | `IslandService`, `IslandRepository`, `IslandGrid`, `IslandData`, `IslandUpgradeService`, `IslandBankService`, `IslandBankRepository` |
| `clan` | Modelo, repositorio, rangos, niveles, alianzas, puntos y servicio de clanes | `ClanService`, `ClanRepository`, `ClanData`, `ClanLevels`, `ClanRank` |
| `incremental` | Estado y lógica del Core, estructuras, ítems y GUI incremental | `CoreService`, `PylonService`, `CondenserService`, `CropGeneratorService`, `BatteryService`, `EssenceService`, `PickaxeService`, `HoeService`, repositorios y menús |
| `economy` | Saldos, comandos económicos, recompensas, precios dinámicos y tienda | `EconomyService`, `EconomyRepository`, `EconomyCommand`, `ShopMenu`, `EconomyRewardService`, `CurrencyAccount` |
| `gui` | Interfaces de administración de islas | `IslandMenuManager`, `IslandTopMenu`, `IslandUpgradeMenu`, `IslandBankMenu` |
| `listener` | Protección/islas y eventos de upgrades | `IslandListener`, `IslandUpgradeListener` |
| `message` | Carga de idioma, formato y traducciones | `Messages` |
| `config` | Carga de YAML | `ConfigFiles` |
| `placeholder` | Integración de PlaceholderAPI | `CoreboundPlaceholderExpansion`, `PlaceholderEnergyFormat` |
| `world` | Generación del mundo vacío | `VoidChunkGenerator` |

## Composición y ciclo de vida

`src/main/java/com/corebound/thecore/TheCorePlugin.java` es el punto de composición. En `onEnable()` realiza, a grandes rasgos:

1. Copia `config.yml` por defecto y llama a `saveResourceIfMissing(...)` para los recursos de idioma, islas, Core y esquema inicial. Los archivos ya existentes no se reemplazan.
2. Migra el archivo histórico `lang/messages_es.yml` a `lang/ES_es.yml` si este último aún no existe y valida spacing de isla.
3. Crea `Messages`, `IslandRepository` y el mundo configurado con `VoidChunkGenerator`.
4. Construye servicios/repositorios: recompensas de economía, esencias, maestrías de pico y azada, upgrades de isla, Core, pylons, condenser, crop generators y batteries.
5. Conecta dependencias cruzadas (por ejemplo, `CoreService` con servicios incrementales y `CoreRepository` con `BatteryService`).
6. Construye menús, registra comandos, listeners y, si está activa, la expansión PlaceholderAPI.
7. Inicializa entidades persistentes ya cargadas, tareas de entidades y guías de alcance de pylons.

En `onDisable()` desregistra la expansión PAPI y fuerza `flush()`/`shutdown()` donde procede. Los errores de persistencia se registran; no debe eliminarse este guardado explícito al modificar el apagado.

```mermaid
flowchart LR
    P[TheCorePlugin] --> I[IslandService + IslandRepository]
    P --> M[Messages / sonidos / menús]
    P --> C[CoreService + CoreRepository]
    C --> Y[PylonService + PylonRepository]
    C --> D[CondenserService + Repository]
    C --> G[CropGeneratorService + Repository]
    C --> B[BatteryService + Repository]
    C --> E[EssenceService + Repository]
    E --> K[PickaxeService]
    E --> H[HoeService]
    P --> ER[EconomyRewardService]
    ER --> CA[CurrencyAccount service API]
    ER --> C
    ER --> H
    I --> U[IslandUpgradeService]
    P --> CMD[CoreCommand]
    P --> L[Listeners]
    P -. opcional .-> PA[PlaceholderAPI]
```

## Persistencia y repositorios

Los repositorios representan snapshots YAML en `plugins/Corebound/data/`. El estado en memoria se actualiza mediante servicios/repositorios y el guardado de ejecución suele programarse con el `AsyncScheduler` de Paper. `IslandRepository` permite además ejecución síncrona en pruebas (`new IslandRepository(file)`) si no se le pasa un plugin.

| Archivo habitual | Repo/estado |
|---|---|
| `data/islands.yml` | `IslandRepository`: dueño, nombre, índice/centro, miembros/rangos, coops, bans, permisos, settings, spawn y upgrades. |
| `data/clans.yml` | `ClanRepository`: nombre, tag, líder, puntos, nivel, pvp, miembros/rangos y alianzas (flags de PvP de alianza). |
| `data/cores.yml` | `CoreRepository`: nivel, energía, golpes, mejoras, prestigio, fragmentos, entidades vinculadas, estadísticas y entregas pendientes de ítem. |
| `data/pylons.yml` | `PylonRepository` |
| `data/condensers.yml` | `CondenserRepository` |
| `data/crop_generators.yml` | `CropGeneratorRepository` |
| `data/batteries.yml` | `BatteryRepository` |
| `data/essences.yml` | `EssenceRepository` |
| `data/economies.yml` | `EconomyRepository`: saldos de dinero, demanda de compra y último precio de los artículos de `/shop` |
| `data/banks.yml` | `IslandBankRepository`: saldo por índice estable de isla y ventana/último momento de interés |
| `data/player_placed_mining_blocks.yml` | Posiciones de minerales colocados por jugadores, excluidos de recompensas. |

Los snapshots se escriben reemplazando el archivo temporal de forma atómica cuando el sistema de archivos lo permite. `IslandRepository` lleva versiones de escritura para evitar que una escritura antigua reemplace una más reciente y ofrece `flush()` síncrono. Cada repositorio tiene detalles propios: compruébese su implementación antes de cambiar su semántica. Los ítems especiales también llevan PDC (Persistent Data Container) para conservar identidad/progreso al transportarlos.

> `PickaxeService` y `HoeService` conservan mejoras en metadata/PDC de sus herramientas; no hay archivos de repositorio `data/pickaxes.yml` ni `data/hoes.yml`. La azada usa claves PDC separadas para niveles y tamaño de lore.

## Hilos y schedulers

El plugin usa los schedulers de Paper para operaciones sobre mundo y entidades. Los trabajos deben seguir la región/entidad correcta: se observan `GlobalRegionScheduler`, `RegionScheduler`, `EntityScheduler` y `AsyncScheduler`. El pegado `.schem` es asíncrono con FAWE; la finalización de la creación vuelve al scheduler correspondiente. No se debe acceder a entidades o mundo desde un hilo arbitrario.

Las entidades visuales/interactivas se identifican con PDC y UUID almacenados en records. Al cargar entidades se recupera el estado del repositorio y se reanudan animaciones/tareas. Menús y listeners vuelven a consultar el estado antes de mutar para evitar operar sobre un registro obsoleto.

## Recarga: `/core reload`

`CoreCommand` requiere `thecore.admin` y delega a `TheCorePlugin.reloadConfigurations()`.

Antes de aplicar la recarga se lee el `config.yml` candidato y se valida YAML, idioma (`EN_en`/`ES_es`), límites de spacing y el nombre del mundo. Cambiar `world.name` exige reiniciar. Luego se recarga configuración global, servicio/upgrades de isla, idioma, sonidos, menús y configuración de los subsistemas Core, pylons, condenser, cultivos, baterías, esencia, maestrías de pico/azada y `economy/rewards.yml`. También se recarga la tabla `clans.levels` sin reiniciar; los datos de clanes (`data/clans.yml`) no se recargan.

La recarga no carga de nuevo los archivos de estado `data/*.yml`, no cambia el mundo ya creado ni equivale a migrar datos. El depósito de recompensas usa el contrato `CurrencyAccount` registrado en Bukkit; el adaptador actual delega al repositorio de economía, y la recompensa solo se anuncia cuando el depósito termina correctamente. **Por verificar:** los servicios aplican sus configuraciones en secuencia; no se documenta como una transacción atómica frente a un error en mitad de las recargas.

## Grid y creación de islas

`IslandGrid.coordinates(index, distance)` y `indexAt(...)` implementan una espiral cuadrada. `IslandService.islandAt(Location)` calcula la celda probable y después valida si la ubicación pertenece al radio efectivo (que puede aumentar con upgrades). El índice reservado no se reutiliza solo por borrar una isla.

La validación de configuración requiere, entre otras condiciones:

`world.distance-between-islands > 2 * (world.island-radius + radius.max-level * radius.increase-per-level)`

Además, el spacing debe ser positivo, el radio base finito y positivo, el máximo de niveles no negativo y el incremento por nivel al menos 1. No cambie la distancia del grid cuando ya hay datos de isla: las posiciones históricas se derivan de ella.

```mermaid
sequenceDiagram
    participant J as Jugador
    participant C as CoreCommand
    participant I as IslandService
    participant R as IslandRepository
    participant F as FAWE / WorldEdit
    participant P as Paper
    J->>C: /is create <nombre>
    C->>I: create(player, nombre)
    I->>I: validar y reservar índice
    alt Archivo .schem
        I->>F: pegado asíncrono
        F-->>P: completar en scheduler
    else Archivo .nbt
        I->>P: StructureManager.place
    end
    I->>R: registrar IslandData
    I-->>J: ubicación inicial y resultado
```

## Referencias

- [Configuración y restricciones](configuration.md)
- [Comandos](commands.md)
- [Desarrollo seguro](development.md)
- [Ciclo de juego](overview.md)

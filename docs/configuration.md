# Configuración y datos

## Dónde están los archivos

Los recursos de plantilla están en `src/main/resources/`. En el primer inicio, `TheCorePlugin` los copia a `plugins/Corebound/` cuando faltan. `saveResourceIfMissing(...)` **no sobrescribe** archivos instalados; editar solo el recurso del repositorio no cambia una instalación existente. Los servicios suelen cargar su configuración desde los archivos de la carpeta de datos del plugin.

## Recursos de ejecución

| Archivo (bajo `plugins/Corebound/`) | Uso | Recarga |
|---|---|---|
| `config.yml` | Idioma, mundo, spacing/radio, upgrades y protección | Sí; `world.name` requiere reinicio y el spacing no debe cambiarse con islas existentes. |
| `lang/EN_en.yml`, `lang/ES_es.yml` | Textos, claves localizadas y traducciones de configuración | Sí, según `lang`. |
| `is/is_settings.yml` | Diseño de ajustes de isla | Sí, desde los menús/sonidos que lo consumen. |
| `is/is_members.yml` | Diseño de lista de miembros | Sí. |
| `is/is_perms.yml` | Diseño de permisos | Sí. |
| `is/is_top.yml` | Diseño de clasificación | Sí. |
| `core/core.yml` | Ítem, entidades, holograma, combo, sonido del Core | Sí. |
| `core/core_menu.yml` | Diseño del menú del Core | Sí. |
| `core/core_upgrades.yml` | Mejoras del Core | Sí. |
| `core/astral_tree.yml` | Árbol astral | Sí. |
| `core/pylons.yml` | Pylons, rangos, tiers y celdas | Sí. |
| `core/condenser.yml` | Matter Condenser, generación, costes y runas | Sí. |
| `core/crop_generator.yml` | Generador de cultivos, costes, cadencia, menús y runas | Sí. |
| `core/battery.yml` | Baterías, tiers, capacidad, operación offline y runas | Sí. |
| `core/pickaxes.yml` | Maestría de pico | Sí. |
| `values.yml` | Materiales y valores para esencia | Sí (`EssenceService.reload()`). |
| `schematics/default.schem` | Plantilla inicial de isla | No es una opción de reload; se usa al crear islas. |
| `plugin.yml` | Metadatos, comandos y permisos de Bukkit | No; forma parte del JAR. |

## Claves globales

En `config.yml`:

| Clave | Predeterminado | Efecto / advertencia |
|---|---:|---|
| `lang` | `EN_en` | Idiomas admitidos: `EN_en`, `ES_es`; cambiar y ejecutar `/core reload`. |
| `world.name` | `core_void_world` | Mundo de islas, creado al habilitar el plugin; cambio requiere reinicio. |
| `world.distance-between-islands` | `3000` | Separación de la espiral; no cambiar si hay islas persistidas. |
| `world.island-radius` | `35` | Radio inicial de la isla. |
| `world.default-schematic` | `default.schem` | Archivo que usa creación de isla por defecto. |
| `island-upgrades.radius.*` | niveles/costos en YAML | Tope, aumento y costos de radio. |
| `island-upgrades.members.*` | niveles/costos en YAML | Capacidad de miembros. |
| `island-upgrades.hoppers.*` | niveles/costos en YAML | Capacidad de hoppers. |
| `protection.*` | booleanos | Comportamientos adicionales de protección/interacción. |

La validación de spacing exige que la separación supere dos veces el radio máximo permitido: `island-radius + radius.max-level * radius.increase-per-level`. También comprueba que la distancia y radio sean positivos, el radio finito, `max-level >= 0` e incremento `>= 1`.

## Sonido Shepard

En `core/core.yml`, las claves son `sound.shepard.enabled` (por defecto `true`) y `sound.shepard.steps` (por defecto `12`, rango validado 2–64). Los pasos se incrementan por hit y se reinician al expirar combo, recoger el Core o fracturarlo. El progreso está en memoria, no en YAML. Si Shepard se desactiva se conserva el sonido configurado, con un pitch alternativo basado en el combo. Consulte [el detalle del mecanismo](structures.md#sonido-de-golpe-y-escala-shepard).

## Idioma y formato

`message/Messages.java` soporta `EN_en` y `ES_es`. El formato preferido es MiniMessage (`<green>`, `<gray>`, etc.); se aceptan códigos `&` heredados. Los reemplazos aparecen como `%name%`, `<name>` o marcadores específicos de menús/config, según el consumidor. Al introducir textos, se deben mantener equivalentes ambas traducciones y revisar `config-translations`.

## Estado persistente: no es configuración

Los YAML de `plugins/Corebound/data/` guardan estado de juego. `/core reload` no los relee. Haga copia de seguridad antes de manipularlos manualmente.

| Archivo | Estado habitual |
|---|---|
| `data/islands.yml` | Islas, propietarios, miembros/rangos, coops, bans, permisos, ajustes, spawn y mejoras. |
| `data/cores.yml` | Registro de Core y entidades, energía, hits, upgrades, prestigio y estadísticas. |
| `data/pylons.yml` | Pylons y celdas. |
| `data/condensers.yml` | Condensers, nivel y runas. |
| `data/crop_generators.yml` | Generadores, estado y runas. |
| `data/batteries.yml` | Baterías, energía, tier y runas. |
| `data/essences.yml` | Saldos de esencia por jugador. |

Los upgrades de pico se asocian al ítem/PDC; no se debe inferir la existencia de un archivo `data/pickaxes.yml`.

## Recarga y límites

`/core reload` valida el YAML candidato, idioma y spacing, y no acepta cambio del nombre del mundo. Después aplica las configuraciones recargables de islas, upgrades, mensajes, sonidos, menús, Core, pylons, condenser, cultivos, baterías, esencia y pico. No es un comando para recargar datos persistidos, reemplazar schematics ya usados ni crear de nuevo el mundo.

Los permisos Bukkit de `plugin.yml` son distintos de `IslandPermission` (permisos por rango/override dentro de una isla). Detalle en [Comandos](commands.md).

## Referencias

- [Arquitectura y persistencia](architecture.md)
- [Desarrollo](development.md)
- [Estructuras](structures.md)

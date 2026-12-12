# Configuración y datos

## Dónde están los archivos

Los recursos de plantilla están en `src/main/resources/`. En el primer inicio, `TheCorePlugin` los copia a `plugins/Corebound/` cuando faltan. `saveResourceIfMissing(...)` **no sobrescribe** archivos instalados; editar solo el recurso del repositorio no cambia una instalación existente. Los servicios suelen cargar su configuración desde los archivos de la carpeta de datos del plugin.

## Recursos de ejecución

| Archivo (bajo `plugins/Corebound/`) | Uso | Recarga |
|---|---|---|
| `config.yml` | Idioma, mundo, spacing/radio, upgrades, esencia por bajas y protección | Sí; `world.name` requiere reinicio y el spacing no debe cambiarse con islas existentes. |
| `lang/EN_en.yml`, `lang/ES_es.yml` | Textos, claves localizadas y traducciones de configuración | Sí, según `lang`. |
| `is/is_settings.yml` | Diseño de ajustes de isla | Sí, desde los menús/sonidos que lo consumen. |
| `is/is_members.yml` | Diseño de lista de miembros | Sí. |
| `is/is_perms.yml` | Diseño de permisos | Sí. |
| `is/is_top.yml` | Diseño y pesos de clasificación; el nivel de isla usa `island-level.weights.<coal|iron|copper|diamond|redstone|lapis|gold|amethyst|netherite>` | Sí. |
| [`is/bank.yml`](../src/main/resources/is/bank.yml) | Menú del banco, interés por ciclo y espacios/textos de acciones | Sí (`/core reload`). |
| `core/core.yml` | Ítem, entidades, holograma, combo, sonido del Core | Sí. |
| `core/core_menu.yml` | Diseño del menú del Core | Sí. |
| `core/core_upgrades.yml` | Mejoras del Core | Sí. |
| `core/astral_tree.yml` | Árbol astral | Sí. |
| `core/pylons.yml` | Pylons, rangos, tiers y celdas | Sí. |
| `core/condenser.yml` | Matter Condenser, generación, costes y runas | Sí. |
| `core/crop_generator.yml` | Generador de cultivos, costes, cadencia, menús y runas | Sí. |
| `core/battery.yml` | Baterías, tiers, capacidad, operación offline y runas | Sí. |
| [`mastery/pickaxes.yml`](../src/main/resources/mastery/pickaxes.yml) | Maestría de pico | Sí. |
| [`mastery/hoes.yml`](../src/main/resources/mastery/hoes.yml) | Menú, costes, niveles y lore de maestría de azada | Sí. |
| `mastery/axes.yml`, `mastery/shovels.yml`, `mastery/swords.yml` | Maestrías de hacha, pala y espada | Sí. |
| `mastery/armor/{helmet,chestplate,leggings,boots}.yml` | Mejoras de armadura separadas por pieza | Sí. |
| [`economy/config.yml`](../src/main/resources/economy/config.yml) | Saldo inicial y parámetros de precios dinámicos | Sí (`/core reload`). |
| [`economy/rewards.yml`](../src/main/resources/economy/rewards.yml) | Probabilidad y rango de recompensa por golpe al Core, minería, cosecha con azada, tala de troncos y bajas de mobs | Sí (`/core reload`). Cada recompensa está limitada a 10.00 y los importes usan centavos. |
| [`shop/sections.yml`](../src/main/resources/shop/sections.yml) | Título, tamaño, iconos, slots y textos de las secciones de `/shop` | Sí (`/core reload`). |
| [`shop/layout.yml`](../src/main/resources/shop/layout.yml) | Diseño de las vistas de cantidad y stacks (slots, botones y textos) | Sí (`/core reload`). |
| [`shop/items/*.yml`](../src/main/resources/shop/items) | Material, slot, precio y lore de cada artículo; los artículos se pueden comprar y vender | Sí (`/core reload`). |
| `values.yml` | Materiales y valores para esencia | Sí (`EssenceService.reload()`). |
| `schematics/default.schem` | Plantilla inicial de isla | No es una opción de reload; se usa al crear islas. |
| `plugin.yml` | Metadatos, comandos y permisos de Bukkit | No; forma parte del JAR. |

`is/is_top.yml` contiene los pesos enteros de `island-level.weights`: carbón 1, hierro 2, cobre 2, diamante 5, redstone 4, lapislázuli 3, oro 3, amatista 3 y netherite 10 por bloque. El nivel es la suma de cantidad × peso; los bloques de metal en bruto cuentan dentro de su familia. Las cantidades se actualizan con eventos exitosos de colocación y rotura (también explosiones) y se guardan en `data/island_levels.yml`. Los bloques ya existentes al instalar esta función no se escanean retroactivamente, y cambios directos de mundo que no generen esos eventos no se contabilizan.

`is/bank.yml` define `interest-percent` (porcentaje compuesto por ciclo), `cycle-minutes`, filas/título y el material, slot, nombre y lore de los siete ítems del menú. El diseño predeterminado usa paneles de vidrio gris en el borde exterior y deja vacías las ranuras interiores; las seis acciones usan libros en las ranuras 19–21 y 23–25, el saldo usa un lingote de oro en la 22 y la ranura 40 cierra el menú. El banco es común a toda la isla y permanece asociado al índice estable de la isla al transferir su propiedad; los permisos de depósito y retiro se configuran independientemente en `is/is_perms.yml` y por defecto requieren Administrador.

`economy/config.yml` define `starting-balance` y el bloque `dynamic`: `purchase-step`, `minimum-multiplier`, `maximum-multiplier`, `target-average-balance`, `balance-health-weight` y `decay-per-hour`. Cada compra suma demanda al artículo; el multiplicador sube con la demanda y se ajusta según el saldo medio del servidor. La demanda decae cada cinco minutos para que los precios puedan recuperarse. `/shop` lee `shop/sections.yml` para el menú principal, `shop/layout.yml` para las vistas de cantidad/stacks y `shop/items/<sección>.yml` para los artículos. Las secciones predeterminadas son bloques, comida, agricultura, mobs y varios; todos los artículos configurados se pueden comprar y vender. Si un artículo omite `display-name` o `lore`, el cliente muestra el nombre vanilla localizado y solo se añade el precio. En instalaciones existentes, los valores predeterminados no sobrescriben archivos: al actualizar, fusiona los artículos antiguos de `decoration.yml` dentro de `blocks.yml` (con slots libres) y aplica la nueva sección `mobs` de `sections.yml` junto con `items/mobs.yml` manualmente antes de `/core reload`.

Las recompensas se configuran en `rewards.<core|mining|hoe|logging|mob-kill>.chance-percent`, `minimum` y `maximum`. Se hace una sola tirada por golpe válido al Core, mineral natural, ciclo de cosecha con azada o tronco cosechado; la cosecha de área con azada solo tira una vez por acción. Las bajas solo cuentan si un jugador mata una entidad generada naturalmente, de patrulla o jockey; se excluyen jugadores, spawners, cría y entidades creadas por otros medios. El límite es 0–100% y hasta 10.00 por transacción. Los depósitos usan la interfaz `economy.CurrencyAccount`, registrada en el `ServicesManager` de Bukkit mediante un adaptador de la economía actual. El mensaje de transacción solo aparece después de acreditar el saldo. Minería y tala solo recompensan bloques que no hayan sido colocados por jugadores; esa protección se conserva en `data/player_placed_mining_blocks.yml`. Las bajas de mobs se marcan en el PDC de la entidad para que un evento de muerte repetido no genere otro intento de recompensa.

## Claves globales

En `config.yml`:

| Clave | Predeterminado | Efecto / advertencia |
|---|---:|---|
| `lang` | `EN_en` | Idiomas admitidos: `EN_en`, `ES_es`; cambiar y ejecutar `/core reload`. |
| `world.name` | `core_void_world` | Mundo de islas, creado al habilitar el plugin; cambio requiere reinicio. |
| `world.distance-between-islands` | `3000` | Separación de la espiral; no cambiar si hay islas persistidas. |
| `world.island-radius` | `35` | Radio inicial de la isla. |
| `world.default-schematic` | `default.schem` | Archivo que usa creación de isla por defecto. |
| `world.mob-spawn-padding` | `48` | Bloques extra más allá del radio protegido donde se bloquean spawns y se eliminan hostiles ya cargados; cubre la plataforma decorativa del schematic. |
| `homes.default-limit` | `1` | Homes base por jugador sin permisos de capacidad. |
| `homes.max-limit` | `15` | Máximo escaneado para `thecore.homes.limit.<n>`; debe ser mayor o igual al rango más alto. Ver [Rangos y beneficios](ranks-benefits.md). |
| `essence.kill-reward.enabled` | `true` | Activa la esencia hostil por bajas entre jugadores. |
| `essence.kill-reward.chance` | `0.20` | Probabilidad (0–1) de recibir esencia hostil por una baja elegible. |
| `essence.kill-reward.amount` | `1` | Esencia hostil entregada cuando la tirada sale bien. |
| `essence.kill-reward.blacklist-seconds` | `300` | Tiempo por asesino/víctima durante el cual repetir la misma baja no vuelve a intentar la recompensa. |
| `island-upgrades.radius.*` | niveles/costos en YAML | Tope, aumento y costos de radio (`mineral-base-cost`, `vegetal-base-cost`, `hostile-base-cost`, `arboreal-base-cost`, `cost-multiplier`). |
| `island-upgrades.members.*` | niveles/costos en YAML | Capacidad de miembros y costos base por esencia. |
| `island-upgrades.hoppers.*` | niveles/costos en YAML | Capacidad de hoppers y costos base por esencia. |
| `protection.*` | booleanos | Comportamientos adicionales de protección/interacción. |

Los costes de `/is upgrades` rotan por nivel de compra: el nivel 1 requiere mineral + vegetal; el 2, mineral + arbórea; el 3, mineral + hostil; el 4 añade vegetal y arbórea al mineral; desde el nivel 5 se requieren las cuatro esencias. Cada tipo usa su `*-base-cost` correspondiente y el multiplicador existente. En configuraciones antiguas sin `hostile-base-cost` o `arboreal-base-cost`, se usa el coste vegetal como valor compatible.

La recompensa de esencia hostil por bajas (`essence.kill-reward`) se aplica solo cuando un jugador mata a otro; la lista negra es por asesino y víctima, se registra antes de la tirada y evita volver a intentarlo durante `blacklist-seconds`. Los valores se leen en cada muerte, así que `/core reload` aplica cambios sin reiniciar.

La validación de spacing exige que la separación supere dos veces el radio máximo permitido: `island-radius + radius.max-level * radius.increase-per-level`. También comprueba que la distancia y radio sean positivos, el radio finito, `max-level >= 0` e incremento `>= 1`.

## Sonido Shepard

En `core/core.yml`, las claves son `sound.shepard.enabled` (por defecto `true`) y `sound.shepard.steps` (por defecto `12`, rango validado 2–64). Los pasos se incrementan por hit y se reinician al expirar combo, recoger el Core o fracturarlo. El progreso está en memoria, no en YAML. Si Shepard se desactiva se conserva el sonido configurado, con un pitch alternativo basado en el combo. Consulte [el detalle del mecanismo](structures.md#sonido-de-golpe-y-escala-shepard).

## Idioma y formato

`message/Messages.java` soporta `EN_en` y `ES_es`. El formato preferido es MiniMessage con la paleta Flora (primario `<#FF3D00>`, secundario `<#FF9100>`, oro `<#FFC352>`, peligro `<#FF5555>`, blanco `<#F2F2F2>`, muted `<#CACACA>`, etiqueta `<#555555>`, CTA `<#FCE83F>`); no se usan colores con nombre (`<green>`, `<gray>`, `<yellow>`, etc.). Se aceptan códigos `&` heredados por compatibilidad. Los reemplazos aparecen como `%name%`, `<name>` o marcadores específicos de menús/config, según el consumidor. Al introducir textos, se deben mantener equivalentes ambas traducciones y revisar `config-translations`.

## Estado persistente: no es configuración

Los YAML de `plugins/Corebound/data/` guardan estado de juego. `/core reload` no los relee. Haga copia de seguridad antes de manipularlos manualmente.

| Archivo | Estado habitual |
|---|---|
| `data/islands.yml` | Islas, propietarios, miembros/rangos, coops, bans, permisos, ajustes, spawn y mejoras. |
| `data/clans.yml` | Clanes, nombre, tag, líder, puntos, nivel, PvP, miembros/rangos y alianzas. |
| `data/cores.yml` | Registro de Core y entidades, energía, hits, upgrades, prestigio y estadísticas. |
| `data/pylons.yml` | Pylons y celdas. |
| `data/condensers.yml` | Condensers, nivel y runas. |
| `data/crop_generators.yml` | Generadores, estado y runas. |
| `data/batteries.yml` | Baterías, energía, tier y runas. |
| `data/essences.yml` | Saldos de esencia por jugador. |
| `data/economies.yml` | Saldos de dinero y demanda/precio guardado de los artículos de `/shop`. |
| `data/banks.yml` | Saldo compartido por índice estable de isla y marcas de tiempo de interés. |
| `data/island_levels.yml` | Cantidades por tipo de bloques de nivel colocados y aún presentes, agrupadas por índice estable de isla. |
| `data/player_placed_mining_blocks.yml` | Posiciones de minerales colocados por jugadores, excluidos de recompensas de minería. |

Las mejoras de pico y azada se asocian al ítem mediante PDC; no existen archivos `data/pickaxes.yml` o `data/hoes.yml`. La azada guarda sus niveles y la cantidad de lore original en claves PDC independientes. Véanse [`HoeService.java`](../src/main/java/com/corebound/thecore/incremental/HoeService.java), [`HoeUpgrade.java`](../src/main/java/com/corebound/thecore/incremental/HoeUpgrade.java) y [`HoeMasteryMath.java`](../src/main/java/com/corebound/thecore/incremental/HoeMasteryMath.java).

## Recarga y límites

`/core reload` valida el YAML candidato, idioma y spacing, y no acepta cambio del nombre del mundo. Después aplica las configuraciones recargables de islas, tabla `clans.levels`, upgrades, mensajes, sonidos, menús (incluido el banco), interés de banco, economía/shop, Core, pylons, condenser, cultivos, baterías, esencia y maestrías de pico y azada. No es un comando para recargar datos persistidos, reemplazar schematics ya usados ni crear de nuevo el mundo.

Los permisos Bukkit de `plugin.yml` son distintos de `IslandPermission` (permisos por rango/override dentro de una isla). Detalle en [Comandos](commands.md).

## Referencias

- [Arquitectura y persistencia](architecture.md)
- [Desarrollo](development.md)
- [Estructuras](structures.md)

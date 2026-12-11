# Estructuras y sistemas incrementales

Los sistemas principales conectan la energía del Resonance Core con producción automatizada, almacenamiento y progreso permanente. Sus entidades llevan identificadores PDC; el estado lógico lo controlan servicios y repositorios, no el aspecto visual por sí solo.

```mermaid
flowchart TB
    C[Resonance Core] -->|energía| P[Pylons]
    C -->|energía por operación| M[Matter Condenser]
    C -->|energía por pulso| G[Crop Generator]
    C -->|energía excedente| B[Battery]
    P -->|pulsos| C
    B -->|transferencia / offline| C
    C -->|fractura| F[Prestigio y Core Fragments]
    F --> A[Árbol astral]
    A --> C
    A --> P
    P -. celdas .-> P
    M -. runas .-> M
    G -. runas .-> G
    B -. runas .-> B
```

## Resonance Core

**Clases:** `incremental/CoreService.java`, `CoreItem.java`, `CoreRecord.java`, `CoreRepository.java`, `CoreMenu.java`, `CoreUpgradesMenu.java`, `CorePlaceListener.java`.

**Recursos:** `core/core.yml`, `core/core_menu.yml`, `core/core_upgrades.yml`.

Al crear la isla, `IslandCreatedEvent` lleva a `CoreService` a preparar la entrega del ítem. El Core colocado se compone de `ItemDisplay`, `Interaction` y `TextDisplay`, marcados con PDC e indexados por isla. Se coloca sobre bloque sólido con espacio libre, dentro de la isla y por su dueño; no se admite más de un Core registrado por isla. Clic derecho abre su menú, shift-clic derecho permite al dueño recogerlo, y golpear el hitbox produce energía si el jugador puede construir.

El registro conserva nivel, energía, hits/combo, mejoras, prestigio, Core Fragments y mejoras astrales. Al recoger el Core, el progreso se empaqueta de nuevo en el ítem y todas las estructuras colocadas de esa isla se retiran y se devuelven al inventario del jugador (el exceso cae a sus pies), preservando sus mejoras, runas/celdas y energía de baterías. Al colocar un Core, también se limpian estructuras antiguas persistidas antes de crear el Core, de modo que no queden estructuras activas separadas de su Core aunque el nuevo Core se coloque lejos. La fractura requiere `CoreRecord.MAX_LEVEL`; antes de aplicar el reinicio `CoreService.fractureCore` pide a los servicios asociados destruir/retirar pylons, condenser, crop generator y baterías. No se debe asumir que una fractura conserva el estado de cada estructura: sus reglas son específicas de cada servicio.

### Sonido de golpe y escala Shepard

La configuración está en `sound.shepard.enabled` y `sound.shepard.steps` de `plugins/Corebound/core/core.yml` (recurso inicial: `src/main/resources/core/core.yml`). `enabled` es `true` y `steps` vale **12** por defecto; el validador admite de 2 a 64 pasos.

Con Shepard habilitado, `CoreService.playHitSound(...)` avanza un contador **por cada golpe aceptado** de ese Core/isla. `ShepardTone.voices(step, steps, volume)` aproxima una escala ascendente: la voz raíz sube cromáticamente de pitch 0.5 hasta antes de 1.0; puede superponerse una voz separada por una octava que se desvanece para disimular el retorno. El contador recorre `steps` posiciones y vuelve al comienzo (wrap de octava/periodicidad), dando sensación de ascenso continuo. Es una aproximación con pitches de sonido de Minecraft, no un tono Shepard acústico ideal.

El contador se mantiene **solo en memoria** en `CoreService` (`Map<Long, Integer> shepardSteps`, indexada por isla); no se serializa con `CoreRecord` ni en `data/cores.yml`. Se elimina explícitamente al expirar el combo, recoger el Core o completar una fractura. Reiniciar el servidor también pierde naturalmente este estado volátil. Si `sound.shepard.enabled: false`, se usa un solo sonido configurado en `sound.key` y un pitch alternativo que depende de los hits/combo; no se llama al generador de voces Shepard.

## Pylons

**Clases:** `PylonService`, `PylonRecord`, `PylonRepository`, `PylonMenu`, `CellItem`, `CellRecord`, `CellType`. **Configuración:** `core/pylons.yml`.

Los pylons emiten pulsos periódicos de energía hacia el Core. La colocación comprueba una distancia mínima/máxima desde el Core y una capacidad de pylons disponible; el servicio también puede mostrar una guía de rango. Las mejoras de tier/costos/requisitos dependen del YAML. La interfaz permite gestionar celdas y las opciones de forja forman parte del flujo de compra del Core.

Las celdas de pylon son `FIRE`, `LIGHTNING`, `VOID` y `ENERGY`. La clase común `CellRecord` modela también runas, y `CellType` distingue qué dispositivo acepta cada tipo. Hay fusión de celdas del mismo tipo y tier sujeta a límites. Consultar el código/config antes de tratar un valor de config como una regla permanente.

## Matter Condenser

**Clases:** `CondenserService`, `CondenserRecord`, `CondenserRepository`, `CondenserMath`, `CondenserMenu`, `CondenserRuneMenu`. **Configuración:** `core/condenser.yml`.

El listener procesa eventos de formación de `COBBLESTONE`/`STONE` asociados a la isla y, cuando hay un condenser activo y se cumplen sus reglas/coste de energía, puede generar un resultado mineral según las chances y pesos configurados. Tiene nivel, coste de compra, nivel mínimo del Core, coste de generación, mejora y runas. La colocación comprueba el rango definido por las distancias de pylons.

Las runas `CONDENSER_EFFICIENCY` y `CONDENSER_YIELD` reducen coste o aumentan probabilidad de mineral. El archivo de datos es `data/condensers.yml`. El menú/servicio manejan extracción y bloqueo de pickup, pero los permisos y estado deben validarse contra `CondenserService` antes de describirlos como una regla universal.

## Crop Generator / Crop Catalyst

**Clases:** `CropGeneratorService`, `CropGeneratorRecord`, `CropGeneratorRepository`, `CropGeneratorMath`, `CropGeneratorMenu`, `CropGeneratorRuneMenu`. **Configuración:** `core/crop_generator.yml`.

Produce intentos/pulsos de crecimiento con demora y coste de energía variables según nivel y runas. El servicio observa los bloques/cultivos que soporta y limita el procesamiento al estado `ACTIVE`; la interfaz puede mostrar `ACTIVE`, `IDLE` o `DISABLED`. `CROP_EFFICIENCY` mejora el rendimiento de cosecha y `CROP_ENERGY_EFFICIENCY` reduce coste. Los datos se guardan en `data/crop_generators.yml`.

**Por verificar:** el comportamiento exacto por material (incluidos bambú, cactus, caña, kelp y etapas de cultivo) está repartido entre listener/cálculos y puede cambiar; inspeccione `CropGeneratorService` antes de ampliar esta lista como promesa de compatibilidad.

## Batteries

**Clases:** `BatteryService`, `BatteryRecord`, `BatteryRepository`, `BatteryMenu`. **Configuración:** `core/battery.yml`.

Una batería almacena energía que no cabe en el Core y puede acumular producción offline, con eficiencia/intervalo y límite ligados a la configuración y mejoras de horas offline del Core. El menú informa capacidad y energía, permite transferir energía a este Core, subir tier y gestionar runas. `BATTERY_CAPACITY` y `BATTERY_OFFLINE` son runas distintas; no son las celdas elementales de pylon. Estado en `data/batteries.yml`.

## Maestría de azada

**Clases:** [`HoeService.java`](../src/main/java/com/corebound/thecore/incremental/HoeService.java), [`HoeUpgrade.java`](../src/main/java/com/corebound/thecore/incremental/HoeUpgrade.java), [`HoeMasteryMath.java`](../src/main/java/com/corebound/thecore/incremental/HoeMasteryMath.java). **Configuración:** [`mastery/hoes.yml`](../src/main/resources/mastery/hoes.yml). **Mensajes:** [`EN_en.yml`](../src/main/resources/lang/EN_en.yml) y [`ES_es.yml`](../src/main/resources/lang/ES_es.yml), claves `hoe-*`/`hoe-ui`.

Cualquier herramienta cuyo material termine en `_HOE` abre Hoes Mastery con clic derecho. Romper con clic izquierdo trigo, zanahorias, patatas, remolacha, verruga del Nether, cacao, bayas dulces, tallos de calabaza o sandía, cultivo de flor de antorcha y cultivo de planta jarra solo procesa cultivos maduros; los restablece a edad cero y entrega sus drops. Las bayas maduras conservan la cosecha de clic derecho de Minecraft y vuelven a edad uno. El área amplía la cosecha hasta 5x5 y dispara eventos de rotura para los bloques vecinos, respetando listeners de protección. Eficiencia duplica drops con probabilidad 10–55% (10 niveles); no aplica el encantamiento vanilla Eficiencia. Reparación añade Mending (máximo 1), Durabilidad añade Unbreaking (máximo 10) y Telequinesis entrega los drops al inventario con overflow al suelo. Los niveles y el tamaño de lore usan PDC exclusivo de azadas.

La configuración se copia si falta a `plugins/Corebound/mastery/hoes.yml`; una configuración antigua en `plugins/Corebound/core/hoes.yml` se migra si el destino todavía no existe. Los cambios se recargan con `/core reload`. Los datos de mejoras no están en un YAML: acompañan a cada herramienta mediante PDC.

## Runas y celdas

`CellType` distingue cuatro celdas de pylon y seis runas de dispositivos:

| Dispositivo | Tipos |
|---|---|
| Pylon | `FIRE`, `LIGHTNING`, `VOID`, `ENERGY` |
| Matter Condenser | `CONDENSER_EFFICIENCY`, `CONDENSER_YIELD` |
| Crop Generator | `CROP_EFFICIENCY`, `CROP_ENERGY_EFFICIENCY` |
| Battery | `BATTERY_CAPACITY`, `BATTERY_OFFLINE` |

El lore de cada ítem de celda/runa indica su estructura de origen (`Pilón`, `Condensador de materia`, `Catalizador de Cultivos` o `Batería`) con texto localizado. Los ítems llevan tipo/tier en PDC. Los servicios validan compatibilidad y tier máximo antes de instalar; los menús normalmente permiten instalación mediante shift-clic y recuperación con clic en la ranura ocupada. `CellRecord.MAX_TIER` es 5, aunque el máximo utilizable también depende del dispositivo/nivel.

## Fractura y árbol astral

`CoreService#fractureCore` es la acción de prestigio (nivel máximo requerido por el Core). El resultado de `CoreRecord.fracture()` define el reinicio y la recompensa. Los Core Fragments se gastan en el árbol configurado por `core/astral_tree.yml`; `AstralSkill` contiene actualmente las habilidades `RESONANCE` y `PYLON_ATTUNEMENT`. El método de mejora comprueba propietario, nivel de prestigio requerido y saldo de fragmentos.

## Véase también

- [Menús](menus.md)
- [Configuración](configuration.md)
- [Glosario](glossary.md)

# Visión general

## Propósito

Corebound es un plugin para Paper 26.2 que combina islas protegidas en un mundo vacío con progresión incremental. Cada isla tiene un núcleo central (el **Resonance Core**): los golpes generan energía, la energía se transforma en mejoras y estructuras, y estas aumentan o automatizan la producción. La clase principal es `src/main/java/com/corebound/thecore/TheCorePlugin.java`; los comandos se despachan desde `src/main/java/com/corebound/thecore/command/CoreCommand.java`.

El mundo se crea con `src/main/java/com/corebound/thecore/world/VoidChunkGenerator.java`. Cada isla recibe un índice reservado y una posición de una espiral cuadrada, en vez de buscar una ubicación mediante un recorrido completo de todas las islas.

## Ciclo principal de juego

1. El jugador crea una isla con `/is create <nombre>`.
2. `IslandService` valida y reserva su índice; pega el esquema configurado y finaliza el registro de la isla. Los `.schem` se pegan mediante FAWE/WorldEdit; los `.nbt` usan `StructureManager` de Paper.
3. Se entrega al dueño un ítem **Resonance Core**. El dueño lo coloca sobre un bloque sólido de su isla; aparecen entidades visuales e interactivas asociadas al estado persistente.
4. Los jugadores con permiso de construcción golpean el núcleo. El núcleo produce energía y acumula combo; el propietario puede mejorarlo y aumentar su capacidad.
5. Se compran y colocan estructuras: los pylons producen energía pasiva, el Matter Condenser modifica resultados de formación de piedra y los Crop Generators aceleran el crecimiento. Las baterías almacenan excedentes y participan en producción fuera de línea.
6. Se sacrifican materiales para obtener esencia mineral o vegetal; además, las cosechas naturales elegibles en islas pueden otorgar Esencia Vegetal según sus drops reales. La esencia sirve para mejoras de isla y de maestría de pico y azada; la maestría de azada cosecha y replanta cultivos maduros.
7. Al alcanzar el nivel máximo del núcleo, el dueño puede realizar una **Dimensional Fracture**: se reinician progresos definidos por el sistema, se destruyen estructuras asociadas y se obtienen prestigio/fragmentos.
8. Los **Core Fragments** permiten comprar habilidades permanentes del árbol astral, que refuerzan la producción del siguiente ciclo.

## Progresión y código

| Sistema | Función principal | Implementación / recurso |
|---|---|---|
| Islas | Creación, visitas, permisos, protección, upgrades | `island/IslandService.java`, `island/IslandGrid.java`, `config.yml` |
| Resonance Core | Energía por golpe, combo, mejoras, fractura | `incremental/CoreService.java`, `core/core.yml` |
| Pylons | Pulsos de energía pasiva y celdas | `incremental/PylonService.java`, `core/pylons.yml` |
| Matter Condenser | Conversión de resultados de piedra a mineral con coste de energía | `incremental/CondenserService.java`, `core/condenser.yml` |
| Crop Generator | Pulsos de crecimiento y runas | `incremental/CropGeneratorService.java`, `core/crop_generator.yml` |
| Battery | Almacenamiento, transferencia y generación offline | `incremental/BatteryService.java`, `core/battery.yml` |
| Esencia y maestrías | Sacrificio de materiales y mejoras de pico/azada | `incremental/EssenceService.java`, `incremental/PickaxeService.java`, `incremental/HoeService.java`, `values.yml`, `mastery/pickaxes.yml`, `mastery/hoes.yml` |
| Banco de isla | Puntos compartidos con interés compuesto por ciclo, administrados desde `/is bank` | `island/IslandBankService.java`, `island/IslandBankRepository.java`, `is/bank.yml` |
| Economía y tienda | Saldo por jugador, `/pay`, `/balance`, `/core eco`, recompensas por actividad y `/shop` con precios dinámicos | `economy/EconomyService.java`, `economy/ShopMenu.java`, `economy/rewards.yml`, `shop/` |
| Fractura y árbol astral | Prestigio, fragmentos y mejoras permanentes | `CoreService#fractureCore`, `incremental/AstralTreeMenu.java`, `core/astral_tree.yml` |

> Los términos que aparecen en la interfaz pueden variar con el idioma. En código el árbol se identifica como `AstralTree`/`Astral Fracture Tree`; no se encontró un identificador «AJA».

## Diagrama del ciclo

```mermaid
flowchart TD
    A[Crear isla: /is create] --> B[IslandService reserva índice y pega plantilla]
    B --> C[Entregar y colocar Resonance Core]
    C --> D[Golpes autorizados]
    D --> E[Energía, combo y mejoras]
    E --> F[Pylons: producción pasiva]
    E --> G[Condenser y Crop Generator]
    E --> H[Baterías: excedente y operación offline]
    F --> E
    G --> E
    H --> E
    I[Materiales sacrificados] --> J[Esencias]
    J --> K[Mejoras de isla, pico y azada]
    K --> D
    E --> L[Dimensional Fracture al nivel máximo]
    L --> M[Prestigio y Core Fragments]
    M --> N[Árbol astral]
    N --> D
    N --> F
```

## Dependencias e integraciones

| Dependencia | Estado | Uso |
|---|---|---|
| Paper API 26.2 | Plataforma | Entidades `Display`/`Interaction`, componentes, eventos y schedulers. |
| FastAsyncWorldEdit | Obligatoria (`depend` en `plugin.yml`) | API WorldEdit y pegado de archivos `.schem`. |
| PlaceholderAPI | Opcional (`softdepend`) | Expansión `thecore`, si está instalado y habilitado. |

## Qué no debe confundirse

- `src/main/resources/*.yml` son valores iniciales/copias de configuración; la instancia normalmente lee YAML bajo `plugins/Corebound/`.
- `plugins/Corebound/data/*.yml` contiene estado persistente y no se vuelve a leer con `/core reload`.
- Los pasos de sonido Shepard son un efecto volátil en memoria del servidor, no una progresión guardada con el Core. Detalle en [Estructuras y sistemas](structures.md#sonido-de-golpe-y-escala-shepard).
- Para permisos, comandos y archivos concretos, véanse [Comandos](commands.md), [Configuración](configuration.md) y [Arquitectura](architecture.md).

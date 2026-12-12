# Matter Condenser — Solar Forge Skin

Diseño conceptual y modelo **Java Block/Item** (`java_block`) para una skin cosmética del **Condensador de Materia**, inspirada en la paleta **Flora** de Corebound (forja solar, obsidiana oscura, latón dorado y núcleo de plasma incandescente).

> **Estado de integración:** este directorio documenta y entrega el proyecto editable y los archivos exportados del modelo. El plugin (`CondenserService.java`) actualmente usa el material configurado en `core/condenser.yml` (`BLAST_FURNACE`) sin aplicar `item_model` ni `CustomModelData` propios, y no existe todavía un resource pack integrado en `src/main/resources/`.

## Archivos del asset

- `matter_condenser_solar_forge.bbmodel` — proyecto editable de Blockbench (`java_block`).
- `matter_condenser_solar_forge.json` — modelo exportado para Minecraft Java Block/Item (72 cubos en 5 grupos, `display` transforms incluidos).
- `matter_condenser_solar_forge.png` — atlas de textura pixel-art de **64×64 px** (cuadrícula 4×4 de tiles de 16×16 px).

## Escala, resolución y paleta

- **Volumen del modelo:** contenido dentro de `[0, 0, 0]` a `[16, 16, 16]` (1×1×1 bloque estándar en unidades de Minecraft). En juego, `CondenserService` lo renderiza mediante `ItemDisplay` con `ItemDisplayTransform.FIXED` y `condenser.display.scale: 1.2`.
- **Resolución de textura:** `64×64` px (espacio UV normalizado `16×16`, 4 px por unidad UV; recorte alfa binario compatible con `cutout`).
- **Paleta:**
  - **Obsidiana forjada (chasis):** `#141218`, `#1E1B24`, `#2B2734`, `#3B3647`, `#4E485C`.
  - **Latón / oro Flora (remates, abrazaderas y corona):** `#7A4E1D`, `#A86F2A`, `#D69638`, `#FFC352`, `#FFE49E`.
  - **Plasma solar (núcleo, conductos, runas y rejilla):** `#8C1D00`, `#CC2E00`, `#FF3D00`, `#FF9100`, `#FCE83F`, `#FFF7C2`.

## Silueta y estructura del modelo

El proyecto consta de **72 cubos** organizados en **5 grupos**:

1. `base` — zócalo escalonado de obsidiana, cuatro zapatas esquineras blindadas, rejillas de admisión térmica frontales/traseras (guiño a `BLAST_FURNACE`) y crisol central con borde dorado.
2. `frame` — cuatro pilares esquineros con doble collarín de latón, corona superior abierta con bisel dorado, cuatro tirantes radiales y aguja emisora superior.
3. `core` — cámara de contención con ventana recortada (`alpha = 0` en el centro), núcleo solar interno y dos cubos cristalinos rotados `45°` (ejes `Y` y `X`) unidos por un haz vertical al crisol y a la corona.
4. `rings_and_fins` — anillo ecuatorial energético, anillo superior dorado, cuatro aletas disipadoras diagonales (`±45°` en `Y`) y cuatro aletas colectoras superiores inclinadas `±22.5°`.
5. `conduits_and_runes` — conductos laterales de plasma con mirilla luminosa, collarines atornillados y codos superiores; además de bahías frontal y trasera con tableta rúnica grabada para reflejar los espacios de runas del Condensador.

## Animaciones y estados

- El modelo Java Block/Item es estático; la animación de rotación en el mundo la aporta `CondenserService` girando la entidad `ItemDisplay` según `condenser.display.rotation-speed-ticks` (`20` por defecto en `src/main/resources/core/condenser.yml`).
- No define variantes separadas por estado (`ACTIVE`/`IDLE`) ni texturas animadas (`.mcmeta`), aunque el atlas permite añadir animación vertical a los tiles del núcleo o conductos si se desea más adelante.

## Ruta de destino en Resource Pack e integración

El archivo `matter_condenser_solar_forge.json` referencia la textura `#0` como `corebound:item/matter_condenser_solar_forge`. Para cargarlo en un cliente de Minecraft mediante resource pack:

1. Copiar `matter_condenser_solar_forge.png` a `assets/corebound/textures/item/matter_condenser_solar_forge.png`.
2. Copiar `matter_condenser_solar_forge.json` a `assets/corebound/models/item/matter_condenser_solar_forge.json`.
3. Crear la definición de ítem en `assets/corebound/items/matter_condenser_solar_forge.json` apuntando a `"model": "corebound:item/matter_condenser_solar_forge"`, o bien enlazarlo mediante un selector/override sobre `minecraft:blast_furnace` (el material por defecto en `core/condenser.yml`).
4. Para que el plugin aplique la skin automáticamente a jugadores que la desbloqueen, será necesario asignar `item_model` (o `CustomModelData`) al `ItemStack` creado en `CondenserService#createItem` y `CondenserService#configureDisplay`.

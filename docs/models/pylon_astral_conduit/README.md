# Resonance Pylon — Astral Conduit Skin

Diseño y modelo **Java Block/Item** (`java_block`) para una skin cosmética del **Pilón de Resonancia** (`Resonance Pylon`), pensada como un obelisco/resonador astral de alta energía compatible con el universo visual de Corebound.

> **Estado de integración:** este directorio documenta y entrega el proyecto editable y los archivos exportados del modelo. El plugin (`PylonService.java`) actualmente renderiza los pilones colocados usando `ItemDisplay` con `pylon.display.base-material` (`SEA_LANTERN` por defecto o el `baseMaterial` de la celda dominante según `CellType.java`) más un segundo `ItemDisplay` con `END_ROD`, y no existe todavía un resource pack integrado en `src/main/resources/`.

## Archivos del asset

- `pylon_astral_conduit.bbmodel` — proyecto editable de Blockbench (`java_block`).
- `pylon_astral_conduit.json` — modelo exportado para Minecraft Java Block/Item (48 cubos en 5 grupos, `display` transforms incluidos).
- `pylon_astral_conduit.png` — atlas de textura pixel-art de **64×64 px** (cuadrícula 4×4 de tiles de 16×16 px).

## Escala, resolución y paleta

- **Volumen del modelo:** contenido dentro de `[1.2, 0, 1.2]` a `[14.8, 26, 14.8]` (válido dentro del límite `[-16, 32]` de Minecraft Java Block/Item, con silueta vertical de obelisco de 1.625 bloques de altura). Los `display` transforms (`gui` a escala `0.46`, `fixed` a `0.45`) ajustan el encuadre para inventario e `ItemDisplay` (`ItemDisplayTransform.FIXED`).
- **Resolución de textura:** `64×64` px (espacio UV normalizado `16×16`, 4 px por unidad UV; recorte alfa binario compatible con `cutout`).
- **Paleta:**
  - **Basalto cósmico (estructura):** `#12101B`, `#1C182B`, `#29233D`, `#3C3458`, `#524875`.
  - **Oro celestial (remates Flora y bobinas):** `#7A4E1D`, `#B87B28`, `#E0A43E`, `#FFC352`, `#FFE7A3`.
  - **Plasma cian y amatista (núcleo, halos y celdas):** `#005F8C`, `#0096C7`, `#48CAE4`, `#90E0EF`, `#E8FCFF`, `#5A189A`, `#9D4EDD`, `#C77DFF`.

## Silueta y estructura del modelo

El proyecto consta de **48 cubos** organizados en **5 grupos**:

1. `pedestal` — base octogonal-escalonada con 4 zapatas esquineras, 4 rejillas luminosas inspiradas en `SEA_LANTERN`, pozo energético superior y 4 contrafuertes inclinados `±22.5°`.
2. `mast` — columna inferior blindada, cámara abierta de 4 puntales esquineros con doble collarín dorado, doble torre de bobinas estriadas y capitel emisor superior.
3. `core_crystal` — haz vertical de energía cian desde el pozo hasta el capitel, cristal de resonancia central multifacético (`45°` en `Y` y `X`) y cristal emisor en la cúspide hasta `y = 26`.
4. `rings` — dos halos orbitales flotantes inclinados en direcciones opuestas (`+22.5°` en `X` alrededor de la cámara central y `-22.5°` en `Z` alrededor de la bobina superior).
5. `electrodes_and_cells` — cuatro electrodos radiales flotantes en las diagonales (`±45°` en `Y`) con borde dorado exterior y plasma interior, dos zócalos frontales/traseros para celdas (`VOID`/`ENERGY`) y dos placas rúnicas laterales.

## Animaciones y estados

- El modelo Java Block/Item es estático; los pulsos de partículas hacia el Core y la lógica de celdas/tiers se gestionan en `PylonService.java`.
- No define variantes separadas por tipo de celda (`FIRE`, `LIGHTNING`, `VOID`, `ENERGY`) ni `.mcmeta`.

## Ruta de destino en Resource Pack e integración

El archivo `pylon_astral_conduit.json` referencia la textura `#0` como `corebound:item/pylon_astral_conduit`. Para cargarlo en un cliente de Minecraft mediante resource pack:

1. Copiar `pylon_astral_conduit.png` a `assets/corebound/textures/item/pylon_astral_conduit.png`.
2. Copiar `pylon_astral_conduit.json` a `assets/corebound/models/item/pylon_astral_conduit.json`.
3. Crear la definición de ítem en `assets/corebound/items/pylon_astral_conduit.json` apuntando a `"model": "corebound:item/pylon_astral_conduit"`, o enlazarlo mediante selector/override sobre `minecraft:sea_lantern` (`pylon.item.material` en `core/pylons.yml`).
4. Para usarlo como skin cosmética en juego, asignar `item_model` (o `CustomModelData`) al ítem y al `ItemDisplay` en `PylonService#createPylonItem` y `PylonService#configureDisplay` (y opcionalmente ocultar o reemplazar el `rodDisplayId` de `END_ROD` si la skin ya incluye la aguja superior).

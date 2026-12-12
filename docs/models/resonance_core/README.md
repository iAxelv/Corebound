# Resonance Core

Modelo **Java Block/Item** (`java_block`) para el **Núcleo de Resonancia (`Resonance Core`)**, pieza central de cada isla en Corebound. Combina obsidiana llorosa fracturada (`CRYING_OBSIDIAN`), vetas de energía amatista/vacío, anillos giroscópicos dorados y un corazón solar incandescente (paleta Flora).

> **Estado de integración:** este directorio entrega el proyecto editable y el modelo exportado. El plugin (`CoreService.java`) actualmente renderiza el Núcleo colocado como `ItemDisplay` usando `display.material` (`CRYING_OBSIDIAN` por defecto en `core/core.yml`, escala `1.3`), y no existe todavía un resource pack integrado en `src/main/resources/`.

## Archivos del asset

- `resonance_core.bbmodel` — proyecto editable de Blockbench (`java_block`).
- `resonance_core.json` — modelo exportado para Minecraft Java Block/Item (25 cubos en 4 grupos, `display` transforms incluidos).
- `resonance_core.png` — atlas de textura pixel-art de **64×64 px**.

## Escala, resolución y paleta

- **Volumen del modelo:** contenido dentro de `[0.6, 0.4, 0.6]` a `[15.4, 15.6, 15.4]`, centrado en `[8, 8, 8]` para rotar de forma equilibrada alrededor del eje `Y` en `ItemDisplay`.
- **Resolución de textura:** `64×64` px (espacio UV normalizado `16×16`).
- **Paleta:**
  - **Obsidiana llorosa:** `#110C1A`, `#1D1430`, `#2B1E45`, `#3E2C61`.
  - **Fractura amatista:** `#5A189A`, `#9D4EDD`, `#C77DFF`, `#F3D9FF`.
  - **Oro Flora:** `#7A4E1D`, `#B87B28`, `#E0A43E`, `#FFC352`, `#FFE7A3`.
  - **Corazón solar:** `#FF3D00`, `#FF9100`, `#FCE83F`, `#FFF7C2`.

## Silueta y estructura del modelo

1. `core_heart` — singularidad solar central y dos cubos estelares rotados `45°` (`Y` y `X`).
2. `obsidian_shell` — 8 fragmentos flotantes de obsidiana llorosa en los octantes exteriores con vetas de fractura amatista.
3. `gyro_rings` — 2 anillos giroscópicos entrelazados (`+22.5°` en `X` y `-22.5°` en `Z`).
4. `polar_anchors` — tapas polares superior/inferior y 4 electrodos cardinales dorados.

## Ruta de destino en Resource Pack e integración

El archivo `resonance_core.json` referencia la textura `#0` como `corebound:item/resonance_core`. Para cargarlo en juego:

1. Copiar `resonance_core.png` a `assets/corebound/textures/item/resonance_core.png`.
2. Copiar `resonance_core.json` a `assets/corebound/models/item/resonance_core.json`.
3. Definir `assets/corebound/items/resonance_core.json` (o enlazarlo sobre `minecraft:crying_obsidian` mediante `item_model` / `CustomModelData`).

# Matter Condenser

A Java Block/Item model of an industrial matter condenser, authored in Blockbench. The machine keeps its square support frame, central condenser, pipework, upper/lower ring details, and service hardware.

## Files

- `matter_condenser.bbmodel` — editable Blockbench project.
- `matter_condenser.json` — Java Block/Item model export.
- `matter_condenser.png` — 16×16 pixel texture used by the model.

## Model structure

The project contains 43 cubes in five groups: `frame`, `core`, `pipes`, `rings`, and `details`. The core housing uses a steel border with a transparent center in its UV tile, revealing the cyan matter core through the casing without adding geometry. The resource-pack export maps `#0` to `corebound:item/matter_condenser` and uses the PNG at `assets/corebound/textures/item/matter_condenser.png`.

The resource-pack export is wired to the modern item-model definition at `assets/corebound/items/matter_condenser.json`, which references the geometry at `assets/corebound/models/item/matter_condenser.json`. `src/main/resources/pack.mcmeta` declares the Minecraft 1.21.11 resource-pack format. The assets are bundled in the plugin JAR, but Paper plugins do not automatically send resource packs to clients. To enable the custom visual, resource-pack maintainers must copy the `pack.mcmeta` and `assets/corebound/` entries into a client resource pack, host it, and configure the server's resource-pack URL/hash using their normal server setup. No force-send behavior is added by this plugin.

The `.bbmodel` is the editable Blockbench project; the plugin resource model is a normalized Java item/block model export with Blockbench-only project/group metadata removed. The model was inspected from front and three-quarter views in Blockbench. The views show the front chamber, exposed core, top frame, side pipe runs, and base details.
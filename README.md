# NTM: GregTech Integration

Addon that connects HBM's Nuclear Tech Mod: Decentralized Edition and GregTech CEu Modern.

- Minecraft 1.21.1, NeoForge 21.1.267
- GregTech CEu Modern 8.0.0-SNAPSHOT, NTM: Decentralized Edition 1.0.0-beta.15

## For modpacks

### Settings

Three files in `config/`, every option commented inside:

- `ntmgt-startup.toml` — what changes registration: NTM metals as GT materials, NTM items used as GT's,
  GT metals as NTM materials (and which to leave out), shared fluids, GT radioactivity off. Restart to apply.
- `ntmgt-common.toml` — game rules: what GT items melt in NTM's crucible, hot ingots, slag for rubber and
  plastics, cable insulation, GT ores and their metal/stone amounts, GT molds in NTM's foundry, NTM ducts taking
  from GT only on the output side, NTM hazards on GT items, the arc furnace's melting, alloy templates and
  electrode heat, screwdrivers and wrenches shared by both mods,
  steel from GT's iron ores. Read while the game runs.
- `ntmgt-client.toml` — tooltips (formulas, fluid lines, material ids), GT marks in the multi fluid identifier,
  replaced GT fluids left out of it, and what JEI hides.

### Molten metal ids

Every GT metal and alloy with an ingot is an NTM material named like the GT material: `bronze`,
`stainless_steel`, `tungsten_steel`, ... NTM's own keep NTM's names (`copper`, `steel`, `aluminum`). NTM recipe
files take these names, e.g. a crucible alloy in a datapack (`data/<pack>/recipe/crucible/<name>.json`):

```json
{
  "type": "hbm:crucible",
  "frequency": 9,
  "icon": {"id": "gtceu:bronze_ingot"},
  "input_materials": [{"amount": 54, "material": "copper"}, {"amount": 18, "material": "tin"}],
  "order": 2049,
  "output_materials": [{"amount": 72, "material": "bronze"}]
}
```

72 = one ingot. In game: hover molten metal or scraps (JEI's crucible and casting pages) with advanced tooltips
(F3+H) on — the last line is `NTM material: <id>` (`tooltips.materialIds = "always"` shows it without F3+H).

### Steel from GT's iron ores

NTM's blast furnace makes steel from the ores GT smelts into iron, as much as from iron ore. Add more with the item
tags `ntmgt:iron_ores` (ore blocks) and `ntmgt:raw_iron_ores` (raw ores).

### Ores in GregTech veins

NTM's ores generate in GT ore veins (13 of them, ids `ntmgt:ntm_*`); NTM's own scattered ores and clusters do not. Override
a vein with `data/ntmgt/gtceu/ore_vein/<name>.json` in a datapack. Lead, cobalt, asbestos
and cinnabar come from GT's own veins. NTM's schist, strata, caves, depth and bedrock deposits, oil, limestone
and the coltan and australium fields stay. `worldgen.ntmOresInGtVeins` in the common config switches it, new chunks only.

The ores of NTM's graphitic schist lie in blots, one ore to a blot, about twice as much as before: feature
`ntmgt:schist_blots` (type `ntmgt:ore_blots`, ores and sizes in its JSON), `worldgen.schistOreBlots` in the config.

Veins of ores GT has no surface rock for have the addon's own (`ntmgt:*_indicator`); like GT's, a click marks the vein on
the map.

GT's prospectors show NTM's ores in their own colours (`prospector.ntmOres`); more blocks for them to see go into the
block tag `ntmgt:prospector_ores`. NTM's strata (bauxite, hematite, malachite, ..., block tag
`ntmgt:prospector_strata`) have a mode and a tab of their own there, so as not to cover the ores.

### Arc furnace alloys

The large arc furnace in liquid mode melts the next batch while metal is still in it and pours all the time. A
batch that does not fit waits with a full bar until there is room.

Alloy templates are chosen with the button under the power bar. It opens the same recipe selector as the
assembly machine. A template:

- shares the bath between its inputs in the recipe's proportions. When an input has its share (bath, grid and
  queue together), more of it is refused, so a hopper cannot fill the furnace with one metal. Items that melt into
  anything else are refused too;
- turns the inputs into the alloy when the three electrodes give enough heat together, in kelvin like GT's blast
  temperatures: graphite 700, lanthanium 1000, desh 1350, saturnite 1800 by default (`arcFurnace.electrodeHeat.*`
  in `ntmgt-common.toml`). One strong electrode and two weak ones are fine if the sum is enough. Three graphite give
  2100 K, three saturnite 5400 K, and each of the 20 mixes gives a different sum;
- pours only the alloy. The rest stays in the bath until the template is taken out (the cross in the selector),
  then everything pours.

JEI has a page of them ("Arc Furnace Alloys", U on the furnace, R on an alloy's ingot). Recipes are a datapack
(`data/<pack>/recipe/<name>.json`), amounts in NTM quanta:

```json
{
  "type": "ntmgt:arc_alloy",
  "heat": 3000,
  "icon": {"id": "gtceu:tungsten_steel_ingot"},
  "input_materials": [{"amount": 72, "material": "tungsten"}, {"amount": 72, "material": "steel"}],
  "output_materials": [{"amount": 144, "material": "tungsten_steel"}]
}
```

`heat` is optional: without it the alloy's GT blast temperature is taken (tungsten steel 3000 K, HSS-G 4200 K;
none means any electrodes). `icon` is optional: without it the template shows the alloy's ingot. `name` (optional)
sets the template's id, by default it is the file name. The mod ships no templates.

## Build

1. Put the dependency jars into `libs/` (list in `libs/README.md`).
2. `./gradlew build` → `build/libs/`. Needs JDK 21 (Gradle picks it via toolchains).
3. `./gradlew runClient` starts a dev client with the mods from `libs/`.

## License

GPL-3.0-or-later, see `LICENSE`.

Not GPL: the ore textures in `src/main/resources/assets/hbm/textures/block` by NuclearGrandFather, property of
NuclearGrandFather and SecretAgent12 ([NTM: DE pull request 52](https://github.com/SecretAgent12/NTM-Decentralized-Edition/pull/52)),
under the NTM: DE assets license: they replace NTM: DE's own and need NTM: DE installed.

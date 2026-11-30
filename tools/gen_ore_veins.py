"""GT ore veins of NTM's ores (data/ntmgt/gtceu/ore_vein), the biome modifiers that take NTM's scattered ores out
(data/ntmgt/neoforge/biome_modifier, condition ntmgt:ore_veins) and the veins' names. See compat/OreVeins.
Also the ore blots of NTM's schist (world/OreBlotsFeature).

Usage: tools/gen_ore_veins.py   (no arguments, overwrites its files)

A vein's ores: "hbm:x" is NTM's block (stone or netherrack; with its deepslate twin where it has one), "gtceu:x" is a GT
material, placed as GT's own ore. Metals GT has an ore for stay GT ores: they drop NTM's raw ore (material_links.tsv).
Every vein has one GT material: GT's maps and prospectors find a vein by its materials (JourneyMap's and
Xaero's renderers fail on a vein without any).
"""
import json, os, shutil

ROOT = "src/main/resources/"
DEEPSLATE = {"ore_titanium", "ore_tungsten", "ore_uranium", "ore_sulfur", "ore_niter", "ore_fluorite", "ore_rare",
             "ore_coltan", "ore_lignite"}
WORLDS = {  # layer -> (dimension, biomes, surface rock placement)
    "stone": ("overworld", "is_overworld", "surface"), "deepslate": ("overworld", "is_overworld", "surface"),
    "netherrack": ("the_nether", "is_nether", "above"), "endstone": ("the_end", "is_end", "above"),
}
# name: (layer, weight, (y min, y max), (size min, max), density, surface rock, [(ore, weight, min, max)], en, ru)
VEINS = {
    "ntm_titanium": ("stone", 80, (5, 60), (32, 40), .25, "ntmgt:titanium",
        [("hbm:ore_titanium", 4, 2, 4), ("gtceu:ilmenite", 1, 1, 1), ("hbm:cluster_titanium", 1, 1, 1)],
        "Titanium (NTM)", "Титановая жила (NTM)"),
    "ntm_aluminium": ("stone", 60, (10, 80), (32, 40), .25, "aluminium",
        [("gtceu:aluminium", 4, 2, 4), ("gtceu:bauxite", 2, 1, 1), ("hbm:cluster_aluminium", 1, 1, 1)],
        "Aluminium (NTM)", "Алюминиевая жила (NTM)"),
    "ntm_lignite": ("stone", 60, (20, 90), (38, 44), .25, "ntmgt:lignite",
        [("hbm:ore_lignite", 4, 2, 4), ("gtceu:coal", 1, 1, 1)],
        "Lignite (NTM)", "Лигнитовая жила (NTM)"),
    # Was sulfur and niter together; the name stays for GT's saved vein maps, which do not load without it.
    "ntm_sulfur_niter": ("stone", 70, (5, 60), (32, 40), .2, "sulfur",
        [("hbm:ore_sulfur", 4, 2, 4), ("gtceu:sulfur", 1, 1, 1), ("gtceu:pyrite", 1, 1, 1)],
        "Sulfur (NTM)", "Серная жила (NTM)"),
    "ntm_niter": ("stone", 60, (5, 60), (32, 40), .2, "saltpeter",
        [("hbm:ore_niter", 4, 2, 4), ("gtceu:saltpeter", 1, 1, 1)],
        "Niter (NTM)", "Селитряная жила (NTM)"),
    "ntm_fluorite": ("stone", 50, (5, 60), (32, 40), .2, "ntmgt:fluorite",
        [("hbm:ore_fluorite", 3, 2, 4), ("gtceu:beryllium", 2, 1, 2)],
        "Fluorite and Beryllium (NTM)", "Жила флюорита и бериллия (NTM)"),
    "ntm_uranium": ("deepslate", 40, (-55, -10), (32, 40), .25, "ntmgt:uranium",
        [("hbm:ore_uranium", 3, 2, 4), ("gtceu:thorium", 2, 1, 2)],
        "Uranium and Thorium (NTM)", "Урано-ториевая жила (NTM)"),
    "ntm_tungsten": ("deepslate", 40, (-55, -5), (32, 40), .25, "ntmgt:tungsten",
        [("hbm:ore_tungsten", 4, 2, 4), ("gtceu:scheelite", 1, 1, 1)],
        "Tungsten (NTM)", "Вольфрамовая жила (NTM)"),
    "ntm_rare_earth": ("deepslate", 30, (-55, -10), (32, 40), .2, "ntmgt:rare_earth",
        [("hbm:ore_rare", 4, 2, 4), ("gtceu:tantalite", 1, 1, 1), ("hbm:ore_coltan", 1, 1, 1)],
        "Rare Earth and Coltan (NTM)", "Жила редких земель и колтана (NTM)"),
    "ntm_nether_uranium": ("netherrack", 40, (10, 60), (32, 40), .25, "ntmgt:uranium",
        [("hbm:ore_nether_uranium", 3, 2, 4), ("gtceu:thorium", 1, 1, 1)],
        "Nether Uranium (NTM)", "Урановая жила Незера (NTM)"),
    "ntm_nether_tungsten": ("netherrack", 50, (30, 110), (32, 40), .25, "ntmgt:tungsten",
        [("hbm:ore_nether_tungsten", 3, 2, 4), ("gtceu:cobalt", 1, 1, 1), ("hbm:ore_nether_cobalt", 1, 1, 1)],
        "Nether Tungsten and Cobalt (NTM)", "Вольфрамо-кобальтовая жила Незера (NTM)"),
    "ntm_nether_fire": ("netherrack", 70, (20, 110), (38, 44), .25, "ntmgt:phosphorus",
        [("hbm:ore_nether_fire", 3, 2, 3), ("hbm:ore_nether_coal", 3, 2, 3), ("hbm:ore_nether_sulfur", 2, 1, 2),
         ("gtceu:sulfur", 1, 1, 1)],
        "Phosphorus and Infernal Coal (NTM)", "Жила фосфора и адского угля (NTM)"),
    "ntm_tikite": ("endstone", 40, (15, 60), (32, 40), .25, "ntmgt:trixite",
        [("hbm:ore_tikite", 4, 2, 4), ("gtceu:cobalt", 1, 1, 1)],
        "Trixite (NTM)", "Трикситовая жила (NTM)"),
}
# NTM's scattered ores now in veins (ours or GT's own): galena gives lead, nickel cobalt, garnet tin asbestos, redstone
# cinnabar. Not here: coltan and australium (their own places), limestone, depth deposits, gneiss, strata,
# caves, bedrock ores, oil, alexandrite, nether plutonium (NTM's own switch).
SCATTERED = {
    "overworld": ["ore_" + x for x in ("uranium titanium tungsten thorium beryllium lead aluminium cobalt sulfur niter "
                  "fluorite asbestos cinnabar rare lignite").split()]
                 + ["cluster_" + x for x in "aluminium copper iron titanium".split()],
    "nether": ["ore_nether_" + x for x in "coal cobalt fire sulfur tungsten uranium".split()],
    "end": ["ore_end_tikite"],
}


def target(ore, layer):
    mod, name = ore.split(":")
    if mod == "gtceu":
        return ore
    def state(block, rule):
        return {"state": {"Name": "hbm:" + block}, "target": rule}
    tag = lambda t: {"predicate_type": "minecraft:tag_match", "tag": t}
    if layer == "netherrack":
        return [state(name, {"predicate_type": "minecraft:block_match", "block": "minecraft:netherrack"})]
    if layer == "endstone":
        return [state(name, tag("c:end_stone_ore_replaceables"))]
    deep = name + "_deepslate" if name in DEEPSLATE else name
    return [state(name, tag("minecraft:stone_ore_replaceables")),
            state(deep, tag("minecraft:deepslate_ore_replaceables"))]


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")


def uniform(lo, hi):
    return {"type": "minecraft:uniform", "min_inclusive": lo, "max_inclusive": hi}


out = ROOT + "data/ntmgt/gtceu/ore_vein/"
shutil.rmtree(out, ignore_errors=True)
for name, (layer, weight, ys, size, density, rock, ores, _, _) in VEINS.items():
    dim, biomes, placement = WORLDS[layer]
    write(f"{out}{name}.json", {
        "biomes": "#minecraft:" + biomes, "cluster_size": uniform(*size), "density": density, "weight": weight,
        "dimension_filter": ["minecraft:" + dim], "discard_chance_on_air_exposure": 0.0, "layer": "gtceu:" + layer,
        "height_range": {"height": uniform({"absolute": ys[0]}, {"absolute": ys[1]})},
        "generator": {"type": "gtceu:layer", "layer_patterns": [[
            {"targets": [target(o, layer)], "weight": w, "min_size": lo, "max_size": hi} for o, w, lo, hi in ores]]},
        "indicators": [{"type": "gtceu:surface", "block": {"Name": rock + "_indicator", "Properties": {"facing": "down"}}
                        if rock.startswith("ntmgt:") else "gtceu:" + rock, "density": 0.2, "placement": placement,
                        "radius": 5}],
    })
for world, features in SCATTERED.items():
    write(f"{ROOT}data/ntmgt/neoforge/biome_modifier/no_scattered_{world}_ores.json", {
        "neoforge:conditions": [{"type": "ntmgt:ore_veins"}],
        "type": "neoforge:remove_features", "biomes": f"#minecraft:is_{world}",
        "features": ["hbm:" + f for f in features], "steps": "underground_ores"})
# Our surface rocks (world/OreIndicatorBlock): drop (item, min, max), names. Model and texture are GT's.
ROCKS = {
    "titanium": ("gtceu:tiny_titanium_dust", 3, 5, "Titanium Surface Rock", "Титановый камушек"),
    "tungsten": ("gtceu:tiny_tungsten_dust", 3, 5, "Tungsten Surface Rock", "Вольфрамовый камушек"),
    "uranium": ("hbm:nugget_uranium", 2, 4, "Uranium Surface Rock", "Урановый камушек"),
    "fluorite": ("hbm:fluorite", 1, 1, "Fluorite Surface Rock", "Флюоритовый камушек"),
    "rare_earth": ("gtceu:tiny_rare_earth_dust", 3, 5, "Rare Earth Surface Rock", "Редкоземельный камушек"),
    "lignite": ("hbm:lignite", 1, 1, "Lignite Surface Rock", "Лигнитовый камушек"),
    "phosphorus": ("hbm:powder_fire", 1, 1, "Phosphorus Surface Rock", "Фосфорный камушек"),
    "trixite": ("hbm:powder_niobium_tiny", 2, 4, "Trixite Surface Rock", "Трикситовый камушек"),
}
ROT = {"down": {}, "up": {"x": 180}, "north": {"y": 90}, "south": {"y": 270}, "west": {"x": 270}, "east": {"x": 90}}
for rock, (item, lo, hi, _, _) in ROCKS.items():
    r, assets = rock + "_indicator", ROOT + "assets/ntmgt/"
    write(f"{assets}blockstates/{r}.json", {"variants": {
        f"facing={f}": {"model": "ntmgt:block/ore_indicator", **rot} for f, rot in ROT.items()}})
    write(f"{assets}models/item/{r}.json", {"parent": "ntmgt:block/ore_indicator"})
    write(f"{ROOT}data/ntmgt/loot_table/blocks/{r}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": item, "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}},
            {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
             "formula": "minecraft:uniform_bonus_count", "parameters": {"bonusMultiplier": 1}},
            {"function": "minecraft:explosion_decay"}]}]}]})
write(ROOT + "assets/ntmgt/models/block/ore_indicator.json",
      {"parent": "gtceu:block/surface_rock", "render_type": "minecraft:cutout_mipped"})

# NTM's schist (stone_gneiss, a lens up to 9 thick round y 30): blots, the ores by about NTM's own shares, the rare ones up.
SCHIST = {"copper": 28, "iron": 22, "uranium": 22, "gas": 18, "gold": 12, "lithium": 10, "rare": 10, "asbestos": 8}
SCHIST_SIZE = {"rare": 0.5}  # radius against the others
data = ROOT + "data/ntmgt/"
write(data + "worldgen/configured_feature/schist_blots.json", {"type": "ntmgt:ore_blots", "config": {
    "host": "hbm:stone_gneiss", "min_y": 20, "max_y": 44, "cell": 24, "min_radius": 8.0, "max_radius": 12.0,
    "density": 0.8, "edge_density": 0.25,
    "ores": [{"state": {"Name": "hbm:ore_gneiss_" + o}, "weight": w}
             | ({"size": SCHIST_SIZE[o]} if o in SCHIST_SIZE else {}) for o, w in SCHIST.items()]}})
write(data + "worldgen/placed_feature/schist_blots.json", {"feature": "ntmgt:schist_blots", "placement": [
    {"type": "hbm:world_config", "switches": ["overworld_ores"]}, {"type": "minecraft:biome"}]})
schist = {"neoforge:conditions": [{"type": "ntmgt:schist_blots"}], "biomes": "#minecraft:is_overworld"}
write(data + "neoforge/biome_modifier/schist_blots.json", schist | {
    "type": "neoforge:add_features", "features": "ntmgt:schist_blots", "step": "underground_ores"})
write(data + "neoforge/biome_modifier/no_mixed_schist_ores.json", schist | {
    "type": "neoforge:remove_features", "features": ["hbm:ore_gneiss_" + o for o in SCHIST], "steps": "underground_ores"})
for i, lang in ((-2, "en_us"), (-1, "ru_ru")):
    path = f"{ROOT}assets/ntmgt/lang/{lang}.json"
    d = {k: v for k, v in json.load(open(path)).items() if "ore_vein." not in k}
    d.update({f"block.ntmgt.{r}_indicator": v[i] for r, v in ROCKS.items()})
    d.update({"gtceu.jei.ore_vein." + n: v[i] for n, v in VEINS.items()})
    write(path, d)

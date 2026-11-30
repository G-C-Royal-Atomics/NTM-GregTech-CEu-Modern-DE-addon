package com.gcroyalatomics.ntmgt.dev;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.compat.OreVeins;
import com.gregtechceu.gtceu.api.data.worldgen.GTOreDefinition;
import com.gregtechceu.gtceu.api.data.worldgen.ores.OreBlockPlacer;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.integration.map.cache.server.ServerCache;
import com.gregtechceu.gtceu.integration.recipeviewer.widgets.OreVeinRecipeWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.BulkSectionAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;

/** MoldStand's part for compat/OreVeins: the pack's veins and biome modifiers, and freshly generated chunks. */
final class OreVeinStand {
    interface Steps { void step(String name, Runnable action, int waitAfter); }

    interface Check { void check(boolean ok, String what); }

    private static final Set<String> OFF_OVERWORLD = Set.of("ore_uranium", "ore_titanium", "ore_tungsten", "ore_thorium",
            "ore_beryllium", "ore_lead", "ore_aluminium", "ore_cobalt", "ore_sulfur", "ore_niter", "ore_fluorite",
            "ore_asbestos", "ore_cinnabar", "ore_rare", "cluster_aluminium", "cluster_copper", "cluster_iron",
            "cluster_titanium");
    private static final Set<String> OFF_NETHER = Set.of("ore_nether_coal", "ore_nether_cobalt", "ore_nether_fire",
            "ore_nether_sulfur", "ore_nether_tungsten", "ore_nether_uranium");
    private static final Set<String> KEPT_OVERWORLD = Set.of("ore_lignite", "ore_limestone", "ore_gneiss_uranium",
            "stratum_gneiss", "deposit_borax", "deposit_zirconium", "deposit_coltan", "ore_australium",
            "bedrock_ore_overworld", "ore_alexandrite");
    private static final int R = 8; // scanned area, chunks

    private OreVeinStand() {}

    static void add(Steps steps, Check check, Supplier<MinecraftServer> server) {
        steps.step("veins: client", () -> client(check), 5);
        steps.step("veins: features", () -> server.get().submit(() -> features(check, server.get())).join(), 5);
        steps.step("veins: switch", () -> server.get().submit(() -> off(check, server.get())).join(), 5);
        // Far from the stand, so nothing is loaded there; the End's outer islands.
        steps.step("veins: overworld chunks", () -> server.get().submit(() -> scan(check, server.get(), Level.OVERWORLD)).join(), 40);
        steps.step("veins: nether chunks", () -> server.get().submit(() -> scan(check, server.get(), Level.NETHER)).join(), 40);
        steps.step("veins: end chunks", () -> server.get().submit(() -> scan(check, server.get(), Level.END)).join(), 40);
        steps.step("veins: place", () -> server.get().submit(() -> place(check, server.get())).join(), 40);
    }

    private static List<Holder.Reference<GTOreDefinition>> ours(net.minecraft.core.HolderLookup.RegistryLookup<GTOreDefinition> veins) {
        return veins.listElements().filter(h -> h.key().location().getNamespace().equals("ntmgt")).toList();
    }

    /** The client got the veins from the server; what JEI's vein page and the map layers ask of them. */
    private static void client(Check check) {
        var veins = ours(Minecraft.getInstance().level.registryAccess().lookupOrThrow(GTRegistries.Keys.ORE_VEIN));
        check.check(veins.size() == 11, "client has the NTM ore veins: " + veins.size());
        for (var h : veins) {
            GTOreDefinition vein = h.value();
            String key = OreVeinRecipeWidget.getOreName(vein);
            var blocks = OreVeinRecipeWidget.getContainedOresAndBlocks(vein);
            var raw = OreVeinRecipeWidget.getRawMaterialList(vein);
            check.check(I18n.exists(key) && !vein.veinGenerator().getAllMaterials().isEmpty() && !blocks.isEmpty()
                    && raw.stream().noneMatch(net.minecraft.world.item.ItemStack::isEmpty),
                    "vein page: " + I18n.get(key) + " " + raw + ", materials " + vein.veinGenerator().getAllMaterials());
        }
    }

    /** worldgen.ntmOresInGtVeins off: veins stay with weight 0 (GT then never picks them), scattered ores stay. */
    private static Void off(Check check, MinecraftServer server) {
        var veins = ours(server.registryAccess().lookupOrThrow(GTRegistries.Keys.ORE_VEIN));
        int[] weights = veins.stream().mapToInt(v -> v.value().weight()).toArray();
        NtmGtConfig.ORE_VEINS.set(false);
        boolean cond = OreVeins.INSTANCE.test(null);
        OreVeins.onServer(new net.neoforged.neoforge.event.server.ServerAboutToStartEvent(server));
        boolean zero = veins.stream().allMatch(v -> v.value().weight() == 0);
        NtmGtConfig.ORE_VEINS.set(true);
        for (int i = 0; i < weights.length; i++) veins.get(i).value().weight(weights[i]);
        OreVeins.onServer(new net.neoforged.neoforge.event.server.ServerAboutToStartEvent(server));
        check.check(zero && !cond && OreVeins.INSTANCE.test(null) && veins.stream().allMatch(v -> v.value().weight() > 0),
                "worldgen.ntmOresInGtVeins switches the veins: off: condition " + cond + ", weights 0 " + zero);
        return null;
    }

    private static Void features(Check check, MinecraftServer server) {
        check(check, server, Level.OVERWORLD, OFF_OVERWORLD, KEPT_OVERWORLD);
        check(check, server, Level.NETHER, OFF_NETHER, Set.of("ore_nether_smoldering", "deposit_nether_neodymium_floor"));
        check(check, server, Level.END, Set.of("ore_end_tikite"), Set.of());
        return null;
    }

    private static void check(Check check, MinecraftServer server, ResourceKey<Level> dim, Set<String> off, Set<String> kept) {
        Set<String> present = new TreeSet<>();
        int biomes = 0;
        for (Holder<Biome> biome : server.getLevel(dim).getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
            biomes++;
            var features = biome.value().getGenerationSettings().features();
            for (int step = 0; step < features.size(); step++)
                for (Holder<PlacedFeature> f : features.get(step))
                    f.unwrapKey().filter(k -> k.location().getNamespace().equals("hbm"))
                            .ifPresent(k -> present.add(k.location().getPath()));
        }
        Set<String> left = new TreeSet<>(off);
        left.retainAll(present);
        Set<String> lost = new TreeSet<>(kept);
        lost.removeAll(present);
        check.check(left.isEmpty() && lost.isEmpty(), dim.location() + ", " + biomes + " biomes: scattered NTM ores off "
                + (left.isEmpty() ? "" : "EXCEPT " + left) + (lost.isEmpty() ? ", the rest kept" : ", LOST " + lost));
    }

    private static Map<String, Integer> count(LevelChunk chunk, Map<String, Integer> into) {
        for (LevelChunkSection section : chunk.getSections()) {
            if (section.hasOnlyAir()) continue;
            section.getStates().count((state, n) -> {
                var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                if (id.getNamespace().equals("hbm") || id.getNamespace().equals("gtceu") && id.getPath().endsWith("_ore"))
                    into.merge(id.toString(), n, Integer::sum);
            });
        }
        return into;
    }

    private static Void scan(Check check, MinecraftServer server, ResourceKey<Level> dim) {
        ServerLevel level = server.getLevel(dim);
        int cx = 150, cz = 150;
        Map<String, Integer> blocks = new TreeMap<>(), inChunks = new TreeMap<>();
        int chunks = 0;
        for (int x = cx - R; x <= cx + R; x++)
            for (int z = cz - R; z <= cz + R; z++) {
                Map<String, Integer> here = count(level.getChunk(x, z), new TreeMap<>());
                here.forEach((k, n) -> blocks.merge(k, n, Integer::sum));
                here.keySet().forEach(k -> inChunks.merge(k, 1, Integer::sum));
                chunks++;
            }
        Map<String, Integer> found = new TreeMap<>();
        int all = 0;
        for (var vein : ServerCache.instance.getNearbyVeins(dim, new BlockPos(cx * 16, 0, cz * 16), R * 16)) {
            String id = vein.definition().unwrapKey().map(k -> k.location().toString()).orElse("?");
            all++;
            if (id.startsWith("ntmgt")) found.merge(id, 1, Integer::sum);
        }
        // Ores no NTM vein has as a block: none may be left. The others: only where a vein is, not in every chunk.
        Set<String> gone = dim == Level.OVERWORLD ? Set.of("hbm:ore_lead", "hbm:ore_lead_deepslate", "hbm:ore_aluminium",
                "hbm:ore_thorium", "hbm:ore_thorium_deepslate", "hbm:ore_beryllium", "hbm:ore_beryllium_deepslate",
                "hbm:ore_asbestos", "hbm:ore_cobalt_deepslate", "hbm:ore_cinnabar_deepslate", "hbm:cluster_iron",
                "hbm:cluster_copper") : Set.of();
        Set<String> left = new TreeSet<>(gone);
        left.retainAll(blocks.keySet());
        Set<String> everywhere = new TreeSet<>();
        for (var e : inChunks.entrySet())
            if (e.getKey().startsWith("hbm:ore_") && !e.getKey().contains("lignite") && e.getValue() > chunks * 0.6)
                everywhere.add(e.getKey());
        check.check(left.isEmpty() && everywhere.isEmpty() && all > 0, dim.location() + ", " + chunks + " new chunks, " + all
                + " veins, of them NTM's " + found + "; scattered left " + left + " " + everywhere);
        StringBuilder hbm = new StringBuilder();
        inChunks.forEach((k, n) -> {
            if (k.startsWith("hbm:") && (k.contains("ore") || k.contains("cluster")))
                hbm.append(' ').append(k.substring(4)).append('=').append(blocks.get(k)).append('/').append(n);
        });
        com.gcroyalatomics.ntmgt.NtmGt.LOGGER.info("[ntmgt] stand veins {} (blocks/chunks):{}", dim.location(), hbm);
        return null;
    }

    /** Every vein's own generator and placers on real terrain: all its ores come out, in the right stone. */
    private static Void place(Check check, MinecraftServer server) {
        int n = 0;
        for (var h : ours(server.registryAccess().lookupOrThrow(GTRegistries.Keys.ORE_VEIN))) {
            GTOreDefinition vein = h.value();
            ServerLevel level = server.getLevel(vein.dimensionFilter().iterator().next());
            boolean end = level.dimension() == Level.END;
            int y = end ? 50 : level.dimension() == Level.NETHER ? 40 : h.key().location().getPath().matches(".*(uranium|tungsten|rare_earth)") ? -32 : 28;
            BlockPos origin = end ? new BlockPos(20, y, 20) : new BlockPos(3200 + 80 * n, y, 3200);
            for (int x = -2; x <= 2; x++)
                for (int z = -2; z <= 2; z++) level.getChunk((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z);
            Map<BlockPos, OreBlockPlacer> placers = vein.veinGenerator().generate(level, RandomSource.create(7 + n), vein, origin);
            Map<String, Integer> before = new TreeMap<>(), after = new TreeMap<>();
            placers.keySet().forEach(p -> before.merge(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString(), 1, Integer::sum));
            try (BulkSectionAccess access = new BulkSectionAccess(level)) {
                placers.forEach((p, placer) -> {
                    LevelChunkSection section = access.getSection(p);
                    if (section != null) placer.placeBlock(access, section);
                });
            }
            placers.keySet().forEach(p -> after.merge(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString(), 1, Integer::sum));
            Map<String, Integer> placed = new TreeMap<>();
            after.forEach((k, c) -> {
                int d = c - before.getOrDefault(k, 0);
                if (d > 0) placed.put(k, d);
            });
            Set<String> missing = new TreeSet<>();
            vein.veinGenerator().getAllEntries().forEach(e -> e.vein().ifLeft(state -> {
                String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                if (!placed.containsKey(id)) missing.add(id);
            }).ifRight(material -> {
                if (placed.keySet().stream().noneMatch(k -> k.startsWith("gtceu:") && k.endsWith(material.getName() + "_ore")))
                    missing.add(material.getName());
            }));
            // A vein may lie wholly in one kind of stone: then the other twin is not there.
            missing.removeIf(id -> id.startsWith("hbm:") && (placed.containsKey(id + "_deepslate")
                    || id.endsWith("_deepslate") && placed.containsKey(id.substring(0, id.length() - 10))));
            check.check(missing.isEmpty(), "vein placed: " + h.key().location() + " at " + origin.toShortString() + " " + placed
                    + (missing.isEmpty() ? "" : ", MISSING " + missing));
            n++;
        }
        return null;
    }
}

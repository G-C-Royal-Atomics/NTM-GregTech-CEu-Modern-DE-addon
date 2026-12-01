package com.gcroyalatomics.ntmgt.dev;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.compat.OreVeins;
import com.gcroyalatomics.ntmgt.world.OreIndicatorBlock;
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
            "ore_asbestos", "ore_cinnabar", "ore_rare", "ore_lignite", "cluster_aluminium", "cluster_copper", "cluster_iron",
            "cluster_titanium");
    private static final Set<String> OFF_NETHER = Set.of("ore_nether_coal", "ore_nether_cobalt", "ore_nether_fire",
            "ore_nether_sulfur", "ore_nether_tungsten", "ore_nether_uranium");
    private static final Set<String> KEPT_OVERWORLD = Set.of("ore_limestone",
            "stratum_gneiss", "deposit_borax", "deposit_zirconium", "deposit_coltan", "ore_australium",
            "bedrock_ore_overworld", "ore_alexandrite");
    private static final int R = 8; // scanned area, chunks

    private OreVeinStand() {}

    static void add(Steps steps, Check check, Supplier<MinecraftServer> server) {
        steps.step("ore textures", () -> {
            var resources = Minecraft.getInstance().getResourceManager();
            int own = 0;
            Set<String> not = new TreeSet<>();
            for (var e : resources.listResources("textures/block", id -> id.getNamespace().equals("hbm")).entrySet())
                if (resources.getResourceStack(e.getKey()).stream().anyMatch(r -> r.sourcePackId().contains("ntmgt"))) {
                    if (e.getValue().sourcePackId().contains("ntmgt")) own++;
                    else not.add(e.getKey().getPath());
                }
            check.check(own == 41 && not.isEmpty(), "ore textures of the addon over NTM's: " + own + ", hidden " + not);
        }, 5);
        steps.step("rocks: client", () -> rocks(check), 5);
        steps.step("veins: client", () -> client(check), 5);
        steps.step("veins: features", () -> server.get().submit(() -> features(check, server.get())).join(), 5);
        steps.step("veins: switch", () -> server.get().submit(() -> off(check, server.get())).join(), 5);
        // Far from the stand, so nothing is loaded there; the End's outer islands.
        steps.step("veins: overworld chunks", () -> server.get().submit(() -> scan(check, server.get(), Level.OVERWORLD)).join(), 40);
        steps.step("veins: nether chunks", () -> server.get().submit(() -> scan(check, server.get(), Level.NETHER)).join(), 40);
        steps.step("veins: schist", () -> server.get().submit(() -> schist(check, server.get())).join(), 40);
        steps.step("veins: end chunks", () -> server.get().submit(() -> scan(check, server.get(), Level.END)).join(), 40);
        steps.step("veins: place", () -> server.get().submit(() -> place(check, server.get())).join(), 40);
    }

    private static List<Holder.Reference<GTOreDefinition>> ours(net.minecraft.core.HolderLookup.RegistryLookup<GTOreDefinition> veins) {
        return veins.listElements().filter(h -> h.key().location().getNamespace().equals("ntmgt")).toList();
    }

    /** The client got the veins from the server; what JEI's vein page and the map layers ask of them. */
    private static void client(Check check) {
        var veins = ours(Minecraft.getInstance().level.registryAccess().lookupOrThrow(GTRegistries.Keys.ORE_VEIN));
        check.check(veins.size() == 13, "client has the NTM ore veins: " + veins.size());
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
        NtmGtConfig.SCHIST_BLOTS.set(false);
        boolean blots = OreVeins.SchistBlots.INSTANCE.test(null);
        NtmGtConfig.SCHIST_BLOTS.set(true);
        boolean cond = OreVeins.INSTANCE.test(null);
        OreVeins.onServer(new net.neoforged.neoforge.event.server.ServerAboutToStartEvent(server));
        boolean zero = veins.stream().allMatch(v -> v.value().weight() == 0);
        NtmGtConfig.ORE_VEINS.set(true);
        for (int i = 0; i < weights.length; i++) veins.get(i).value().weight(weights[i]);
        OreVeins.onServer(new net.neoforged.neoforge.event.server.ServerAboutToStartEvent(server));
        check.check(zero && !cond && !blots && OreVeins.SchistBlots.INSTANCE.test(null) && OreVeins.INSTANCE.test(null) && veins.stream().allMatch(v -> v.value().weight() > 0),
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

    /** The prospector in the hand by a real right click; the tabs of its window; what each mode lists. */
    static void prospector(Steps steps, Check check, Supplier<MinecraftServer> server,
                           java.util.function.Consumer<net.minecraft.world.item.ItemStack> hold, java.util.function.Consumer<String> shot) {
        steps.step("prospector: blocks", () -> server.get().submit(() -> {
            BlockPos at = server.get().getPlayerList().getPlayers().getFirst().blockPosition().atY(100);
            server.get().overworld().setBlockAndUpdate(at, block("hbm:stone_resource_limestone").defaultBlockState());
            server.get().overworld().setBlockAndUpdate(at.offset(2, 0, 2), block("hbm:ore_tungsten").defaultBlockState());
        }).join(), 5);
        steps.step("prospector: modes", () -> {
            for (String tier : List.of("lv", "hv", "luv")) {
                List<String> on = modes(tier);
                NtmGtConfig.PROSPECTOR_ORES.set(false);
                List<String> off = modes(tier);
                NtmGtConfig.PROSPECTOR_ORES.set(true);
                List<String> want = new java.util.ArrayList<>(off);
                want.add(1, "behavior.prospector.mode.ntmgt_strata");
                check.check(on.equals(want) && !off.contains("behavior.prospector.mode.ntmgt_strata"),
                        "prospector " + tier + " by shift-clicks: " + on + ", switched off: " + off);
            }
        }, 2);
        steps.step("prospector: hold", () -> {
            var stack = new net.minecraft.world.item.ItemStack(
                    BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("gtceu:prospector.luv")));
            var battery = com.gregtechceu.gtceu.api.capability.GTCapabilityHelper.getElectricItem(stack);
            battery.charge(battery.getMaxCharge(), Integer.MAX_VALUE, true, false);
            hold.accept(stack);
        }, 10);
        steps.step("prospector: use", () -> {
            var mc = Minecraft.getInstance();
            mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
        }, 200);
        steps.step("prospector: ores", () -> mode(check, "ores", "hbm:ore_tungsten", "hbm:stone_resource_limestone"), 2);
        steps.step("prospector: ores shot", () -> shot.accept("prospector-ores"), 5);
        steps.step("prospector: strata tab", () -> tab(check, "ntmgt_strata"), 200);
        steps.step("prospector: strata", () -> mode(check, "strata", "hbm:stone_resource_limestone", "hbm:ore_tungsten"), 2);
        steps.step("prospector: strata shot", () -> shot.accept("prospector-strata"), 5);
        steps.step("prospector: ores tab", () -> tab(check, "ntmgt_ores"), 200);
        steps.step("prospector: ores again", () -> mode(check, "ores", "hbm:ore_tungsten", "hbm:stone_resource_limestone"), 2);
        steps.step("prospector: close", () -> Minecraft.getInstance().player.closeContainer(), 10);
        steps.step("prospector: empty hand", () -> hold.accept(net.minecraft.world.item.ItemStack.EMPTY), 5);
    }

    /** The modes of a prospector in the order of its shift-click, from the first one round to it again. */
    private static List<String> modes(String tier) {
        var stack = new net.minecraft.world.item.ItemStack(
                BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("gtceu:prospector." + tier)));
        var item = (com.gregtechceu.gtceu.api.item.ComponentItem) stack.getItem();
        var scanner = item.getComponents().stream()
                .filter(com.gregtechceu.gtceu.common.item.behavior.ProspectorScannerBehavior.class::isInstance)
                .map(com.gregtechceu.gtceu.common.item.behavior.ProspectorScannerBehavior.class::cast).findFirst().orElseThrow();
        List<String> names = new java.util.ArrayList<>();
        for (String name = scanner.getMode(stack).unlocalizedName; !names.contains(name) && names.size() < 9;
             name = scanner.getMode(stack).unlocalizedName) {
            names.add(name);
            scanner.setNextMode(stack);
        }
        return names;
    }

    private static net.minecraft.world.level.block.Block block(String id) {
        return BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id));
    }

    private static brachy.modularui.screen.ModularPanel<?> panel() {
        return Minecraft.getInstance().screen instanceof brachy.modularui.api.IMuiScreen s ? s.screen().getMainPanel() : null;
    }

    private static com.gregtechceu.gtceu.common.mui.widgets.prospector.ProspectorMapHandler<?> map(brachy.modularui.api.widget.IWidget w) {
        if (w instanceof com.gregtechceu.gtceu.common.mui.widgets.prospector.ProspectorMapHandler<?> m) return m;
        for (var child : w.getChildren()) {
            var m = map(child);
            if (m != null) return m;
        }
        return null;
    }

    private static void tab(Check check, String name) {
        var button = panel() == null ? null : brachy.modularui.widget.WidgetTree.findFirstWithNameNullable(panel(), name);
        check.check(button instanceof brachy.modularui.widgets.ButtonWidget<?>, "prospector tab " + name + ": " + button);
        if (button instanceof brachy.modularui.widgets.ButtonWidget<?> b) b.onMousePressed(0);
    }

    private static void mode(Check check, String name, String in, String out) {
        var map = panel() == null ? null : map(panel());
        if (map == null) {
            check.check(false, "prospector " + name + ": no map, screen " + Minecraft.getInstance().screen);
            return;
        }
        Set<String> items;
        try {
            var f = map.getClass().getDeclaredField("items");
            f.setAccessible(true);
            items = new TreeSet<>(((Map<String, ?>) f.get(map)).keySet());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        check.check(items.contains(in) && !items.contains(out), "prospector " + name + " (" + map.getMode().unlocalizedName + "): "
                + items.size() + " kinds " + (items.size() > 14 ? "" : items) + (items.contains(in) ? "" : ", NO " + in)
                + (items.contains(out) ? ", HAS " + out : ""));
    }

    private static void rocks(Check check) {
        var mc = Minecraft.getInstance();
        for (var e : OreIndicatorBlock.BLOCKS.entrySet()) {
            var state = e.getValue().get().defaultBlockState();
            boolean model = true;
            for (var f : net.minecraft.core.Direction.values())
                model &= mc.getBlockRenderer().getBlockModel(state.setValue(OreIndicatorBlock.FACING, f))
                        != mc.getModelManager().getMissingModel();
            int colour = mc.getBlockColors().getColor(state, null, null, 1);
            String name = e.getValue().get().getName().getString();
            check.check(model && colour != -1 && !name.startsWith("block."), "surface rock " + name + ", model " + model
                    + ", colour " + Integer.toHexString(colour));
        }
    }

    /** Our surface rocks generated in the scanned chunks: on a click each finds its vein; what it drops. */
    private static void foundRocks(Check check, ServerLevel level, int cx, int cz, Map<String, Integer> veins) {
        Map<String, Integer> found = new TreeMap<>(), marked = new TreeMap<>();
        Map<String, String> drops = new TreeMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = (cx - R) * 16; x < (cx + R + 1) * 16; x++) for (int z = (cz - R) * 16; z < (cz + R + 1) * 16; z++)
            for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
                var state = level.getBlockState(p.set(x, y, z));
                if (!(state.getBlock() instanceof OreIndicatorBlock rock)) continue;
                String name = BuiltInRegistries.BLOCK.getKey(rock).getPath();
                found.merge(name, 1, Integer::sum);
                if (!rock.veins(level, p.immutable()).isEmpty()) marked.merge(name, 1, Integer::sum);
                drops.computeIfAbsent(name, k -> net.minecraft.world.level.block.Block.getDrops(state, level, p.immutable(), null).toString());
            }
        // The rock of a vein lies within 5 blocks of its middle, so the click finds it; veins by the area's edge may not count.
        boolean all = found.entrySet().stream().allMatch(e -> marked.getOrDefault(e.getKey(), 0) * 10 >= e.getValue() * 9);
        check.check(!found.isEmpty() && all && drops.values().stream().noneMatch(d -> d.equals("[]") || d.contains("air")),
                level.dimension().location() + " surface rocks " + found + ", mark a vein " + marked + ", drop " + drops + ", veins " + veins);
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
        foundRocks(check, level, cx, cz, found);
        // Ores no NTM vein has as a block: none may be left. The others: only where a vein is, not in every chunk.
        Set<String> gone = dim == Level.OVERWORLD ? Set.of("hbm:ore_lead", "hbm:ore_lead_deepslate", "hbm:ore_aluminium",
                "hbm:ore_thorium", "hbm:ore_thorium_deepslate", "hbm:ore_beryllium", "hbm:ore_beryllium_deepslate",
                "hbm:ore_asbestos", "hbm:ore_cobalt_deepslate", "hbm:ore_cinnabar_deepslate", "hbm:cluster_iron",
                "hbm:cluster_copper") : Set.of();
        Set<String> left = new TreeSet<>(gone);
        left.retainAll(blocks.keySet());
        Set<String> everywhere = new TreeSet<>();
        for (var e : inChunks.entrySet())
            if (e.getKey().startsWith("hbm:ore_") && e.getValue() > chunks * 0.6)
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

    /** Schist of new chunks: its ore share, and that ore blocks' neighbours are the same ore (blots, not a mix). */
    private static Void schist(Check check, MinecraftServer server) {
        Set<String> mixed = new TreeSet<>();
        boolean added = false;
        for (Holder<Biome> biome : server.overworld().getChunkSource().getGenerator().getBiomeSource().possibleBiomes())
            for (var set : biome.value().getGenerationSettings().features())
                for (Holder<PlacedFeature> f : set) {
                    String id = f.unwrapKey().map(k -> k.location().toString()).orElse("");
                    if (id.startsWith("hbm:ore_gneiss_")) mixed.add(id);
                    added |= id.equals("ntmgt:schist_blots");
                }
        ServerLevel level = server.overworld();
        long host = 0, same = 0, other = 0;
        Map<String, Integer> ores = new TreeMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // NTM's own noise of the schist lens (configured feature hbm:stratum_gneiss) says where it is thick.
        var noise = com.hbm.world.NtmWorldgenFields.get(level).fractal(
                net.minecraft.resources.ResourceLocation.parse("hbm:noise/stratum_gneiss"), 4);
        double[] one = new double[1];
        int cx = 0, cz = 0, best = -1;
        for (int x = 200; x < 400; x += 4) for (int z = 200; z < 400; z += 4) {
            int sum = 0;
            for (int dx = -6; dx <= 6; dx += 3) for (int dz = -6; dz <= 6; dz += 3) {
                noise.getGrid((x + dx) * 16, (z + dz) * 16, 1, 1, 0.01, 0.01, one);
                int range = one[0] <= 5 ? -1 : (int) ((one[0] - 5) * 3); // NoiseBand.halfHeight
                sum += Math.max(0, 1 + (range > 4 ? 8 - range : range));
            }
            if (sum > best) {
                best = sum;
                cx = x;
                cz = z;
            }
        }
        for (int x = cx - R; x <= cx + R; x++) for (int z = cz - R; z <= cz + R; z++) level.getChunk(x, z);
        int x0 = (cx - R) * 16, z0 = (cz - R) * 16, n = (2 * R + 1) * 16;
        for (int x = x0; x < x0 + n; x++) for (int z = z0; z < z0 + n; z++) for (int y = 20; y <= 44; y++) {
            var block = level.getBlockState(p.set(x, y, z)).getBlock();
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            if (id.equals("hbm:stone_gneiss")) host++;
            if (!id.startsWith("hbm:ore_gneiss_")) continue;
            ores.merge(id.substring(15), 1, Integer::sum);
            if (x + 1 == x0 + n) continue;
            var next = level.getBlockState(p.set(x + 1, y, z)).getBlock();
            if (next == block) same++;
            else if (BuiltInRegistries.BLOCK.getKey(next).toString().startsWith("hbm:ore_gneiss_")) other++;
        }
        StringBuilder map = new StringBuilder(); // one floor from above: a letter per ore block
        for (int z = z0; z < z0 + n; z += 2) {
            map.append('\n');
            for (int x = x0; x < x0 + n; x += 2) {
                String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(p.set(x, 30, z)).getBlock()).getPath();
                map.append(id.startsWith("ore_gneiss_") ? id.equals("ore_gneiss_gas") ? 'S' : id.charAt(11)
                        : id.equals("stone_gneiss") ? '.' : ' ');
            }
        }
        com.gcroyalatomics.ntmgt.NtmGt.LOGGER.info("[ntmgt] stand schist map at {} {}:{}", x0, z0, map);
        long ore = ores.values().stream().mapToInt(Integer::intValue).sum();
        double share = (double) ore / Math.max(1, ore + host), pure = (double) same / Math.max(1, same + other);
        check.check(mixed.isEmpty() && added && ore > 0 && share > 0.2 && pure > 0.95, String.format(java.util.Locale.ROOT,
                "schist: %d blocks, ore %.0f%%, next ore the same %.1f%%, %s%s", ore + host, share * 100, pure * 100, ores,
                mixed.isEmpty() ? "" : ", NTM's own left " + mixed));
        return null;
    }

    /** GT's prospector on the vein just placed: every NTM ore of it is found, in its own colour, not the stone's grey. */
    private static void prospect(Check check, ServerLevel level, GTOreDefinition vein, String name, Set<BlockPos> where) {
        var mode = com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode.ORE;
        Map<String, String> colours = new TreeMap<>();
        Set<com.gregtechceu.gtceu.api.data.chemical.material.Material> materials = new java.util.HashSet<>();
        boolean grey = false;
        for (var pos : where.stream().map(net.minecraft.world.level.ChunkPos::new).distinct().toList()) {
            var storage = new com.gregtechceu.gtceu.api.item.component.prospector.ProspectingUpdatePacket<>(pos.x, pos.z, mode).data;
            mode.scan(storage, level.getChunk(pos.x, pos.z));
            for (var row : storage) for (var cell : row) for (var item : cell) {
                if (item.left().isPresent()) materials.add(item.left().get());
                // A vanilla or GT block without a material is not ours to colour.
                if (item.right().isEmpty() || colours.containsKey(mode.getUniqueId(item))
                        || !mode.getUniqueId(item).startsWith("hbm:")) continue;
                int c = mode.getItemColor(item), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                colours.put(mode.getUniqueId(item), Integer.toHexString(c));
                grey |= Math.max(r, Math.max(g, b)) < 140 || c == (0xFF000000 | item.right().get().getBlock().defaultMapColor().col);
            }
        }
        Set<String> missing = new TreeSet<>();
        vein.veinGenerator().getAllEntries().forEach(e -> e.vein().ifLeft(state -> {
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().replace("_deepslate", "");
            // Sulfur, niter, cobalt: GT knows NTM's block by c:ores and lists it as its own material, coloured.
            var known = com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper.getMaterialEntry(state.getBlock());
            if (!colours.containsKey(id) && (known == null || !materials.contains(known.material()))) missing.add(id);
        }));
        boolean twins = colours.keySet().stream().anyMatch(id -> id.endsWith("_deepslate"));
        boolean strata = colours.keySet().stream().anyMatch(id -> id.startsWith("hbm:stone_resource"));
        check.check(missing.isEmpty() && !grey && !twins && !strata, "prospector on " + name + ": " + colours
                + (missing.isEmpty() ? "" : ", NOT SEEN " + missing) + (grey ? ", GREY" : "") + (twins ? ", TWINS" : ""));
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
            Map<BlockPos, OreBlockPlacer> placers;
            int tries = 0;
            do { // in the Nether: a place of netherrack, not a lava sea or a soul sand valley
                if (tries > 0) origin = origin.offset(0, 0, 80);
                for (int x = -2; x <= 2; x++)
                    for (int z = -2; z <= 2; z++) level.getChunk((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z);
                placers = vein.veinGenerator().generate(level, RandomSource.create(7 + n), vein, origin);
            } while (level.dimension() == Level.NETHER && ++tries < 12 && placers.keySet().stream()
                    .filter(p -> level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.NETHERRACK)).count() < placers.size() / 2);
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
            prospect(check, level, vein, h.key().location().getPath(), placers.keySet());
            n++;
        }
        return null;
    }
}

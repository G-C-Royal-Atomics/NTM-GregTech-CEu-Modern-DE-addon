package com.gcroyalatomics.ntmgt.compat;

import com.gcroyalatomics.ntmgt.NtmGt;
import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.world.OreIndicatorBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NTM's ores on GT's prospector (mixin/ProspectorOreModeMixin). GT colours an ore by its material; NTM's blocks have none
 * and were drawn in their map colour, the grey of the stone. The colour here is by the ore's name: that of the GT
 * material of the same metal, made brighter if dark, or one of our own. Ores NTM keeps out of c:ores, which is what GT
 * scans for, are in the block tag ntmgt:prospector_ores. A deepslate ore counts as its stone twin.
 * NTM's strata (tag ntmgt:prospector_strata) have a mode of their own.
 */
public final class ProspectorOres {
    private static final TagKey<Block> MORE =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(NtmGt.MOD_ID, "prospector_ores"));
    private static final TagKey<Block> STRATA =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(NtmGt.MOD_ID, "prospector_strata"));
    private static final String STRATA_NAME = "behavior.prospector.mode.ntmgt_strata";
    /** A word of the block's name -> GT material whose colour to take. */
    private static final Map<String, String> MATERIALS = Map.ofEntries(Map.entry("aluminium", "aluminium"),
            Map.entry("beryllium", "beryllium"), Map.entry("lead", "lead"), Map.entry("cobalt", "cobalt"),
            Map.entry("sulfur", "sulfur"), Map.entry("niter", "saltpeter"), Map.entry("asbestos", "asbestos"),
            Map.entry("cinnabar", "cinnabar"), Map.entry("iron", "iron"), Map.entry("copper", "copper"),
            Map.entry("gold", "gold"), Map.entry("lithium", "lithium"), Map.entry("neodymium", "neodymium"),
            Map.entry("diamond", "diamond"), Map.entry("emerald", "emerald"), Map.entry("bauxite", "bauxite"),
            Map.entry("hematite", "hematite"), Map.entry("malachite", "malachite"), Map.entry("titanium", "titanium"),
            Map.entry("thorium", "thorium"));
    private static final Map<String, Integer> COLOURS = Map.ofEntries(Map.entry("uranium", 0x3CE63C),
            Map.entry("tungsten", 0x5C86E6), Map.entry("plutonium", 0xF05050), Map.entry("fluorite", 0x7AF0D2),
            Map.entry("rare", 0xFF8CC8), Map.entry("rareearth", 0xFF8CC8), Map.entry("coltan", 0xD08A46),
            Map.entry("lignite", 0x9A6432), Map.entry("limestone", 0xD8D2B0), Map.entry("australium", 0xFFE600),
            Map.entry("schrabidium", 0x32FFFF), Map.entry("tikite", 0x8C64FF), Map.entry("fire", 0xFF5A1E),
            Map.entry("coal", 0xC83C64), Map.entry("gas", 0x78C8FF), Map.entry("alexandrite", 0x1EC8A0),
            Map.entry("smoldering", 0xFFA03C), Map.entry("gem", 0xFF3060), Map.entry("molysite", 0xE6D23C),
            Map.entry("zirconium", 0xE8D8B4), Map.entry("borax", 0xDCE6FF));
    private static final Map<Block, Optional<Integer>> CACHE = new ConcurrentHashMap<>();

    private ProspectorOres() {}

    /** The mode of NTM's strata, beside GT's ore mode: bodies of stone that would cover the ores on one map. */
    public static ProspectorMode<?> strata() {
        return Strata.MODE;
    }

    /** Whether the mode of this name lists the block; ore: GT's own answer. */
    public static boolean scanned(String mode, boolean ore, BlockState state) {
        if (mode.equals(STRATA_NAME)) return state.is(STRATA);
        if (!NtmGtConfig.on(NtmGtConfig.PROSPECTOR_ORES)) return ore;
        return (ore || state.is(MORE)) && !state.is(STRATA);
    }

    /** GT's ore mode is an anonymous class; the strata mode is one more of it, told apart by its name. */
    private static final class Strata {
        private static final ProspectorMode<?> MODE;

        static {
            try {
                var constructor = ProspectorMode.ORE.getClass().getDeclaredConstructor(String.class, int.class);
                constructor.setAccessible(true);
                MODE = (ProspectorMode<?>) constructor.newInstance(STRATA_NAME, ProspectorMode.ORE.cellSize);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("[ntmgt] GT's prospector ore mode has changed", e);
            }
        }
    }

    /** The state the prospector lists this one as: NTM's stone ore for its deepslate twin. */
    public static BlockState listed(BlockState state) {
        if (!NtmGtConfig.on(NtmGtConfig.PROSPECTOR_ORES)) return state;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("hbm") || !id.getPath().startsWith("ore_") || !id.getPath().endsWith("_deepslate"))
            return state;
        ResourceLocation stone = id.withPath(p -> p.substring(0, p.length() - "_deepslate".length()));
        return BuiltInRegistries.BLOCK.containsKey(stone) ? BuiltInRegistries.BLOCK.get(stone).defaultBlockState() : state;
    }

    /** ARGB, empty for a block that is not NTM's ore or has no colour here. */
    public static Optional<Integer> colour(BlockState state) {
        if (!NtmGtConfig.on(NtmGtConfig.PROSPECTOR_ORES)) return Optional.empty();
        return CACHE.computeIfAbsent(state.getBlock(), ProspectorOres::find);
    }

    private static Optional<Integer> find(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (!id.getNamespace().equals("hbm")) return Optional.empty();
        for (String word : id.getPath().split("_")) {
            Optional<Integer> colour = word(word);
            if (colour.isPresent()) return colour;
        }
        return Optional.empty();
    }

    private static Optional<Integer> word(String word) {
        Integer own = COLOURS.get(word);
        if (own != null) return Optional.of(0xFF000000 | own);
        String name = MATERIALS.get(word);
        Material material = name == null ? null : MaterialNames.gt(name);
        return material == null ? Optional.empty() : Optional.of(bright(material.getMaterialRGB()));
    }

    /** Surface rocks (world/OreIndicatorBlock) have the colours of the prospector. */
    public static int rock(OreIndicatorBlock block) {
        return word(block.ore()).orElse(-1);
    }

    public static void blockColours(RegisterColorHandlersEvent.Block event) {
        OreIndicatorBlock.BLOCKS.values().forEach(b ->
                event.register((state, level, pos, tint) -> rock(b.get()), b.get()));
    }

    public static void itemColours(RegisterColorHandlersEvent.Item event) {
        OreIndicatorBlock.BLOCKS.values().forEach(b -> event.register((stack, tint) -> rock(b.get()), b.get()));
    }

    private static int bright(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255, max = Math.max(1, Math.max(r, Math.max(g, b)));
        if (max < 160) {
            r = r * 160 / max;
            g = g * 160 / max;
            b = b * 160 / max;
        }
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}

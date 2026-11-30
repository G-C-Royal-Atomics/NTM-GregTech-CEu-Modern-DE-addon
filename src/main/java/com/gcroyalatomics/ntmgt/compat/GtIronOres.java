package com.gcroyalatomics.ntmgt.compat;

import com.gcroyalatomics.ntmgt.NtmGt;
import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Condition ntmgt:gt_iron_ores of data/ntmgt/recipe/blast_furnace: steel from GT's iron ores (the ones GT smelts into
 * iron, tags ntmgt:iron_ores and ntmgt:raw_iron_ores) in NTM's blast furnace, with NTM's own amounts for iron ore.
 */
public record GtIronOres() implements ICondition {
    public static final GtIronOres INSTANCE = new GtIronOres();
    private static final MapCodec<GtIronOres> CODEC = MapCodec.unit(INSTANCE).stable();

    public static void register(IEventBus modBus) {
        DeferredRegister<MapCodec<? extends ICondition>> codecs =
                DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, NtmGt.MOD_ID);
        codecs.register("gt_iron_ores", () -> CODEC);
        codecs.register(modBus);
    }

    @Override
    public boolean test(IContext context) {
        return NtmGtConfig.on(NtmGtConfig.GT_IRON_STEEL);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}

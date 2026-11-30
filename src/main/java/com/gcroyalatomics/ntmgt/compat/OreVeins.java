package com.gcroyalatomics.ntmgt.compat;

import com.gcroyalatomics.ntmgt.NtmGt;
import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * NTM's ores in GT ore veins (tools/gen_ore_veins.py). The veins are always there: GT's vein registry is synchronized
 * and a client reads them from its own jar, where a condition would go by the client's config; and GT's saved vein maps
 * name them and would not load without. Switched off they have weight 0, which GT does not pick. The condition
 * ntmgt:ore_veins is for the biome modifiers that take NTM's scattered ores out (not synchronized).
 */
public record OreVeins() implements ICondition {
    public static final OreVeins INSTANCE = new OreVeins();
    private static final MapCodec<OreVeins> CODEC = MapCodec.unit(INSTANCE).stable();

    /** Condition ntmgt:schist_blots, of the biome modifiers of world/OreBlotsFeature. */
    public record SchistBlots() implements ICondition {
        public static final SchistBlots INSTANCE = new SchistBlots();
        private static final MapCodec<SchistBlots> CODEC = MapCodec.unit(INSTANCE).stable();

        @Override
        public boolean test(IContext context) {
            return NtmGtConfig.on(NtmGtConfig.SCHIST_BLOTS);
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    public static void register(IEventBus modBus) {
        DeferredRegister<MapCodec<? extends ICondition>> codecs =
                DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, NtmGt.MOD_ID);
        codecs.register("ore_veins", () -> CODEC);
        codecs.register("schist_blots", () -> SchistBlots.CODEC);
        codecs.register(modBus);
    }

    public static void onServer(ServerAboutToStartEvent event) {
        if (NtmGtConfig.on(NtmGtConfig.ORE_VEINS)) return;
        event.getServer().registryAccess().lookupOrThrow(GTRegistries.Keys.ORE_VEIN).listElements()
                .filter(vein -> vein.key().location().getNamespace().equals(NtmGt.MOD_ID))
                .forEach(vein -> vein.value().weight(0));
    }

    @Override
    public boolean test(IContext context) {
        return NtmGtConfig.on(NtmGtConfig.ORE_VEINS);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}

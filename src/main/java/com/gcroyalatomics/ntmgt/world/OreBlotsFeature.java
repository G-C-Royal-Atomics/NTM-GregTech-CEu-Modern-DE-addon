package com.gcroyalatomics.ntmgt.world;

import com.gcroyalatomics.ntmgt.NtmGt;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/**
 * Ore in a flat stratum (NTM's schist) as ink blots seen from above, one ore to a blot: the world is a grid of cells, each
 * holds one blot at a random place with a wavy edge, rich in the middle and poor at the edge. A column belongs to the
 * nearest blot. It all comes from the world seed and the cell, so chunks agree on a blot in any order of generation.
 */
public final class OreBlotsFeature extends Feature<OreBlotsFeature.Config> {
    /** size: this ore's blots against the others, a part of the radius. */
    public record Ore(BlockState state, int weight, double size) {
        static final Codec<Ore> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("state").forGetter(Ore::state),
                Codec.intRange(1, 10000).fieldOf("weight").forGetter(Ore::weight),
                Codec.doubleRange(0.1, 1).optionalFieldOf("size", 1.0).forGetter(Ore::size)).apply(i, Ore::new));
    }

    /** Radii are of the mean circle, the edge is up to half as far again; kept under a cell, so 3x3 cells are enough. */
    public record Config(Block host, int minY, int maxY, int cell, double minRadius, double maxRadius, float density,
                         float edgeDensity, List<Ore> ores) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.<Config>create(i -> i.group(
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("host").forGetter(Config::host),
                Codec.INT.fieldOf("min_y").forGetter(Config::minY),
                Codec.INT.fieldOf("max_y").forGetter(Config::maxY),
                Codec.intRange(8, 256).fieldOf("cell").forGetter(Config::cell),
                Codec.doubleRange(1, 128).fieldOf("min_radius").forGetter(Config::minRadius),
                Codec.doubleRange(1, 128).fieldOf("max_radius").forGetter(Config::maxRadius),
                Codec.floatRange(0, 1).fieldOf("density").forGetter(Config::density),
                Codec.floatRange(0, 1).fieldOf("edge_density").forGetter(Config::edgeDensity),
                Ore.CODEC.listOf(1, 64).fieldOf("ores").forGetter(Config::ores)).apply(i, Config::new))
                .validate(c -> c.maxRadius >= c.minRadius && c.maxRadius * REACH <= c.cell
                        ? com.mojang.serialization.DataResult.success(c)
                        : com.mojang.serialization.DataResult.error(() -> "max_radius must be at least min_radius and at most cell / " + REACH));
    }

    private static final double WAVE2 = 0.25, WAVE3 = 0.18, WAVE5 = 0.1, REACH = 1 + WAVE2 + WAVE3 + WAVE5;

    private record Blot(double x, double z, double radius, double p2, double p3, double p5, BlockState ore) {
        /** Distance from the middle in parts of the blot's radius in this direction: under 1 is inside. */
        double at(double px, double pz) {
            double a = Math.atan2(pz - z, px - x);
            double r = radius * (1 + WAVE2 * Math.sin(2 * a + p2) + WAVE3 * Math.sin(3 * a + p3) + WAVE5 * Math.sin(5 * a + p5));
            return Math.hypot(px - x, pz - z) / r;
        }
    }

    public OreBlotsFeature() {
        super(Config.CODEC);
    }

    public static void register(IEventBus modBus) {
        DeferredRegister<Feature<?>> features = DeferredRegister.create(Registries.FEATURE, NtmGt.MOD_ID);
        features.register("ore_blots", OreBlotsFeature::new);
        features.register(modBus);
    }

    private static Blot blot(Config cfg, long seed, int cx, int cz) {
        RandomSource r = RandomSource.create(seed ^ cx * 341873128712L ^ cz * 132897987541L ^ 0x5C4157L);
        r.nextLong(); // neighbouring seeds give near first numbers
        double x = (cx + r.nextDouble()) * cfg.cell, z = (cz + r.nextDouble()) * cfg.cell;
        double radius = cfg.minRadius + r.nextDouble() * (cfg.maxRadius - cfg.minRadius), turn = Math.PI * 2;
        double p2 = r.nextDouble() * turn, p3 = r.nextDouble() * turn, p5 = r.nextDouble() * turn;
        int pick = r.nextInt(cfg.ores.stream().mapToInt(Ore::weight).sum());
        for (Ore ore : cfg.ores) {
            pick -= ore.weight;
            if (pick < 0) return new Blot(x, z, radius * ore.size, p2, p3, p5, ore.state);
        }
        throw new IllegalStateException();
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        int cx0 = Math.floorDiv(x0, cfg.cell) - 1, cx1 = Math.floorDiv(x0 + 15, cfg.cell) + 1;
        int cz0 = Math.floorDiv(z0, cfg.cell) - 1, cz1 = Math.floorDiv(z0 + 15, cfg.cell) + 1;
        Blot[] blots = null; // only when there is something to fill
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            Blot nearest = null;
            double best = 1;
            boolean looked = false;
            for (int y = cfg.minY; y <= cfg.maxY; y++) {
                if (!level.getBlockState(pos.set(x, y, z)).is(cfg.host)) continue;
                if (!looked) {
                    looked = true;
                    if (blots == null) {
                        blots = new Blot[(cx1 - cx0 + 1) * (cz1 - cz0 + 1)];
                        int n = 0;
                        for (int cx = cx0; cx <= cx1; cx++)
                            for (int cz = cz0; cz <= cz1; cz++) blots[n++] = blot(cfg, level.getSeed(), cx, cz);
                    }
                    for (Blot b : blots) {
                        double t = b.at(x + 0.5, z + 0.5);
                        if (t < best) {
                            best = t;
                            nearest = b;
                        }
                    }
                }
                if (nearest == null) break;
                float density = best < 0.6 ? cfg.density
                        : (float) (cfg.density + (cfg.edgeDensity - cfg.density) * (best - 0.6) / 0.4);
                if (ctx.random().nextFloat() >= density) continue;
                level.setBlock(pos, nearest.ore, 2);
                placed = true;
            }
        }
        return placed;
    }
}

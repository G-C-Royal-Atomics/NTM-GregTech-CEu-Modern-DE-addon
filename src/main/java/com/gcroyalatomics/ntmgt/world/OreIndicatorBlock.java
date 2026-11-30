package com.gcroyalatomics.ntmgt.world;

import com.gcroyalatomics.ntmgt.NtmGt;
import com.gregtechceu.gtceu.api.data.worldgen.ores.GeneratedVeinMetadata;
import com.gregtechceu.gtceu.common.network.packets.prospecting.SPacketProspectOre;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.integration.map.cache.server.ServerCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Surface rock over a vein of an NTM ore GT has no surface rock for (GT makes them of materials with a GT ore). As GT's:
 * clicked or broken it marks the veins near on the player's map, here those that have this block as an indicator.
 */
public final class OreIndicatorBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** Name -> the ore word of compat/ProspectorOres whose colour it has. */
    private static final Map<String, String> KINDS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<OreIndicatorBlock>> BLOCKS = new LinkedHashMap<>();
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.DOWN, box(2, 0, 2, 14, 3, 14), Direction.UP, box(2, 13, 2, 14, 16, 14),
            Direction.NORTH, box(2, 2, 0, 14, 14, 3), Direction.SOUTH, box(2, 2, 13, 14, 14, 16),
            Direction.WEST, box(0, 2, 2, 3, 14, 14), Direction.EAST, box(13, 2, 2, 16, 14, 14));

    static {
        KINDS.put("titanium", "titanium");
        KINDS.put("tungsten", "tungsten");
        KINDS.put("uranium", "uranium");
        KINDS.put("fluorite", "fluorite");
        KINDS.put("rare_earth", "rare");
        KINDS.put("lignite", "lignite");
        KINDS.put("phosphorus", "fire");
        KINDS.put("trixite", "tikite");
    }

    private final String ore;

    private OreIndicatorBlock(BlockBehaviour.Properties properties, String ore) {
        super(properties);
        this.ore = ore;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.DOWN));
    }

    public static void register(IEventBus modBus) {
        DeferredRegister.Blocks blocks = DeferredRegister.createBlocks(NtmGt.MOD_ID);
        DeferredRegister.Items items = DeferredRegister.createItems(NtmGt.MOD_ID);
        KINDS.forEach((name, ore) -> {
            DeferredBlock<OreIndicatorBlock> block = blocks.registerBlock(name + "_indicator",
                    p -> new OreIndicatorBlock(p, ore), BlockBehaviour.Properties.of().strength(0.25F)
                            .sound(SoundType.GRAVEL).noOcclusion().pushReaction(PushReaction.DESTROY));
            BLOCKS.put(name, block);
            items.registerItem(name + "_indicator", p -> new BlockItem(block.get(), p), new Item.Properties());
        });
        blocks.register(modBus);
        items.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) BLOCKS.values().forEach(e::accept);
        });
    }

    public String ore() {
        return ore;
    }

    /** The veins near that have this block as their indicator. */
    public List<GeneratedVeinMetadata> veins(Level level, BlockPos pos) {
        int range = ConfigHolder.INSTANCE.compat.minimap.surfaceRockProspectRange;
        if (range <= 0) return List.of();
        return ServerCache.instance.getNearbyVeins(level.dimension(), pos, range).stream()
                .filter(vein -> vein.definition().value().indicatorGenerators().stream().anyMatch(i -> i.block() != null
                        && i.block().left().filter(state -> state.is(this)).isPresent())).toList();
    }

    private void prospect(Level level, BlockPos pos, Player player) {
        if (player instanceof ServerPlayer p)
            PacketDistributor.sendToPlayer(p, new SPacketProspectOre(level.dimension(), veins(level, pos)));
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
                                       FluidState fluid) {
        prospect(level, pos, player);
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        prospect(level, pos, player);
        return level.destroyBlock(pos, true, player) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos on = pos.relative(facing);
        return level.getBlockState(on).isFaceSturdy(level, on, facing.getOpposite());
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbor, from, moved);
        if (!canSurvive(state, level, pos))
            Block.updateOrDestroy(state, Blocks.AIR.defaultBlockState(), level, pos, Block.UPDATE_ALL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getNearestLookingVerticalDirection());
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}

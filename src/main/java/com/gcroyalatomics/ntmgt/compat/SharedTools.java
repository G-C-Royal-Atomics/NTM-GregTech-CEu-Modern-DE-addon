package com.gcroyalatomics.ntmgt.compat;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.block.PipeBlock;
import com.gregtechceu.gtceu.api.item.IGTTool;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;
import com.gregtechceu.gtceu.common.data.item.GTItemAbilities;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.hbm.blocks.network.CraneBlockBase;
import com.hbm.blocks.network.FluidPipeAnchorBlock;
import com.hbm.capability.NtmContracts;
import com.hbm.interfaces.IToolable;
import com.hbm.interfaces.IToolable.ToolType;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemTooling;
import com.hbm.items.tool.ItemWrench;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Screwdrivers and wrenches of either mod work on the other's blocks.
 * GT's on NTM's: the clicks go NTM's way (NTM's own tool: the block first, sneaking skips it, then the tool), the wear
 * is GT's. NTM has no block for a wrench but the pipe anchors. NTM's on GT's: ToolHelperMixin names their GT tool type,
 * NtmToolMixin gives the abilities GT asks for and lets a sneaking player's click reach GT's blocks, as GT's tools do.
 */
public final class SharedTools {
    private SharedTools() {}

    public static boolean on() {
        return NtmGtConfig.on(NtmGtConfig.SHARED_TOOLS);
    }

    /** The NTM tool a GT tool is, null for anything else. */
    public static @Nullable ToolType ntmType(ItemStack stack) {
        if (!(stack.getItem() instanceof IGTTool) || !on()) return null;
        Set<GTToolType> types = ToolHelper.getToolTypes(stack);
        if (types.contains(GTToolType.SCREWDRIVER)) return ToolType.SCREWDRIVER;
        return types.contains(GTToolType.WRENCH) ? ToolType.WRENCH : null;
    }

    /** The GT tool an NTM tool is, null for anything else. */
    public static @Nullable GTToolType gtType(Item item) {
        if (item instanceof ItemWrench) return GTToolType.WRENCH;
        if (!(item instanceof ItemTooling tooling)) return null;
        return switch (tooling.toolType()) {
            case SCREWDRIVER -> GTToolType.SCREWDRIVER;
            case WRENCH -> GTToolType.WRENCH;
            default -> null;
        };
    }

    /** What GT asks the tool itself besides its type. */
    public static boolean can(Item item, ItemAbility ability) {
        GTToolType type = on() ? gtType(item) : null;
        if (type == null) return false;
        return type == GTToolType.SCREWDRIVER ? GTItemAbilities.DEFAULT_SCREWDRIVER_ACTIONS.contains(ability)
                : ability == GTItemAbilities.WRENCH_CONFIGURE || GTItemAbilities.DEFAULT_WRENCH_ACTIONS.contains(ability);
    }

    public static boolean sneakReaches(Item item, LevelReader level, BlockPos pos) {
        if (!on() || gtType(item) == null) return false;
        Block block = level.getBlockState(pos).getBlock();
        return block instanceof MetaMachineBlock || block instanceof PipeBlock<?, ?, ?>;
    }

    public static void onUse(UseItemOnBlockEvent event) {
        ToolType tool = ntmType(event.getItemStack());
        Player player = event.getPlayer();
        if (tool == null || player == null) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        ItemStack stack = event.getItemStack();
        Block block = level.getBlockState(pos).getBlock();

        if (tool == ToolType.WRENCH) {
            // before GT's wrench "rotates" the block: on blocks without a rotation of its own it only wears
            if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_BEFORE_BLOCK) return;
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("hbm")) return;
            ItemInteractionResult result = ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // NTM's own use
            if (block instanceof FluidPipeAnchorBlock && !player.isShiftKeyDown()) {
                boolean linking = stack.has(com.hbm.items.ModDataComponents.WRENCH_TARGET.get());
                if (ModItems.WRENCH.get().useOn(event.getUseOnContext()).consumesAction()) {
                    if (linking) wear(level, player, stack, GTToolType.WRENCH);
                    result = ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
            }
            event.cancelWithResult(result);
            return;
        }

        IToolable toolable = NtmContracts.TOOLABLE.at(level, pos);
        if (toolable == null) return;
        switch (event.getUsePhase()) {
            case BLOCK -> { // GT's tools reach the block when sneaking, NTM's do not; cranes let NTM's by class
                if (player.isSecondaryUseActive() || block instanceof CraneBlockBase)
                    event.cancelWithResult(ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION);
            }
            case ITEM_AFTER_BLOCK -> {
                if (!ToolHelper.canUse(stack)) return;
                UseOnContext ctx = event.getUseOnContext();
                if (!toolable.onScrew(level, player, pos, ctx.getClickedFace(), ctx.getClickLocation(), tool)) return;
                wear(level, player, stack, GTToolType.SCREWDRIVER);
                event.cancelWithResult(ItemInteractionResult.sidedSuccess(level.isClientSide));
            }
            default -> {}
        }
    }

    private static void wear(Level level, Player player, ItemStack stack, GTToolType type) {
        if (level.isClientSide || !(player instanceof ServerPlayer server)) return;
        ToolHelper.playToolSound(type, server);
        if (!server.isCreative()) ToolHelper.damageItem(stack, server, 1);
    }

    /** NTM's wrenches take GT's machines and pipes down at a wrench's speed. */
    public static void onComponents(ModifyDefaultComponentsEvent event) {
        for (Item item : List.<Item>of(ModItems.WRENCH.get(), ModItems.WRENCH_ARCHINEER.get())) {
            Tool own = item.components().get(DataComponents.TOOL);
            List<Tool.Rule> rules = new ArrayList<>();
            if (own != null) rules.addAll(own.rules());
            rules.add(Tool.Rule.minesAndDrops(CustomTags.MINEABLE_WITH_WRENCH, 6F));
            event.modify(item, b -> b.set(DataComponents.TOOL, new Tool(rules, own == null ? 1F : own.defaultMiningSpeed(),
                    own == null ? 1 : own.damagePerBlock())));
        }
    }
}

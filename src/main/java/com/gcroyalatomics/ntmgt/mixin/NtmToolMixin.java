package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.compat.SharedTools;
import com.hbm.backport.compat.ItemCompat;
import com.hbm.items.tool.ItemTooling;
import com.hbm.items.tool.ItemWrench;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.neoforged.neoforge.common.ItemAbility;
import org.spongepowered.asm.mixin.Mixin;

/** NTM's screwdrivers and wrenches have what GT's blocks ask of a tool (SharedTools). */
@Mixin(value = {ItemTooling.class, ItemWrench.class}, remap = false)
public abstract class NtmToolMixin extends ItemCompat {
    private NtmToolMixin(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return SharedTools.can(this, ability) || super.canPerformAction(stack, ability);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        return SharedTools.sneakReaches(this, level, pos) || super.doesSneakBypassUse(stack, level, pos, player);
    }
}

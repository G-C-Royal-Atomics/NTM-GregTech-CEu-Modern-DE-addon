package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.compat.SharedTools;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Set;

/** GT's machines, pipes and covers know NTM's screwdrivers and wrenches. */
@Mixin(value = ToolHelper.class, remap = false)
public abstract class ToolHelperMixin {
    @Inject(method = "getToolTypes", at = @At("RETURN"), cancellable = true)
    private static void ntmgt$ntmTool(ItemStack tool, CallbackInfoReturnable<Set<GTToolType>> cir) {
        GTToolType type = SharedTools.gtType(tool.getItem());
        if (type == null || !SharedTools.on() || cir.getReturnValue().contains(type)) return;
        Set<GTToolType> types = new HashSet<>(cir.getReturnValue());
        types.add(type);
        cir.setReturnValue(types);
    }
}

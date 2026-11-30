package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.compat.SharedTools;
import com.hbm.blockentity.machine.BlockEntityLockableBase;
import com.hbm.interfaces.IToolable;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lock picking (pin + screwdriver) takes GT's screwdriver. */
@Mixin(value = BlockEntityLockableBase.class, remap = false)
public abstract class NtmLockPickMixin {
    @Inject(method = "isScrewdriver", at = @At("RETURN"), cancellable = true)
    private static void ntmgt$gtScrewdriver(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && SharedTools.ntmType(stack) == IToolable.ToolType.SCREWDRIVER) cir.setReturnValue(true);
    }
}

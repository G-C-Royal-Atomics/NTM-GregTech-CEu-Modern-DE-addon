package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.compat.SharedTools;
import com.hbm.interfaces.IToolable;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NTM's blocks that ask what tool is held (diode, paintable tube, RBMK lever and keypad) know GT's. */
@Mixin(value = IToolable.ToolType.class, remap = false)
public abstract class NtmToolTypeMixin {
    @Inject(method = "getType", at = @At("RETURN"), cancellable = true)
    private static void ntmgt$gtTool(ItemStack stack, CallbackInfoReturnable<IToolable.ToolType> cir) {
        if (cir.getReturnValue() == null) cir.setReturnValue(SharedTools.ntmType(stack));
    }
}

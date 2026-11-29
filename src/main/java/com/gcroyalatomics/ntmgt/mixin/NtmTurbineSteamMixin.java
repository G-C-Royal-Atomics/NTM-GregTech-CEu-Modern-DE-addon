package com.gcroyalatomics.ntmgt.mixin;

import com.hbm.blockentity.machine.BlockEntityMachineLargeTurbine;
import com.hbm.blockentity.machine.BlockEntityMachineTurbine;
import com.hbm.blockentity.machine.BlockEntityTurbineBase;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NTM's turbines have nothing to do with GT's steam (balance: the two steams stay apart). NTM lets a fluid identifier
 * set their tank to any fluid, and then GT's steam filled it: the identifier does not take, and a tank set so in an
 * older save takes none.
 */
@Mixin(value = FluidTankNTM.class, remap = false)
public abstract class NtmTurbineSteamMixin {
    @Unique private static final ResourceLocation NTMGT$GT_STEAM = ResourceLocation.fromNamespaceAndPath("gtceu", "steam");
    @Shadow private BlockEntity owner;

    @Unique
    private boolean ntmgt$refuses(Fluid fluid) {
        return fluid != null && (owner instanceof BlockEntityTurbineBase || owner instanceof BlockEntityMachineTurbine
                || owner instanceof BlockEntityMachineLargeTurbine)
                && BuiltInRegistries.FLUID.getKey(fluid).equals(NTMGT$GT_STEAM);
    }

    @Inject(method = "setTankTypeByIdentifier", at = @At("HEAD"), cancellable = true)
    private void ntmgt$identifier(Fluid fluid, CallbackInfo ci) {
        if (ntmgt$refuses(fluid)) ci.cancel();
    }

    @Inject(method = {"accepts", "joins"}, at = @At("HEAD"), cancellable = true)
    private void ntmgt$noSteam(Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (ntmgt$refuses(fluid)) cir.setReturnValue(false);
    }
}

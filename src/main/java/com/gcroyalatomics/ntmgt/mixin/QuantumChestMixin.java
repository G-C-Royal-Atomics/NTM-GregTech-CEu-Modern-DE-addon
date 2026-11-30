package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.compat.SharedTools;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Taking the chest down with NTM's wrench does not pull items out of it, as with GT's (which it asks for by tag). */
@Mixin(value = QuantumChestMachine.class, remap = false)
public abstract class QuantumChestMixin {
    @Inject(method = "onLeftClick", at = @At("HEAD"), cancellable = true)
    private void ntmgt$ntmWrench(Player player, InteractionHand hand, Direction direction,
                                 CallbackInfoReturnable<Boolean> cir) {
        if (SharedTools.on() && SharedTools.gtType(player.getItemInHand(hand).getItem()) == GTToolType.WRENCH
                && direction == ((QuantumChestMachine) (Object) this).getFrontFacing()) cir.setReturnValue(false);
    }
}

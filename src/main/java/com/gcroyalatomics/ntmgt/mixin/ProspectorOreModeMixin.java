package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.compat.ProspectorOres;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Either;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GT's prospector in ore mode (ProspectorMode.ORE): NTM's ores, see {@link ProspectorOres}. */
@Mixin(targets = "com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode$1", remap = false)
public class ProspectorOreModeMixin {
    @ModifyExpressionValue(method = "scan([[[Lcom/mojang/datafixers/util/Either;Lnet/minecraft/world/level/chunk/LevelChunk;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState ntmgt$listed(BlockState state) {
        return ProspectorOres.listed(state);
    }

    @ModifyExpressionValue(method = "scan([[[Lcom/mojang/datafixers/util/Either;Lnet/minecraft/world/level/chunk/LevelChunk;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean ntmgt$scanned(boolean ore, @Local BlockState state) {
        return ProspectorOres.scanned(((ProspectorMode<?>) (Object) this).unlocalizedName, ore, state);
    }

    @Inject(method = "getItemColor(Lcom/mojang/datafixers/util/Either;)I", at = @At("HEAD"), cancellable = true)
    private void ntmgt$colour(Either<Material, BlockState> item, CallbackInfoReturnable<Integer> cir) {
        item.right().flatMap(ProspectorOres::colour).ifPresent(cir::setReturnValue);
    }
}

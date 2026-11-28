package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.arc.ArcAlloys;
import com.gcroyalatomics.ntmgt.arc.ArcFurnaceAccess;
import com.hbm.backport.storage.ValueInput;
import com.hbm.backport.storage.ValueOutput;
import com.hbm.blockentity.machine.BlockEntityMachineArcFurnace;
import com.hbm.items.machine.upgrade.UpgradeManager;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NTM's large arc furnace: the alloy template (chosen through NTM's recipe selector, saved and synced as one more
 * sync unit), ntmgt's liquid-mode tick (ArcAlloys) and the template's input limits.
 */
@Mixin(value = BlockEntityMachineArcFurnace.class, remap = false)
public abstract class ArcFurnaceMixin implements ArcFurnaceAccess {
    @Unique private static final int NTMGT$UNIT = 10;
    @Unique private static final String NTMGT$KEY = "ntmgt_alloy";
    @Unique private static final String NTMGT$NONE = "null"; // the recipe selector's "no selection"

    @Shadow @Final private UpgradeManager upgradeManager;
    @Shadow private int pourColor;
    @Shadow private float pourLen;

    @Unique private String ntmgt$alloy = "";

    @Override
    public String ntmgt$alloy() {
        return ntmgt$alloy;
    }

    @Override
    public void ntmgt$setAlloy(String name) {
        ntmgt$alloy = name == null || name.equals(NTMGT$NONE) ? "" : name;
        ((BlockEntityMachineArcFurnace) (Object) this).setChanged();
    }

    @Override
    public UpgradeManager ntmgt$upgrades() {
        return upgradeManager;
    }

    @Override
    public void ntmgt$setPour(int color, float length) {
        pourColor = color;
        if (color != -1) pourLen = length;
    }

    @Inject(method = "tickServer", at = @At("HEAD"), cancellable = true)
    private void ntmgt$tick(CallbackInfo ci) {
        BlockEntityMachineArcFurnace be = (BlockEntityMachineArcFurnace) (Object) this;
        if (!ArcAlloys.takesOver(be)) return;
        ArcAlloys.tick(be);
        ci.cancel();
    }

    // ------------------------------------------------------------ template from the recipe selector

    @Inject(method = "receiveControl", at = @At("HEAD"), cancellable = true)
    private void ntmgt$select(CompoundTag data, CallbackInfo ci) {
        if (!data.contains("selection") || !data.contains("index")) return;
        ntmgt$setAlloy(data.getString("selection"));
        ci.cancel();
    }

    // ------------------------------------------------------------ input limits under a template

    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void ntmgt$canPlace(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot > 4 && ArcAlloys.admits((BlockEntityMachineArcFurnace) (Object) this, stack, 1) <= 0)
            cir.setReturnValue(false);
    }

    @Inject(method = "canPlaceItemThroughFace", at = @At("HEAD"), cancellable = true)
    private void ntmgt$canPlaceFace(int slot, ItemStack stack, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (slot > 4 && ArcAlloys.admits((BlockEntityMachineArcFurnace) (Object) this, stack, 1) <= 0)
            cir.setReturnValue(false);
    }

    @ModifyVariable(method = "distributeInput", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private long ntmgt$distribute(long amount, ItemStack type) {
        return ArcAlloys.admits((BlockEntityMachineArcFurnace) (Object) this, type, amount);
    }

    // ------------------------------------------------------------ save and sync

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void ntmgt$load(ValueInput input, CallbackInfo ci) {
        ntmgt$alloy = input.getStringOr(NTMGT$KEY, "");
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void ntmgt$save(ValueOutput output, CallbackInfo ci) {
        if (!ntmgt$alloy.isEmpty()) output.putString(NTMGT$KEY, ntmgt$alloy);
    }

    @ModifyReturnValue(method = "syncUnitMask", at = @At("RETURN"))
    private long ntmgt$mask(long mask) {
        return mask | 1L << NTMGT$UNIT;
    }

    @Inject(method = "writeSyncUnit", at = @At("HEAD"), cancellable = true)
    private void ntmgt$write(int unit, ByteBuf output, CallbackInfo ci) {
        if (unit != NTMGT$UNIT) return;
        new FriendlyByteBuf(output).writeUtf(ntmgt$alloy);
        ci.cancel();
    }

    @Inject(method = "readSyncUnit", at = @At("HEAD"), cancellable = true)
    private void ntmgt$read(int unit, ByteBuf input, CallbackInfo ci) {
        if (unit != NTMGT$UNIT) return;
        ntmgt$alloy = new FriendlyByteBuf(input).readUtf();
        ci.cancel();
    }
}

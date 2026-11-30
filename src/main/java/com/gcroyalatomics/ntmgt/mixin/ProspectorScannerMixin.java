package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.compat.ProspectorOres;
import com.gcroyalatomics.ntmgt.compat.ProspectorTabs;
import com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode;
import com.gregtechceu.gtceu.common.item.behavior.ProspectorScannerBehavior;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import brachy.modularui.factory.PlayerInventoryGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Every GT prospector with the ore mode gets the mode of NTM's strata after it, and tabs of the two in its window. */
@Mixin(value = ProspectorScannerBehavior.class, remap = false)
public class ProspectorScannerMixin {
    @Shadow @Final @Mutable private ProspectorMode<?>[] modes;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void ntmgt$strata(int radius, long cost, ProspectorMode<?>[] given, CallbackInfo ci) {
        if (!NtmGtConfig.on(NtmGtConfig.PROSPECTOR_ORES)) return;
        List<ProspectorMode<?>> all = new ArrayList<>(Arrays.asList(modes));
        int ore = all.indexOf(ProspectorMode.ORE);
        if (ore < 0) return;
        all.add(ore + 1, ProspectorOres.strata());
        modes = all.toArray(ProspectorMode[]::new);
    }

    @ModifyReturnValue(method = "buildUI(Lbrachy/modularui/factory/PlayerInventoryGuiData;Lbrachy/modularui/value/sync/PanelSyncManager;Lbrachy/modularui/screen/UISettings;)Lbrachy/modularui/screen/ModularPanel;",
            at = @At("RETURN"))
    private ModularPanel<?> ntmgt$tabs(ModularPanel<?> panel, PlayerInventoryGuiData<?> data, PanelSyncManager sync,
                                       UISettings settings) {
        return ProspectorTabs.add(panel, data.getPlayer(), modes);
    }
}

package com.gcroyalatomics.ntmgt.mixin;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.compat.ProspectorTabs;
import com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode;
import com.gregtechceu.gtceu.common.item.behavior.ProspectorScannerBehavior;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import brachy.modularui.factory.PlayerInventoryGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Every GT prospector with the ore mode gets the mode of NTM's strata after it, and tabs of the two in its window. */
@Mixin(value = ProspectorScannerBehavior.class, remap = false)
public class ProspectorScannerMixin {
    @Shadow @Final private ProspectorMode<?>[] modes;
    @Unique private ProspectorMode<?>[] ntmgt$withStrata;

    /** Asked at each use: GT makes its items before the configs are loaded. */
    @ModifyExpressionValue(method = {"getMode", "use", "appendHoverText", "lambda$setNextMode$1"},
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
                    target = "Lcom/gregtechceu/gtceu/common/item/behavior/ProspectorScannerBehavior;modes:[Lcom/gregtechceu/gtceu/api/item/component/prospector/ProspectorMode;"))
    private ProspectorMode<?>[] ntmgt$strata(ProspectorMode<?>[] own) {
        if (!NtmGtConfig.on(NtmGtConfig.PROSPECTOR_ORES)) return own;
        if (ntmgt$withStrata == null) ntmgt$withStrata = ProspectorTabs.withStrata(own);
        return ntmgt$withStrata;
    }

    @ModifyReturnValue(method = "buildUI(Lbrachy/modularui/factory/PlayerInventoryGuiData;Lbrachy/modularui/value/sync/PanelSyncManager;Lbrachy/modularui/screen/UISettings;)Lbrachy/modularui/screen/ModularPanel;",
            at = @At("RETURN"))
    private ModularPanel<?> ntmgt$tabs(ModularPanel<?> panel, PlayerInventoryGuiData<?> data, PanelSyncManager sync,
                                       UISettings settings) {
        return ProspectorTabs.add(panel, data.getPlayer(), ntmgt$strata(modes));
    }
}

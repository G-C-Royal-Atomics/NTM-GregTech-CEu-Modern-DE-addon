package com.gcroyalatomics.ntmgt.mixin.client;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.compat.GtFluidLinks;
import com.hbm.backport.client.gui.GuiGraphicsExtractor;
import com.hbm.backport.client.gui.ScreenCompat;
import com.hbm.client.gui.ScreenFluidIdentifier;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.inventory.fluid.trait.FluidTraitSimple.FT_NoID;
import com.hbm.inventory.fluid.trait.FluidTraitTooltip;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * NTM's fluid choice (multi fluid identifier) tells GT's fluids from NTM's of the same name (steam): a "GT" mark on
 * the swatch, the mod's name in the tooltip. NTM names other mods' fluids by their id ("Steam" in every language);
 * here they have their own name, so "пар" finds both steams. Fluids named exactly as typed come first (only 9 are
 * shown, and NTM's own used to push the others out); "gt" in the search finds GT's.
 */
@Mixin(value = ScreenFluidIdentifier.class, remap = false)
public abstract class FluidIdentifierScreenMixin extends ScreenCompat {
    @Shadow @Final private Fluid[] searchArray;
    @Shadow private EditBox search;
    @Shadow private int guiLeft;
    @Shadow private int guiTop;

    private FluidIdentifierScreenMixin(Component title) {
        super(title);
    }

    @Unique
    private static boolean ntmgt$on() {
        return NtmGtConfig.on(NtmGtConfig.IDENTIFIER_MARKS);
    }

    @Unique
    private static String ntmgt$namespace(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid).getNamespace();
    }

    /** The name in the player's language: NTM's for its own, the fluid's own for other mods'. */
    @Unique
    private static Component ntmgt$name(Fluid fluid) {
        return NTMFluidProperties.isForeign(fluid) ? fluid.getFluidType().getDescription()
                : NTMFluidProperties.getDisplayName(fluid);
    }

    @Inject(method = "updateSearch", at = @At("HEAD"), cancellable = true)
    private void ntmgt$search(CallbackInfo ci) {
        if (!ntmgt$on()) return;
        ci.cancel();
        Set<Fluid> replaced = NtmGtConfig.on(NtmGtConfig.IDENTIFIER_HIDE_REPLACED) ? ntmgt$replaced() : Set.of();
        String typed = search.getValue().toLowerCase(Locale.US).strip();
        List<Fluid> exact = new ArrayList<>(), rest = new ArrayList<>();
        for (Fluid fluid : NTMFluids.displayOrder()) {
            if (NTMFluidProperties.hasTrait(fluid, FT_NoID.class)) continue;
            String name = NTMFluidProperties.clientName(fluid).toLowerCase(Locale.US);
            String gt = ntmgt$gtName(fluid);
            if (name.equals(typed) || gt != null && gt.equals(typed)) exact.add(fluid);
            else if (name.contains(typed) || gt != null && gt.contains(typed)) rest.add(fluid);
        }
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (!NTMFluidProperties.isForeign(fluid) || !fluid.isSource(fluid.defaultFluidState())
                    || replaced.contains(fluid)) continue;
            String own = ntmgt$name(fluid).getString().toLowerCase(Locale.US);
            String id = NTMFluidProperties.clientName(fluid).toLowerCase(Locale.US);
            String mark = ntmgt$namespace(fluid).equals("gtceu") ? " gt" : "";
            if (own.equals(typed) || id.equals(typed) || !mark.isEmpty() && ((own + mark).equals(typed)
                    || (id + mark).equals(typed))) exact.add(fluid);
            else if ((own + mark).contains(typed) || (id + mark).contains(typed)) rest.add(fluid);
        }
        exact.addAll(rest);
        Arrays.fill(searchArray, null);
        for (int i = 0; i < searchArray.length && i < exact.size(); i++) searchArray[i] = exact.get(i);
    }

    /** Marks off: NTM's own search, less the replaced fluids. */
    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private static void ntmgt$hideReplaced(Fluid fluid, String typed, CallbackInfoReturnable<Boolean> cir) {
        if (!NtmGtConfig.on(NtmGtConfig.IDENTIFIER_HIDE_REPLACED)) return;
        if (ntmgt$replaced().contains(fluid)) cir.setReturnValue(false);
        String gt = ntmgt$gtName(fluid);
        if (gt != null && gt.contains(typed)) cir.setReturnValue(true);
    }

    /** GT's name of the (hidden) fluid this NTM one replaced: "glyceryl trinitrate" finds NTM's nitroglycerin. */
    @Unique
    private static String ntmgt$gtName(Fluid fluid) {
        if (!NtmGtConfig.on(NtmGtConfig.IDENTIFIER_HIDE_REPLACED)) return null;
        Fluid gt = GtFluidLinks.replacedBy().get(fluid);
        return gt == null ? null : gt.getFluidType().getDescription().getString().toLowerCase(Locale.US);
    }

    /** GT's own fluids GtFluidLinks replaced with NTM's (gtceu:oil, ...). */
    @Unique
    private static Set<Fluid> ntmgt$replaced() {
        return Set.copyOf(GtFluidLinks.replacedGtFluids());
    }

    /** "GT" in the corner of a GT fluid's swatch (18x18 at 7+18k, 29). Every exit: the swatch loop returns early. */
    @Inject(method = "extractBackground", at = @At("RETURN"))
    private void ntmgt$marks(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!ntmgt$on()) return;
        for (int k = 0; k < searchArray.length && searchArray[k] != null; k++) {
            if (!ntmgt$namespace(searchArray[k]).equals("gtceu")) continue;
            int x = guiLeft + 7 + k * 18, y = guiTop + 29;
            graphics.fill(x + 9, y + 11, x + 17, y + 17, 0xE0000000);
            graphics.pose().pushPose();
            graphics.pose().translate((float) (x + 10), (float) (y + 12), 1F);
            graphics.pose().scale(0.5F, 0.5F, 1F);
            graphics.text(font, "GT", 0, 0, 0xFFFFC840, false);
            graphics.pose().popPose();
        }
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lcom/hbm/inventory/fluid/NTMFluidProperties;getDisplayName(Lnet/minecraft/world/level/material/Fluid;)Lnet/minecraft/network/chat/Component;"))
    private Component ntmgt$tooltipName(Fluid fluid) {
        return ntmgt$on() ? ntmgt$name(fluid) : NTMFluidProperties.getDisplayName(fluid);
    }

    /** The mod's name under the fluid's, as JEI shows it. */
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lcom/hbm/inventory/fluid/trait/FluidTraitTooltip;addInfo(Lnet/minecraft/world/level/material/Fluid;Ljava/util/function/Consumer;)V"))
    private void ntmgt$tooltipMod(Fluid fluid, Consumer<Component> adder) {
        FluidTraitTooltip.addInfo(fluid, adder);
        if (!ntmgt$on()) return;
        String mod = ntmgt$namespace(fluid);
        String name = ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getDisplayName()).orElse(mod);
        adder.accept(Component.literal(name).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
    }
}

package com.gcroyalatomics.ntmgt.mixin.client;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.gcroyalatomics.ntmgt.arc.ArcAlloyRecipe;
import com.gcroyalatomics.ntmgt.arc.ArcAlloyRecipes;
import com.gcroyalatomics.ntmgt.arc.ArcAlloys;
import com.gcroyalatomics.ntmgt.arc.ArcFurnaceAccess;
import com.hbm.backport.client.gui.GuiGraphicsExtractor;
import com.hbm.backport.client.gui.input.MouseButtonEvent;
import com.hbm.backport.client.rendertype.RenderPipelines;
import com.hbm.blockentity.machine.BlockEntityMachineArcFurnace;
import com.hbm.client.ModifierKeys;
import com.hbm.client.gui.GUIElements;
import com.hbm.client.gui.GUIScreenRecipeSelector;
import com.hbm.client.gui.ScreenInfoContainer;
import com.hbm.client.gui.ScreenMachineArcFurnace;
import com.hbm.inventory.container.MenuMachineArcFurnace;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.items.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * The alloy template button of the large arc furnace, under the power bar: shows the chosen alloy (or NTM's template
 * folder) and opens NTM's recipe selector with the ntmgt:arc_alloy recipes, as the assembly machine does.
 */
@Mixin(value = ScreenMachineArcFurnace.class, remap = false)
public abstract class ArcFurnaceScreenMixin extends ScreenInfoContainer<MenuMachineArcFurnace> {
    @Unique private static final ResourceLocation NTMGT$TEXTURE =
            ResourceLocation.fromNamespaceAndPath("ntmgt", "textures/gui/arc_alloy_button.png");
    /** Panel 24x22 at (4,133) in the free corner under the power bar; its slot is 18x18 at (7,135). */
    @Unique private static final int NTMGT$PANEL_X = 4, NTMGT$PANEL_Y = 133, NTMGT$BTN_X = 7, NTMGT$BTN_Y = 135;

    private ArcFurnaceScreenMixin(MenuMachineArcFurnace menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Unique
    private boolean ntmgt$hover(int mouseX, int mouseY) {
        return checkClick(mouseX, mouseY, NTMGT$BTN_X, NTMGT$BTN_Y, 18, 18);
    }

    @Inject(method = "extractLabels", at = @At("TAIL"))
    private void ntmgt$drawButton(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (!NtmGtConfig.on(NtmGtConfig.ARC_ALLOYS)) return;
        graphics.blit(RenderPipelines.GUI_TEXTURED, NTMGT$TEXTURE, NTMGT$PANEL_X, NTMGT$PANEL_Y,
                0F, ntmgt$hover(mouseX, mouseY) ? 32F : 0F, 24, 22, 32, 64);
        ArcAlloyRecipe recipe = ArcAlloys.template(menu.blockEntity());
        graphics.item(recipe != null ? recipe.getIcon() : new ItemStack(ModItems.TEMPLATE_FOLDER),
                NTMGT$BTN_X + 1, NTMGT$BTN_Y + 1);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        if (!NtmGtConfig.on(NtmGtConfig.ARC_ALLOYS) || !ntmgt$hover(mouseX, mouseY)) return;
        GUIElements.drawHoveringTextRecipe(graphics, font, ntmgt$tooltip(menu.blockEntity()), mouseX, mouseY,
                width, height);
    }

    @Unique
    private static List<Component> ntmgt$tooltip(BlockEntityMachineArcFurnace be) {
        List<Component> lines = new ArrayList<>();
        ArcAlloyRecipe recipe = ArcAlloys.template(be);
        if (recipe == null) {
            lines.add(Component.translatable("gui.ntmgt.arc_alloy.none").withStyle(ChatFormatting.YELLOW));
            lines.add(Component.translatable("gui.ntmgt.arc_alloy.choose").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        lines.addAll(recipe.print());
        int heat = ArcAlloys.heat(be);
        lines.add(Component.translatable("gui.ntmgt.arc_alloy.electrodes", heat)
                .withStyle(heat >= recipe.heat() ? ChatFormatting.GREEN : ChatFormatting.RED));
        if (heat < recipe.heat())
            lines.add(Component.translatable("gui.ntmgt.arc_alloy.too_cold").withStyle(ChatFormatting.RED));
        lines.add(Component.translatable("gui.ntmgt.arc_alloy.bath").withStyle(ChatFormatting.BOLD));
        boolean shift = ModifierKeys.detailsHeld();
        for (MaterialStack in : recipe.input) {
            int amount = 0;
            for (MaterialStack m : be.liquids) if (m.material == in.material) amount += m.amount;
            lines.add(in.material.getLocalizedName().copy().append(": ")
                    .append(Mats.formatAmount(amount, shift)).append(" / ")
                    .append(Mats.formatAmount(ArcAlloys.share(recipe, in.material), shift))
                    .withStyle(ChatFormatting.YELLOW));
        }
        if (!be.liquidMode)
            lines.add(Component.translatable("gui.ntmgt.arc_alloy.solid").withStyle(ChatFormatting.RED));
        return lines;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void ntmgt$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (!NtmGtConfig.on(NtmGtConfig.ARC_ALLOYS) || event.button() != 0
                || !ntmgt$hover((int) event.x(), (int) event.y())) return;
        BlockEntityMachineArcFurnace be = menu.blockEntity();
        String current = ((ArcFurnaceAccess) be).ntmgt$alloy();
        GUIScreenRecipeSelector.openSelector(ArcAlloyRecipes.INSTANCE, be.getBlockPos(),
                current.isEmpty() ? null : current, this);
        playClick();
        cir.setReturnValue(true);
    }
}

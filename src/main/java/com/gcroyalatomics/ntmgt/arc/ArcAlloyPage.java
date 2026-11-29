package com.gcroyalatomics.ntmgt.arc;

import com.gcroyalatomics.ntmgt.NtmGt;
import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.hbm.backport.client.gui.GuiGraphicsExtractor;
import com.hbm.blocks.ModBlocks;
import com.hbm.integration.recipeviewer.PageLayout;
import com.hbm.integration.recipeviewer.RecipePage;
import com.hbm.integration.recipeviewer.RecipePages;
import com.hbm.integration.recipeviewer.RecipePanel;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.items.machine.ItemScraps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Client only. The arc furnace alloys (ntmgt:arc_alloy) as a page of NTM's recipe viewer (JEI): molten inputs and
 * outputs, the heat the electrodes must give. A slot also shows the material's ingots of the same amount, so the
 * recipe is found from an ingot too.
 */
public final class ArcAlloyPage extends RecipePage<ArcAlloyRecipe> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(NtmGt.MOD_ID, "arc_alloy");
    private static final int HEIGHT = 78;

    private ArcAlloyPage() {
        super(ID, ArcAlloyRecipe.class);
    }

    /** Client setup: registries are filled, JEI has not started. */
    public static void register() {
        RecipePages.addon(new ArcAlloyPage());
    }

    private static List<ItemStack> shown(MaterialStack stack) {
        List<ItemStack> out = new ArrayList<>();
        out.add(ItemScraps.create(stack, true));
        int ingot = MaterialShapes.INGOT.q(1);
        int count = stack.amount / ingot;
        if (stack.amount % ingot != 0 || count < 1 || count > 64) return out;
        var tag = TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "ingots/" + stack.material.tagPath));
        BuiltInRegistries.ITEM.getTag(tag).ifPresent(set -> set.forEach(item -> out.add(new ItemStack(item, count))));
        return out;
    }

    @Override
    public List<ArcAlloyRecipe> rows() {
        if (!NtmGtConfig.on(NtmGtConfig.ARC_ALLOYS)) return List.of();
        return new ArrayList<>(ArcAlloyRecipes.INSTANCE.recipes());
    }

    @Override
    public ResourceLocation rowId(ArcAlloyRecipe row) {
        return row.recipeId().location();
    }

    @Override
    public Component title() {
        return Component.translatable("gui.ntmgt.arc_alloy.page");
    }

    @Override
    public ItemStack icon() {
        return new ItemStack(ModBlocks.MACHINE_ARC_FURNACE);
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public List<ItemStack> catalysts() {
        return List.of(new ItemStack(ModBlocks.MACHINE_ARC_FURNACE));
    }

    @Override
    public void layout(ArcAlloyRecipe row, PageLayout page) {
        for (int i = 0; i < row.input.length && i < 9; i++)
            page.input(12 + i % 3 * 18, 6 + i / 3 * 18).background().items(shown(row.input[i]));
        for (int i = 0; i < row.output.length && i < 9; i++)
            page.output(102 + i % 3 * 18, 6 + i / 3 * 18).background().items(shown(row.output[i]));
        page.catalyst(75, 31).item(ModBlocks.MACHINE_ARC_FURNACE.get());
    }

    @Override
    public void draw(ArcAlloyRecipe row, GuiGraphicsExtractor graphics) {
        RecipePanel.universalPage(graphics);
        RecipePanel.centred(graphics, Component.translatable("gui.ntmgt.arc_alloy.heat", row.heat()),
                RecipePanel.WIDTH / 2, HEIGHT - 11, RecipePanel.TEXT);
    }
}

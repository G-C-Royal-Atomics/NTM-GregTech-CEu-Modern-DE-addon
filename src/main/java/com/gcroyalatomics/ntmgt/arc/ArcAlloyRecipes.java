package com.gcroyalatomics.ntmgt.arc;

import com.hbm.inventory.recipes.loader.SimpleGenericRecipes;
import net.minecraft.world.item.crafting.RecipeSerializer;

/** The arc furnace's alloy templates, recipe type ntmgt:arc_alloy (datapack: data/&lt;ns&gt;/recipe/*.json). */
public final class ArcAlloyRecipes extends SimpleGenericRecipes<ArcAlloyRecipe> {
    public static final ArcAlloyRecipes INSTANCE = new ArcAlloyRecipes();

    private ArcAlloyRecipes() {}

    @Override
    protected String registryName() {
        return "ntmgt:arc_alloy";
    }

    @Override
    protected RecipeSerializer<ArcAlloyRecipe> serializer() {
        return ArcAlloyRecipe.SERIALIZER;
    }
}

package com.gcroyalatomics.ntmgt.arc;

import com.hbm.backport.RecipeSerializers;
import com.hbm.client.ModifierKeys;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.machine.ItemScraps;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * An alloy of the large arc furnace (liquid mode, template chosen in its GUI): the molten inputs, in these
 * proportions, become the molten outputs once the electrodes give at least {@link #heat()} kelvin. JSON type
 * ntmgt:arc_alloy:
 * <pre>
 * {"type": "ntmgt:arc_alloy", "heat": 3000,
 *  "input_materials": [{"material": "tungsten", "amount": 72}, {"material": "steel", "amount": 72}],
 *  "output_materials": [{"material": "tungsten_steel", "amount": 144}]}
 * </pre>
 * Amounts are NTM quanta (72 = one ingot); the inputs' ratio also splits the furnace's bath between them. Without
 * "heat" the alloy's GT blast temperature is taken (none: any electrodes).
 */
public final class ArcAlloyRecipe extends GenericRecipe {
    private record Extras(List<MaterialStack> input, List<MaterialStack> output, int heat) {}

    private static final MapCodec<Extras> EXTRAS_MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            MaterialStack.CODEC.listOf().optionalFieldOf("input_materials", List.of()).forGetter(Extras::input),
            MaterialStack.CODEC.listOf().optionalFieldOf("output_materials", List.of()).forGetter(Extras::output),
            Codec.INT.optionalFieldOf("heat", 0).forGetter(Extras::heat)
    ).apply(i, Extras::new));
    private static final StreamCodec<RegistryFriendlyByteBuf, Extras> EXTRAS_STREAM_CODEC = StreamCodec.composite(
            MaterialStack.STREAM_CODEC.apply(ByteBufCodecs.list()), Extras::input,
            MaterialStack.STREAM_CODEC.apply(ByteBufCodecs.list()), Extras::output,
            ByteBufCodecs.VAR_INT, Extras::heat,
            Extras::new);
    private static final BiConsumer<ArcAlloyRecipe, Extras> APPLY = (r, e) -> {
        r.input = e.input().toArray(MaterialStack[]::new);
        r.output = e.output().toArray(MaterialStack[]::new);
        r.heat = e.heat();
    };
    private static final Function<ArcAlloyRecipe, Extras> EXTRACT =
            r -> new Extras(Arrays.asList(r.input), Arrays.asList(r.output), r.heat);

    public static final MapCodec<ArcAlloyRecipe> MAP_CODEC = GenericRecipe
            .mapCodec(ArcAlloyRecipe::new, EXTRAS_MAP_CODEC, APPLY, EXTRACT)
            .validate(r -> r.input.length == 0 || r.output.length == 0
                    || Arrays.stream(r.input).anyMatch(m -> m.amount <= 0)
                    || Arrays.stream(r.output).anyMatch(m -> m.amount <= 0)
                    ? DataResult.error(() -> "arc_alloy needs positive input_materials and output_materials")
                    : DataResult.success(r));
    public static final StreamCodec<RegistryFriendlyByteBuf, ArcAlloyRecipe> STREAM_CODEC =
            GenericRecipe.streamCodec(ArcAlloyRecipe::new, EXTRAS_STREAM_CODEC, APPLY, EXTRACT);
    public static final RecipeSerializer<ArcAlloyRecipe> SERIALIZER = RecipeSerializers.of(MAP_CODEC, STREAM_CODEC);

    public MaterialStack[] input = new MaterialStack[0];
    public MaterialStack[] output = new MaterialStack[0];
    /** "heat" as written, 0 when left out. */
    public int heat;
    private int autoHeat = -1;
    private ItemStack autoIcon;

    public ArcAlloyRecipe(String name) {
        super(name);
    }

    /** Kelvin the three electrodes together must give (ArcAlloys#heat): "heat", else the alloy's GT blast temperature. */
    public int heat() {
        if (heat > 0 || output.length == 0) return heat;
        if (autoHeat < 0) {
            var gt = com.gcroyalatomics.ntmgt.compat.MaterialNames.gt(output[0].material.tagPath);
            var blast = gt == null ? null
                    : gt.getProperty(com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey.BLAST);
            autoHeat = blast == null ? 0 : blast.getBlastTemperature();
        }
        return autoHeat;
    }

    public int inputSum() {
        int sum = 0;
        for (MaterialStack m : input) sum += m.amount;
        return sum;
    }

    /** The input amount of this material, 0 if it is not an input. */
    public int inputOf(com.hbm.inventory.material.NTMMaterial mat) {
        for (MaterialStack m : input) if (m.material == mat) return m.amount;
        return 0;
    }

    public boolean isOutput(com.hbm.inventory.material.NTMMaterial mat) {
        for (MaterialStack m : output) if (m.material == mat) return true;
        return false;
    }

    /** The given icon, else the first output's ingot (c:ingots/...), else its molten scraps. */
    @Override
    public ItemStack getIcon() {
        ItemStack given = super.getIcon();
        if (!given.isEmpty() || output.length == 0) return given;
        if (autoIcon == null) {
            MaterialStack out = output[0];
            TagKey<net.minecraft.world.item.Item> ingots = TagKey.create(Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("c", "ingots/" + out.material.tagPath));
            autoIcon = BuiltInRegistries.ITEM.getTag(ingots)
                    .filter(set -> set.size() > 0)
                    .map(set -> new ItemStack(set.get(0)))
                    .orElseGet(() -> ItemScraps.create(new MaterialStack(out.material, MaterialShapes.INGOT.q(1)), true));
        }
        return autoIcon;
    }

    /** Named by the alloy (the first output material), unless the recipe sets its own localization. */
    @Override
    public Component getLocalizedName() {
        if (customLocalization || nameWrapper != null || output.length == 0) return super.getLocalizedName();
        return output[0].material.getLocalizedName();
    }

    @Override
    public List<Component> print() {
        List<Component> list = new ArrayList<>();
        header(list);
        list.add(Component.translatable("gui.ntmgt.arc_alloy.heat", heat()).withStyle(ChatFormatting.RED));
        input(list);
        output(list);
        return list;
    }

    @Override
    protected void input(List<Component> list) {
        materials(list, "gui.recipe.input", input);
    }

    @Override
    protected void output(List<Component> list) {
        materials(list, "gui.recipe.output", output);
    }

    private static void materials(List<Component> list, String key, MaterialStack[] stacks) {
        list.add(Component.translatable(key).append(":").withStyle(ChatFormatting.BOLD));
        boolean shift = ModifierKeys.detailsHeld();
        for (MaterialStack stack : stacks)
            list.add(stack.material.getLocalizedName().copy().append(": ").append(Mats.formatAmount(stack.amount, shift)));
    }

    @Override
    public GenericRecipes<?, ?> table() {
        return ArcAlloyRecipes.INSTANCE;
    }
}

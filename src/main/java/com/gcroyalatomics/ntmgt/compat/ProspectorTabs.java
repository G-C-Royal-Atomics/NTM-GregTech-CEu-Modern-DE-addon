package com.gcroyalatomics.ntmgt.compat;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.GuiTextures;
import brachy.modularui.drawable.ItemDrawable;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.widgets.ButtonWidget;
import com.gregtechceu.gtceu.api.item.component.prospector.ProspectorMode;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tabs "ores" and "NTM's strata" in the window of GT's prospector. GT keeps the mode on the item and changes it by a
 * shift-click; a tab does the same and opens the window again, which builds the map of the new mode.
 */
public final class ProspectorTabs {
    private ProspectorTabs() {}

    /** The modes with the strata mode after the ore mode; the same array if there is no ore mode. */
    public static ProspectorMode<?>[] withStrata(ProspectorMode<?>[] modes) {
        List<ProspectorMode<?>> all = new ArrayList<>(Arrays.asList(modes));
        int ore = all.indexOf(ProspectorMode.ORE);
        if (ore < 0) return modes;
        all.add(ore + 1, ProspectorOres.strata());
        return all.toArray(ProspectorMode[]::new);
    }

    public static ModularPanel<?> add(ModularPanel<?> panel, Player player, ProspectorMode<?>[] modes) {
        List<ProspectorMode<?>> all = Arrays.asList(modes);
        int ore = all.indexOf(ProspectorMode.ORE), strata = all.indexOf(ProspectorOres.strata());
        int now = mode(player.getMainHandItem(), modes.length);
        if (ore < 0 || strata < 0 || now != ore && now != strata) return panel;
        tab(panel, player, modes[ore], ore, now, 26, "minecraft:raw_iron");
        tab(panel, player, modes[strata], strata, now, 46, "hbm:stone_resource_bauxite");
        return panel;
    }

    private static void tab(ModularPanel<?> panel, Player player, ProspectorMode<?> mode, int index, int now, int top, String icon) {
        panel.child(new ButtonWidget<>()
                .name(mode == ProspectorMode.ORE ? "ntmgt_ores" : "ntmgt_strata")
                .size(18).top(top).leftRelAnchor(0f, 1f).decoration()
                .background(index == now ? GuiTextures.MC_BUTTON_HOVERED : GuiTextures.MC_BUTTON)
                .overlay(new ItemDrawable(BuiltInRegistries.ITEM.get(ResourceLocation.parse(icon))).asIcon().size(14))
                .tooltipBuilder(t -> t.add(Text.lang(mode.unlocalizedName)))
                .syncHandler(new InteractionSyncHandler().setOnMousePressed(mouse -> {
                    if (index == now) return;
                    if (player instanceof ServerPlayer p) setMode(p, index);
                    else Client.reopen();
                }))
                .excludeAreaInRecipeViewer());
    }

    static int mode(ItemStack stack, int modes) {
        return stack.getOrDefault(GTDataComponents.SCANNER_MODE, (byte) 0) % modes;
    }

    private static void setMode(ServerPlayer player, int mode) {
        ItemStack stack = player.getMainHandItem();
        stack.set(GTDataComponents.SCANNER_MODE, (byte) mode);
        // The open window has no inventory slots, so nothing would send the item; the client builds its map by it.
        player.connection.send(new ClientboundContainerSetSlotPacket(ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0,
                player.getInventory().selected, stack.copy()));
    }

    private static final class Client {
        /**
         * The window is closed and the prospector used again from the client, after the press: so the server sees the
         * new mode, the close and the use in this order. Opened by the server over the old window, the new one would be
         * closed by the old one's close.
         */
        static void reopen() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            mc.tell(() -> {
                if (mc.player == null || mc.gameMode == null) return;
                mc.player.closeContainer();
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            });
        }
    }
}

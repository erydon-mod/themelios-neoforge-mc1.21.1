package com.oliver.erydonthemelios;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class ModItemGroups {
    public static final CreativeModeTab ERYDON_THEMELIOS = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ResourceLocation.fromNamespaceAndPath(ErydonThemelios.MOD_ID, "themelios"),
            FabricItemGroup.builder()
                    .icon(() -> new ItemStack(ModItems.EMBLEM))
                    .title(Component.translatable("itemGroup.themelios"))
                    .displayItems((context, entries) -> ModBlocks.orderedBlocks().forEach(entries::accept))
                    .build()
    );

    private ModItemGroups() {
    }

    public static void register() {
        ErydonThemelios.LOGGER.info("[{}] Creative tab registered", ErydonThemelios.MOD_ID);
    }
}

package com.oliver.erydonthemelios;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public final class ModItems {
    public static final Item EMBLEM = Registry.register(
            BuiltInRegistries.ITEM,
            ResourceLocation.fromNamespaceAndPath(ErydonThemelios.MOD_ID, "emblem"),
            new Item(new Item.Properties()) {
                @Override
                public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag type) {
                    if (!type.isCreative()) {
                        tooltip.add(Component.translatable("tooltip.themelios.emblem").withStyle(ChatFormatting.GRAY));
                    }
                }
            }
    );

    private ModItems() {
    }

    public static void register() {
        ErydonThemelios.LOGGER.info("[{}] Items registered", ErydonThemelios.MOD_ID);
    }
}

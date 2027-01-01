package com.oliver.erydonthemelios.compat.jei;

import com.oliver.erydonthemelios.ErydonThemelios;
import com.oliver.erydonthemelios.ModBlocks;
import com.oliver.erydonthemelios.client.migration.IdAliasSearchVocabulary;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Supplies shared search aliases and shape guidance through JEI's information pages. */
@JeiPlugin
public final class ThemeliosJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID = ResourceLocation.fromNamespaceAndPath(ErydonThemelios.MOD_ID, "jei");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerIngredientAliases(IIngredientAliasRegistration registration) {
        for (Block block : ModBlocks.orderedBlocks()) {
            ItemStack stack = new ItemStack(block);
            List<String> aliases = IdAliasSearchVocabulary.terms(stack);
            if (!aliases.isEmpty()) {
                registration.addAliases(VanillaTypes.ITEM_STACK, stack, aliases);
            }
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<ItemStack> orderedStacks = ModBlocks.orderedBlocks().stream().map(ItemStack::new).toList();
        for (ThemeliosJeiInfo page : ThemeliosJeiInfo.values()) {
            List<ItemStack> stacks = orderedStacks.stream()
                    .filter(stack -> page.matches(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()))
                    .toList();
            if (!stacks.isEmpty()) {
                registration.addItemStackInfo(stacks, Component.translatable(page.translationKey()));
            }
        }
    }
}

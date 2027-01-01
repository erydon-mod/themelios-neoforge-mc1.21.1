package com.oliver.erydonthemelios.compat.rei;

import com.oliver.erydonthemelios.ErydonThemelios;
import com.oliver.erydonthemelios.ModBlocks;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.entry.CollapsibleEntryRegistry;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.client.subsets.SubsetsRegistry;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Optional catalogue registration only; no world, tick or rendering hooks. */
@SuppressWarnings("removal")
@me.shedaniel.rei.forge.REIPluginClient
public final class ThemeliosReiClientPlugin implements REIClientPlugin {
    @Override
    public void registerEntries(EntryRegistry registry) {
        registry.removeEntryIf(entry -> entry.getValue() instanceof ItemStack stack
                && stack.getItem() instanceof BlockItem
                && ErydonThemelios.MOD_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace()));
        registry.addEntries(Catalogue.ITEMS.stream()
                .<EntryStack<?>>map(EntryStacks::of)
                .toList());
    }

    @Override
    public void registerCollapsibleEntries(CollapsibleEntryRegistry registry) {
        for (ThemeliosReiGroup group : ThemeliosReiGroup.values()) {
            List<EntryStack<?>> entries = entries(group);
            if (entries.size() > 1) {
                registry.group(ResourceLocation.fromNamespaceAndPath(ErydonThemelios.MOD_ID, "rei_group_" + group.id()), Component.translatable(group.translationKey()), entries);
            }
        }
    }

    @Override
    public void registerSubsets(SubsetsRegistry registry) {
        for (ThemeliosReiGroup group : ThemeliosReiGroup.values()) {
            List<EntryStack<?>> entries = entries(group);
            if (!entries.isEmpty()) {
                registry.registerPathEntries(group.subsetPath(), entries);
            }
        }
    }

    private static List<EntryStack<?>> entries(ThemeliosReiGroup group) {
        return Catalogue.ITEMS.stream()
                .filter(item -> group.matches(BuiltInRegistries.ITEM.getKey(item).getPath()))
                .<EntryStack<?>>map(EntryStacks::of)
                .toList();
    }

    // Registry items are fixed after startup. Reuse the creative ordering without
    // retaining REI stacks or resource-dependent render data across reloads.
    private static final class Catalogue {
        private static final List<Item> ITEMS = ModBlocks.orderedBlocks().stream().map(Block::asItem).toList();
    }
}

package com.oliver.erydonthemelios.compat.emi;

import com.oliver.erydonthemelios.ErydonThemelios;
import com.oliver.erydonthemelios.ModBlocks;
import com.oliver.erydonthemelios.client.migration.IdAliasSearchVocabulary;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Supplies generated old/current names and IDs to EMI search. */
@dev.emi.emi.api.EmiEntrypoint
public final class ThemeliosEmiPlugin implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        int termCount = 0;
        for (Block block : ModBlocks.orderedBlocks()) {
            ItemStack stack = new ItemStack(block);
            List<String> terms = IdAliasSearchVocabulary.terms(stack);
            if (terms.isEmpty()) continue;
            EmiStack ingredient = EmiStack.of(stack);
            for (String term : terms) {
                registry.addAlias(ingredient, Component.literal(term));
                termCount++;
            }
        }
        ErydonThemelios.LOGGER.info("[id-migration][emi] Registered {} Themelios search terms.", termCount);
    }
}

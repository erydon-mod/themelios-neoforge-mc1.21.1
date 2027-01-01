package com.oliver.erydonthemelios.item;

import com.oliver.erydonthemelios.ErydonThemelios;
import com.oliver.erydonthemelios.client.migration.IdAliasSearchVocabulary;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Keeps player placement help separate from the vocabulary used to index creative search. */
public final class ThemeliosBlockItem extends BlockItem {
    public ThemeliosBlockItem(Block block, Item.Properties settings) {
        super(block, settings);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                              List<Component> tooltip, TooltipFlag type) {
        super.appendHoverText(stack, context, tooltip, type);
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null || !ErydonThemelios.MOD_ID.equals(itemId.getNamespace())) {
            return;
        }
        if (!type.isCreative()) {
            addPlacementHelp(itemId.getPath(), tooltip);
            return;
        }
        for (String term : IdAliasSearchVocabulary.terms(itemId)) {
            tooltip.add(Component.literal(term));
        }
    }

    private static void addPlacementHelp(String path, List<Component> tooltip) {
        if (path.endsWith("_block")) hint(tooltip, "block");
        else if (path.endsWith("_slab")) hint(tooltip, "slab");
        else if (path.endsWith("_stairs")) hint(tooltip, "stairs");
        else if (path.endsWith("_wall")) hint(tooltip, "wall");
        else if (path.endsWith("_cylinder_small")) hint(tooltip, "cylinder_small");
        else if (path.endsWith("_cylinder_large")) hint(tooltip, "cylinder_large");
        else if (path.endsWith("_cornice_small") || path.endsWith("_cornice_large")) {
            hint(tooltip, "cornice");
            hint(tooltip, "corner");
        } else {
            if (path.endsWith("_layer")) hint(tooltip, "layer");
            else if (path.endsWith("_layer_vertical")) hint(tooltip, "layer_vertical");
            else if (path.endsWith("_slice_horizontal")) hint(tooltip, "slice_horizontal");
            else if (path.endsWith("_slice_vertical")) hint(tooltip, "slice_vertical");
            else if (path.endsWith("_post")) hint(tooltip, "post");
            else return;
            hint(tooltip, "thicken");
            hint(tooltip, "sneak");
        }
    }

    private static void hint(List<Component> tooltip, String key) {
        tooltip.add(Component.translatable("tooltip.themelios." + key).withStyle(ChatFormatting.GRAY));
    }
}

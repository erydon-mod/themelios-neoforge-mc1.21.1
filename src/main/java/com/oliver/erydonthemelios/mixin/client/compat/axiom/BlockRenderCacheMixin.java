package com.oliver.erydonthemelios.mixin.client.compat.axiom;

import com.oliver.erydonthemelios.ErydonThemelios;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the inventory view and grout in the palette. Axiom still handles explicit state previews. */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.render.BlockRenderCache", remap = false)
public abstract class BlockRenderCacheMixin {
    @Inject(method = "shouldRenderAsItem", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void themelios$useInventoryIcon(BlockState state, ItemStack stack,
                                                    CallbackInfoReturnable<Boolean> result) {
        if (!stack.isEmpty() && ErydonThemelios.MOD_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace())) {
            result.setReturnValue(true);
        }
    }
}

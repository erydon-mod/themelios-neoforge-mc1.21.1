package com.oliver.erydonthemelios.mixin.client;

import com.oliver.erydonthemelios.client.finish.ThemeliosStoneFinishLabelsPack;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import java.util.List;

@Mixin(MultiPackResourceManager.class)
abstract class StoneFinishResourceManagerMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PackResources> themelios$stoneFinishLabels(List<PackResources> packs,
                                                                PackType type, List<PackResources> original) {
        return ThemeliosStoneFinishLabelsPack.append(type, packs);
    }
}

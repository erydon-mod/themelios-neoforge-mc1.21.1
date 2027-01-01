package com.oliver.erydonthemelios.mixin.client.texturealias;

import com.oliver.erydonthemelios.client.texturealias.CollectionResourcePackCompatibility;
import com.oliver.erydonthemelios.client.texturealias.CollectionPackProfile;
import com.oliver.erydonthemelios.client.texturealias.FamilyTextureAliasCoordinator;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Pack.class, priority = 900)
abstract class ResourcePackProfileMixin implements CollectionPackProfile {
    @Shadow @Final private Pack.ResourcesSupplier resources;
    @Shadow @Final private net.minecraft.server.packs.PackLocationInfo location;
    @Shadow @Final private Pack.Metadata metadata;

    @Unique private CollectionResourcePackCompatibility.Report themelios$collectionReport;

    @Override
    public synchronized CollectionResourcePackCompatibility.Report erydon$collectionStatus() {
        if (themelios$collectionReport == null) {
            Pack profile = (Pack) (Object) this;
            // Read only the small marker through the raw factory: no alias wrapping/hash preload.
            try (PackResources raw = resources.openPrimary(location)) {
                themelios$collectionReport = CollectionResourcePackCompatibility.inspect(
                        profile.getId(), metadata.description().getString(), raw);
            } catch (RuntimeException exception) {
                themelios$collectionReport = CollectionResourcePackCompatibility.unavailable(
                        profile.getId(), metadata.description().getString());
            }
        }
        return themelios$collectionReport;
    }

    @Inject(method = "getCompatibility", at = @At("HEAD"), cancellable = true)
    private void themelios$markIncompatibleCollectionPack(CallbackInfoReturnable<PackCompatibility> callback) {
        if (FamilyTextureAliasCoordinator.isLeader() && erydon$collectionStatus().rejected()) {
            callback.setReturnValue(PackCompatibility.TOO_OLD);
        }
    }

    @Inject(method = "getDescription", at = @At("RETURN"), cancellable = true)
    private void themelios$explainIncompatibleCollectionPack(CallbackInfoReturnable<Component> callback) {
        if (!FamilyTextureAliasCoordinator.isLeader()) return;
        var status = erydon$collectionStatus();
        if (status.rejected()) {
            callback.setReturnValue(callback.getReturnValue().copy().append("\n")
                    .append(Component.translatable(status.reason().translationKey()).withStyle(ChatFormatting.RED)));
        }
    }

    @Inject(method = "open", at = @At("HEAD"))
    private void themelios$invalidateCollectionStatus(CallbackInfoReturnable<PackResources> callback) {
        synchronized (this) {
            // Run before any family RETURN callback can cancel later injections.
            themelios$collectionReport = null;
        }
    }

    @Inject(method = "open", at = @At("RETURN"), cancellable = true)
    private void themelios$wrapExactTextureAliasPack(
            CallbackInfoReturnable<PackResources> info
    ) {
        if (!FamilyTextureAliasCoordinator.isLeader()) {
            return;
        }

        PackResources original = info.getReturnValue();
        Pack profile = (Pack) (Object) this;
        var status = CollectionResourcePackCompatibility.inspect(profile.getId(), metadata.description().getString(), original);
        synchronized (this) {
            // A resource reload may reuse the profile after its pack files changed.
            themelios$collectionReport = status;
        }
        PackResources pack = CollectionResourcePackCompatibility.disableIfLegacy(profile.getId(), original, status);
        PackResources wrapped =
                FamilyTextureAliasCoordinator.wrapFamilyNamespaces(pack);
        if (wrapped != pack) {
            info.setReturnValue(wrapped);
        } else if (pack != original) {
            info.setReturnValue(pack);
        }
    }
}

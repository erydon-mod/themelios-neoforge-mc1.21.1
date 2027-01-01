package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.ErydonThemelios;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class SynapheiaModelLoadingPlugin
        implements PreparableModelLoadingPlugin<SynapheiaManifest.Prepared> {
    private static final ResourceLocation CTM_PHASE = ResourceLocation.fromNamespaceAndPath(ErydonThemelios.MOD_ID, "synapheia_ctm");

    public static void register() {
        PreparableModelLoadingPlugin.register(SynapheiaModelLoadingPlugin::load,
                new SynapheiaModelLoadingPlugin());
    }

    /** Only placed Themelios models with active rules belong to Synapheia. */
    public static boolean ownsCtmModel(ModelResourceLocation modelId) {
        if (modelId == null || "inventory".equals(modelId.getVariant())
                || !ErydonThemelios.MOD_ID.equals(modelId.id().getNamespace())) {
            return false;
        }
        return !SynapheiaService.current().rulesFor(modelId.id()).isEmpty();
    }

    public static CompletableFuture<SynapheiaManifest.Prepared> load(ResourceManager manager, Executor executor) {
        long startedNanos = System.nanoTime();
        SynapheiaMetrics.event("resource_reload_phase", SynapheiaMode.SYNAPHEIA, 0L, fields(
                "phase", "ctm_rule_prepare", "state", "start", "duration_ns", 0L
        ));
        return CompletableFuture.supplyAsync(() -> {
            try {
                SynapheiaManifest.Prepared prepared = SynapheiaManifest.load(manager);
                return prepared.withDuration(System.nanoTime() - startedNanos);
            } catch (RuntimeException exception) {
                String reason = exception.getMessage() == null || exception.getMessage().isBlank()
                        ? exception.getClass().getSimpleName()
                        : exception.getMessage();
                SynapheiaMetrics.event("ctm_rule_parsed", SynapheiaMode.SYNAPHEIA, 0L, fields(
                        "rule_id", "<active-resource-stack>", "method", "unknown", "status", "rejected",
                        "reason", reason
                ));
                ErydonThemelios.LOGGER.error("[{}] Synapheia cannot load the active CTM rules: {}", ErydonThemelios.MOD_ID, reason);
                throw exception;
            }
        }, executor);
    }

    @Override
    public void onInitializeModelLoader(SynapheiaManifest.Prepared prepared,
                                        ModelLoadingPlugin.Context pluginContext) {
        SynapheiaService.Snapshot snapshot = SynapheiaService.publish(prepared);
        var meshes = new StoneMeshModel.Loader();
        pluginContext.modifyModelAfterBake().register(CTM_PHASE, (model, context) -> {
            model = CylinderCapGeometry.repair(context.resourceId() != null
                    ? context.resourceId() : context.topLevelId() == null ? null : context.topLevelId().id(), model);
            ModelResourceLocation id = context.topLevelId();
            if (id != null) model = meshes.apply(id.id(), model, "inventory".equals(id.getVariant()));
            return wrapModel(id, model, snapshot);
        });
    }

    static BakedModel wrapModel(ModelResourceLocation modelId, BakedModel model, SynapheiaService.Snapshot snapshot) {
        if (model == null || modelId == null || !ErydonThemelios.MOD_ID.equals(modelId.id().getNamespace())) {
            return model;
        }
        ResourceLocation blockId = modelId.id();
        if ("inventory".equals(modelId.getVariant())) {
            model = StoneInventoryModel.fit(blockId.getPath(), model);
            var groutRule = snapshot.groutRuleFor(blockId);
            return groutRule == null ? model : new SynapheiaGroutPreviewModel(model, groutRule);
        }
        return snapshot.rulesFor(blockId).isEmpty() ? model
                : new SynapheiaRepeatBakedModel(model, modelId, blockId, snapshot);
    }

    private static Map<String, Object> fields(Object... entries) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            fields.put((String) entries[index], entries[index + 1]);
        }
        return fields;
    }
}

package com.oliver.erydonthemelios.client.model;

import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class StoneInventoryModelTest {
    @Test
    void stockViewsCentreEachShapeAndPreserveNonGuiTransforms() {
        for (String shape : List.of("block", "slab", "layer", "layer_vertical", "slice_horizontal",
                "slice_vertical", "post", "stairs", "wall", "cylinder_small", "cylinder_large",
                "cornice_small", "cornice_large", "herringbone_grout_layer", "herringbone_grout_layer_vertical",
                "tiled_cylinder_small", "aged_tiled_layer", "guilloche_silver_block")) {
            String path = "glacium_" + shape;
            var model = read(ResourceLocation.fromNamespaceAndPath("themelios", "item/" + path));
            model.resolveParents(StoneInventoryModelTest::read);
            var original = model.getTransforms();
            var source = new SimpleBakedModel(List.of(), Map.of(), true, true, false, null, original, null);
            var result = StoneInventoryModel.fit(path, source);
            assertInstanceOf(StoneInventoryModel.class, result, path);
            assertTrue(result.usesBlockLight(), path);
            var fitted = result.getTransforms();
            assertSame(original.moddedTransforms, fitted.moddedTransforms);
            // A static item model needs no stack or bootstrapped item registry.
            assertSame(result, result.getRenderPasses(null, false).getFirst(), path);
            PoseStack applied = new PoseStack();
            PoseStack expected = new PoseStack();
            fitted.gui.apply(false, expected);
            assertSame(result, result.applyTransform(ItemDisplayContext.GUI, applied, false), path);
            assertEquals(expected.last().pose(), applied.last().pose(), path);
            for (var mode : ItemDisplayContext.values()) {
                if (mode != ItemDisplayContext.GUI) {
                    assertSame(original.getTransform(mode), fitted.getTransform(mode), path + " " + mode);
                }
            }
            int yaw = shape.startsWith("cornice_") ? 45 : shape.equals("stairs") ? 135 : 225;
            assertEquals(new Vector3f(30, yaw, 0), fitted.gui.rotation, path);
            checkBounds(path, model, fitted);
        }
    }

    @Test
    void leavesCustomDisplayAndOtherItemsAlone() {
        var custom = new SimpleBakedModel(List.of(), Map.of(), true, true, false, null, ItemTransforms.NO_TRANSFORMS, null);
        assertSame(custom, StoneInventoryModel.fit("glacium_block", custom));
        assertSame(custom, StoneInventoryModel.fit("emblem", custom));

        // ItemTransform.equals omits NeoForge's additional right rotation.
        var t = ItemTransform.NO_TRANSFORM;
        var gui = new ItemTransform(new Vector3f(30, 225, 0), new Vector3f(), new Vector3f(0.625F),
                new Vector3f(0, 90, 0));
        var display = new ItemTransforms(t, t, t, t, t, gui, t, t);
        var rotated = new SimpleBakedModel(List.of(), Map.of(), true, true, false, null, display, null);
        assertSame(rotated, StoneInventoryModel.fit("glacium_block", rotated));
    }

    private static void checkBounds(String path, BlockModel model, ItemTransforms fitted) {
        var stack = new PoseStack();
        fitted.gui.apply(false, stack);
        var min = new Vector3f(Float.POSITIVE_INFINITY);
        var max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (var e : model.getElements()) {
            for (int corner = 0; corner < 8; corner++) {
                var p = new Vector3f((corner & 1) == 0 ? e.from.x : e.to.x, (corner & 2) == 0 ? e.from.y : e.to.y,
                        (corner & 4) == 0 ? e.from.z : e.to.z).div(16);
                if (e.rotation != null && e.rotation.angle() != 0) {
                    assertEquals(Direction.Axis.Y, e.rotation.axis(), path);
                    assertFalse(e.rotation.rescale(), path);
                    p.sub(e.rotation.origin()).rotateY((float) Math.toRadians(e.rotation.angle())).add(e.rotation.origin());
                }
                stack.last().pose().transformPosition(p.sub(0.5F, 0.5F, 0.5F));
                min.min(p);
                max.max(p);
            }
        }
        assertEquals(0, (min.x + max.x) / 2, 0.001, path);
        assertEquals(0, (min.y + max.y) / 2, 0.001, path);
        float span = Math.max(max.x - min.x, max.y - min.y);
        assertTrue(span >= 0.85F && span <= 0.90F, path + " span " + span);
    }

    private static BlockModel read(ResourceLocation id) {
        var file = "assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json";
        var input = StoneInventoryModelTest.class.getClassLoader().getResourceAsStream(file);
        assertNotNull(input, file);
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return BlockModel.fromStream(reader);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

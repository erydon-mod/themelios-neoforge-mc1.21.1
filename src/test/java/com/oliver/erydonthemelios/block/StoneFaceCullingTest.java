package com.oliver.erydonthemelios.block;

import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StoneFaceCullingTest {
    @Test
    void upperLayerTemplatesMatchTheUpperCollisionBox() throws IOException {
        // Both mods resolve these parents in the same namespace, in either pack order.
        Path root = Path.of("src/main/resources/assets/erydon/models/block/layer/layer");
        for (int height = 2; height < 16; height += 2) {
            var path = root.resolve("layer_top_height" + height + ".json");
            var model = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            var box = model.getAsJsonArray("elements").get(0).getAsJsonObject();
            assertEquals(16 - height, box.getAsJsonArray("from").get(1).getAsInt());
            assertEquals(16, box.getAsJsonArray("to").get(1).getAsInt());
            var faces = box.getAsJsonObject("faces");
            for (Direction side : Direction.values()) {
                String key = side.getSerializedName();
                var face = faces.getAsJsonObject(key);
                assertEquals(side != Direction.DOWN, face.has("cullface"));
                if (face.has("cullface")) assertEquals(key, face.get("cullface").getAsString());
            }
        }
    }

    @Test
    void everyCuboidJoinMatchesMinecraftFaceCoverage() {
        List<VoxelShape> shapes = new ArrayList<>();
        for (int depth = 1; depth <= 8; depth++) {
            double d = depth / 8.0;
            double inset = (1 - d) / 2;
            // All three post axes.
            shapes.add(Shapes.box(inset, 0, inset, 1-inset, 1, 1-inset));
            shapes.add(Shapes.box(0, inset, inset, 1, 1-inset, 1-inset));
            shapes.add(Shapes.box(inset, inset, 0, 1-inset, 1-inset, 1));
            for (double x : new double[]{0, 1-d}) {
                // Horizontal and vertical layers (including half slabs).
                shapes.add(Shapes.box(x, 0, 0, x+d, 1, 1));
                shapes.add(Shapes.box(0, x, 0, 1, x+d, 1));
                shapes.add(Shapes.box(0, 0, x, 1, 1, x+d));
                for (double z : new double[]{0, 1-d}) {
                    // Vertical and horizontal slices at each corner.
                    shapes.add(Shapes.box(x, 0, z, x+d, 1, z+d));
                    shapes.add(Shapes.box(x, z, 0, x+d, z+d, 1));
                    shapes.add(Shapes.box(0, x, z, 1, x+d, z+d));
                }
            }
        }
        for (VoxelShape from : shapes) {
            for (VoxelShape to : shapes) {
                for (Direction side : Direction.values()) {
                    assertEquals(Shapes.blockOccudes(from, to, side),
                            StoneFaceCulling.covered(from, to, side),
                            () -> from + " facing " + side + " against " + to);
                }
            }
        }
    }
}

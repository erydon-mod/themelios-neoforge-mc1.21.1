package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.client.model.SpiralStairCtmGeometry.Vertex;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class SynapheiaCellGeometryTest {
    @Test
    void directProjectionAndFallbackMatchTheFullSplitterExactly() {
        Random random = new Random(10731);
        for (Direction face : Direction.values()) {
            for (int sample = 0; sample < 512; sample++) {
                float start = switch (sample % 8) {
                    case 0 -> 0.0F;
                    case 1 -> -0.0005F;
                    case 2 -> -0.0011F;
                    case 3 -> -1.0F;
                    case 4 -> 1.0F;
                    default -> random.nextFloat() / 4;
                };
                float end = switch (sample % 8) {
                    case 0 -> 1.0F;
                    case 1 -> 1.0005F;
                    case 2 -> 1.0011F;
                    case 3 -> 0.0F;
                    case 4 -> 2.0F;
                    default -> 1.0F - random.nextFloat() / 4;
                };
                Vertex a = vertex(face, start, start, 0);
                Vertex b = vertex(face, start, end, 1);
                Vertex c = vertex(face, end, end, 2);
                Vertex d = vertex(face, end, start, 3);
                List<Vertex> vertices = switch (sample % 7) {
                    case 0 -> List.of(a, b, c, a); // padded triangle
                    case 1 -> List.of(a, a, b, b);
                    case 2 -> List.of(a, d, c, b);
                    case 3 -> List.of(a, b, vertex(face, start + 0.0000005F, end, 2), d);
                    case 4 -> List.of(a, b, vertex(face, end, random.nextFloat(), 2), d);
                    default -> List.of(a, b, c, d);
                };
                assertEquals(SpiralStairCtmGeometry.split(face, vertices),
                        SynapheiaCellGeometry.split(face, vertices));
            }
        }
    }

    private static Vertex vertex(Direction face, float s, float t, int index) {
        float depth = 0.25F * index;
        float x = face.getAxis() == Direction.Axis.X ? depth : s;
        float y = face.getAxis() == Direction.Axis.Y ? depth : t;
        float z = switch (face.getAxis()) {
            case X -> s;
            case Y -> t;
            case Z -> depth;
        };
        return new Vertex(x, y, z, 0xff204060 + index, 16 * index, index % 2 == 0,
                0.0F, 1.0F, 0.0F, 0.25F + depth, 0.75F - depth);
    }
}

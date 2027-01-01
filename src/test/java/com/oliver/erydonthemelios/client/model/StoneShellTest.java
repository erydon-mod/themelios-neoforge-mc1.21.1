package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.client.model.StoneShell.Face;
import com.oliver.erydonthemelios.client.model.StoneShell.Family;
import com.oliver.erydonthemelios.client.model.StoneShell.Neighbour;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.EnumMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class StoneShellTest {
    @Test
    void everyTemplateIsAnExactOnceCoveredExterior() {
        var counts = new EnumMap<Family, Integer>(Family.class);
        for (var entry : StoneShell.TEMPLATES.entrySet()) {
            StoneShell shell = entry.getValue();
            counts.merge(shell.family, 1, Integer::sum);
            assertSame(shell, StoneShell.match(entry.getKey()));
            var check = new Exterior();
            check.fill(shell, 0, 0);
            check.draw(shell.exposed, 0, 0);
            check.verify();
        }
        assertEquals(24, counts.get(Family.STAIR));
        assertEquals(160, counts.get(Family.WALL));
        assertEquals(1, counts.get(Family.WALL_ITEM));
        assertEquals(16, counts.get(Family.CORNICE));
    }

    @Test
    void pairedCornicesChooseTheSameOwnerFromBothBlocksIncludingDiagonals() {
        var profiles = StoneShell.TEMPLATES.values().stream().filter(s -> s.family == Family.CORNICE).toList();
        int pairs = 0;
        for (var a : profiles) for (var b : profiles) {
            if (a.boxes.get(0).y0() != b.boxes.get(0).y0()) continue;
            for (int[] offset : new int[][]{{1, 0}, {0, 1}, {1, 1}, {1, -1}}) {
                int x = offset[0], z = offset[1];
                var check = new Exterior();
                check.fill(a, 0, 0);
                check.fill(b, x, z);
                check.draw(a.mesh(List.of(new Neighbour(x, z, b))), 0, 0);
                check.draw(b.mesh(List.of(new Neighbour(-x, -z, a))), x, z);
                check.verify();
                pairs++;
            }
        }
        assertEquals(512, pairs);
    }

    // Independently rasterize the original volumes on the exact authoring grid.
    // Each outward unit square must be present once, with no concealed fragments.
    private static final class Exterior {
        private static final int[] STRIDE = {0, 1, 66, 66 * 18};
        private final BitSet volume = new BitSet();
        private final BitSet drawn = new BitSet();

        private int index(int x, int y, int z) {
            return (x + 25) + (y + 1) * STRIDE[2] + (z + 25) * STRIDE[3];
        }

        void fill(StoneShell shell, int dx, int dz) {
            for (var box : shell.boxes) {
                var b = box.move(16 * dx, 16 * dz);
                for (int z = b.z0(); z < b.z1(); z++) for (int y = b.y0(); y < b.y1(); y++) {
                    volume.set(index(b.x0(), y, z), index(b.x1(), y, z));
                }
            }
        }

        void draw(List<Face> faces, int dx, int dz) {
            for (var f : faces) {
                int n = Math.abs(f.normal()), a = n % 3 + 1, b = (n + 1) % 3 + 1;
                int area = (f.coordinate(1, a) - f.coordinate(0, a)) * (f.coordinate(2, b) - f.coordinate(0, b))
                        - (f.coordinate(1, b) - f.coordinate(0, b)) * (f.coordinate(2, a) - f.coordinate(0, a));
                assertTrue(area * f.normal() > 0, "Degenerate or reversed quad");
                assertEquals(Math.floorDiv(f.u0(), 16), Math.floorDiv(f.u1() - 1, 16));
                assertEquals(Math.floorDiv(f.v0(), 16), Math.floorDiv(f.v1() - 1, 16));
                int origin = index(16 * dx, 0, 16 * dz) + STRIDE[n] * (f.plane() - (f.normal() > 0 ? 1 : 0));
                for (int u = f.u0(); u < f.u1(); u++) for (int v = f.v0(); v < f.v1(); v++) {
                    int voxel = origin + STRIDE[a] * u + STRIDE[b] * v;
                    int slot = voxel * 7 + f.normal() + 3;
                    if (drawn.get(slot)) fail("Overlapping fragments at " + f);
                    drawn.set(slot);
                }
            }
        }

        void verify() {
            for (int i = volume.nextSetBit(0); i >= 0; i = volume.nextSetBit(i + 1)) {
                for (int n = -3; n <= 3; n++) {
                    if (n == 0 || volume.get(i + Integer.signum(n) * STRIDE[Math.abs(n)])) continue;
                    int slot = i * 7 + n + 3;
                    if (!drawn.get(slot)) fail("Uncovered exterior at " + i + " normal " + n);
                    drawn.clear(slot);
                }
            }
            assertTrue(drawn.isEmpty(), "Internal or misplaced fragments");
        }
    }
}

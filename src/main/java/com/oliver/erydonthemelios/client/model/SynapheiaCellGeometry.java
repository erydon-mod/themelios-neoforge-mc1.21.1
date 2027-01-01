package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.client.model.SpiralStairCtmGeometry.CellVertex;
import com.oliver.erydonthemelios.client.model.SpiralStairCtmGeometry.Fragment;
import com.oliver.erydonthemelios.client.model.SpiralStairCtmGeometry.Vertex;
import net.minecraft.core.Direction;

import java.util.List;

/** Avoid the four clipping passes when they would leave the original quad intact. */
final class SynapheiaCellGeometry {
    private SynapheiaCellGeometry() { }

    static List<Fragment> split(Direction face, List<Vertex> vertices) {
        if (face != null && vertices.size() == 4) {
            CellVertex a = project(face, vertices.get(0));
            CellVertex b = project(face, vertices.get(1));
            CellVertex c = project(face, vertices.get(2));
            CellVertex d = project(face, vertices.get(3));
            // Do not bypass the splitter's duplicate removal, triangle padding or
            // area test. It also owns all overhangs and nonzero world-cell offsets.
            if (a != null && b != null && c != null && d != null
                    && distinct(a, b) && distinct(b, c) && distinct(c, d) && distinct(d, a)
                    && Math.abs(cross(a, b) + cross(b, c) + cross(c, d) + cross(d, a)) > 1.0e-6) {
                return List.of(new Fragment(0, 0, List.of(a, b, c, d)));
            }
        }
        return SpiralStairCtmGeometry.split(face, vertices);
    }

    private static CellVertex project(Direction face, Vertex vertex) {
        float s = SpiralStairCtmGeometry.snapToCell(face.getAxis() == Direction.Axis.X ? vertex.z() : vertex.x());
        float t = SpiralStairCtmGeometry.snapToCell(face.getAxis() == Direction.Axis.Y ? vertex.z() : vertex.y());
        return s >= 0 && s <= 1 && t >= 0 && t <= 1 ? new CellVertex(vertex, s, t) : null;
    }

    private static boolean distinct(CellVertex a, CellVertex b) {
        return Math.abs(a.localS() - b.localS()) > SpiralStairCtmGeometry.RANGE_EPSILON
                || Math.abs(a.localT() - b.localT()) > SpiralStairCtmGeometry.RANGE_EPSILON;
    }

    private static double cross(CellVertex a, CellVertex b) {
        return (double) a.localS() * b.localT() - (double) b.localS() * a.localT();
    }
}

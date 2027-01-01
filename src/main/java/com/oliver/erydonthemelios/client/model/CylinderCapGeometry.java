package com.oliver.erydonthemelios.client.model;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Welds the two cap fans and outside edges of the eight native strips once at bake time. */
final class CylinderCapGeometry {
    // The authored strips round coincident corners to four decimal model units.
    private static final float CORNER_EPSILON = 0.00001F;

    private CylinderCapGeometry() { }

    static BakedModel repair(ResourceLocation id, BakedModel model) {
        if (!isCylinder(id) || model == null || model.getClass() != SimpleBakedModel.class) return model;
        RandomSource random = RandomSource.create(0);
        List<BakedQuad> sides = model.getQuads(null, null, random);
        if (sides.size() != 32) return model;
        TextureAtlasSprite sprite = sides.get(0).getSprite();
        var up = model.getQuads(null, Direction.UP, random);
        var down = model.getQuads(null, Direction.DOWN, random);
        var top = strips(up, Direction.UP, sprite);
        var bottom = strips(down, Direction.DOWN, sprite);
        List<Point> ring = ring(top);
        if (ring.isEmpty() || !matches(top, ring) || !matches(bottom, ring)) return model;
        // Same shape and size as the packaged masters. Leave adapted radii alone.
        float apothem = (id.getPath().endsWith("small") ? 3.99375F : 7.9875F) / 16;
        if (Math.abs(0.5F - apothem - ring.get(0).x) > CORNER_EPSILON) return model;
        var wall = weld(sides, ring, sprite);
        if (wall.size() != 16) return model;
        Map<Direction, List<BakedQuad>> faces = new EnumMap<>(Direction.class);
        for (Direction face : Direction.values()) {
            if (face.getAxis() == Direction.Axis.Y) {
                faces.put(face, cap(face == Direction.UP ? up.get(0) : down.get(0), face, ring));
            } else {
                if (!model.getQuads(null, face, random).isEmpty()) return model;
                faces.put(face, List.of());
            }
        }
        return new SimpleBakedModel(wall, faces,
                model.useAmbientOcclusion(), model.usesBlockLight(), model.isGui3d(),
                model.getParticleIcon(), model.getTransforms(), model.getOverrides());
    }

    static boolean isCylinder(ResourceLocation id) {
        if (id == null) return false;
        String path = id.getPath();
        return (path.endsWith("cylinder_small") || path.endsWith("cylinder_large"))
                && ("themelios".equals(id.getNamespace())
                || ("erydon".equals(id.getNamespace()) && path.startsWith("block/cylinder/")));
    }

    private static boolean compatible(BakedQuad quad, TextureAtlasSprite sprite) {
        int[] data = quad.getVertices();
        if (sprite == null || quad.getSprite() != sprite || data.length != 32
                || quad.getTintIndex() != -1 || !quad.isShade() || !quad.hasAmbientOcclusion()) return false;
        for (int i = 0; i < 32; i += 8) {
            if (data[i + 3] != -1 || data[i + 6] != 0) return false;
        }
        return true;
    }

    private static List<List<Point>> strips(List<BakedQuad> source, Direction face, TextureAtlasSprite sprite) {
        if (source.size() != 8) return List.of();
        List<List<Point>> polygons = new ArrayList<>();
        float height = face == Direction.UP ? 1.0F : 0.0F;
        for (BakedQuad quad : source) {
            if (quad.getDirection() != face || !compatible(quad, sprite)) return List.of();
            int[] data = quad.getVertices();
            List<Point> polygon = new ArrayList<>();
            for (int offset = 0; offset < 32; offset += 8) {
                float y = Float.intBitsToFloat(data[offset + 1]);
                if (!Float.isFinite(y) || Math.abs(y - height) > CORNER_EPSILON) return List.of();
                polygon.add(new Point(Float.intBitsToFloat(data[offset]),
                        Float.intBitsToFloat(data[offset + 2])));
            }
            polygons.add(polygon);
        }
        return polygons;
    }

    private static int corner(Point point, List<Point> ring) {
        for (int i = 0; i < ring.size(); i++) {
            if (point.distanceSquared(ring.get(i)) < CORNER_EPSILON * CORNER_EPSILON) return i;
        }
        return -1;
    }

    private static boolean matches(List<List<Point>> strips, List<Point> ring) {
        if (strips.size() != 8) return false;
        var footprints = new HashSet<Integer>();
        for (var strip : strips) {
            int mask = 0;
            for (Point point : strip) {
                int index = corner(point, ring);
                if (index < 0) return false;
                mask |= 1 << index;
            }
            footprints.add(mask);
        }
        // Each rectangle spans two opposite edges of the 16-gon.
        for (int i = 0; i < 8; i++) {
            int edge = 1 << i | 1 << ((i + 1) % 8);
            if (!footprints.contains(edge | edge << 8)) return false;
        }
        return true;
    }

    private static List<BakedQuad> weld(List<BakedQuad> source, List<Point> ring, TextureAtlasSprite sprite) {
        var result = new ArrayList<BakedQuad>(16);
        var spans = new HashSet<Integer>();
        for (var quad : source) {
            if (!compatible(quad, sprite) || quad.getDirection().getAxis() == Direction.Axis.Y) return List.of();
            int[] data = quad.getVertices().clone();
            int low = 0, high = 0;
            for (int offset = 0; offset < 32; offset += 8) {
                int index = corner(new Point(Float.intBitsToFloat(data[offset]),
                        Float.intBitsToFloat(data[offset + 2])), ring);
                if (index < 0) return List.of();
                float y = Float.intBitsToFloat(data[offset + 1]);
                if (Math.abs(y) < CORNER_EPSILON) low |= 1 << index;
                else if (Math.abs(y - 1) < CORNER_EPSILON) high |= 1 << index;
                else return List.of();
                data[offset] = Float.floatToRawIntBits(ring.get(index).x);
                data[offset + 1] = Float.floatToRawIntBits(y < 0.5F ? 0 : 1);
                data[offset + 2] = Float.floatToRawIntBits(ring.get(index).z);
            }
            if (low != high || Integer.bitCount(low) != 2 || !spans.add(low)) return List.of();
            int gap = 31 - Integer.numberOfLeadingZeros(low) - Integer.numberOfTrailingZeros(low);
            if (gap == 7 || gap == 9) continue; // A chord inside the solid.
            if (gap != 1 && gap != 15) return List.of();
            result.add(new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), sprite, quad.isShade()));
        }
        return List.copyOf(result);
    }

    private static List<BakedQuad> cap(BakedQuad first, Direction face, List<Point> ring) {
        float height = face == Direction.UP ? 1.0F : 0.0F;
        List<BakedQuad> result = new ArrayList<>(8);
        TextureAtlasSprite sprite = first.getSprite();
        for (List<Point> cap : fan(ring, face == Direction.UP)) {
            int[] data = first.getVertices().clone();
            for (int vertex = 0; vertex < 4; vertex++) {
                Point point = cap.get(vertex);
                int offset = vertex * 8;
                data[offset] = Float.floatToRawIntBits(point.x());
                data[offset + 1] = Float.floatToRawIntBits(height);
                data[offset + 2] = Float.floatToRawIntBits(point.z());
                // One block-space projection for the entire cap; never shrink each patch.
                data[offset + 4] = Float.floatToRawIntBits(sprite.getU0()
                        + point.x() * (sprite.getU1() - sprite.getU0()));
                data[offset + 5] = Float.floatToRawIntBits(sprite.getV0()
                        + (face == Direction.UP ? point.z() : 1.0F - point.z()) * (sprite.getV1() - sprite.getV0()));
            }
            result.add(new BakedQuad(data, first.getTintIndex(), face, sprite, first.isShade()));
        }
        return List.copyOf(result);
    }

    static List<List<Point>> retile(List<List<Point>> polygons, boolean up) {
        var ring = ring(polygons);
        return ring.isEmpty() ? List.of() : fan(ring, up);
    }

    private static List<Point> ring(List<List<Point>> polygons) {
        List<Point> corners = new ArrayList<>();
        for (List<Point> polygon : polygons) {
            for (Point point : polygon) {
                if (!Float.isFinite(point.x()) || !Float.isFinite(point.z())
                        || point.x() < 0 || point.x() > 1 || point.z() < 0 || point.z() > 1) {
                    return List.of();
                }
                if (point.distanceSquared(new Point(0.5F, 0.5F)) < CORNER_EPSILON * CORNER_EPSILON) {
                    continue;
                }
                if (corners.stream().noneMatch(other ->
                        other.distanceSquared(point) < CORNER_EPSILON * CORNER_EPSILON)) {
                    corners.add(point);
                }
            }
        }
        // Leave third-party replacement geometry alone when it is not the authored 16-gon.
        if (corners.size() != 16) return List.of();
        corners.sort(Comparator.comparingDouble(point ->
                Math.atan2(point.z() - 0.5, point.x() - 0.5)));
        float radiusSquared = corners.get(0).distanceSquared(new Point(0.5F, 0.5F));
        for (int index = 0; index < 16; index++) {
            Point point = corners.get(index);
            Point next = corners.get((index + 1) % 16);
            double turn = Math.atan2(
                    (point.x() - 0.5) * (next.z() - 0.5) - (point.z() - 0.5) * (next.x() - 0.5),
                    (point.x() - 0.5) * (next.x() - 0.5) + (point.z() - 0.5) * (next.z() - 0.5));
            if (Math.abs(point.distanceSquared(new Point(0.5F, 0.5F)) - radiusSquared) > CORNER_EPSILON
                    || Math.abs(turn - Math.PI / 8) > 0.001) return List.of();
        }
        return corners;
    }

    private static List<List<Point>> fan(List<Point> corners, boolean up) {
        List<List<Point>> result = new ArrayList<>(8);
        Point centre = new Point(0.5F, 0.5F);
        for (int index = 0; index < 16; index += 2) {
            Point a = corners.get(index);
            Point b = corners.get((index + 1) % 16);
            Point c = corners.get((index + 2) % 16);
            result.add(up ? List.of(centre, c, b, a) : List.of(centre, a, b, c));
        }
        return List.copyOf(result);
    }

    record Point(float x, float z) {
        float distanceSquared(Point other) {
            float dx = x - other.x;
            float dz = z - other.z;
            return dx * dx + dz * dz;
        }
    }
}

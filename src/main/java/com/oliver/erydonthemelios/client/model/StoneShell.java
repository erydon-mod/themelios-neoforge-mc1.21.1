package com.oliver.erydonthemelios.client.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Exact geometry shared across all the stone finishes. Coordinates are sixteenths of a
 * block. A signed axis (1, 2, 3 for +X, +Y, +Z) names the normal. The other axes follow
 * in cyclic order so positive faces always have the same winding.
 */
final class StoneShell {
    static final int EAST = 1, UP = 2, SOUTH = 3, WEST = -1, DOWN = -2, NORTH = -3;
    enum Family { STAIR, WALL, WALL_ITEM, CORNICE }

    static final Map<Set<Face>, StoneShell> TEMPLATES = templates();

    final Family family;
    final List<Box> boxes;
    final List<Face> exposed;

    private StoneShell(Family family, List<Box> boxes) {
        this.family = family;
        this.boxes = List.copyOf(boxes);
        this.exposed = mesh(List.of());
    }

    // A resource pack may replace the geometry at any level. Match every baked rectangle,
    // including its plane and orientation, after all blockstate rotations and multipart rules.
    static StoneShell match(Set<Face> faces) {
        return TEMPLATES.get(faces);
    }

    private static Map<Set<Face>, StoneShell> templates() {
        var result = new HashMap<Set<Face>, StoneShell>();
        for (int turns = 0; turns < 4; turns++) {
            for (boolean top : List.of(false, true)) {
                Part slab = new Part(new Box(0, 0, 0, 16, 8, 16));
                Part step = new Part(new Box(8, 8, 0, 16, 16, 16), DOWN);
                Part outer = new Part(new Box(8, 8, 8, 16, 16, 16), DOWN);
                Part inner = new Part(new Box(0, 8, 8, 8, 16, 16), DOWN, EAST);
                for (var stair : List.of(List.of(slab, step), List.of(slab, outer), List.of(slab, step, inner))) {
                    var parts = new ArrayList<Part>();
                    for (Part part : stair) parts.add(part.transform(turns, top));
                    add(result, Family.STAIR, parts);
                }
            }

            // Match CorniceBlock.Size. The underside of the upper course covers the
            // contact, so the two lower courses omit their upper faces in the source.
            for (var profile : List.of(
                    List.of(course(1, 10, 13), course(2, 13, 15), course(3, 15, 16)),
                    List.of(course(4, 0, 10), course(6, 10, 14), course(8, 14, 16)))) {
                var parts = new ArrayList<Part>();
                for (Part piece : profile) parts.add(piece.transform(turns, false));
                add(result, Family.CORNICE, parts);
                for (Part piece : profile) parts.add(piece.transform(turns + 1, false));
                add(result, Family.CORNICE, parts);
            }
        }

        Part post = new Part(new Box(4, 0, 4, 12, 16, 12));
        add(result, Family.WALL_ITEM, List.of(post, new Part(new Box(5, 0, 0, 11, 13, 16))));
        // Four independent arms, each absent, low or tall. A post alone is already minimal.
        for (int mask = 1; mask < 81; mask++) {
            var arms = new ArrayList<Part>();
            for (int bits = mask, turns = 0; bits != 0; bits /= 3, turns++) {
                int kind = bits % 3;
                if (kind != 0) {
                    var arm = new Part(new Box(5, 0, 0, 11, kind == 1 ? 14 : 16, 8), SOUTH);
                    arms.add(arm.transform(turns, false));
                }
            }
            add(result, Family.WALL, arms);
            arms.add(post);
            add(result, Family.WALL, arms);
        }
        return Map.copyOf(result);
    }

    private static Part course(int depth, int low, int high) {
        var box = new Box(-depth, low, 0, 16 + depth, high, depth);
        return high == 16 ? new Part(box) : new Part(box, UP);
    }

    private record Part(Box box, int... omitted) {
        Part transform(int turns, boolean upsideDown) {
            Box b = box;
            int[] skip = omitted.clone();
            for (int t = 0; t < turns; t++) {
                b = new Box(16 - b.z1, b.y0, b.x0, 16 - b.z0, b.y1, b.x1);
                for (int i = 0; i < skip.length; i++) {
                    skip[i] = switch (skip[i]) {
                        case NORTH -> EAST;
                        case EAST -> SOUTH;
                        case SOUTH -> WEST;
                        case WEST -> NORTH;
                        default -> skip[i];
                    };
                }
            }
            if (upsideDown) {
                // Blockstates rotate an upside-down stair 180 degrees around X.
                b = new Box(b.x0, 16 - b.y1, 16 - b.z1, b.x1, 16 - b.y0, 16 - b.z0);
                for (int i = 0; i < skip.length; i++) if (Math.abs(skip[i]) != EAST) skip[i] *= -1;
            }
            return new Part(b, skip);
        }
    }

    private static void add(Map<Set<Face>, StoneShell> output, Family family, List<Part> parts) {
        var signature = new HashSet<Face>();
        for (Part part : parts) {
            for (int n = -3; n <= 3; n++) if (n != 0) signature.add(part.box.face(n));
            for (int n : part.omitted) signature.remove(part.box.face(n));
        }
        var shell = new StoneShell(family, parts.stream().map(Part::box).toList());
        output.put(Set.copyOf(signature), shell);
    }

    record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        Box move(int dx, int dz) {
            return new Box(x0 + dx, y0, z0 + dz, x1 + dx, y1, z1 + dz);
        }

        Face face(int n) {
            return switch (Math.abs(n)) {
                case EAST -> new Face(n, n < 0 ? x0 : x1, y0, z0, y1, z1);
                case UP -> new Face(n, n < 0 ? y0 : y1, z0, x0, z1, x1);
                case SOUTH -> new Face(n, n < 0 ? z0 : z1, x0, y0, x1, y1);
                default -> throw new IllegalArgumentException("Unknown normal " + n);
            };
        }
    }

    record Face(int normal, int plane, int u0, int v0, int u1, int v1) {
        int coordinate(int vertex, int axis) {
            int corner = normal > 0 ? vertex : (4 - vertex) % 4;
            int n = Math.abs(normal);
            if (axis == n) return plane;
            if (axis == n % 3 + 1) return corner == 1 || corner == 2 ? u1 : u0;
            return corner >= 2 ? v1 : v0;
        }

        boolean atBoundary() {
            return plane == (normal > 0 ? 16 : 0);
        }

        // Remove only the covered rectangle. All cuts use existing coordinates.
        void subtract(Face other, List<Face> result) {
            int left = Math.max(u0, other.u0), bottom = Math.max(v0, other.v0);
            int right = Math.min(u1, other.u1), top = Math.min(v1, other.v1);
            if (left >= right || bottom >= top) {
                result.add(this);
                return;
            }
            if (u0 < left) result.add(new Face(normal, plane, u0, v0, left, v1));
            if (u1 > right) result.add(new Face(normal, plane, right, v0, u1, v1));
            if (v0 < bottom) result.add(new Face(normal, plane, left, v0, right, bottom));
            if (v1 > top) result.add(new Face(normal, plane, left, top, right, v1));
        }

        Face merge(Face other) {
            if (normal != other.normal || plane != other.plane) return null;
            if (u0 == other.u0 && u1 == other.u1 && (v1 == other.v0 || v0 == other.v1)) {
                return new Face(normal, plane, u0, Math.min(v0, other.v0), u1, Math.max(v1, other.v1));
            }
            if (v0 == other.v0 && v1 == other.v1 && (u1 == other.u0 || u0 == other.u1)) {
                return new Face(normal, plane, Math.min(u0, other.u0), v0, Math.max(u1, other.u1), v1);
            }
            return null;
        }

        // Split overhangs at texture cell boundaries before projection. A neighbour
        // may cull the central piece but cannot hide the flanks outside its block.
        void tile(List<Face> result) {
            for (int u = u0; u < u1; u = nextCell(u)) {
                for (int v = v0; v < v1; v = nextCell(v)) {
                    result.add(new Face(normal, plane, u, v, Math.min(u1, nextCell(u)), Math.min(v1, nextCell(v))));
                }
            }
        }

        private static int nextCell(int i) {
            return (Math.floorDiv(i, 16) + 1) * 16;
        }
    }

    record Neighbour(int dx, int dz, StoneShell shell) { }

    List<Face> mesh(List<Neighbour> neighbours) {
        // Same-plane ties go to the earlier block in world X/Z order, then the
        // earlier box. Only this block's exterior is returned. The other block
        // reaches the same decision independently, including across chunk borders.
        var all = new ArrayList<Box>();
        for (var neighbour : neighbours) {
            if (neighbour.dx < 0 || neighbour.dx == 0 && neighbour.dz < 0) append(all, neighbour);
        }
        int first = all.size();
        all.addAll(boxes);
        for (var neighbour : neighbours) {
            if (neighbour.dx > 0 || neighbour.dx == 0 && neighbour.dz > 0) append(all, neighbour);
        }

        var result = new ArrayList<Face>();
        for (int i = first; i < first + boxes.size(); i++) {
            for (int n = -3; n <= 3; n++) {
                if (n == 0) continue;
                Face face = all.get(i).face(n);
                var pieces = new ArrayList<Face>();
                pieces.add(face);
                for (int j = 0; j < all.size() && !pieces.isEmpty(); j++) {
                    if (i == j) continue;
                    Face other = all.get(j).face(n);
                    int near = all.get(j).face(-n).plane;
                    if (n > 0 ? near > face.plane || other.plane < face.plane
                            : near < face.plane || other.plane > face.plane) continue;
                    if (other.plane == face.plane && i < j) continue;
                    var next = new ArrayList<Face>();
                    for (Face piece : pieces) piece.subtract(other, next);
                    pieces = next;
                }
                for (Face piece : pieces) merge(result, piece);
            }
        }
        if (family != Family.CORNICE) return List.copyOf(result);
        var tiled = new ArrayList<Face>();
        for (Face face : result) face.tile(tiled);
        return List.copyOf(tiled);
    }

    private static void append(List<Box> all, Neighbour neighbour) {
        for (Box box : neighbour.shell.boxes) all.add(box.move(16 * neighbour.dx, 16 * neighbour.dz));
    }

    private static void merge(List<Face> faces, Face fragment) {
        for (int i = 0; i < faces.size(); ) {
            Face joined = fragment.merge(faces.get(i));
            if (joined == null) {
                i++;
            } else {
                fragment = joined;
                faces.remove(i);
                i = 0;
            }
        }
        faces.add(fragment);
    }
}

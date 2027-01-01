package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.client.model.StoneShell.Face;
import com.oliver.erydonthemelios.client.model.StoneShell.Family;
import com.oliver.erydonthemelios.client.model.StoneShell.Neighbour;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Select a native stone shell before repeat textures and grout consume its quads. */
final class StoneMeshModel extends ForwardingBakedModel {
    private static final Direction[] DIRECTIONS = Direction.values();

    /** One per model loader. Multipart models are often shared by hundreds of state IDs. */
    static final class Loader {
        private final Map<Family, Map<BakedModel, BakedModel>> models = new EnumMap<>(Family.class);

        BakedModel apply(ResourceLocation id, BakedModel source, boolean inventory) {
            if (id == null || source == null || !"themelios".equals(id.getNamespace())) return source;
            String path = id.getPath();
            Family family;
            if (path.endsWith("_stairs")) family = Family.STAIR;
            else if (path.endsWith("_wall")) family = inventory ? Family.WALL_ITEM : Family.WALL;
            else if (path.endsWith("_cornice_small") || path.endsWith("_cornice_large")) family = Family.CORNICE;
            else return source;
            synchronized (models) {
                var cache = models.computeIfAbsent(family, ignored -> new IdentityHashMap<>());
                return cache.computeIfAbsent(source, model -> {
                    if (model.getClass() == SimpleBakedModel.class) return resolve(model, null, family).model;
                    if (model instanceof MultiPartBakedModel && !inventory && ((FabricBakedModel) model).isVanillaAdapter()
                            && (family == Family.CORNICE || family == Family.WALL)) {
                        return new StoneMeshModel(model, family);
                    }
                    return model;
                });
            }
        }
    }

    private final Family family;
    private final Map<BlockState, Fit> states = new ConcurrentHashMap<>();

    private StoneMeshModel(BakedModel source, Family family) {
        this.wrapped = source;
        this.family = family;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    private Fit fit(BlockState state) {
        return states.computeIfAbsent(state, key -> resolve(wrapped, key, family));
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random) {
        return (state == null ? wrapped : fit(state).model).getQuads(state, face, random);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random,
                                    ModelData data, RenderType layer) {
        return (state == null ? wrapped : fit(state).model).getQuads(state, face, random, data, layer);
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        Fit fit = fit(state);
        BakedModel selected = fit.model;
        if (family == Family.CORNICE && fit.shell != null && view != null && pos != null) {
            // The largest projection is half a block. Perpendicular runs can also
            // overlap at a diagonal. Never trim against an unmatched replacement.
            List<Neighbour> neighbours = null;
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 0 && z == 0) continue;
                    BlockState other = view.getBlockState(pos.offset(x, 0, z));
                    if (!other.is(state.getBlock())) continue;
                    Fit adjacent = fit(other);
                    if (adjacent.shell == null || adjacent.sprite != fit.sprite) continue;
                    if (neighbours == null) neighbours = new ArrayList<>();
                    neighbours.add(new Neighbour(x, z, adjacent.shell));
                }
            }
            if (neighbours != null) selected = fit.join(neighbours);
        }
        ((FabricBakedModel) selected).emitBlockQuads(view, state, pos, random, context);
    }

    private static final class Fit {
        final BakedModel model;
        final StoneShell shell;
        final TextureAtlasSprite sprite;
        private Map<List<Neighbour>, BakedModel> joined;

        Fit(BakedModel model, StoneShell shell, TextureAtlasSprite sprite) {
            this.model = model;
            this.shell = shell;
            this.sprite = sprite;
        }

        synchronized BakedModel join(List<Neighbour> neighbours) {
            if (joined == null) joined = new LinkedHashMap<>(16, 0.75F, true);
            var found = joined.get(neighbours);
            if (found != null) return found;
            var faces = shell.mesh(neighbours);
            var result = faces.equals(shell.exposed) ? model : bake(model, sprite, faces);
            if (joined.size() == 16) joined.remove(joined.keySet().iterator().next());
            joined.put(List.copyOf(neighbours), result);
            return result;
        }
    }

    private static Fit resolve(BakedModel source, BlockState state, Family family) {
        var original = new Fit(source, null, null);
        var signature = new HashSet<Face>();
        var random = RandomSource.create(0);
        TextureAtlasSprite stone = null;
        for (int i = 0; i <= DIRECTIONS.length; i++) {
            Direction cull = i < DIRECTIONS.length ? DIRECTIONS[i] : null;
            for (var quad : source.getQuads(state, cull, random)) {
                if (stone == null) stone = quad.getSprite();
                if (stone == null || quad.getSprite() != stone || quad.getTintIndex() != -1
                        || !quad.isShade() || !quad.hasAmbientOcclusion() || quad.getVertices().length != 32) return original;
                Face face = rectangle(quad);
                if (face == null || !signature.add(face)) return original;
                boolean culled = switch (family) {
                    case CORNICE -> face.normal() != StoneShell.DOWN && (face.atBoundary()
                            || face.plane() < 0 || face.plane() > 16);
                    case WALL_ITEM -> face.atBoundary() && face.normal() != StoneShell.UP;
                    default -> face.atBoundary();
                };
                if (cull != (culled ? quad.getDirection() : null)) return original;
            }
        }
        var shell = StoneShell.match(signature);
        if (shell == null || shell.family != family) return original;
        return new Fit(bake(source, stone, shell.exposed), shell, stone);
    }

    private static Face rectangle(BakedQuad quad) {
        int[] data = quad.getVertices();
        int n = switch (quad.getDirection()) {
            case EAST -> StoneShell.EAST;
            case WEST -> StoneShell.WEST;
            case UP -> StoneShell.UP;
            case DOWN -> StoneShell.DOWN;
            case NORTH -> StoneShell.NORTH;
            case SOUTH -> StoneShell.SOUTH;
        };
        int a = Math.abs(n) - 1, b = (a + 1) % 3, c = (a + 2) % 3;
        int plane = pixel(data[a]);
        int u0 = pixel(data[b]), v0 = pixel(data[c]);
        int u1 = pixel(data[b + 16]), v1 = pixel(data[c + 16]);
        if (u0 == u1 || v0 == v1) return null;
        var result = new Face(n, plane, Math.min(u0, u1), Math.min(v0, v1), Math.max(u0, u1), Math.max(v0, v1));
        int first = u0 < u1 ? (v0 < v1 ? 0 : 3) : (v0 < v1 ? 1 : 2);
        if (n < 0) first = 4 - first;
        for (int i = 0; i < 4; i++) {
            int offset = i * 8;
            if (data[offset + 3] != -1 || data[offset + 6] != 0) return null;
            for (int axis = 0; axis < 3; axis++) {
                float value = Float.intBitsToFloat(data[offset + axis]) * 16;
                if (!Float.isFinite(value) || Math.abs(value - result.coordinate((first + i) % 4, axis + 1)) > 0.0001F) {
                    return null;
                }
            }
        }
        return result;
    }

    private static int pixel(int bits) {
        return Math.round(Float.intBitsToFloat(bits) * 16);
    }

    private static BakedModel bake(BakedModel source, TextureAtlasSprite sprite, List<Face> faces) {
        List<BakedQuad> free = new ArrayList<>();
        var sides = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : DIRECTIONS) sides.put(side, new ArrayList<>());
        for (Face face : faces) {
            var quad = quad(face, sprite);
            boolean cull = face.atBoundary() && face.u0() >= 0 && face.v0() >= 0 && face.u1() <= 16 && face.v1() <= 16;
            (cull ? sides.get(quad.getDirection()) : free).add(quad);
        }
        return new SimpleBakedModel(free, sides, source.useAmbientOcclusion(), source.usesBlockLight(), source.isGui3d(),
                source.getParticleIcon(), source.getTransforms(), source.getOverrides());
    }

    private static BakedQuad quad(Face face, TextureAtlasSprite sprite) {
        Direction side = switch (face.normal()) {
            case StoneShell.NORTH -> Direction.NORTH;
            case StoneShell.SOUTH -> Direction.SOUTH;
            case StoneShell.EAST -> Direction.EAST;
            case StoneShell.WEST -> Direction.WEST;
            case StoneShell.UP -> Direction.UP;
            case StoneShell.DOWN -> Direction.DOWN;
            default -> throw new IllegalArgumentException("Unknown face " + face);
        };
        int[] data = new int[32];
        int n = Math.abs(face.normal());
        for (int i = 0; i < 4; i++) {
            int at = i * 8;
            for (int axis = 1; axis <= 3; axis++) {
                data[at + axis - 1] = Float.floatToRawIntBits(face.coordinate(i, axis) / 16F);
            }
            data[at + 3] = -1;
            // Use the same world projection as Synapheia, also for plain stone.
            float a = face.coordinate(i, n % 3 + 1) / 16F - Math.floorDiv(face.u0(), 16);
            float b = face.coordinate(i, (n + 1) % 3 + 1) / 16F - Math.floorDiv(face.v0(), 16);
            float u = n == 3 ? a : b, v = n == 3 ? b : a;
            if (side == Direction.NORTH || side == Direction.EAST) u = 1 - u;
            if (side != Direction.UP) v = 1 - v;
            data[at + 4] = Float.floatToRawIntBits(sprite.getU0() + u * (sprite.getU1() - sprite.getU0()));
            data[at + 5] = Float.floatToRawIntBits(sprite.getV0() + v * (sprite.getV1() - sprite.getV0()));
        }
        return new BakedQuad(data, -1, side, sprite, true);
    }
}

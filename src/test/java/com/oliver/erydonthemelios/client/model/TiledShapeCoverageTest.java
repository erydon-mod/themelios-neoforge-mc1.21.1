package com.oliver.erydonthemelios.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.oliver.erydonthemelios.client.model.SpiralStairCtmGeometry.Vertex;
import com.oliver.erydonthemelios.client.texturealias.TextureAliasResourcePack;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.renderer.block.model.BlockModel;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class TiledShapeCoverageTest {
    private static final Path NATIVE = Path.of("src/main/resources");
    private static final Set<String> FORMS = Set.of(
            "block", "slab", "stairs", "layer", "layer_vertical", "slice_horizontal", "slice_vertical", "post",
            "cornice_small", "cornice_large", "cylinder_small", "cylinder_large");

    @Test
    void allNativeAndOptionalPackVariantsReuseStockTexturesAndKeepThePlacedOwner() throws Exception {
        verify(null, 16);
        verifyOptional("ERYDON_TILED_OLDER_PACK", 64);
        verifyOptional("ERYDON_TILED_32X_PACK", 32);
        verifyOptional("ERYDON_TILED_64X_PACK", 64);
    }

    private static void verifyOptional(String name, int size) throws Exception {
        String pack = System.getenv(name);
        if (pack != null && !pack.isBlank()) verify(Path.of(pack), size);
    }

    private static PackLocationInfo packInfo(String id) {
        return new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty());
    }

    private static void verify(Path pack, int size) throws Exception {
        List<PackResources> packs = new ArrayList<>();
        packs.add(new PathPackResources(packInfo("themelios-native"), NATIVE));
        if (pack != null) packs.add(TextureAliasResourcePack.wrapFamilyNamespaces(
                new FilePackResources.FileResourcesSupplier(pack).openPrimary(packInfo(pack.getFileName().toString()))));
        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, packs)) {
            var snapshot = SynapheiaService.publish(SynapheiaManifest.load(resources));
            var models = new ModelGraph(resources);
            Set<ResourceLocation> stockTiles = new HashSet<>();
            Map<String, Integer> forms = new HashMap<>();
            int variants = 0;
            for (var asset : resources.listResources("blockstates", id ->
                    id.getNamespace().equals("themelios") && id.getPath().contains("_tiled_")).entrySet()) {
                String path = asset.getKey().getPath().substring("blockstates/".length()).replace(".json", "");
                ResourceLocation block = ResourceLocation.fromNamespaceAndPath("themelios", path);
                String bank = "optifine/ctm/" + path.substring(0, path.indexOf("_tiled_"));
                ResourceLocation stock = ResourceLocation.fromNamespaceAndPath("minecraft", bank + "/0");
                String form = path.substring(path.indexOf("_tiled_") + "_tiled_".length());
                assertTrue(FORMS.contains(form), path);
                forms.merge(form, 1, Integer::sum);
                String sourcePath = path.replace("_tiled_", "_");
                var rule = snapshot.groutRuleFor(block);
                assertNotNull(rule, path);
                assertEquals("themelios-native", rule.sourcePack());
                assertEquals(36, rule.tiles().size());
                assertEquals(SynapheiaRepeatSelection.STAGGERED_RANDOM, rule.selection());
                for (Direction face : Direction.values()) {
                    assertSame(rule, snapshot.repeatRuleFor(block, face, stock), path);
                }
                try (var reader = asset.getValue().openAsReader()) {
                    var blockstate = JsonParser.parseReader(reader).getAsJsonObject();
                    JsonObject source = readJson(resources,
                            ResourceLocation.fromNamespaceAndPath("themelios", "blockstates/" + sourcePath + ".json"));
                    verifyStateStructure(source, blockstate, models);
                    if (pack == null) verifyLoot(sourcePath, path);
                    if (blockstate.has("multipart")) {
                        assertEquals(4, blockstate.getAsJsonArray("multipart").size(), path);
                        for (var part : blockstate.getAsJsonArray("multipart")) {
                            models.verify(part.getAsJsonObject().getAsJsonObject("apply")
                                    .get("model").getAsString(), stock);
                        }
                        verifyPlacedOwner(snapshot, block, "shape=north,waterlogged=false");
                        verifyPlacedOwner(snapshot, block, "shape=north_east,waterlogged=true");
                    } else {
                        var states = blockstate.getAsJsonObject("variants");
                        for (var state : states.entrySet()) {
                            models.verify(state.getValue().getAsJsonObject().get("model").getAsString(), stock);
                            verifyPlacedOwner(snapshot, block, state.getKey());
                        }
                    }
                }
                models.verify("themelios:item/" + path, stock);
                models.verifyGeometry("themelios:item/" + sourcePath, "themelios:item/" + path);
                for (ResourceLocation tile : rule.tiles()) {
                    assertTrue(tile.getPath().startsWith(bank + "/"));
                    if (stockTiles.add(tile)) verifySprite(resources, tile, size);
                }
                var preview = SynapheiaModelLoadingPlugin.wrapModel(new ModelResourceLocation(block, "inventory"),
                        new SimpleBakedModel(List.of(), emptyFaces(), true, true, true, null, null, null), snapshot);
                assertInstanceOf(SynapheiaGroutPreviewModel.class, preview);
                // A static item model needs no stack or bootstrapped item registry.
                assertSame(preview, preview.getRenderPasses(null, true).getFirst());
                variants++;
            }
            assertEquals(648, variants);
            assertEquals(FORMS, forms.keySet());
            assertTrue(forms.values().stream().allMatch(count -> count == 54), forms.toString());
            assertEquals(54 * 36, stockTiles.size());
            for (ResourceLocation sprite : SynapheiaGrout.maskIds()) {
                int groutSize = Integer.parseInt(sprite.getPath().split("/")[3]);
                verifySprite(resources, sprite, groutSize);
            }
        }
    }

    private static void verifyPlacedOwner(SynapheiaService.Snapshot snapshot, ResourceLocation block, String state) {
        var placed = new ModelResourceLocation(block, state);
        assertTrue(SynapheiaModelLoadingPlugin.ownsCtmModel(placed), placed.toString());
        assertInstanceOf(SynapheiaRepeatBakedModel.class, SynapheiaModelLoadingPlugin.wrapModel(
                placed, new SimpleBakedModel(List.of(), emptyFaces(), true, true, true, null, null, null), snapshot));
    }

    private static void verifyStateStructure(JsonElement original, JsonElement tiled, ModelGraph models)
            throws IOException {
        if (original.isJsonObject()) {
            assertTrue(tiled.isJsonObject());
            assertEquals(original.getAsJsonObject().keySet(), tiled.getAsJsonObject().keySet());
            for (var field : original.getAsJsonObject().entrySet()) {
                JsonElement actual = tiled.getAsJsonObject().get(field.getKey());
                if (field.getKey().equals("model")) models.verifyGeometry(field.getValue().getAsString(), actual.getAsString());
                else verifyStateStructure(field.getValue(), actual, models);
            }
        } else if (original.isJsonArray()) {
            assertTrue(tiled.isJsonArray());
            assertEquals(original.getAsJsonArray().size(), tiled.getAsJsonArray().size());
            for (int i = 0; i < original.getAsJsonArray().size(); i++) {
                verifyStateStructure(original.getAsJsonArray().get(i), tiled.getAsJsonArray().get(i), models);
            }
        } else {
            assertEquals(original, tiled);
        }
    }

    private static void verifyLoot(String original, String tiled) throws IOException {
        Path directory = NATIVE.resolve("data/themelios/loot_table/blocks");
        JsonElement source = JsonParser.parseString(Files.readString(directory.resolve(original + ".json")));
        JsonElement expected = replaceDrop(source, "themelios:" + original, "themelios:" + tiled);
        JsonElement actual = JsonParser.parseString(Files.readString(directory.resolve(tiled + ".json")));
        assertEquals(expected, actual, tiled + " must retain the original form's drop counts and conditions");
    }

    private static JsonElement replaceDrop(JsonElement value, String original, String tiled) {
        if (value.isJsonObject()) {
            JsonObject result = new JsonObject();
            value.getAsJsonObject().entrySet().forEach(entry ->
                    result.add(entry.getKey(), replaceDrop(entry.getValue(), original, tiled)));
            return result;
        }
        if (value.isJsonArray()) {
            JsonArray result = new JsonArray();
            value.getAsJsonArray().forEach(item -> result.add(replaceDrop(item, original, tiled)));
            return result;
        }
        return value.equals(new JsonPrimitive(original)) ? new JsonPrimitive(tiled) : value;
    }

    private static JsonObject readJson(MultiPackResourceManager resources, ResourceLocation id) throws IOException {
        var resource = resources.getResource(id);
        if (resource.isPresent()) {
            try (var reader = resource.get().openAsReader()) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
        String path = "assets/" + id.getNamespace() + "/" + id.getPath();
        var input = TiledShapeCoverageTest.class.getClassLoader().getResourceAsStream(path);
        assertNotNull(input, path);
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static final class ModelGraph {
        private final MultiPackResourceManager resources;
        private final Map<ResourceLocation, ModelData> cache = new HashMap<>();

        private ModelGraph(MultiPackResourceManager resources) {
            this.resources = resources;
        }

        private void verify(String path, ResourceLocation stock) throws IOException {
            ModelData model = resolve(ResourceLocation.parse(path));
            assertEquals(stock.toString(), texture(model.textures(), "#particle"), path + " particle");
            assertFalse(model.elements().isEmpty(), path);
            for (JsonElement element : model.elements()) {
                for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                    assertEquals(stock.toString(), texture(model.textures(),
                            face.getValue().getAsJsonObject().get("texture").getAsString()), path + " " + face.getKey());
                }
            }
        }

        private void verifyGeometry(String original, String tiled) throws IOException {
            assertEquals(resolve(ResourceLocation.parse(original)).elements(), resolve(ResourceLocation.parse(tiled)).elements(),
                    tiled + " must retain its original component geometry");
        }

        private ModelData resolve(ResourceLocation id) throws IOException {
            ModelData known = cache.get(id);
            if (known != null) return known;
            JsonObject json = readJson(resources, id.withPath("models/" + id.getPath() + ".json"));
            ModelData parent = json.has("parent") ? resolve(ResourceLocation.parse(json.get("parent").getAsString()))
                    : new ModelData(Map.of(), new JsonArray());
            Map<String, String> textures = new LinkedHashMap<>(parent.textures());
            if (json.has("textures")) json.getAsJsonObject("textures").entrySet()
                    .forEach(entry -> textures.put(entry.getKey(), entry.getValue().getAsString()));
            ModelData resolved = new ModelData(textures, json.has("elements")
                    ? json.getAsJsonArray("elements") : parent.elements());
            cache.put(id, resolved);
            return resolved;
        }

        private static String texture(Map<String, String> textures, String value) {
            Set<String> visited = new HashSet<>();
            while (value.startsWith("#")) {
                assertTrue(visited.add(value), "Cyclic model texture reference " + value);
                String resolved = textures.get(value.substring(1));
                assertNotNull(resolved, "Missing model texture " + value);
                value = resolved;
            }
            return ResourceLocation.parse(value).toString();
        }

        private record ModelData(Map<String, String> textures, JsonArray elements) { }
    }

    private static void verifySprite(MultiPackResourceManager resources, ResourceLocation id, int size) throws IOException {
        try (var input = resources.getResource(id.withPath("textures/" + id.getPath() + ".png")).orElseThrow()
                .open()) {
            var image = ImageIO.read(input);
            assertNotNull(image, id.toString());
            assertEquals(size, image.getWidth(), id.toString());
            assertEquals(size, image.getHeight(), id.toString());
        }
    }

    @Test
    void actualCorniceAndCylinderQuadsProduceAlignedGroutInTheirPlacedProjection() throws IOException {
        var id = ResourceLocation.fromNamespaceAndPath("minecraft", "optifine/ctm/aganite/0");
        try (var contents = new SpriteContents(id, new FrameSize(64, 64), new NativeImage(64, 64, false),
                ResourceMetadata.EMPTY)) {
            TextureAtlasSprite stock = new TextureAtlasSprite(id, contents, 256, 256, 64, 64) { };
            for (String shape : List.of("cornice_small", "cornice_large", "cylinder_small", "cylinder_large")) {
                String group = shape.substring(0, shape.indexOf('_'));
                Path model = NATIVE.resolve("assets/erydon/models/block/" + group + "/" + shape + ".json");
                try (var reader = java.nio.file.Files.newBufferedReader(model)) {
                    var elements = BlockModel.fromStream(reader).getElements();
                    int groutQuads = 0;
                    int stoneQuads = 0;
                    for (int yaw : new int[]{0, 90, 180, 270}) {
                        for (var element : elements) for (var side : element.faces.entrySet()) {
                            var quad = new FaceBakery().bakeQuad(element.from, element.to, side.getValue(), stock,
                                    side.getKey(), BlockModelRotation.by(0, yaw), element.rotation, element.shade);
                            var data = quad.getVertices();
                            List<Vertex> vertices = new ArrayList<>(4);
                            for (int i = 0; i < data.length; i += 8) {
                                vertices.add(new Vertex(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]),
                                        Float.intBitsToFloat(data[i + 2]), -1, 0, false, 0, 0, 0, 0, 0));
                            }
                            Direction face = quad.getDirection();
                            for (var cell : SpiralStairCtmGeometry.split(face, vertices)) {
                                var partition = SynapheiaGrout.partition(cell.spriteVertices(face), 64, face, true);
                                for (var piece : partition.pieces()) {
                                    if (piece.grout()) {
                                        assertTrue(partition.orientation() >= 0, shape + " yaw=" + yaw + " face=" + face);
                                        groutQuads++;
                                    } else stoneQuads++;
                                }
                            }
                        }
                    }
                    assertTrue(groutQuads > 0, shape);
                    assertTrue(stoneQuads > 0, shape);
                }
            }
        }
    }

    private static EnumMap<Direction, List<net.minecraft.client.renderer.block.model.BakedQuad>> emptyFaces() {
        var faces = new EnumMap<Direction, List<net.minecraft.client.renderer.block.model.BakedQuad>>(Direction.class);
        for (Direction direction : Direction.values()) faces.put(direction, List.of());
        return faces;
    }
}

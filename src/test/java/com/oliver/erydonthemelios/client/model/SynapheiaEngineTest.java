package com.oliver.erydonthemelios.client.model;

import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.PackType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SynapheiaEngineTest {
    @Test
    void signedOutOfBoundsGeometrySplitsAtEveryWorldCell() {
        List<SpiralStairCtmGeometry.Vertex> vertices = List.of(
                vertex(-0.5F, 0.25F, -0.5F),
                vertex(1.5F, 0.25F, -0.5F),
                vertex(1.5F, 0.25F, 1.5F),
                vertex(-0.5F, 0.25F, 1.5F)
        );

        List<SpiralStairCtmGeometry.Fragment> fragments =
                SpiralStairCtmGeometry.split(Direction.UP, vertices);

        assertEquals(9, fragments.size());
        assertEquals(Set.of(-1, 0, 1), fragments.stream()
                .map(SpiralStairCtmGeometry.Fragment::cellS)
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of(-1, 0, 1), fragments.stream()
                .map(SpiralStairCtmGeometry.Fragment::cellT)
                .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void trianglePaddingSurvivesNormalAndFlippedRendererOrders() {
        TangentVertex first = new TangentVertex(0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        TangentVertex second = new TangentVertex(1.0F, 0.0F, 0.0F, 1.0F, 0.0F);
        TangentVertex third = new TangentVertex(0.0F, 1.0F, 0.0F, 0.0F, 1.0F);

        List<TangentVertex> padded =
                SynapheiaRepeatBakedModel.padTriangle(first, second, third);

        assertEquals(List.of(first, second, third, first), padded);
        assertValidTangentTriangle(padded, 0, 1, 2);
        assertValidTangentTriangle(padded, 1, 2, 3);
    }

    @Test
    void legacyAgedRulesAlsoIndexCanonicalBlocks() {
        List<ResourceLocation> tiles = IntStream.range(0, 36)
                .mapToObj(index -> ResourceLocation.fromNamespaceAndPath("minecraft", "optifine/ctm/aganite/" + index))
                .toList();
        ResourceLocation legacy = ResourceLocation.fromNamespaceAndPath("themelios", "aganite_block_aged");
        ResourceLocation canonical = ResourceLocation.fromNamespaceAndPath("themelios", "aganite_aged_block");
        SynapheiaManifest.Rule rule = new SynapheiaManifest.Rule(
                ResourceLocation.fromNamespaceAndPath("minecraft", "synapheia/themelios/aganite.properties"),
                "test", SynapheiaManifest.Method.REPEAT, tiles,
                Set.of(Direction.values()), Set.of(legacy), Set.of(), true, 10,
                SynapheiaManifest.OverlayLayer.CUTOUT);
        SynapheiaManifest.Prepared prepared =
                new SynapheiaManifest.Prepared(List.of(rule), "test", 1, 1, 0, 1L);

        SynapheiaService.Snapshot first = SynapheiaService.publish(prepared);
        SynapheiaService.Snapshot second = SynapheiaService.publish(prepared);

        assertNotEquals(first.generation(), second.generation());
        assertEquals(List.of(rule), second.rulesFor(legacy));
        assertEquals(List.of(rule), second.rulesFor(canonical));
    }

    @Test
    void connectedTextureSelectorCoversAllFortySevenTiles() {
        Set<Integer> tiles = IntStream.range(0, 256)
                .filter(SynapheiaEngineTest::isCanonicalMask)
                .map(SynapheiaRepeatBakedModel::connectedTileIndex)
                .boxed()
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(IntStream.range(0, 47).boxed()
                .collect(java.util.stream.Collectors.toSet()), tiles);
    }

    @Test
    void resourceStackReadsOnlyPrivateRulesAndKeepsLegacySpriteIds(@TempDir Path temp) throws Exception {
        Path base = temp.resolve("native");
        Path overrides = temp.resolve("overrides");
        String path = "assets/minecraft/synapheia/themelios/stone/base.properties";
        String rule = "method=repeat\nwidth=6\nheight=6\nmatchBlocks=themelios:aganite_block\n";
        for (Path pack : List.of(base, overrides)) Files.createDirectories(pack.resolve(path).getParent());
        Files.writeString(base.resolve(path), rule + "tiles=36-71\n");
        Files.writeString(overrides.resolve(path), rule + "tiles=./0.png 1-34 textures/optifine/ctm/stone/35\n"
                + "matchTiles=./source\n");
        for (String folder : List.of("minecraft/optifine/ctm", "minecraft/mcpatcher/ctm",
                "other/synapheia/themelios", "minecraft/synapheia/erydon", "minecraft/synapheia/themelios_extra")) {
            Path dir = Files.createDirectories(overrides.resolve("assets/" + folder));
            Files.writeString(dir.resolve("bad.properties"), "\ufeffmethod=fixed\n");
            Files.writeString(dir.resolve("foreign.properties"), rule + "tiles=36-71\npriority=999\n");
        }
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(
                pack("native", base), pack("overrides", overrides)))) {
            var rules = SynapheiaManifest.load(manager).rules();
            assertEquals(1, rules.size());
            var selected = rules.get(0);
            assertEquals("overrides", selected.sourcePack());
            assertEquals("minecraft:optifine/ctm/themelios/stone/0", selected.tiles().get(0).toString());
            assertEquals("minecraft:optifine/ctm/themelios/stone/34", selected.tiles().get(34).toString());
            assertEquals("minecraft:optifine/ctm/stone/35", selected.tiles().get(35).toString());
            assertEquals("minecraft:optifine/ctm/themelios/stone/source", selected.matchTiles().iterator().next().toString());
        }
        Files.writeString(base.resolve(path), "\ufeffmethod=fixed\n");
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                List.of(pack("native", base)))) {
            var error = assertThrows(IllegalStateException.class, () -> SynapheiaManifest.load(manager));
            assertTrue(error.getMessage().contains("minecraft:synapheia/themelios/stone/base.properties"));
        }
    }

    private static PathPackResources pack(String id, Path path) {
        var info = new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty());
        return new PathPackResources(info, path);
    }

    @Test
    void everyProductionRuleUsesASupportedSynapheiaMethod() throws Exception {
        Path root = Path.of("src/main/resources/assets/minecraft/synapheia/themelios");
        try (var namespaces = Files.list(Path.of("src/main/resources/assets"))) {
            for (Path namespace : namespaces.filter(Files::isDirectory).toList()) {
                for (String legacy : List.of("optifine/ctm", "mcpatcher/ctm")) {
                    Path publicRules = namespace.resolve(legacy);
                    if (!Files.isDirectory(publicRules)) continue;
                    try (var paths = Files.walk(publicRules)) {
                        assertTrue(paths.noneMatch(file -> file.toString().endsWith(".properties")),
                                "Rules leaked into " + publicRules);
                    }
                }
            }
        }
        int repeat = 0;
        int overlay = 0;
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(file -> file.toString().endsWith(".properties")).toList()) {
                Properties properties = new Properties();
                try (InputStream input = Files.newInputStream(path)) {
                    properties.load(input);
                }
                Set<ResourceLocation> blocks =
                        SynapheiaManifest.parseBlocks(properties.getProperty("matchBlocks"));
                if (blocks.isEmpty()) {
                    continue;
                }
                String relative = Path.of("src/main/resources/assets/minecraft")
                        .relativize(path).toString().replace('\\', '/');
                SynapheiaManifest.Rule rule = SynapheiaManifest.parseRule(
                        ResourceLocation.fromNamespaceAndPath("minecraft", relative), "production-test", properties, blocks);
                if (rule.method() == SynapheiaManifest.Method.REPEAT) {
                    repeat++;
                } else {
                    overlay++;
                }
            }
        }
        assertEquals(342, repeat);
        assertEquals(192, overlay);
    }

    @Test
    void repeatGridPreservesAllSixFaceOrientationsAtSignedCoordinates() {
        Set<Integer> indices = java.util.Arrays.stream(Direction.values())
                .map(face -> SynapheiaTileGrid.repeatTileIndex(-7, 31, -11, face))
                .collect(java.util.stream.Collectors.toSet());
        assertTrue(indices.size() >= 4);
        assertTrue(indices.stream().allMatch(index -> index >= 0 && index < 36));
    }

    private static SpiralStairCtmGeometry.Vertex vertex(float x, float y, float z) {
        return new SpiralStairCtmGeometry.Vertex(
                x, y, z, -1, 0, true, 0.0F, 1.0F, 0.0F, Float.NaN, Float.NaN);
    }

    private static void assertValidTangentTriangle(List<TangentVertex> vertices,
                                                   int firstIndex,
                                                   int secondIndex,
                                                   int thirdIndex) {
        TangentVertex first = vertices.get(firstIndex);
        TangentVertex second = vertices.get(secondIndex);
        TangentVertex third = vertices.get(thirdIndex);
        float firstEdgeX = second.x - first.x;
        float firstEdgeY = second.y - first.y;
        float firstEdgeZ = second.z - first.z;
        float secondEdgeX = third.x - first.x;
        float secondEdgeY = third.y - first.y;
        float secondEdgeZ = third.z - first.z;
        float crossX = firstEdgeY * secondEdgeZ - firstEdgeZ * secondEdgeY;
        float crossY = firstEdgeZ * secondEdgeX - firstEdgeX * secondEdgeZ;
        float crossZ = firstEdgeX * secondEdgeY - firstEdgeY * secondEdgeX;
        float crossLengthSquared = crossX * crossX + crossY * crossY + crossZ * crossZ;
        float uvDeterminant = (second.u - first.u) * (third.v - first.v)
                - (second.v - first.v) * (third.u - first.u);

        assertTrue(crossLengthSquared > 0.000000001F);
        assertTrue(Math.abs(uvDeterminant) > 0.000000001F);
    }

    private static boolean isCanonicalMask(int mask) {
        for (int corner = 0; corner < 4; corner++) {
            int cornerBit = 1 << (corner * 2 + 1);
            int firstEdge = 1 << (corner * 2);
            int secondEdge = 1 << (((corner + 1) & 3) * 2);
            if ((mask & cornerBit) != 0
                    && ((mask & firstEdge) == 0 || (mask & secondEdge) == 0)) {
                return false;
            }
        }
        return true;
    }

    private record TangentVertex(float x, float y, float z, float u, float v) {
    }
}

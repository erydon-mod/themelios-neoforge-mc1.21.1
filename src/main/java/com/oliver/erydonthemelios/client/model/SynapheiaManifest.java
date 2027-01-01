package com.oliver.erydonthemelios.client.model;

import com.oliver.erydonthemelios.ErydonThemelios;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Builds Synapheia's immutable rule manifest from the active CTM resource stack. */
final class SynapheiaManifest {
    static final String ROOT = "synapheia/" + ErydonThemelios.MOD_ID;
    private static final String SPRITE_ROOT = "optifine/ctm/themelios";
    private static final Set<Direction> ALL_FACES = Set.copyOf(EnumSet.allOf(Direction.class));
    private static final Comparator<Rule> RULE_ORDER = Comparator
            .comparingInt(Rule::priority).reversed()
            .thenComparing((Rule rule) -> rule.matchTiles().isEmpty())
            .thenComparing(rule -> rule.resourceId().getPath());

    private SynapheiaManifest() {
    }

    private static boolean isRule(ResourceLocation id) {
        return "minecraft".equals(id.getNamespace()) && id.getPath().startsWith(ROOT + "/")
                && id.getPath().endsWith(".properties");
    }

    static Prepared load(ResourceManager manager) {
        // Select the top resource per ID before parsing. Never open another engine's rules.
        var resources = new ArrayList<>(manager.listResources(ROOT, SynapheiaManifest::isRule).entrySet());
        resources.sort(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::getPath)));
        List<Rule> rules = new ArrayList<>(resources.size());
        Set<String> sourcePacks = new LinkedHashSet<>();
        int bytesRead = 0;
        for (Map.Entry<ResourceLocation, Resource> entry : resources) {
            ResourceLocation resourceId = entry.getKey();
            Resource resource = entry.getValue();
            byte[] bytes = read(resourceId, resource);
            bytesRead += bytes.length;
            Properties properties = loadProperties(resourceId, bytes);
            Set<ResourceLocation> blocks = parseBlocks(properties.getProperty("matchBlocks"));
            if (blocks.isEmpty()) {
                continue;
            }

            Rule rule = parseRule(resourceId, resource.sourcePackId(), properties, blocks);
            rules.add(rule);
            sourcePacks.add(rule.sourcePack());
            if (SynapheiaMetrics.enabled()) {
                SynapheiaMetrics.event("ctm_rule_parsed", SynapheiaMode.SYNAPHEIA, 0L, fields(
                        "rule_id", rule.id(), "method", rule.method().propertyValue(),
                        "status", "accepted", "block_count", rule.blocks().size()
                ));
            }
        }

        if (rules.isEmpty()) {
            throw new IllegalStateException("No active Themelios rules under minecraft:" + ROOT + "/.");
        }
        rules.sort(RULE_ORDER);
        long repeatCount = rules.stream().filter(rule -> rule.method() == Method.REPEAT).count();
        long overlayCount = rules.stream().filter(rule -> rule.method() == Method.OVERLAY_CTM).count();
        if (repeatCount == 0) {
            throw new IllegalStateException("The active resource stack contains no Themelios repeat rules.");
        }
        return new Prepared(List.copyOf(rules), String.join(", ", sourcePacks), bytesRead,
                Math.toIntExact(repeatCount), Math.toIntExact(overlayCount), 0L);
    }

    static Rule parseRule(ResourceLocation resourceId,
                          String sourcePack,
                          Properties properties,
                          Set<ResourceLocation> blocks) {
        Method method;
        try {
            method = Method.fromProperty(require(properties, "method", resourceId));
        } catch (IllegalStateException exception) {
            throw invalid(resourceId, exception.getMessage());
        }
        int expectedTiles = method == Method.REPEAT ? 36 : 47;
        List<ResourceLocation> tiles = parseTextureIds(require(properties, "tiles", resourceId), resourceId);
        if (tiles.size() != expectedTiles) {
            throw invalid(resourceId, method.propertyValue() + " requires " + expectedTiles
                    + " tiles, found " + tiles.size());
        }

        if (method == Method.REPEAT) {
            int width = parseInt(properties.getProperty("width", "0"), "width", resourceId);
            int height = parseInt(properties.getProperty("height", "0"), "height", resourceId);
            if (width != 6 || height != 6) {
                throw invalid(resourceId, "repeat rules must be 6x6");
            }
        }
        OverlayLayer layer = method == Method.OVERLAY_CTM
                ? OverlayLayer.fromProperty(properties.getProperty("layer", "cutout"), resourceId)
                : OverlayLayer.CUTOUT;

        String connect = properties.getProperty("connect", "block").trim();
        if (!"block".equalsIgnoreCase(connect)) {
            throw invalid(resourceId, "only connect=block is supported, found " + connect);
        }
        boolean innerSeams = Boolean.parseBoolean(properties.getProperty("innerSeams", "false").trim());
        Set<Direction> faces = parseFaces(properties.getProperty("faces", "all"), resourceId);
        Set<ResourceLocation> matchTiles = Set.copyOf(parseTextureIds(
                properties.getProperty("matchTiles", ""), resourceId));
        int priority = parseInt(properties.getProperty("priority", "0"), "priority", resourceId);
        SynapheiaRepeatSelection selection;
        SynapheiaGrout grout;
        try {
            selection = SynapheiaRepeatSelection.fromProperties(properties);
            String groutValue = properties.getProperty("synapheiaGrout");
            grout = groutValue == null ? null : SynapheiaGrout.parse(groutValue);
        } catch (IllegalArgumentException exception) {
            throw invalid(resourceId, exception.getMessage());
        }
        if (grout != null && (method != Method.REPEAT || selection != SynapheiaRepeatSelection.STAGGERED_RANDOM)) {
            throw invalid(resourceId, "shared grout requires staggered repeat");
        }

        return new Rule(resourceId, sourcePack, method, List.copyOf(tiles), faces,
                Set.copyOf(blocks), matchTiles, innerSeams, priority, layer, selection, grout);
    }

    static Set<ResourceLocation> parseBlocks(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        Set<ResourceLocation> blocks = new LinkedHashSet<>();
        for (String raw : value.trim().split("\\s+")) {
            String token = raw.trim();
            if (token.isEmpty() || "\\".equals(token) || token.startsWith("!")) {
                continue;
            }
            int stateStart = token.indexOf('[');
            if (stateStart >= 0) {
                token = token.substring(0, stateStart);
            }
            ResourceLocation id = token.indexOf(':') >= 0
                    ? ResourceLocation.tryParse(token)
                    : ResourceLocation.tryParse("minecraft:" + token);
            if (id != null && ErydonThemelios.MOD_ID.equals(id.getNamespace())) {
                blocks.add(id);
            }
        }
        return Set.copyOf(blocks);
    }

    private static byte[] read(ResourceLocation id, Resource resource) {
        try (var input = resource.open()) {
            return input.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read CTM rule " + id + ".", exception);
        }
    }

    private static Properties loadProperties(ResourceLocation id, byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            throw invalid(id, "UTF-8 BOM is not permitted");
        }
        Properties properties = new Properties();
        try (var input = new ByteArrayInputStream(bytes)) {
            properties.load(input);
            return properties;
        } catch (IOException | IllegalArgumentException exception) {
            throw new IllegalStateException("Unable to parse CTM rule " + id + ".", exception);
        }
    }

    private static Set<Direction> parseFaces(String value, ResourceLocation resourceId) {
        EnumSet<Direction> faces = EnumSet.noneOf(Direction.class);
        for (String token : value.trim().toLowerCase(Locale.ROOT).split("\\s+")) {
            switch (token) {
                case "", "\\" -> { }
                case "all" -> faces.addAll(ALL_FACES);
                case "sides" -> faces.addAll(List.of(Direction.NORTH, Direction.SOUTH,
                        Direction.WEST, Direction.EAST));
                case "top", "up" -> faces.add(Direction.UP);
                case "bottom", "down" -> faces.add(Direction.DOWN);
                case "north" -> faces.add(Direction.NORTH);
                case "south" -> faces.add(Direction.SOUTH);
                case "west" -> faces.add(Direction.WEST);
                case "east" -> faces.add(Direction.EAST);
                default -> throw invalid(resourceId, "unsupported face " + token);
            }
        }
        if (faces.isEmpty()) {
            throw invalid(resourceId, "faces must not be empty");
        }
        return Set.copyOf(faces);
    }

    private static List<ResourceLocation> parseTextureIds(String value, ResourceLocation resourceId) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<ResourceLocation> result = new ArrayList<>();
        for (String token : value.trim().split("\\s+")) {
            if (token.isEmpty() || "\\".equals(token) || "<skip>".equals(token)) {
                continue;
            }
            int dash = token.indexOf('-');
            if (dash > 0 && token.substring(0, dash).chars().allMatch(Character::isDigit)
                    && token.substring(dash + 1).chars().allMatch(Character::isDigit)) {
                int first = Integer.parseInt(token.substring(0, dash));
                int last = Integer.parseInt(token.substring(dash + 1));
                if (last < first) {
                    throw invalid(resourceId, "descending tile range " + token);
                }
                for (int index = first; index <= last; index++) {
                    result.add(resolveTextureId(Integer.toString(index), resourceId));
                }
            } else {
                result.add(resolveTextureId(token, resourceId));
            }
        }
        return List.copyOf(result);
    }

    private static ResourceLocation resolveTextureId(String token, ResourceLocation resourceId) {
        String namespace = resourceId.getNamespace();
        String path = token.replace('\\', '/');
        int namespaceSeparator = path.indexOf(':');
        if (namespaceSeparator >= 0) {
            namespace = path.substring(0, namespaceSeparator);
            path = path.substring(namespaceSeparator + 1);
        }
        if (path.startsWith("textures/")) {
            path = path.substring("textures/".length());
        } else if (path.startsWith("./")) {
            path = spriteDirectory(resourceId) + "/" + path.substring(2);
        } else if (path.indexOf('/') < 0) {
            path = spriteDirectory(resourceId) + "/" + path;
        }
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - 4);
        }
        ResourceLocation id = ResourceLocation.tryParse(namespace + ":" + path);
        if (id == null) {
            throw invalid(resourceId, "invalid texture identifier " + token);
        }
        return id;
    }

    // Bare tiles and ./paths are relative to the original sprite tree.
    private static String spriteDirectory(ResourceLocation rule) {
        String path = rule.getPath();
        return SPRITE_ROOT + path.substring(ROOT.length(), path.lastIndexOf('/'));
    }

    private static String require(Properties properties, String key, ResourceLocation resourceId) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw invalid(resourceId, "missing " + key);
        }
        return value.trim();
    }

    private static int parseInt(String value, String label, ResourceLocation resourceId) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw invalid(resourceId, label + " must be an integer");
        }
    }

    private static IllegalStateException invalid(ResourceLocation resourceId, String reason) {
        return new IllegalStateException("Unsupported Themelios CTM rule " + resourceId + ": " + reason + ".");
    }

    private static Map<String, Object> fields(Object... entries) {
        Map<String, Object> fields = new java.util.LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            fields.put((String) entries[index], entries[index + 1]);
        }
        return fields;
    }

    enum Method {
        REPEAT("repeat"),
        OVERLAY_CTM("overlay_ctm");

        private final String propertyValue;

        Method(String propertyValue) {
            this.propertyValue = propertyValue;
        }

        static Method fromProperty(String value) {
            for (Method method : values()) {
                if (method.propertyValue.equalsIgnoreCase(value.trim())) {
                    return method;
                }
            }
            throw new IllegalStateException("unsupported method " + value);
        }

        String propertyValue() {
            return propertyValue;
        }
    }

    enum OverlayLayer {
        CUTOUT("cutout"),
        TRANSLUCENT("translucent");

        private final String propertyValue;

        OverlayLayer(String propertyValue) {
            this.propertyValue = propertyValue;
        }

        static OverlayLayer fromProperty(String value, ResourceLocation resourceId) {
            for (OverlayLayer layer : values()) {
                if (layer.propertyValue.equalsIgnoreCase(value.trim())) {
                    return layer;
                }
            }
            throw invalid(resourceId, "overlay_ctm layer must be cutout or translucent");
        }
    }

    record Prepared(List<Rule> rules,
                    String sourcePacks,
                    int bytes,
                    int repeatRuleCount,
                    int overlayRuleCount,
                    long durationNanos) {
        Prepared withDuration(long durationNanos) {
            return new Prepared(rules, sourcePacks, bytes, repeatRuleCount, overlayRuleCount, durationNanos);
        }
    }

    record Rule(ResourceLocation resourceId,
                String sourcePack,
                Method method,
                List<ResourceLocation> tiles,
                Set<Direction> faces,
                Set<ResourceLocation> blocks,
                Set<ResourceLocation> matchTiles,
                boolean innerSeams,
                int priority,
                OverlayLayer layer,
                SynapheiaRepeatSelection selection,
                SynapheiaGrout grout) {
        Rule(ResourceLocation resourceId, String sourcePack, Method method, List<ResourceLocation> tiles, Set<Direction> faces,
             Set<ResourceLocation> blocks, Set<ResourceLocation> matchTiles, boolean innerSeams, int priority, OverlayLayer layer) {
            this(resourceId, sourcePack, method, tiles, faces, blocks, matchTiles, innerSeams, priority, layer,
                    SynapheiaRepeatSelection.GRID, null);
        }

        String id() {
            return resourceId + "@" + sourcePack;
        }

        boolean matches(Direction face, ResourceLocation sourceSprite) {
            return face != null && faces.contains(face)
                    && (matchTiles.isEmpty() || matchTiles.contains(sourceSprite));
        }
    }
}

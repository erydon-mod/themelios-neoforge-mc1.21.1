package com.oliver.erydonthemelios.client.texturealias;

import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class TextureAliasTestSupport {
    static final String NAMESPACE = "erydon";
    static final String ALIAS_PATH = "textures/block/pilot_alias.png";
    static final ResourceLocation ALIAS = ResourceLocation.fromNamespaceAndPath(NAMESPACE, ALIAS_PATH);

    private TextureAliasTestSupport() {
    }

    static AliasFixture singleAliasPack(String name, String contents) {
        FakePack pack = new FakePack(name);
        return populateSingleAlias(pack, NAMESPACE, ALIAS_PATH, contents);
    }

    static AliasFixture populateSingleAlias(
            FakePack pack,
            String namespace,
            String aliasPath,
            String contents
    ) {
        ResourceLocation alias = ResourceLocation.fromNamespaceAndPath(namespace, aliasPath);
        byte[] canonicalBytes = bytes(contents);
        ResourceLocation blob = blobId(namespace, canonicalBytes);
        pack.putBytes(blob, canonicalBytes);
        LinkedHashMap<ResourceLocation, ResourceLocation> aliases = new LinkedHashMap<>();
        aliases.put(alias, blob);
        addManifest(pack, namespace, aliases);
        return new AliasFixture(pack, alias, blob);
    }

    static void addManifest(
            FakePack pack,
            String namespace,
            Map<ResourceLocation, ResourceLocation> aliases
    ) {
        pack.put(
                ResourceLocation.fromNamespaceAndPath(namespace, TextureAliasManifest.MANIFEST_PATH),
                manifest(namespace, aliases)
        );
    }

    static ResourceLocation blobId(String namespace, byte[] contents) {
        return ResourceLocation.fromNamespaceAndPath(
                namespace,
                "texture_blobs/" + sha256(contents) + ".png"
        );
    }

    static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(data)
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String manifest(
            String namespace,
            Map<ResourceLocation, ResourceLocation> aliases
    ) {
        StringBuilder json = new StringBuilder(
                "{\"schema_version\":1,\"format\":\"erydon-texture-aliases\","
                        + "\"namespace\":\"" + namespace + "\",\"tier\":\"test\","
                        + "\"aliases\":["
        );
        boolean first = true;
        Set<ResourceLocation> blobs = new LinkedHashSet<>();
        for (Map.Entry<ResourceLocation, ResourceLocation> entry : aliases.entrySet()) {
            if (!first) {
                json.append(',');
            }
            first = false;
            ResourceLocation alias = entry.getKey();
            ResourceLocation target = entry.getValue();
            String fileSha = target.getPath()
                    .substring("texture_blobs/".length(), target.getPath().length() - 4);
            String logicalPath = alias.getPath();
            if (logicalPath.startsWith("textures/")) {
                logicalPath = logicalPath.substring("textures/".length());
            }
            logicalPath = logicalPath.substring(0, logicalPath.length() - 4);
            json.append("{\"file_sha256\":\"").append(fileSha)
                    .append("\",\"logical_id\":\"")
                    .append(alias.getNamespace()).append(':').append(logicalPath)
                    .append("\",\"mcmeta_present\":false,\"mcmeta_sha256\":null,")
                    .append("\"path\":\"").append(alias.getPath())
                    .append("\",\"role\":\"albedo\",\"source\":\"test\",")
                    .append("\"target\":\"assets/").append(namespace).append('/')
                    .append(target.getPath()).append("\",\"tier\":\"test\"}");
            blobs.add(target);
        }
        json.append("],\"blobs\":[");
        first = true;
        for (ResourceLocation blob : blobs) {
            if (!first) {
                json.append(',');
            }
            first = false;
            String fileSha = blob.getPath()
                    .substring("texture_blobs/".length(), blob.getPath().length() - 4);
            json.append("{\"file_sha256\":\"").append(fileSha)
                    .append("\",\"target\":\"assets/").append(namespace).append('/')
                    .append(blob.getPath()).append("\"}");
        }
        return json.append("]}").toString();
    }

    record AliasFixture(FakePack pack, ResourceLocation alias, ResourceLocation blob) {
    }

    static class FakePack implements PackResources {
        private final PackLocationInfo info;
        private final Map<ResourceLocation, byte[]> resources = new LinkedHashMap<>();
        private final Map<ResourceLocation, Integer> supplierReads = new LinkedHashMap<>();
        private int closeCount;

        FakePack(String id) {
            this.info = new PackLocationInfo(
                    id,
                    Component.literal(id),
                    PackSource.DEFAULT,
                    Optional.empty()
            );
        }

        void put(ResourceLocation id, String value) {
            putBytes(id, bytes(value));
        }

        void putBytes(ResourceLocation id, byte[] value) {
            resources.put(id, value.clone());
        }

        int closeCount() {
            return closeCount;
        }

        int supplierReads(ResourceLocation id) {
            return supplierReads.getOrDefault(id, 0);
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... segments) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
            byte[] value = type == PackType.CLIENT_RESOURCES
                    ? resources.get(id)
                    : null;
            return value == null
                    ? null
                    : () -> {
                        supplierReads.merge(id, 1, Integer::sum);
                        return new ByteArrayInputStream(value);
                    };
        }

        @Override
        public void listResources(
                PackType type,
                String namespace,
                String prefix,
                ResourceOutput consumer
        ) {
            if (type != PackType.CLIENT_RESOURCES) {
                return;
            }
            resources.entrySet().stream()
                    .filter(entry -> entry.getKey().getNamespace().equals(namespace))
                    .filter(entry -> matchesPrefix(entry.getKey().getPath(), prefix))
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> consumer.accept(
                            entry.getKey(),
                            () -> {
                                supplierReads.merge(entry.getKey(), 1, Integer::sum);
                                return new ByteArrayInputStream(entry.getValue());
                            }
                    ));
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            if (type != PackType.CLIENT_RESOURCES) {
                return Set.of();
            }
            Set<String> namespaces = new LinkedHashSet<>();
            resources.keySet().forEach(id -> namespaces.add(id.getNamespace()));
            return namespaces;
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> metaReader) {
            return null;
        }

        @Override
        public PackLocationInfo location() {
            return info;
        }

        @Override
        public void close() {
            closeCount++;
        }

        private static boolean matchesPrefix(String path, String prefix) {
            return prefix.isEmpty()
                    || path.equals(prefix)
                    || path.startsWith(prefix + "/");
        }
    }

    static final class NullStreamPack extends FakePack {
        private final Set<String> namespaces;
        private int openCount;

        NullStreamPack(String name, Set<String> namespaces) {
            super(name);
            this.namespaces = Set.copyOf(namespaces);
        }

        int openCount() {
            return openCount;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
            if (type != PackType.CLIENT_RESOURCES) {
                return null;
            }
            openCount++;
            return () -> null;
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return type == PackType.CLIENT_RESOURCES ? namespaces : Set.of();
        }
    }
}

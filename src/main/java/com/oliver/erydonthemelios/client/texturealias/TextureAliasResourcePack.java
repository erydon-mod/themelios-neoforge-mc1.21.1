package com.oliver.erydonthemelios.client.texturealias;

import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class TextureAliasResourcePack implements PackResources {
    private static final Logger LOGGER = LoggerFactory.getLogger("Themelios/TextureAliases");
    private static final String DISABLE_PROPERTY = "erydon.texture_aliases.disable";
    private static final AtomicBoolean DISABLE_WARNING_LOGGED = new AtomicBoolean();
    public static final List<String> FAMILY_NAMESPACES =
            List.of("daedalon", "erydon", "minecraft", "themelios");

    private final PackResources delegate;
    private final String namespace;
    private final Map<String, String> aliases;

    protected TextureAliasResourcePack(PackResources delegate, String namespace, TextureAliasManifest manifest)
            throws IOException {
        this.delegate = delegate;
        this.namespace = namespace;
        this.aliases = manifest.aliases();

        Map<String, String> expectedHashesByTarget = new LinkedHashMap<>();
        for (Map.Entry<String, String> alias : aliases.entrySet()) {
            String expectedSha = manifest.fileSha256(alias.getKey());
            String previousSha = expectedHashesByTarget.putIfAbsent(alias.getValue(), expectedSha);
            if (previousSha != null && !previousSha.equals(expectedSha)) {
                throw new IOException("Conflicting hashes for texture alias target in pack '"
                        + delegate.packId() + "': " + alias.getValue());
            }
        }
        for (Map.Entry<String, String> target : expectedHashesByTarget.entrySet()) {
            ResourceLocation targetId = ResourceLocation.fromNamespaceAndPath(namespace, target.getKey());
            IoSupplier<InputStream> supplier = delegate.getResource(PackType.CLIENT_RESOURCES, targetId);
            if (supplier == null) {
                throw new IOException("Dangling texture alias target in pack '" + delegate.packId()
                        + "': " + target.getKey());
            }
            byte[] bytes;
            try (InputStream input = supplier.get()) {
                bytes = input.readAllBytes();
            }
            String actualSha = sha256(bytes);
            if (!actualSha.equals(target.getValue())) {
                throw new IOException("Texture alias blob hash differs from manifest in pack '"
                        + delegate.packId() + "': " + target.getKey()
                        + " (" + actualSha + " != " + target.getValue() + ")");
            }
        }
    }

    public static PackResources wrap(PackResources pack, String namespace) {
        if (Boolean.getBoolean(DISABLE_PROPERTY)) {
            if (DISABLE_WARNING_LOGGED.compareAndSet(false, true)) {
                LOGGER.warn("Texture aliases are disabled by -D{}=true", DISABLE_PROPERTY);
            }
            return pack;
        }

        if (findHandler(pack, namespace) != null) {
            return pack;
        }
        if (!pack.getNamespaces(PackType.CLIENT_RESOURCES).contains(namespace)) {
            return pack;
        }

        try {
            TextureAliasManifest manifest = TextureAliasManifest.load(pack, namespace);
            if (manifest == null || manifest.aliases().isEmpty()) {
                return pack;
            }
            TextureAliasResourcePack aliasPack = new TextureAliasResourcePack(pack, namespace, manifest);
            LOGGER.info("Loaded {} exact texture aliases for namespace {} from pack '{}'",
                    manifest.aliases().size(), namespace, pack.packId());
            return aliasPack;
        } catch (IOException | RuntimeException exception) {
            throw closeAndWrapFailure(pack, namespace, exception);
        }
    }

    public static PackResources wrapFamilyNamespaces(PackResources pack) {
        PackResources wrapped = pack;
        for (String namespace : FAMILY_NAMESPACES) {
            wrapped = wrap(wrapped, namespace);
        }
        return wrapped;
    }

    public static List<PackResources> wrapAll(List<PackResources> packs, String namespace) {
        List<PackResources> wrapped = new ArrayList<>(packs.size());
        int currentIndex = -1;
        try {
            for (int index = 0; index < packs.size(); index++) {
                currentIndex = index;
                wrapped.add(wrap(packs.get(index), namespace));
            }
            return List.copyOf(wrapped);
        } catch (RuntimeException exception) {
            for (int index = 0; index < packs.size(); index++) {
                if (index == currentIndex) {
                    continue;
                }
                try {
                    packs.get(index).close();
                } catch (RuntimeException closeFailure) {
                    exception.addSuppressed(closeFailure);
                }
            }
            throw exception;
        }
    }

    static TextureAliasResourcePack findHandler(PackResources pack, String namespace) {
        PackResources current = pack;
        while (current instanceof TextureAliasResourcePack aliasPack) {
            if (aliasPack.handlesNamespace(namespace)) {
                return aliasPack;
            }
            current = aliasPack.delegate;
        }
        return null;
    }

    boolean handlesNamespace(String candidateNamespace) {
        return namespace.equals(candidateNamespace);
    }

    IoSupplier<InputStream> openCanonical(String aliasPath) {
        String targetPath = aliases.get(aliasPath);
        if (targetPath == null) {
            return null;
        }
        return delegate.getResource(
                PackType.CLIENT_RESOURCES,
                ResourceLocation.fromNamespaceAndPath(namespace, targetPath)
        );
    }

    boolean hasPhysical(ResourceLocation id) {
        return delegate.getResource(PackType.CLIENT_RESOURCES, id) != null;
    }

    String expectedFileSha256(String aliasPath) {
        String target = aliases.get(aliasPath);
        if (target == null || !target.startsWith("texture_blobs/")
                || !target.endsWith(".png")) {
            return null;
        }
        return target.substring("texture_blobs/".length(), target.length() - ".png".length());
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... segments) {
        return delegate.getRootResource(segments);
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        IoSupplier<InputStream> physical = delegate.getResource(type, id);
        if (physical != null || type != PackType.CLIENT_RESOURCES || !namespace.equals(id.getNamespace())) {
            return physical;
        }

        String targetPath = aliases.get(id.getPath());
        if (targetPath == null) {
            return null;
        }
        return delegate.getResource(type, ResourceLocation.fromNamespaceAndPath(namespace, targetPath));
    }

    @Override
    public void listResources(PackType type, String requestedNamespace, String prefix, ResourceOutput consumer) {
        if (type != PackType.CLIENT_RESOURCES || !namespace.equals(requestedNamespace)) {
            delegate.listResources(type, requestedNamespace, prefix, consumer);
            return;
        }

        Set<ResourceLocation> physicalIds = new HashSet<>();
        delegate.listResources(type, requestedNamespace, prefix, (id, supplier) -> {
            physicalIds.add(id);
            consumer.accept(id, supplier);
        });

        for (Map.Entry<String, String> alias : aliases.entrySet()) {
            ResourceLocation aliasId = ResourceLocation.fromNamespaceAndPath(namespace, alias.getKey());
            if (!matchesPrefix(aliasId.getPath(), prefix)
                    || physicalIds.contains(aliasId)
                    || delegate.getResource(type, aliasId) != null) {
                continue;
            }

            IoSupplier<InputStream> target = delegate.getResource(
                    PackType.CLIENT_RESOURCES,
                    ResourceLocation.fromNamespaceAndPath(namespace, alias.getValue())
            );
            if (target == null) {
                throw new IllegalStateException("Texture alias target disappeared from pack '" + delegate.packId()
                        + "': " + alias.getKey() + " -> " + alias.getValue());
            }
            consumer.accept(aliasId, target);
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return delegate.getNamespaces(type);
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> metaReader) throws IOException {
        return delegate.getMetadataSection(metaReader);
    }

    @Override
    public PackLocationInfo location() {
        return delegate.location();
    }

    @Override
    public void close() {
        delegate.close();
    }

    private static boolean matchesPrefix(String path, String prefix) {
        return prefix.isEmpty() || path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private static IllegalStateException closeAndWrapFailure(
            PackResources pack,
            String namespace,
            Exception cause
    ) {
        IllegalStateException failure = wrapFailure(pack, namespace, cause);
        try {
            pack.close();
        } catch (RuntimeException closeFailure) {
            failure.addSuppressed(closeFailure);
        }
        return failure;
    }

    private static IllegalStateException wrapFailure(
            PackResources pack,
            String namespace,
            Exception cause
    ) {
        return new IllegalStateException(
                "Invalid texture alias manifest for namespace " + namespace
                        + " in pack '" + pack.packId() + "'",
                cause
        );
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

}

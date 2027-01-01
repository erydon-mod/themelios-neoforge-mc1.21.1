package com.oliver.erydonthemelios.client.texturealias;

import org.junit.jupiter.api.Test;

/** NeoForge's JUnit launch applies the client mixin before inspecting real pack profiles. */
final class CollectionPackProfileTest {
    @Test
    void profileMetadataAndCachedAssetGateAgree() {
        CollectionPackProfileLaunchChecks.run();
    }
}

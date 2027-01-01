package com.oliver.erydonthemelios.compat;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class NeoForgeDependencyTest {
    @Test
    void requiresRegistryAliasesBeforeStartingTheMod() throws Exception {
        var metadata = Files.readString(Path.of("src/main/resources/META-INF/neoforge.mods.toml")).replace("\r\n", "\n");
        var build = new Properties();
        try (var input = Files.newInputStream(Path.of("gradle.properties"))) {
            build.load(input);
        }
        String version = build.getProperty("neo_version");
        String api = build.getProperty("ffapi_version").split("[+]")[0];
        assertTrue(metadata.contains("modId=\"neoforge\"\ntype=\"required\"\nversionRange=\"[" + version + ",21.2)\""));
        assertTrue(metadata.contains("modId=\"fabric_api\"\ntype=\"required\"\nversionRange=\"[" + api + ",)\""));
        assertEquals(void.class, Registry.class.getMethod("addAlias", ResourceLocation.class, ResourceLocation.class)
                .getReturnType());
    }
}

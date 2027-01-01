package com.oliver.erydonthemelios.client.config;

import com.oliver.erydonthemelios.ErydonThemelios;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import java.util.function.Function;

/** Follow the installed ERYDON extension without linking against ERYDON or copying its settings. */
final class ErydonSettingsBridge {
    private ErydonSettingsBridge() { }

    static Function<Screen, Screen> find() {
        try {
            var companion = ModList.get().getModContainerById("erydon").orElse(null);
            if (companion == null) return null;
            var factory = companion.getCustomExtension(IConfigScreenFactory.class).orElse(null);
            return factory == null ? null : parent -> factory.createScreen(companion, parent);
        } catch (LinkageError | RuntimeException failure) {
            ErydonThemelios.LOGGER.warn("Compatible ERYDON settings screen is unavailable", failure);
            return null;
        }
    }
}

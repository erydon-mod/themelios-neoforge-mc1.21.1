package com.oliver.erydonthemelios.client.config;

import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Explicit links to the current public help and community pages. */
final class FamilyHelpScreen extends ThemeliosSettingsPage {
    FamilyHelpScreen(Screen parent) {
        super(parent, Component.translatable("screen.erydon_family.help.title"));
    }

    @Override protected void buildContent() {
        link("support", "https://www.erydon.co.uk/support");
        link("community", "https://discord.gg/MaqUvVgTFm");
        link("product", "https://www.erydon.co.uk/collection/themelios");
    }

    private void link(String key, String url) {
        button(Component.translatable("screen.erydon_family.help." + key),
                button -> ConfirmLinkScreen.confirmLinkNow(this, url, false)).setTooltip(Tooltip.create(Component.literal(url)));
    }
}

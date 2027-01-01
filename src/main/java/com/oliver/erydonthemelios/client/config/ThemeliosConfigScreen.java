package com.oliver.erydonthemelios.client.config;

import com.oliver.erydonthemelios.ErydonThemelios;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import java.io.IOException;

/** Client drafts survive resize and navigation; only Save changes the shared notice preference. */
public final class ThemeliosConfigScreen extends ThemeliosSettingsPage {
    private final Function<Screen, Screen> erydon = ErydonSettingsBridge.find();
    private boolean notice = true;
    private Component error;

    public ThemeliosConfigScreen(Screen parent) {
        super(parent, Component.translatable("screen.themelios.config.title"));
        try {
            notice = FamilyClientOptions.readNotice();
        } catch (IOException failure) {
            ErydonThemelios.LOGGER.warn("Could not open ERYDON family client preferences", failure);
            error = Component.translatable("screen.erydon_family.config.load_failed");
        }
    }

    @Override protected void buildContent() {
        paragraph(assetInfo());
        paragraph(ownership());
        if (error != null) paragraph(error, ThemeliosConfigUi.ERROR_COLOR);
        var shared = button(Component.translatable("screen.erydon_family.config.open_erydon"), button -> openErydon());
        shared.active = erydon != null;
        shared.setTooltip(Tooltip.create(Component.translatable("screen.erydon_family.config.shared_help")));
        button(noticeLabel(), button -> {
            notice = !notice;
            button.setMessage(noticeLabel());
        }).setTooltip(Tooltip.create(Component.translatable("screen.erydon_family.config.notice_help")));
        buttonPair(Component.translatable("screen.erydon_family.pack.button"), Component.translatable("screen.erydon_family.pack.help"),
                button -> { if (minecraft != null) minecraft.setScreen(new CollectionPackStatusScreen(this)); },
                Component.translatable("screen.erydon_family.help.title"), Component.translatable("tooltip.themelios.help"),
                button -> { if (minecraft != null) minecraft.setScreen(new FamilyHelpScreen(this)); });
    }

    @Override protected void buildFooter() {
        int half = (panel.contentWidth() - 8) / 2;
        footerButton(panel.contentLeft(), half, Component.translatable("screen.erydon_family.config.save"),
                button -> save(), ThemeliosConfigUi.Button.Style.PRIMARY)
                .setTooltip(Tooltip.create(Component.translatable("tooltip.themelios.save")));
        footerButton(panel.contentLeft() + half + 8, half, CommonComponents.GUI_CANCEL,
                button -> onClose(), ThemeliosConfigUi.Button.Style.QUIET)
                .setTooltip(Tooltip.create(Component.translatable("tooltip.themelios.cancel")));
    }

    private Component assetInfo() {
        String generation = FabricLoader.getInstance().getModContainer("themelios")
                .map(mod -> mod.getMetadata().getCustomValue("erydon:family_compatibility_generation"))
                .map(value -> Integer.toString(value.getAsNumber().intValue())).orElse("?");
        return Component.translatable("screen.erydon_family.config.assets", generation);
    }

    private Component ownership() {
        return Component.translatable(erydon == null ? "screen.erydon_family.config.standalone"
                : "screen.erydon_family.config.shared");
    }

    private Component noticeLabel() {
        return Component.translatable("screen.erydon_family.config.notice", notice ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private void openErydon() {
        if (minecraft == null || erydon == null) return;
        try {
            Screen screen = erydon.apply(this);
            if (screen == null) throw new IllegalStateException("ERYDON returned no settings screen");
            minecraft.setScreen(screen);
        } catch (RuntimeException | LinkageError failure) {
            ErydonThemelios.LOGGER.warn("Could not open ERYDON settings", failure);
            showError(Component.translatable("screen.erydon_family.config.open_failed"));
        }
    }

    private void save() {
        try {
            FamilyClientOptions.saveNotice(notice);
            onClose();
        } catch (IOException failure) {
            ErydonThemelios.LOGGER.warn("Could not save ERYDON family client preferences", failure);
            showError(Component.translatable("screen.erydon_family.config.save_failed"));
        }
    }

    private void showError(Component message) {
        if (minecraft != null) minecraft.setScreen(new FamilyMessageScreen(this, message));
        else error = message;
    }
}

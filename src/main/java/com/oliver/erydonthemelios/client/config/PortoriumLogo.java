package com.oliver.erydonthemelios.client.config;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;

/** One filtered texture, sampled only while a settings page is visible. */
final class PortoriumLogo {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("themelios", "textures/gui/themelios-logo-gui.png");
    private static final int FRAME_WIDTH = 256;
    private static final int FRAME_HEIGHT = 89;
    private static final int COLUMNS = 8;
    private static final int FRAME_COUNT = 142;
    // The last row contains unused cells. Include it in the UV scale but never play those cells.
    static final int SHEET_HEIGHT = ((FRAME_COUNT + COLUMNS - 1) / COLUMNS) * FRAME_HEIGHT;
    static final int TOP = 7;
    static final int HEIGHT = 32;
    static final int WIDTH = Math.round(HEIGHT * FRAME_WIDTH / (float) FRAME_HEIGHT);

    private PortoriumLogo() { }

    static boolean available(ResourceManager resources) {
        return resources.getResource(TEXTURE).isPresent();
    }

    static boolean fits(ThemeliosConfigLayout.Frame panel, boolean available) {
        return available && panel.contentWidth() >= WIDTH
                && panel.contentHeight() >= ThemeliosConfigLayout.BUTTON_HEIGHT;
    }

    static int frameAt(long milliseconds) {
        return Math.floorMod(milliseconds / 50L, FRAME_COUNT);
    }

    static void draw(GuiGraphics context, int centerX, int panelTop) {
        int frame = frameAt(Util.getMillis());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            context.blit(TEXTURE, centerX - WIDTH / 2, panelTop + TOP, WIDTH, HEIGHT,
                    (float) (frame % COLUMNS * FRAME_WIDTH), (float) (frame / COLUMNS * FRAME_HEIGHT),
                    FRAME_WIDTH, FRAME_HEIGHT, COLUMNS * FRAME_WIDTH, SHEET_HEIGHT);
        } finally {
            RenderSystem.disableBlend();
        }
    }
}

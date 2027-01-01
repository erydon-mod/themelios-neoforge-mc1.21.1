package com.oliver.erydonthemelios.client;

import com.oliver.erydonthemelios.client.texturealias.FamilyTextureAliasCoordinator;
import com.oliver.erydonthemelios.client.config.FamilyClientOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

/**
 * Replaces the old command advert with one concise resource-pack notice on
 * each connection. Family leader election prevents duplicate family notices.
 */
public final class CollectionResourcePackNotice {
    private static final String MODRINTH_URL = "https://modrinth.com/user/ERYDON";
    private static final String CURSEFORGE_URL =
            "https://www.curseforge.com/members/erydon/projects";

    private CollectionResourcePackNotice() {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(() -> showIfNeeded(client)));
    }

    private static void showIfNeeded(Minecraft client) {
        if (!FamilyTextureAliasCoordinator.isLeader()
                || client.player == null || !FamilyClientOptions.showResourcePackNotice()) {
            return;
        }

        MutableComponent modrinth = link(
                MODRINTH_URL,
                "message.erydon_family.resource_packs.modrinth",
                "message.erydon_family.resource_packs.open_modrinth"
        );
        MutableComponent curseForge = link(
                CURSEFORGE_URL,
                "message.erydon_family.resource_packs.curseforge",
                "message.erydon_family.resource_packs.open_curseforge"
        );
        MutableComponent message = Component.literal("[ERYDON] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.translatable(
                        "message.erydon_family.resource_packs.notice",
                        modrinth,
                        curseForge
                ).withStyle(ChatFormatting.YELLOW));
        client.player.displayClientMessage(message, false);
    }

    private static MutableComponent link(
            String url,
            String labelKey,
            String hoverKey
    ) {
        return Component.translatable(labelKey)
                .withStyle(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable(hoverKey)
                        )));
    }
}

package com.oliver.erydonthemelios.options;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.item.BlockItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import org.lwjgl.glfw.GLFW;
import java.util.List;
import java.util.Map;
import java.util.function.*;

/** One remappable binding, with independently installed and versioned providers. */
public final class OptionsClient implements ClientModInitializer {
    private static final String API = "erydon:options/v1/";
    @Override public void onInitializeClient() {
        var loader = FabricLoader.getInstance();
        var share = loader.getObjectShare();
        share.put(API + Options.ID, (Function<BlockPos, Map<String,Object>>) OptionsClient::model);
        if (!loader.isModLoaded("oikos") && share.putIfAbsent(API + "owner", Options.ID) == null) {
            var key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.erydon.options",
                    GLFW.GLFW_KEY_J, "key.categories.gameplay"));
            bind(key);
            ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                while (key.consumeClick()) {
                    if (mc.screen == null && mc.player != null && !Screen.hasShiftDown()) openTarget(mc);
                }
            });
        }
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!(stack.getItem() instanceof BlockItem item) || !Options.owns(item.getBlock().defaultBlockState())) return;
            var client = Minecraft.getInstance();
            if (client.player == null || !client.player.isCreative() || !(share.get(API + "key") instanceof KeyMapping key)) return;
            var state = item.getBlock().defaultBlockState();
            if (!state.getProperties().isEmpty() && !OptionPolicy.controls(client.level, client.player.blockPosition(), state).isEmpty())
                lines.add(FamilyUi.text(key.getTranslatedKeyMessage().getString() + " · Block options").copy().withStyle(ChatFormatting.DARK_GRAY));
        });
    }

    public static void bind(KeyMapping key) {
        FabricLoader.getInstance().getObjectShare().put(API + "key", key);
    }

    @SuppressWarnings("unchecked")
    public static Draft at(BlockPos pos) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isCreative() || !mc.level.hasChunkAt(pos)) return null;
        String id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).getNamespace();
        Object factory = FabricLoader.getInstance().getObjectShare().get(API + id);
        if (!(factory instanceof Function<?, ?>)) return null;
        var model = ((Function<BlockPos, Map<String,Object>>)factory).apply(pos);
        return model == null ? null : new Draft(model);
    }

    public static boolean openTarget(Minecraft mc) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return false;
        Draft draft = at(hit.getBlockPos());
        if (draft == null) return false;
        mc.setScreen(new OptionsScreen(draft));
        return true;
    }

    static String value(BlockState state, Property<?> property) {

        if (!state.hasProperty(property)) return "Adjust";
        Object v = state.getValue(property);
        return v instanceof Boolean b ? (b ? "On" : "Off") : Draft.title(v.toString());
    }

    private static Map<String,Object> model(BlockPos hit) {
        var mc = Minecraft.getInstance();
        var world = mc.level;
        if (world == null || !ClientPlayNetworking.canSend(Options.CHANNEL)) return null;
        var pos = OptionPolicy.anchor(world, hit);
        if (pos == null || !world.hasChunkAt(pos)) return null;
        var start = world.getBlockState(pos);
        if (!Options.owns(start) || OptionPolicy.controls(world, pos, start).isEmpty()) return null;
        Predicate<List<BlockState>> send = path -> {
            if (world != mc.level || !world.hasChunkAt(pos) || world.getBlockState(pos) != start
                    || !ClientPlayNetworking.canSend(Options.CHANNEL)) return false;
            ClientPlayNetworking.send(new Options.Edit(hit, pos, Block.getId(start),
                    path.stream().mapToInt(Block::getId).toArray()));
            return true;
        };
        return Map.of("pos", pos, "state", start, "submit", send,
                "label", (BiFunction<BlockState,Property<?>,String>) OptionsClient::value,
                "controls", (Function<BlockState,List<Property<?>>>) s -> OptionPolicy.controls(world, pos, s),
                "choices", (BiFunction<BlockState,Property<?>,List<BlockState>>) (s,p) -> OptionPolicy.choices(world, pos, s, p));
    }
}

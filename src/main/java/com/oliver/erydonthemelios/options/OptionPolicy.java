package com.oliver.erydonthemelios.options;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import java.util.List;
import java.util.Set;

public final class OptionPolicy {
    // Neighbour shapes, waterlogging and slab ownership stay with vanilla.
    private static final Set<String> ADJUSTABLE = Set.of("layers", "axis", "top", "facing", "half");

    public static BlockPos anchor(BlockGetter world, BlockPos pos) { return pos; }

    public static List<Property<?>> controls(BlockGetter world, BlockPos pos, BlockState state) {
        return state.getProperties().stream().filter(p -> ADJUSTABLE.contains(p.getName())).toList();
    }

    public static List<BlockState> choices(BlockGetter world, BlockPos pos, BlockState state, Property<?> p) {
        return Options.values(state, p);
    }

    public static boolean apply(ServerPlayer player, BlockPos pos, BlockState old, BlockState state) {
        var world = player.serverLevel();
        return world.getBlockState(pos) == old && state.canSurvive(world, pos)
                && world.setBlock(pos, state, Block.UPDATE_ALL);
    }
}

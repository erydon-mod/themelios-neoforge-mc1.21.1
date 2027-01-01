package com.oliver.erydonthemelios.block;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.core.Direction;

public final class StoneSlabBlock extends SlabBlock {
    public StoneSlabBlock(Properties settings) {
        super(settings);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState neighbor, Direction side) {
        return StoneFaceCulling.hidden(state, neighbor, side);
    }
}

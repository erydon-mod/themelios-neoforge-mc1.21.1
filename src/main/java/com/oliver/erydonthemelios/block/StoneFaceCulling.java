package com.oliver.erydonthemelios.block;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.EmptyBlockGetter;

/** Only these solid, single-cuboid models exactly match their cached collision shapes. */
final class StoneFaceCulling {
    // Use the same opt-out as ERYDON when a pack replaces the shared models.
    static final boolean ENABLED = Boolean.parseBoolean(
            System.getProperty("erydon.perf.stoneFaceCulling", "true"));

    private StoneFaceCulling() {}

    static boolean hidden(BlockState state, BlockState neighbor, Direction side) {
        // Exact types exclude glass variants and other subclasses with different geometry.
        if (!ENABLED || !supported(neighbor.getBlock().getClass()) || !supported(state.getBlock().getClass())) {
            return false;
        }
        return covered(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                neighbor.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), side);
    }

    private static boolean supported(Class<?> type) {
        return type == LayerBlock.class || type == LayerVerticalBlock.class
                || type == VerticalSliceBlock.class || type == HorizontalSliceBlock.class
                || type == PostBlock.class || type == StoneSlabBlock.class;
    }

    // All coordinates are exact multiples of 1/16. Compare the two in-plane intervals
    // directly instead of allocating two face shapes per neighbor during a chunk build.
    static boolean covered(VoxelShape from, VoxelShape to, Direction side) {
        Axis normal = side.getAxis();
        if (side.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
            if (from.max(normal) != 1 || to.min(normal) != 0) return false;
        } else if (from.min(normal) != 0 || to.max(normal) != 1) {
            return false;
        }
        return (normal == Axis.X || contains(to, from, Axis.X))
                && (normal == Axis.Y || contains(to, from, Axis.Y))
                && (normal == Axis.Z || contains(to, from, Axis.Z));
    }

    private static boolean contains(VoxelShape outer, VoxelShape inner, Axis axis) {
        return outer.min(axis) <= inner.min(axis) && outer.max(axis) >= inner.max(axis);
    }
}

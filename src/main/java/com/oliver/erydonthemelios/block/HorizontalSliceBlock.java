package com.oliver.erydonthemelios.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;

@SuppressWarnings("deprecation")
public class HorizontalSliceBlock extends Block implements SimpleWaterloggedBlock {
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty TOP = BooleanProperty.create("top");

    private static final VoxelShape[][][] SHAPES = new VoxelShape[4][2][8];

    static {
        for (int i = 1; i <= 8; i++) {
            int d = i * 2;

            SHAPES[idx(Direction.NORTH)][0][i - 1] = Block.box(0, 0, 0, 16, d, d);
            SHAPES[idx(Direction.NORTH)][1][i - 1] = Block.box(0, 16 - d, 0, 16, 16, d);

            SHAPES[idx(Direction.SOUTH)][0][i - 1] = Block.box(0, 0, 16 - d, 16, d, 16);
            SHAPES[idx(Direction.SOUTH)][1][i - 1] = Block.box(0, 16 - d, 16 - d, 16, 16, 16);

            SHAPES[idx(Direction.EAST)][0][i - 1] = Block.box(16 - d, 0, 0, 16, d, 16);
            SHAPES[idx(Direction.EAST)][1][i - 1] = Block.box(16 - d, 16 - d, 0, 16, 16, 16);

            SHAPES[idx(Direction.WEST)][0][i - 1] = Block.box(0, 0, 0, d, d, 16);
            SHAPES[idx(Direction.WEST)][1][i - 1] = Block.box(0, 16 - d, 0, d, 16, 16);
        }
    }

    public HorizontalSliceBlock(Properties settings) {
        super(settings.noOcclusion());
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(LAYERS, 1)
                .setValue(WATERLOGGED, false)
                .setValue(FACING, Direction.NORTH)
                .setValue(TOP, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, WATERLOGGED, FACING, TOP);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState neighbor, Direction side) {
        return StoneFaceCulling.hidden(state, neighbor, side);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[idx(state.getValue(FACING))][state.getValue(TOP) ? 1 : 0][state.getValue(LAYERS) - 1];
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[idx(state.getValue(FACING))][state.getValue(TOP) ? 1 : 0][state.getValue(LAYERS) - 1];
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
        return true;
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (context.getItemInHand().is(asItem())) {
            return LayerPlacement.canMerge(state.getValue(LAYERS), context,
                    LayerPlacement.horizontalSliceFaces(state.getValue(FACING), state.getValue(TOP)));
        }
        return state.getValue(LAYERS) == 1 && super.canBeReplaced(state, context);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        BlockState existing = ctx.getLevel().getBlockState(pos);
        if (existing.is(this)) {
            if (!canBeReplaced(existing, ctx)) {
                return null;
            }
            return existing
                    .setValue(LAYERS, Math.min(8, existing.getValue(LAYERS) + 1))
                    .setValue(WATERLOGGED, existing.getValue(WATERLOGGED))
                    .setValue(FACING, existing.getValue(FACING))
                    .setValue(TOP, existing.getValue(TOP));
        }

        boolean waterlogged = ctx.getLevel().getFluidState(pos).getType() == Fluids.WATER;
        Placement placement = resolvePlacement(pos, ctx.getClickLocation(), ctx.getClickedFace());

        return this.defaultBlockState()
                .setValue(FACING, placement.facing())
                .setValue(TOP, placement.top())
                .setValue(WATERLOGGED, waterlogged);
    }


    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighborState,
                                                LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        }
        return super.updateShape(state, dir, neighborState, world, pos, neighborPos);
    }

    private static Placement resolvePlacement(BlockPos pos, Vec3 hit, Direction side) {
        double fracX = hit.x - pos.getX();
        double fracY = hit.y - pos.getY();
        double fracZ = hit.z - pos.getZ();

        if (side == Direction.UP) {
            return new Placement(nearestEdge(fracX, fracZ), false);
        }
        if (side == Direction.DOWN) {
            return new Placement(nearestEdge(fracX, fracZ), true);
        }

        return new Placement(side.getOpposite(), fracY > 0.5D);
    }

    private static Direction nearestEdge(double fracX, double fracZ) {
        double north = fracZ;
        double south = 1.0D - fracZ;
        double west = fracX;
        double east = 1.0D - fracX;

        double min = north;
        Direction edge = Direction.NORTH;
        if (south < min) {
            min = south;
            edge = Direction.SOUTH;
        }
        if (west < min) {
            min = west;
            edge = Direction.WEST;
        }
        if (east < min) {
            edge = Direction.EAST;
        }
        return edge;
    }

    private static int idx(Direction direction) {
        return switch (direction) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    private record Placement(Direction facing, boolean top) {
    }
}

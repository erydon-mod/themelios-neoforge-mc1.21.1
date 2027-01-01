package com.oliver.erydonthemelios.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;

@SuppressWarnings("deprecation")
public class LayerVerticalBlock extends Block implements SimpleWaterloggedBlock {
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final VoxelShape[][] SHAPES = new VoxelShape[4][8];

    static {
        for (int layers = 1; layers <= 8; layers++) {
            int depth = layers * 2;
            SHAPES[index(Direction.NORTH)][layers - 1] = Block.box(0, 0, 0, 16, 16, depth);
            SHAPES[index(Direction.SOUTH)][layers - 1] = Block.box(0, 0, 16 - depth, 16, 16, 16);
            SHAPES[index(Direction.WEST)][layers - 1] = Block.box(0, 0, 0, depth, 16, 16);
            SHAPES[index(Direction.EAST)][layers - 1] = Block.box(16 - depth, 0, 0, 16, 16, 16);
        }
    }

    public LayerVerticalBlock(Properties settings) {
        super(settings.noOcclusion());
        registerDefaultState(defaultBlockState()
                .setValue(LAYERS, 1)
                .setValue(WATERLOGGED, false)
                .setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, WATERLOGGED, FACING);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState neighbor, Direction side) {
        return StoneFaceCulling.hidden(state, neighbor, side);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[index(state.getValue(FACING))][state.getValue(LAYERS) - 1];
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return getShape(state, world, pos, context);
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (context.getItemInHand().is(asItem())) {
            return LayerPlacement.canMerge(state.getValue(LAYERS), context,
                    LayerPlacement.verticalLayerFaces(state.getValue(FACING)));
        }
        return false;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState existing = context.getLevel().getBlockState(pos);
        if (existing.getBlock() == this) {
            if (!canBeReplaced(existing, context)) {
                return null;
            }
            return existing.setValue(LAYERS, existing.getValue(LAYERS) + 1);
        }

        Direction side = context.getClickedFace();
        Player player = context.getPlayer();
        Direction facing = side.getAxis().isHorizontal()
                ? side.getOpposite()
                : player == null ? Direction.NORTH : player.getDirection();
        FluidState fluid = context.getLevel().getFluidState(pos);

        return defaultBlockState()
                .setValue(FACING, facing)
                .setValue(LAYERS, 1)
                .setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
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
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                                LevelAccessor world, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        }
        return super.updateShape(state, direction, neighborState, world, pos, neighborPos);
    }

    private static int index(Direction direction) {
        return switch (direction) {
            case SOUTH -> 1;
            case WEST -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }
}

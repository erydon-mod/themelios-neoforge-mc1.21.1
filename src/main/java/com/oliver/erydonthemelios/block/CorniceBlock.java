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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;

import java.util.EnumMap;
import java.util.Map;

/** A top-edge cornice that can hold one run or two perpendicular runs. */
@SuppressWarnings("deprecation")
public final class CorniceBlock extends Block implements SimpleWaterloggedBlock {
    public static final EnumProperty<CorniceShape> SHAPE =
            EnumProperty.create("shape", CorniceShape.class);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final Map<Size, Map<CorniceShape, VoxelShape>> SHAPES = createShapes();

    private final Size size;

    public CorniceBlock(Properties settings, Size size) {
        super(settings.noOcclusion());
        this.size = size;
        registerDefaultState(stateDefinition.any()
                .setValue(SHAPE, CorniceShape.NORTH)
                .setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SHAPE, WATERLOGGED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos,
                                      CollisionContext context) {
        return SHAPES.get(size).get(state.getValue(SHAPE));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos,
                                        CollisionContext context) {
        return getShape(state, world, pos, context);
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (!context.getItemInHand().is(asItem())) {
            return false;
        }
        CorniceShape shape = state.getValue(SHAPE);
        return shape.isStraight() && shape.add(edgeFor(context, true)) != null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        boolean waterlogged = context.getLevel().getFluidState(context.getClickedPos()).getType()
                == Fluids.WATER;

        if (!existing.is(this)) {
            return defaultBlockState()
                    .setValue(SHAPE, CorniceShape.of(edgeFor(context, false)))
                    .setValue(WATERLOGGED, waterlogged);
        }

        CorniceShape combined = existing.getValue(SHAPE).add(edgeFor(context, true));
        return combined == null ? null : existing.setValue(SHAPE, combined);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction,
                                                BlockState neighborState, LevelAccessor world,
                                                BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        }
        return super.updateShape(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(SHAPE, state.getValue(SHAPE).rotate(rotation));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(SHAPE, state.getValue(SHAPE).mirror(mirror));
    }

    private static Direction edgeFor(BlockPlaceContext context, boolean replacingCornice) {
        if (!replacingCornice && context.getClickedFace().getAxis().isHorizontal()) {
            return context.getClickedFace().getOpposite();
        }

        BlockPos pos = context.getClickedPos();
        Vec3 hit = context.getClickLocation();
        double x = clamp(hit.x - pos.getX());
        double z = clamp(hit.z - pos.getZ());
        double closest = z;
        Direction edge = Direction.NORTH;
        if (1.0D - x < closest) {
            closest = 1.0D - x;
            edge = Direction.EAST;
        }
        if (1.0D - z < closest) {
            closest = 1.0D - z;
            edge = Direction.SOUTH;
        }
        if (x < closest) {
            edge = Direction.WEST;
        }
        return edge;
    }

    private static double clamp(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }

    private static Map<Size, Map<CorniceShape, VoxelShape>> createShapes() {
        Map<Size, Map<CorniceShape, VoxelShape>> bySize = new EnumMap<>(Size.class);
        for (Size size : Size.values()) {
            Map<Direction, VoxelShape> runs = new EnumMap<>(Direction.class);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                runs.put(direction, createRun(size.boxes, direction));
            }

            Map<CorniceShape, VoxelShape> shapes = new EnumMap<>(CorniceShape.class);
            for (CorniceShape shape : CorniceShape.values()) {
                VoxelShape result = runs.get(shape.first);
                if (shape.second != null) {
                    result = Shapes.or(result, runs.get(shape.second));
                }
                shapes.put(shape, result.optimize());
            }
            bySize.put(size, Map.copyOf(shapes));
        }
        return Map.copyOf(bySize);
    }

    private static VoxelShape createRun(double[][] boxes, Direction direction) {
        VoxelShape result = Shapes.empty();
        for (double[] box : boxes) {
            double minX = box[0];
            double minY = box[1];
            double minZ = box[2];
            double maxX = box[3];
            double maxY = box[4];
            double maxZ = box[5];
            VoxelShape part = switch (direction) {
                case EAST -> box(16.0D - maxZ, minY, minX,
                        16.0D - minZ, maxY, maxX);
                case SOUTH -> box(16.0D - maxX, minY, 16.0D - maxZ,
                        16.0D - minX, maxY, 16.0D - minZ);
                case WEST -> box(minZ, minY, 16.0D - maxX,
                        maxZ, maxY, 16.0D - minX);
                default -> box(minX, minY, minZ, maxX, maxY, maxZ);
            };
            result = Shapes.or(result, part);
        }
        return result.optimize();
    }

    public enum Size {
        SMALL(new double[][]{
                {-2.0D, 13.0D, 0.0D, 18.0D, 15.0D, 2.0D},
                {-3.0D, 15.0D, 0.0D, 19.0D, 16.0D, 3.0D},
                {-1.0D, 10.0D, 0.0D, 17.0D, 13.0D, 1.0D}
        }),
        LARGE(new double[][]{
                {-6.0D, 10.0D, 0.0D, 22.0D, 14.0D, 6.0D},
                {-8.0D, 14.0D, 0.0D, 24.0D, 16.0D, 8.0D},
                {-4.0D, 0.0D, 0.0D, 20.0D, 10.0D, 4.0D}
        });

        private final double[][] boxes;

        Size(double[][] boxes) {
            this.boxes = boxes;
        }
    }

    public enum CorniceShape implements StringRepresentable {
        NORTH("north", Direction.NORTH, null),
        EAST("east", Direction.EAST, null),
        SOUTH("south", Direction.SOUTH, null),
        WEST("west", Direction.WEST, null),
        NORTH_EAST("north_east", Direction.NORTH, Direction.EAST),
        EAST_SOUTH("east_south", Direction.EAST, Direction.SOUTH),
        SOUTH_WEST("south_west", Direction.SOUTH, Direction.WEST),
        WEST_NORTH("west_north", Direction.WEST, Direction.NORTH);

        private final String name;
        private final Direction first;
        private final Direction second;

        CorniceShape(String name, Direction first, Direction second) {
            this.name = name;
            this.first = first;
            this.second = second;
        }

        public boolean isStraight() {
            return second == null;
        }

        public CorniceShape add(Direction direction) {
            if (!isStraight() || direction == first || direction.getAxis() == first.getAxis()) {
                return null;
            }
            return of(first, direction);
        }

        CorniceShape rotate(Rotation rotation) {
            return of(rotation.rotate(first), second == null ? null : rotation.rotate(second));
        }

        CorniceShape mirror(Mirror mirror) {
            return of(mirror.mirror(first), second == null ? null : mirror.mirror(second));
        }

        static CorniceShape of(Direction direction) {
            return of(direction, null);
        }

        private static CorniceShape of(Direction first, Direction second) {
            if (second == null || first == second) {
                return switch (first) {
                    case EAST -> EAST;
                    case SOUTH -> SOUTH;
                    case WEST -> WEST;
                    default -> NORTH;
                };
            }
            if (contains(first, second, Direction.NORTH, Direction.EAST)) {
                return NORTH_EAST;
            }
            if (contains(first, second, Direction.EAST, Direction.SOUTH)) {
                return EAST_SOUTH;
            }
            if (contains(first, second, Direction.SOUTH, Direction.WEST)) {
                return SOUTH_WEST;
            }
            if (contains(first, second, Direction.WEST, Direction.NORTH)) {
                return WEST_NORTH;
            }
            throw new IllegalArgumentException("Cornice edges must be adjacent");
        }

        private static boolean contains(Direction first, Direction second,
                                        Direction expectedFirst, Direction expectedSecond) {
            return first == expectedFirst && second == expectedSecond
                    || first == expectedSecond && second == expectedFirst;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}

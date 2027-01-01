package com.oliver.erydonthemelios.gametest;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.ArrayList;
import java.util.List;

/** Check the actual 1.21.1 block states and their registered collision shapes. */
@GameTestHolder("themelios_gametest")
@PrefixGameTestTemplate(false)
public final class StoneJoinGameTests {
    @GameTest(template = "empty")
    public void dryAndWaterloggedJoins(GameTestHelper context) {
        boolean enabled = Boolean.parseBoolean(System.getProperty("erydon.perf.stoneFaceCulling", "true"));
        List<BlockState> boxes = new ArrayList<>();
        for (String shape : List.of("layer", "layer_vertical", "slice_horizontal", "slice_vertical", "post", "slab")) {
            boxes.addAll(block(shape).getStateDefinition().getPossibleStates());
        }
        var world = context.getLevel();
        for (var from : boxes) {
            var fromShape = from.getCollisionShape(world, BlockPos.ZERO);
            for (var to : boxes) {
                var toShape = to.getCollisionShape(world, BlockPos.ZERO);
                for (Direction side : Direction.values()) {
                    boolean expected = enabled && Shapes.blockOccudes(fromShape, toShape, side);
                    if (from.skipRendering(to, side) != expected) {
                        context.assertTrue(false, from + " facing " + side + " against " + to);
                    }
                }
            }
            context.assertTrue(!from.skipRendering(Blocks.GLASS.defaultBlockState(), Direction.UP),
                    "Do not hide faces against glass");
        }

        for (var cylinder : List.of(block("cylinder_small"), block("cylinder_large"))) {
            for (var from : cylinder.getStateDefinition().getPossibleStates()) {
                var oppositeWater = from.cycle(BlockStateProperties.WATERLOGGED);
                for (Direction side : Direction.values()) {
                    boolean cap = enabled && side.getAxis() == Direction.Axis.Y;
                    context.assertTrue(from.skipRendering(oppositeWater, side) == cap, "Matching cylinder ends");
                    context.assertTrue(!from.skipRendering(boxes.get(0), side), "Cylinder and layer");
                }
                var other = block(cylinder == block("cylinder_small") ? "cylinder_large" : "cylinder_small");
                context.assertTrue(!from.skipRendering(other.defaultBlockState(), Direction.UP), "Unequal cylinder ends");
            }
        }
        context.succeed();
    }

    private static Block block(String shape) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("themelios", "aganite_" + shape)).orElseThrow();
    }
}

package com.oliver.erydonthemelios.gametest;

import com.oliver.erydonthemelios.block.CorniceBlock;
import com.oliver.erydonthemelios.migration.ThemeliosIdMigration;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Runs against the production registries and normally loaded vanilla loot manager. */
@GameTestHolder("themelios_gametest")
@PrefixGameTestTemplate(false)
public final class BlockLootGameTests {
    private static final String PACK_FOLDER = "themelios-loot-validation-override";
    private static final String PACK_ID = "file/" + PACK_FOLDER;

    @GameTest(template = "empty", timeoutTicks = 1200)
    public void nativeQuantityAliasesWaterAndHigherPriorityDataPacks(GameTestHelper context) {
        MinecraftServer server = context.getLevel().getServer();
        List<String> original = new ArrayList<>(LootTestVersion.enabledPacks(server));
        // A previous failed test may have left its isolated-world fixture enabled.
        boolean wasEnabled = original.remove(PACK_ID);
        CompletableFuture<Void> initial = wasEnabled
                ? server.reloadResources(original) : CompletableFuture.completedFuture(null);
        CompletableFuture<?>[] pending = {initial};
        int[] phase = {0};
        Results results = new Results(context);
        context.failIfEver(() -> {
            if (phase[0] == 3 || !pending[0].isDone()) return;
            try {
                // isDone above prevents blocking the server thread during either reload.
                pending[0].join();
                if (phase[0] == 0) {
                    checkNativeCatalogue(context, results);
                    results.assertSuccess();
                    writeOverridePack(server);
                    server.getPackRepository().reload();
                    List<String> enabled = new ArrayList<>(original);
                    enabled.add(PACK_ID); // Last enabled pack has the highest data priority.
                    phase[0] = 1;
                    pending[0] = server.reloadResources(enabled);
                } else if (phase[0] == 1) {
                    results.check("data_pack_nonempty_override", state("aganite_layer").setValue(
                            (IntegerProperty) state("aganite_layer").getBlock().getStateDefinition().getProperty("layers"), 8),
                            Items.DIAMOND, 3);
                    results.check("data_pack_empty_override", state("aganite_slab").setValue(SlabBlock.TYPE, SlabType.DOUBLE),
                            Items.AIR, 0);
                    phase[0] = 2;
                    pending[0] = server.reloadResources(original);
                } else {
                    BlockState layer = state("aganite_layer");
                    results.check("native_after_override_removed", layer.setValue(
                            (IntegerProperty) layer.getBlock().getStateDefinition().getProperty("layers"), 8), layer.getBlock().asItem(), 8);
                    results.check("native_slab_after_override_removed", state("aganite_slab").setValue(SlabBlock.TYPE, SlabType.DOUBLE),
                            state("aganite_slab").getBlock().asItem(), 2);
                    results.report();
                    results.assertSuccess();
                    phase[0] = 3;
                    context.succeed();
                }
            } catch (IOException | RuntimeException exception) {
                phase[0] = 3;
                context.assertTrue(false, "Loot data-pack test failed: " + exception);
            }
        });
    }

    private static void checkNativeCatalogue(GameTestHelper context, Results results) {
        results.check("vanilla_positive_control", Blocks.DIRT.defaultBlockState(), Items.DIRT, 1);
        List<Block> blocks = BuiltInRegistries.BLOCK.stream()
                .filter(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("themelios")).toList();
        context.assertTrue(blocks.size() == 3588, "Exercise all 3,588 canonical Themelios blocks");
        int stackables = 0, slabs = 0, cornices = 0;
        HashSet<Class<?>> orientationSamples = new HashSet<>();
        for (Block block : blocks) {
            BlockState state = block.defaultBlockState();
            context.assertTrue(state.requiresCorrectToolForDrops()
                            && Items.DIAMOND_PICKAXE.getDefaultInstance().isCorrectToolForDrops(state)
                            && !ItemStack.EMPTY.isCorrectToolForDrops(state),
                    "Production harvest settings must require a suitable pickaxe: " + BuiltInRegistries.BLOCK.getKey(block));
            results.check("canonical_default", state, block.asItem(), 1);
            if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                results.check("waterlogged_default", state.setValue(BlockStateProperties.WATERLOGGED, true), block.asItem(), 1);
            }
            if (block.getStateDefinition().getProperty("layers") instanceof IntegerProperty layers) {
                stackables++;
                for (int quantity = 1; quantity <= 8; quantity++) for (boolean water : new boolean[]{false, true}) {
                    results.check("all_stack_quantities_and_water", state.setValue(layers, quantity)
                            .setValue(BlockStateProperties.WATERLOGGED, water), block.asItem(), quantity);
                }
                // Check every authored facing/top/post-axis state once per stackable family.
                if (orientationSamples.add(block.getClass())) for (BlockState oriented : block.getStateDefinition().getPossibleStates()) {
                    results.check("stack_orientation_matrix", oriented, block.asItem(), oriented.getValue(layers));
                }
            } else if (block instanceof SlabBlock) {
                slabs++;
                for (BlockState slab : block.getStateDefinition().getPossibleStates()) {
                    results.check("all_slab_states", slab, block.asItem(), slab.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1);
                }
            } else if (block instanceof CorniceBlock) {
                cornices++;
                for (BlockState cornice : block.getStateDefinition().getPossibleStates()) {
                    results.check("all_cornice_states", cornice, block.asItem(), cornice.getValue(CorniceBlock.SHAPE).isStraight() ? 1 : 2);
                }
            }
        }
        context.assertTrue(stackables == 1470 && orientationSamples.size() == 5 && slabs == 294 && cornices == 216,
                "Cover all five 294-member stackable families, all slabs, and both 108-member cornice sizes");
        for (var alias : ThemeliosIdMigration.aliases()) {
            Block canonical = BuiltInRegistries.BLOCK.get(alias.canonicalId());
            context.assertTrue(BuiltInRegistries.BLOCK.get(alias.oldId()) == canonical
                            && BuiltInRegistries.ITEM.get(alias.oldId()) == canonical.asItem(),
                    "Published block/item alias changed identity: " + alias.oldId());
            results.check("published_alias_canonical_loot", canonical.defaultBlockState(), canonical.asItem(), 1);
        }
        results.report();
    }

    private static void writeOverridePack(MinecraftServer server) throws IOException {
        Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK_FOLDER);
        Path tables = pack.resolve("data/themelios/" + LootTestVersion.LOOT_FOLDER + "/blocks");
        Files.createDirectories(tables);
        Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":"
                + LootTestVersion.DATA_PACK_FORMAT + ",\"description\":\"Themelios isolated loot regression fixture\"}}\n",
                StandardCharsets.UTF_8);
        // Override a full eight-layer stack without multiplying the pack author's explicit count.
        Files.writeString(tables.resolve("aganite_layer.json"), """
                {"type":"minecraft:block","pools":[{"rolls":1,"entries":[
                  {"type":"minecraft:item","name":"minecraft:diamond","functions":[
                    {"function":"minecraft:set_count","count":3}]}]}]}
                """, StandardCharsets.UTF_8);
        // A deliberate empty override must stay empty, rather than activating a fallback.
        Files.writeString(tables.resolve("aganite_slab.json"), "{\"type\":\"minecraft:block\",\"pools\":[]}\n",
                StandardCharsets.UTF_8);
    }

    private static BlockState state(String path) {
        ResourceLocation id = ResourceLocation.tryParse("themelios:" + path);
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block == Blocks.AIR) throw new IllegalStateException("Missing production block " + id);
        return block.defaultBlockState();
    }

    private static final class Results {
        private final GameTestHelper context;
        private final Map<String, Integer> counts = new LinkedHashMap<>();
        private final List<String> failures = new ArrayList<>();
        private int failureCount;

        private Results(GameTestHelper context) { this.context = context; }

        private void check(String category, BlockState state, Item expected, int quantity) {
            ServerLevel world = context.getLevel();
            BlockPos pos = context.absolutePos(new BlockPos(2, 2, 2));
            // The static loot API evaluates the supplied state/tool, without evaluating a
            // player's harvest gate. Catalogue tool suitability is asserted separately above.
            List<ItemStack> drops = Block.getDrops(state, world, pos, null, null,
                    Items.DIAMOND_PICKAXE.getDefaultInstance());
            int own = drops.stream().filter(stack -> stack.is(expected)).mapToInt(ItemStack::getCount).sum();
            int total = drops.stream().mapToInt(ItemStack::getCount).sum();
            counts.merge(category, 1, Integer::sum);
            if (own != quantity || total != quantity) {
                failureCount++;
                if (failures.size() < 12) failures.add(category + " " + state + " expected="
                        + quantity + "x" + BuiltInRegistries.ITEM.getKey(expected) + " drops=" + drops);
            }
        }

        private void report() {
            System.out.println("THEMELIOS_LOOT_GAME_TEST cases=" + counts + " failures=" + failureCount);
        }

        private void assertSuccess() {
            context.assertTrue(failureCount == 0, "Loot failures=" + failureCount + ": " + String.join("; ", failures));
        }
    }
}

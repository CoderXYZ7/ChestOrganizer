package com.badsiliconlabs.chestorganizer.gametest;

import com.badsiliconlabs.chestorganizer.ChestOrganizer;
import com.badsiliconlabs.chestorganizer.category.ItemCategorizer;
import com.badsiliconlabs.chestorganizer.core.LayoutPlanner;
import com.badsiliconlabs.chestorganizer.data.OrganizerData;
import com.badsiliconlabs.chestorganizer.job.SortJob;
import com.badsiliconlabs.chestorganizer.storage.StorageRef;
import com.badsiliconlabs.chestorganizer.storage.StorageScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-game tests, run with {@code ./gradlew runGameTestServer}. Each test builds real storages in an
 * empty area, runs the sorter and checks the result.
 */
@GameTestHolder(ChestOrganizer.MODID)
@PrefixGameTestTemplate(false)
public final class SorterGameTests {

    private static final String EMPTY = "empty";

    private SorterGameTests() {
    }

    // ------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public static void sortsIntoCategoriesAndEmptiesDump(GameTestHelper helper) {
        BlockPos a = chest(helper, 1, 1, 1), b = chest(helper, 3, 1, 1), c = chest(helper, 5, 1, 1), d = chest(helper, 7, 1, 1);
        BlockPos dump = helper.absolutePos(new BlockPos(1, 1, 5));
        helper.setBlock(new BlockPos(1, 1, 5), Blocks.BARREL);
        OrganizerData.get(helper.getLevel()).setDump(dump, true);

        fill(helper, a, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.DIAMOND, 5), new ItemStack(Items.BREAD, 10));
        fill(helper, b, new ItemStack(Items.OAK_LOG, 32), new ItemStack(Items.DIAMOND, 3));
        fill(helper, c, new ItemStack(Items.BREAD, 10));
        fill(helper, dump, new ItemStack(Items.COBBLESTONE, 16), new ItemStack(Items.OAK_LOG, 20),
                new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_SWORD));

        List<BlockPos> all = List.of(a, b, c, d, dump);
        Map<Item, Integer> before = count(helper, all);

        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        SortJob job = runInstant(helper, player);

        check(helper, job.itemsLeftInDumps() == 0, "dump is not empty");
        check(helper, before.equals(count(helper, all)), "items were lost or created: " + before + " -> " + count(helper, all));
        for (Item item : List.of(Items.COBBLESTONE, Items.OAK_LOG, Items.DIAMOND, Items.BREAD, Items.IRON_SWORD))
            check(helper, holders(helper, all, item).size() == 1, item + " is spread over " + holders(helper, all, item));
        // With four chests and four top-level groups (blocks, equipment, food, materials) every chest has one group.
        for (BlockPos pos : List.of(a, b, c, d)) {
            Set<String> groups = new HashSet<>();
            forEach(helper, pos, s -> groups.add(LayoutPlanner.topLevel(ItemCategorizer.categorize(s))));
            check(helper, groups.size() <= 1, pos + " mixes groups " + groups);
        }
        OrganizerData.get(helper.getLevel()).setDump(dump, false);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void doubleChestCountsOnce(GameTestHelper helper) {
        BlockState left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockState right = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT);
        helper.setBlock(new BlockPos(1, 1, 1), left);
        helper.setBlock(new BlockPos(2, 1, 1), right);
        List<StorageRef> refs = StorageScanner.scan(helper.getLevel(), helper.getBounds());
        check(helper, refs.size() == 1, "expected one storage, found " + refs);
        check(helper, refs.get(0).slots() == 54, "expected 54 slots, found " + refs.get(0).slots());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void machinesAreNotStorage(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.FURNACE);
        helper.setBlock(new BlockPos(3, 1, 1), Blocks.HOPPER);
        helper.setBlock(new BlockPos(5, 1, 1), Blocks.DISPENSER);
        helper.setBlock(new BlockPos(7, 1, 1), Blocks.SHULKER_BOX);
        List<StorageRef> refs = StorageScanner.scan(helper.getLevel(), helper.getBounds());
        check(helper, refs.size() == 1, "only the shulker box should count, found " + refs);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lockedStorageOnlyHoldsItsCategory(GameTestHelper helper) {
        BlockPos a = chest(helper, 1, 1, 1), b = chest(helper, 3, 1, 1);
        OrganizerData data = OrganizerData.get(helper.getLevel());
        data.setLock(b, "food");
        fill(helper, a, new ItemStack(Items.BREAD, 10), new ItemStack(Items.COBBLESTONE, 10));
        fill(helper, b, new ItemStack(Items.DIRT, 10));

        runInstant(helper, helper.makeMockServerPlayerInLevel());

        check(helper, holders(helper, List.of(a, b), Items.BREAD).equals(Set.of(b)), "bread should be in the locked chest");
        check(helper, holders(helper, List.of(a, b), Items.DIRT).equals(Set.of(a)), "dirt should leave the locked chest");
        data.setLock(b, null);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void overflowLosesNothing(GameTestHelper helper) {
        BlockPos a = chest(helper, 1, 1, 1);
        BlockPos dump = chest(helper, 3, 1, 1);
        OrganizerData.get(helper.getLevel()).setDump(dump, true);
        ItemStack[] full = new ItemStack[27];
        for (int i = 0; i < 27; i++)
            full[i] = new ItemStack(Items.STONE, 64);
        fill(helper, a, full);
        fill(helper, dump, new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.GOLD_INGOT, 64));

        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Map<Item, Integer> before = count(helper, List.of(a, dump));
        runInstant(helper, player);
        Map<Item, Integer> after = count(helper, List.of(a, dump));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (!s.isEmpty())
                after.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        check(helper, before.equals(after), "items were lost: " + before + " -> " + after);
        OrganizerData.get(helper.getLevel()).setDump(dump, false);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void fetchBringsItems(GameTestHelper helper) {
        BlockPos a = chest(helper, 1, 1, 1), b = chest(helper, 3, 1, 1);
        fill(helper, a, new ItemStack(Items.DIAMOND, 6), new ItemStack(Items.DIRT, 5));
        fill(helper, b, new ItemStack(Items.DIAMOND, 6));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();

        List<StorageRef> refs = StorageScanner.scan(helper.getLevel(), helper.getBounds());
        SortJob job = SortJob.fetch(player, refs, SortJob.Mode.INSTANT, null, Items.DIAMOND, 10);
        job.runToCompletion(player);

        int inInventory = player.getInventory().countItem(Items.DIAMOND);
        int left = count(helper, List.of(a, b)).getOrDefault(Items.DIAMOND, 0);
        check(helper, inInventory == 10, "expected 10 diamonds in the inventory, got " + inInventory);
        check(helper, left == 2, "expected 2 diamonds left in storage, got " + left);
        check(helper, count(helper, List.of(a)).getOrDefault(Items.DIRT, 0) == 5, "dirt must stay");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void tidyMergesAndOrders(GameTestHelper helper) {
        BlockPos a = chest(helper, 1, 1, 1);
        fill(helper, a, new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.COBBLESTONE, 40),
                new ItemStack(Items.DIAMOND, 4), new ItemStack(Items.COBBLESTONE, 40));
        runInstant(helper, helper.makeMockServerPlayerInLevel());
        IItemHandler h = StorageScanner.handler(helper.getLevel(), a);
        // blocks/stone sorts before materials/gems: 64 + 16 cobblestone, then 7 diamonds
        check(helper, h.getStackInSlot(0).is(Items.COBBLESTONE) && h.getStackInSlot(0).getCount() == 64, "slot 0: " + h.getStackInSlot(0));
        check(helper, h.getStackInSlot(1).is(Items.COBBLESTONE) && h.getStackInSlot(1).getCount() == 16, "slot 1: " + h.getStackInSlot(1));
        check(helper, h.getStackInSlot(2).is(Items.DIAMOND) && h.getStackInSlot(2).getCount() == 7, "slot 2: " + h.getStackInSlot(2));
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void walkingOnlyMovesItemsWithinReach(GameTestHelper helper) {
        BlockPos a = chest(helper, 1, 1, 1), b = chest(helper, 9, 1, 9);
        BlockPos dump = chest(helper, 1, 1, 9);
        OrganizerData.get(helper.getLevel()).setDump(dump, true);
        fill(helper, a, new ItemStack(Items.BREAD, 10), new ItemStack(Items.COBBLESTONE, 30));
        fill(helper, b, new ItemStack(Items.COBBLESTONE, 30), new ItemStack(Items.DIAMOND, 2));
        fill(helper, dump, new ItemStack(Items.BREAD, 5), new ItemStack(Items.OAK_LOG, 7));
        List<BlockPos> all = List.of(a, b, dump);
        Map<Item, Integer> before = count(helper, all);

        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos far = helper.absolutePos(new BlockPos(5, 1, 5));
        player.teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);

        List<StorageRef> refs = StorageScanner.scan(helper.getLevel(), helper.getBounds());
        SortJob job = SortJob.sort(player, refs, SortJob.Mode.MANUAL, null);
        for (int i = 0; i < 5; i++)
            job.tick(player);
        check(helper, job.itemsMoved() == 0, "moved items while out of reach");
        check(helper, job.target() != null, "no target chosen");

        // "Walk": every tick, step next to the current target.
        for (int i = 0; i < 300 && !job.isFinished(); i++) {
            BlockPos t = job.target();
            if (t != null)
                player.teleportTo(t.getX() + 0.5, t.getY(), t.getZ() + 1.5);
            job.tick(player);
        }
        check(helper, job.isFinished(), "walking job did not finish");
        check(helper, job.itemsLeftInDumps() == 0, "dump not empty");
        check(helper, before.equals(count(helper, all)), "items lost: " + before + " -> " + count(helper, all));
        for (Item item : List.of(Items.COBBLESTONE, Items.BREAD, Items.OAK_LOG, Items.DIAMOND))
            check(helper, holders(helper, all, item).size() == 1, item + " is spread over " + holders(helper, all, item));
        check(helper, player.getInventory().isEmpty(), "player still carries items");
        OrganizerData.get(helper.getLevel()).setDump(dump, false);
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------------------

    private static SortJob runInstant(GameTestHelper helper, ServerPlayer player) {
        List<StorageRef> refs = StorageScanner.scan(helper.getLevel(), helper.getBounds());
        SortJob job = SortJob.sort(player, refs, SortJob.Mode.INSTANT, null);
        job.runToCompletion(player);
        return job;
    }

    private static BlockPos chest(GameTestHelper helper, int x, int y, int z) {
        BlockPos rel = new BlockPos(x, y, z);
        helper.setBlock(rel, Blocks.CHEST);
        return helper.absolutePos(rel);
    }

    private static void fill(GameTestHelper helper, BlockPos pos, ItemStack... stacks) {
        IItemHandler h = StorageScanner.handler(helper.getLevel(), pos);
        for (int i = 0; i < stacks.length; i++)
            h.insertItem(i, stacks[i].copy(), false);
    }

    private static void forEach(GameTestHelper helper, BlockPos pos, java.util.function.Consumer<ItemStack> action) {
        IItemHandler h = StorageScanner.handler(helper.getLevel(), pos);
        for (int i = 0; i < h.getSlots(); i++)
            if (!h.getStackInSlot(i).isEmpty())
                action.accept(h.getStackInSlot(i));
    }

    private static Map<Item, Integer> count(GameTestHelper helper, List<BlockPos> positions) {
        Map<Item, Integer> map = new HashMap<>();
        for (BlockPos p : positions)
            forEach(helper, p, s -> map.merge(s.getItem(), s.getCount(), Integer::sum));
        return map;
    }

    private static Set<BlockPos> holders(GameTestHelper helper, List<BlockPos> positions, Item item) {
        Set<BlockPos> set = new HashSet<>();
        for (BlockPos p : positions)
            forEach(helper, p, s -> {
                if (s.is(item))
                    set.add(p);
            });
        return set;
    }

    private static void check(GameTestHelper helper, boolean ok, String message) {
        if (!ok)
            helper.fail(message);
    }
}

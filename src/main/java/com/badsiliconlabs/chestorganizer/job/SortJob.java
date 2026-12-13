package com.badsiliconlabs.chestorganizer.job;

import com.badsiliconlabs.chestorganizer.Config;
import com.badsiliconlabs.chestorganizer.category.ItemCategorizer;
import com.badsiliconlabs.chestorganizer.core.LayoutPlanner;
import com.badsiliconlabs.chestorganizer.storage.StorageEffects;
import com.badsiliconlabs.chestorganizer.storage.StorageRef;
import com.badsiliconlabs.chestorganizer.storage.StorageScanner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One sorting (or fetching) run for one player.
 *
 * <p>The run works like a person tidying a storage room: go to a storage, put down what you carry that
 * belongs there, pick up what does not belong there, go on to the nearest storage that is worth a visit.
 * Dump storages hold nothing in the final layout, so everything in them is picked up; while sorting they
 * also take whatever is being carried that cannot be delivered yet (because its destination is still
 * full of things that have to leave first).</p>
 */
public final class SortJob {

    public enum Kind { SORT, FETCH }

    public enum Mode {
        /** Everything moves at once. */
        INSTANT,
        /** The client's Baritone walks the player to each storage. */
        BARITONE,
        /** The player walks; the mod shows where to go. */
        MANUAL
    }

    /** Talks to the client about walking. Implemented by the network layer. */
    public interface Navigator {
        void goTo(ServerPlayer player, BlockPos pos);

        void stop(ServerPlayer player);
    }

    private final UUID playerId;
    private final ServerLevel level;
    private final Kind kind;
    private final Mode mode;
    private final Navigator navigator;
    private final Carrier carrier;

    private final Map<BlockPos, StorageRef> storages = new LinkedHashMap<>();
    private final Map<String, List<BlockPos>> destinations = new HashMap<>();
    private final Map<BlockPos, Set<String>> allowed = new HashMap<>();
    private LayoutPlanner.Plan plan;

    private final Item fetchItem;
    private int fetchRemaining;

    private BlockPos target;
    private boolean parking;
    private int targetTicks;
    private int pause;
    private BlockPos openStorage;
    private final Set<BlockPos> unreachable = new HashSet<>();
    private final Set<BlockPos> noProgress = new HashSet<>();
    private final Set<BlockPos> tidied = new HashSet<>();
    private int visits;
    private int itemsMoved;
    private boolean finished;

    private SortJob(ServerPlayer player, Kind kind, Mode mode, Navigator navigator, List<StorageRef> refs,
                    Item fetchItem, int fetchAmount) {
        this.playerId = player.getUUID();
        this.level = player.serverLevel();
        this.kind = kind;
        this.mode = mode;
        this.navigator = navigator;
        this.carrier = mode == Mode.INSTANT ? new Carrier.Virtual() : new Carrier.Backpack(player);
        this.fetchItem = fetchItem;
        this.fetchRemaining = fetchAmount;
        for (StorageRef r : refs)
            storages.put(r.pos(), r);
    }

    public static SortJob sort(ServerPlayer player, List<StorageRef> refs, Mode mode, Navigator navigator) {
        SortJob job = new SortJob(player, Kind.SORT, mode, navigator, refs, null, 0);
        job.buildPlan();
        return job;
    }

    public static SortJob fetch(ServerPlayer player, List<StorageRef> refs, Mode mode, Navigator navigator,
                                Item item, int amount) {
        return new SortJob(player, Kind.FETCH, mode, navigator, refs, item, amount);
    }

    // ------------------------------------------------------------------------------------------------
    // Planning
    // ------------------------------------------------------------------------------------------------

    /** Builds the layout plan for a set of storages, without moving anything. */
    public static PlanResult planFor(ServerLevel level, List<StorageRef> refs) {
        Map<String, List<ItemStack>> byCategory = new HashMap<>();
        for (StorageRef r : refs) {
            IItemHandler h = StorageScanner.handler(level, r.pos());
            if (h == null)
                continue;
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                if (s.isEmpty())
                    continue;
                List<ItemStack> list = byCategory.computeIfAbsent(ItemCategorizer.categorize(s), k -> new ArrayList<>());
                boolean merged = false;
                for (ItemStack m : list) {
                    if (ItemStack.isSameItemSameComponents(m, s)) {
                        m.grow(s.getCount());
                        merged = true;
                        break;
                    }
                }
                if (!merged)
                    list.add(s.copy());
            }
        }
        Map<String, Integer> stacks = new HashMap<>();
        byCategory.forEach((cat, list) -> {
            int n = 0;
            for (ItemStack m : list) {
                int max = Math.max(1, m.getMaxStackSize());
                n += (m.getCount() + max - 1) / max;
            }
            stacks.put(cat, n);
        });

        List<StorageRef> targets = refs.stream().filter(r -> !r.dump()).toList();
        List<LayoutPlanner.Storage> input = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++)
            input.add(new LayoutPlanner.Storage(i, targets.get(i).slots(), targets.get(i).locked()));
        LayoutPlanner.Plan plan = LayoutPlanner.plan(input, stacks);

        Map<String, List<BlockPos>> dest = new HashMap<>();
        plan.destinations().forEach((cat, ids) -> {
            List<BlockPos> list = new ArrayList<>();
            ids.forEach(id -> list.add(targets.get(id).pos()));
            dest.put(cat, list);
        });
        Map<BlockPos, List<String>> contents = new LinkedHashMap<>();
        plan.storageContents().forEach((id, cats) -> contents.put(targets.get(id).pos(), cats));
        return new PlanResult(plan, dest, contents);
    }

    public record PlanResult(LayoutPlanner.Plan plan, Map<String, List<BlockPos>> destinations,
                             Map<BlockPos, List<String>> contents) {
    }

    private void buildPlan() {
        PlanResult result = planFor(level, new ArrayList<>(storages.values()));
        this.plan = result.plan();
        result.destinations().forEach((cat, list) -> destinations.put(cat, new ArrayList<>(list)));
        result.contents().forEach((pos, cats) -> allowed.put(pos, new HashSet<>(cats)));
    }

    // ------------------------------------------------------------------------------------------------
    // Running
    // ------------------------------------------------------------------------------------------------

    public UUID playerId() {
        return playerId;
    }

    public boolean isFinished() {
        return finished;
    }

    public Mode mode() {
        return mode;
    }

    public Kind kind() {
        return kind;
    }

    /** The storage the player is heading to, or null. */
    public BlockPos target() {
        return target;
    }

    public int storageCount() {
        return storages.size();
    }

    public LayoutPlanner.Plan plan() {
        return plan;
    }

    /** Runs the whole job right now, regardless of where the player is. */
    public void runToCompletion(ServerPlayer player) {
        int max = Config.MAX_VISITS.get();
        while (!finished) {
            if (visits >= max) {
                finish(player, "Stopped after " + visits + " storage visits (the safety limit).");
                return;
            }
            BlockPos next = chooseNext(player.getEyePosition());
            if (next == null) {
                finish(player, null);
                return;
            }
            visit(next);
        }
    }

    /** One server tick of a walking job. */
    public void tick(ServerPlayer player) {
        if (finished)
            return;
        if (player.serverLevel() != level) {
            finish(player, "You left the dimension, sorting stopped.");
            return;
        }
        if (pause > 0) {
            if (--pause == 0)
                closeLid();
            return;
        }
        if (target == null) {
            if (visits >= Config.MAX_VISITS.get()) {
                finish(player, "Stopped after " + visits + " storage visits (the safety limit).");
                return;
            }
            target = chooseNext(player.getEyePosition());
            if (target == null) {
                finish(player, null);
                return;
            }
            targetTicks = 0;
            if (mode == Mode.BARITONE)
                navigator.goTo(player, target);
        }

        targetTicks++;
        if (inReach(player, target)) {
            if (mode == Mode.BARITONE)
                navigator.stop(player);
            StorageEffects.setOpen(level, target, true);
            openStorage = target;
            player.swing(InteractionHand.MAIN_HAND, true);
            visit(target);
            target = null;
            pause = Math.max(1, Config.VISIT_DELAY_TICKS.get());
            return;
        }

        if (mode == Mode.MANUAL && targetTicks % 10 == 1) {
            double dist = Math.sqrt(reachBoxOf(target).distanceToSqr(player.getEyePosition()));
            player.displayClientMessage(Component.literal(String.format("Go to the storage at %d %d %d (%.0f blocks away)",
                    target.getX(), target.getY(), target.getZ(), dist)).withStyle(ChatFormatting.GOLD), true);
        }
        if (mode == Mode.BARITONE && targetTicks % 200 == 0)
            navigator.goTo(player, target);
        if (targetTicks > Config.TARGET_TIMEOUT_SECONDS.get() * 20) {
            player.displayClientMessage(Component.literal("Could not reach the storage at " + target.toShortString()
                    + ", skipping it.").withStyle(ChatFormatting.YELLOW), false);
            markUnreachable(target);
            target = null;
        }
    }

    public void cancel(ServerPlayer player) {
        if (finished)
            return;
        finish(player, "Sorting stopped.");
    }

    private boolean inReach(ServerPlayer player, BlockPos pos) {
        double reach = Config.REACH.get();
        return reachBoxOf(pos).distanceToSqr(player.getEyePosition()) <= reach * reach;
    }

    private AABB reachBoxOf(BlockPos pos) {
        return StorageEffects.reachBox(level, pos);
    }

    private void markUnreachable(BlockPos pos) {
        unreachable.add(pos);
        destinations.values().forEach(list -> list.remove(pos));
    }

    private void closeLid() {
        if (openStorage != null) {
            StorageEffects.setOpen(level, openStorage, false);
            openStorage = null;
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Choosing where to go
    // ------------------------------------------------------------------------------------------------

    private boolean usable(BlockPos pos) {
        return !unreachable.contains(pos) && !noProgress.contains(pos);
    }

    BlockPos chooseNext(Vec3 from) {
        parking = false;
        List<BlockPos> candidates = new ArrayList<>();

        if (kind == Kind.FETCH) {
            if (fetchRemaining <= 0 || carrier.roomFor(new ItemStack(fetchItem)) <= 0)
                return null;
            for (BlockPos pos : storages.keySet())
                if (usable(pos) && containsFetchItem(pos))
                    candidates.add(pos);
            return nearest(from, candidates);
        }

        for (ItemStack c : carrier.contents()) {
            for (BlockPos d : destinations.getOrDefault(ItemCategorizer.categorize(c), List.of()))
                if (usable(d) && !candidates.contains(d) && hasRoom(d, c))
                    candidates.add(d);
        }
        if (carrier.hasFreeSlot()) {
            for (StorageRef s : storages.values())
                if (usable(s.pos()) && !candidates.contains(s.pos()) && hasPickup(s))
                    candidates.add(s.pos());
        }
        if (Config.SORT_CONTENTS.get()) {
            // Storages that already hold the right things may still need tidying.
            for (StorageRef s : storages.values())
                if (!s.dump() && usable(s.pos()) && !tidied.contains(s.pos()) && !candidates.contains(s.pos())
                        && StorageEffects.tidy(level, s.pos(), true))
                    candidates.add(s.pos());
        }
        if (!candidates.isEmpty())
            return nearest(from, candidates);

        if (!carrier.isEmpty()) {
            // Nothing can be delivered right now: park what we carry in a dump storage.
            for (StorageRef s : storages.values()) {
                if (!s.dump() || !usable(s.pos()))
                    continue;
                for (ItemStack c : carrier.contents()) {
                    if (hasRoom(s.pos(), c)) {
                        candidates.add(s.pos());
                        break;
                    }
                }
            }
            if (!candidates.isEmpty()) {
                parking = true;
                return nearest(from, candidates);
            }
        }
        return null;
    }

    private BlockPos nearest(Vec3 from, List<BlockPos> candidates) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : candidates) {
            double d = reachBoxOf(p).distanceToSqr(from);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    private boolean hasRoom(BlockPos pos, ItemStack stack) {
        IItemHandler h = StorageScanner.handler(level, pos);
        if (h == null)
            return false;
        ItemStack one = stack.copyWithCount(1);
        return ItemHandlerHelper.insertItemStacked(h, one, true).isEmpty();
    }

    private boolean deliverableNow(ItemStack stack) {
        for (BlockPos d : destinations.getOrDefault(ItemCategorizer.categorize(stack), List.of()))
            if (!unreachable.contains(d) && hasRoom(d, stack))
                return true;
        return false;
    }

    private boolean hasPickup(StorageRef s) {
        IItemHandler h = StorageScanner.handler(level, s.pos());
        if (h == null)
            return false;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack in = h.getStackInSlot(i);
            if (!in.isEmpty() && wantsToTake(s, in))
                return true;
        }
        return false;
    }

    private boolean containsFetchItem(BlockPos pos) {
        IItemHandler h = StorageScanner.handler(level, pos);
        if (h == null)
            return false;
        for (int i = 0; i < h.getSlots(); i++)
            if (h.getStackInSlot(i).is(fetchItem))
                return true;
        return false;
    }

    /** Whether an item does not belong where it is and should be picked up. */
    private boolean wantsToTake(StorageRef s, ItemStack stack) {
        if (kind == Kind.FETCH)
            return stack.is(fetchItem);
        String cat = ItemCategorizer.categorize(stack);
        List<BlockPos> dest = destinations.get(cat);
        if (dest == null || dest.isEmpty())
            return false; // nowhere better to put it
        if (s.dump())
            return deliverableNow(stack); // leaving it parked until there is room avoids going in circles
        return !allowed.getOrDefault(s.pos(), Set.of()).contains(cat);
    }

    // ------------------------------------------------------------------------------------------------
    // Moving items at a storage
    // ------------------------------------------------------------------------------------------------

    private void visit(BlockPos pos) {
        visits++;
        StorageRef s = storages.get(pos);
        IItemHandler h = StorageScanner.handler(level, pos);
        if (s == null || h == null) {
            markUnreachable(pos);
            return;
        }
        int moved = 0;
        if (kind == Kind.SORT) {
            moved += deposit(s, h);
            moved += withdraw(s, h);
            moved += deposit(s, h); // things that fit now that misplaced items left
            if (Config.SORT_CONTENTS.get() && !s.dump()) {
                if (StorageEffects.tidy(level, pos, false))
                    moved++;
                tidied.add(pos);
            }
        } else {
            moved += withdraw(s, h);
        }
        parking = false;
        itemsMoved += moved;
        if (moved == 0)
            noProgress.add(pos);
        else
            noProgress.clear();
    }

    private int deposit(StorageRef s, IItemHandler h) {
        Set<String> here = allowed.getOrDefault(s.pos(), Set.of());
        int moved = 0;
        for (ItemStack c : carrier.contents()) {
            String cat = ItemCategorizer.categorize(c);
            boolean belongs = !s.dump() && here.contains(cat);
            boolean park = parking && s.dump() && !deliverableNow(c);
            if (!belongs && !park)
                continue;
            int fit = c.getCount() - ItemHandlerHelper.insertItemStacked(h, c, true).getCount();
            if (fit <= 0)
                continue;
            ItemStack taken = carrier.take(c, fit);
            if (taken.isEmpty())
                continue;
            ItemStack left = ItemHandlerHelper.insertItemStacked(h, taken, false);
            moved += taken.getCount() - left.getCount();
            if (!left.isEmpty())
                giveBack(left);
        }
        return moved;
    }

    private int withdraw(StorageRef s, IItemHandler h) {
        int moved = 0;
        for (int slot = 0; slot < h.getSlots(); slot++) {
            if (kind == Kind.FETCH && fetchRemaining <= 0)
                break;
            ItemStack in = h.getStackInSlot(slot);
            if (in.isEmpty() || !wantsToTake(s, in))
                continue;
            int amount = in.getCount();
            if (kind == Kind.FETCH)
                amount = Math.min(amount, fetchRemaining);
            ItemStack peek = h.extractItem(slot, amount, true);
            if (peek.isEmpty())
                continue;
            int room = carrier.roomFor(peek);
            if (room <= 0) {
                if (!carrier.hasFreeSlot())
                    break;
                continue;
            }
            ItemStack got = h.extractItem(slot, Math.min(room, peek.getCount()), false);
            if (got.isEmpty())
                continue;
            ItemStack left = carrier.add(got);
            int n = got.getCount() - left.getCount();
            moved += n;
            if (kind == Kind.FETCH)
                fetchRemaining -= n;
            if (!left.isEmpty()) {
                ItemStack back = h.insertItem(slot, left, false);
                if (!back.isEmpty())
                    back = ItemHandlerHelper.insertItemStacked(h, back, false);
                if (!back.isEmpty())
                    giveBack(back);
            }
        }
        return moved;
    }

    /** Last resort for items that fit nowhere: hand them to the player (dropped at their feet if full). */
    private void giveBack(ItemStack stack) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerId);
        if (player != null)
            ItemHandlerHelper.giveItemToPlayer(player, stack);
        else
            net.minecraft.world.Containers.dropItemStack(level, 0, level.getMinBuildHeight(), 0, stack);
    }

    // ------------------------------------------------------------------------------------------------
    // Finishing
    // ------------------------------------------------------------------------------------------------

    private void finish(ServerPlayer player, String reason) {
        if (finished)
            return;
        finished = true;
        closeLid();
        if (mode == Mode.BARITONE)
            navigator.stop(player);

        List<Component> lines = new ArrayList<>();
        if (reason != null)
            lines.add(Component.literal(reason).withStyle(ChatFormatting.YELLOW));

        if (kind == Kind.FETCH) {
            int carried = carrier.totalItems();
            carrier.release(player);
            String name = new ItemStack(fetchItem).getHoverName().getString();
            lines.add(Component.literal("Fetched " + carried + " x " + name
                    + (fetchRemaining > 0 ? " (could not find " + fetchRemaining + " more)" : "") + ".")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            lines.add(Component.literal("Sorting done: moved " + itemsMoved + " items in " + visits + " visits across "
                    + storages.size() + " storages.").withStyle(ChatFormatting.GREEN));
            if (plan != null && !plan.fits())
                lines.add(Component.literal("Not enough room for everything. Left over: " + describeOverflow()
                        + ". Add more storage and run it again.").withStyle(ChatFormatting.RED));
            int inDumps = itemsLeftInDumps();
            if (inDumps > 0)
                lines.add(Component.literal(inDumps + " items are still in dump storages: they have nowhere to go.")
                        .withStyle(ChatFormatting.RED));
            if (!carrier.isEmpty()) {
                int n = carrier.totalItems();
                carrier.release(player);
                boolean hasDump = storages.values().stream().anyMatch(StorageRef::dump);
                lines.add(Component.literal(n + " items could not be put away and are now in your inventory."
                        + (hasDump ? "" : " Tip: mark a storage as a dump (/sorter dump add) so the sorter has room to swap things around."))
                        .withStyle(ChatFormatting.YELLOW));
            }
            if (mode != Mode.INSTANT && itemsMoved == 0 && !carrier.hasFreeSlot())
                lines.add(Component.literal("Your inventory is full: free a few slots so you can carry items between storages.")
                        .withStyle(ChatFormatting.YELLOW));
        }
        if (!unreachable.isEmpty())
            lines.add(Component.literal("Skipped " + unreachable.size() + " storages that could not be reached.")
                    .withStyle(ChatFormatting.YELLOW));
        lines.forEach(l -> player.displayClientMessage(l, false));
    }

    private String describeOverflow() {
        StringBuilder sb = new StringBuilder();
        plan.overflowStacks().forEach((cat, n) -> {
            if (!sb.isEmpty())
                sb.append(", ");
            sb.append(cat).append(" (").append(n).append(n == 1 ? " stack)" : " stacks)");
        });
        return sb.toString();
    }

    public int itemsLeftInDumps() {
        int n = 0;
        for (StorageRef s : storages.values()) {
            if (!s.dump())
                continue;
            IItemHandler h = StorageScanner.handler(level, s.pos());
            if (h == null)
                continue;
            for (int i = 0; i < h.getSlots(); i++)
                n += h.getStackInSlot(i).getCount();
        }
        return n;
    }

    public int itemsMoved() {
        return itemsMoved;
    }
}

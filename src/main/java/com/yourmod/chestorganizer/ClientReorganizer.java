package com.yourmod.chestorganizer;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import com.mojang.brigadier.arguments.StringArgumentType;

import java.util.*;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber(modid = ChestOrganizerMod.MODID, value = Dist.CLIENT)
public class ClientReorganizer {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ClientReorganizer INSTANCE = new ClientReorganizer();

    public static ClientReorganizer getInstance() {
        return INSTANCE;
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(net.minecraftforge.client.event.RegisterClientCommandsEvent event) {
        LOGGER.info("Registering ChestOrganizer Client Commands");

        event.getDispatcher().register(
                net.minecraft.commands.Commands.literal("organizeChests")
                        .requires(source -> true)
                        .executes(ctx -> executeReorganization(24))
                        .then(net.minecraft.commands.Commands
                                .argument("radius", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                .executes(
                                        ctx -> executeReorganization(com.mojang.brigadier.arguments.IntegerArgumentType
                                                .getInteger(ctx, "radius")))));

        event.getDispatcher().register(
                net.minecraft.commands.Commands.literal("sortChests")
                        .requires(source -> true)
                        .executes(ctx -> executeSort("category", 24))
                        .then(net.minecraft.commands.Commands.argument("mode", StringArgumentType.word())
                                .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider
                                        .suggest(new String[] { "category", "quantity", "alphabetical" }, builder))
                                .executes(ctx -> executeSort(StringArgumentType.getString(ctx, "mode"), 24))
                                .then(net.minecraft.commands.Commands
                                        .argument("radius",
                                                com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                        .executes(ctx -> executeSort(StringArgumentType.getString(ctx, "mode"),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,
                                                        "radius"))))));

        // getStuff command: /getStuff <query> [amount] [radius]
        event.getDispatcher().register(
                net.minecraft.commands.Commands.literal("getStuff")
                        .requires(source -> true)
                        .then(net.minecraft.commands.Commands.argument("query", StringArgumentType.string())
                                .executes(ctx -> executeGetStuff(StringArgumentType.getString(ctx, "query"), -1, 24))
                                .then(net.minecraft.commands.Commands
                                        .argument("amount",
                                                com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                        .executes(ctx -> executeGetStuff(
                                                StringArgumentType.getString(ctx, "query"),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,
                                                        "amount"),
                                                24))
                                        .then(net.minecraft.commands.Commands
                                                .argument("radius",
                                                        com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                                .executes(ctx -> executeGetStuff(
                                                        StringArgumentType.getString(ctx, "query"),
                                                        com.mojang.brigadier.arguments.IntegerArgumentType
                                                                .getInteger(ctx, "amount"),
                                                        com.mojang.brigadier.arguments.IntegerArgumentType
                                                                .getInteger(ctx, "radius")))))));

        // randomizeChests command: /randomizeChests [radius]
        event.getDispatcher().register(
                net.minecraft.commands.Commands.literal("randomizeChests")
                        .requires(source -> true)
                        .executes(ctx -> executeRandomize(24))
                        .then(net.minecraft.commands.Commands
                                .argument("radius", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                .executes(ctx -> executeRandomize(
                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,
                                                "radius")))));
    }

    private static int executeReorganization(int radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
            return 0;
        mc.player.displayClientMessage(
                Component.literal("Scanning for Capacity-Aware Reorganization (Radius " + radius + ")..."), false);
        List<BlockPos> chests = ChestScanner.scan(mc.level, mc.player.blockPosition(), radius);

        if (chests.size() < 2) {
            mc.player.displayClientMessage(Component.literal("WARNING: Found only " + chests.size()
                    + " chests. Make sure chunks are loaded and chests are visible!"), false);
        }

        mc.player.displayClientMessage(Component.literal("Found " + chests.size() + " chests. Starting..."), false);
        ClientReorganizer.getInstance().startReorganization(chests);
        return 1;
    }

    private static int executeSort(String mode, int radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
            return 0;
        SortMode sortMode;
        try {
            sortMode = SortMode.valueOf(mode.toUpperCase());
        } catch (IllegalArgumentException e) {
            mc.player.displayClientMessage(Component.literal("Invalid sort mode."), false);
            return 0;
        }
        mc.player.displayClientMessage(Component.literal("Scanning for Sorting..."), false);
        List<BlockPos> chests = ChestScanner.scan(mc.level, mc.player.blockPosition(), radius);
        ClientReorganizer.getInstance().startSorting(chests, sortMode);
        return 1;
    }

    private static int executeGetStuff(String query, int amount, int radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
            return 0;

        String normalizedQuery = query.toLowerCase().trim();
        mc.player.displayClientMessage(
                Component.literal("Searching for '" + normalizedQuery + "'"
                        + (amount > 0 ? " (x" + amount + ")" : " (all)") + "..."),
                false);

        // Scan chests
        List<BlockPos> chests = ChestScanner.scan(mc.level, mc.player.blockPosition(), radius);
        if (chests.isEmpty()) {
            mc.player.displayClientMessage(Component.literal("§cNo chests found in radius " + radius), false);
            return 0;
        }

        // Start the fetch operation
        ClientReorganizer.getInstance().startFetch(chests, normalizedQuery, amount);
        return 1;
    }

    private static int executeRandomize(int radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
            return 0;

        mc.player.displayClientMessage(
                Component.literal("Randomizing chests (Radius " + radius + ")..."), false);

        List<BlockPos> chests = ChestScanner.scan(mc.level, mc.player.blockPosition(), radius);
        if (chests.size() < 2) {
            mc.player.displayClientMessage(
                    Component.literal("§cNeed at least 2 chests to randomize. Found: " + chests.size()), false);
            return 0;
        }

        mc.player.displayClientMessage(Component.literal("Found " + chests.size() + " chests. Shuffling..."), false);
        ClientReorganizer.getInstance().startRandomize(chests);
        return 1;
    }

    private enum Phase {
        INDEXING,
        PLANNING,
        EXECUTING,
        FINISHED
    }

    private enum Operation {
        REORGANIZE,
        SORT,
        FETCH,
        RANDOMIZE
    }

    private enum State {
        IDLE,
        MOVING_TO_CHEST,
        WAITING_FOR_OPEN,
        PROCESSING_CHEST,
        CLOSING
    }

    private enum ExecutionMode {
        DEPOSIT_ONLY,
        WITHDRAW_MISPLACED,
        DUMP_ANYWHERE,
        NONE
    }

    private enum SortMode {
        CATEGORY,
        QUANTITY,
        ALPHABETICAL
    }

    // NEW Internal Class for Capacity Tracking
    private static class ChestData {
        List<ItemStack> items = new ArrayList<>();
        int totalSlots;
        int freeSlots;

        ChestData(List<ItemStack> items, int totalSlots) {
            this.items = items;
            this.totalSlots = totalSlots;
            recalculateFreeSlots();
        }

        void recalculateFreeSlots() {
            int count = 0;
            for (ItemStack s : items) {
                if (s.isEmpty())
                    count++;
            }
            // If items size < totalSlots, add diff
            count += (totalSlots - items.size());
            this.freeSlots = count;
        }
    }

    // State Vars
    private Operation currentOperation = Operation.REORGANIZE;
    private Phase currentPhase = Phase.FINISHED;
    private State currentState = State.IDLE;
    private ExecutionMode currentExecutionMode = ExecutionMode.NONE;
    private SortMode currentSortMode = SortMode.CATEGORY;
    private boolean useSimpleCategories = true; // Default to simple categories for better organization

    /**
     * Gets the category for an item, using simple or detailed categorization based
     * on settings.
     */
    private String getCategoryFor(ItemStack stack) {
        return useSimpleCategories ? ItemCategorizer.getSimpleCategory(stack) : ItemCategorizer.getCategory(stack);
    }

    private final Deque<BlockPos> chestQueue = new ArrayDeque<>();

    // Updated Maps
    private final Map<BlockPos, ChestData> chestMap = new HashMap<>();
    // Category -> List of Chests (Priority Order)
    private final Map<String, List<BlockPos>> categoryAssignments = new HashMap<>();

    private BlockPos currentTargetPos;
    private int tickCounter = 0;
    private int sameTargetRetryCount = 0;
    private BlockPos lastTargetPos = null;
    private int sortSlotIndex = 0;

    // Fetch operation state
    private String fetchQuery = "";
    private int fetchAmountRemaining = 0;
    private List<BlockPos> fetchTargetChests = new ArrayList<>();

    public void startReorganization(List<BlockPos> foundChests) {
        reset();
        currentOperation = Operation.REORGANIZE;
        chestQueue.addAll(foundChests);
        currentPhase = Phase.INDEXING;
        currentState = State.IDLE;
    }

    public void startSorting(List<BlockPos> foundChests, SortMode mode) {
        reset();
        currentOperation = Operation.SORT;
        currentSortMode = mode;
        chestQueue.addAll(foundChests);
        currentPhase = Phase.EXECUTING;
        currentState = State.IDLE;
    }

    public void startFetch(List<BlockPos> foundChests, String query, int amount) {
        reset();
        currentOperation = Operation.FETCH;
        fetchQuery = query;
        fetchAmountRemaining = amount; // -1 means "all matching"
        chestQueue.addAll(foundChests);
        currentPhase = Phase.INDEXING; // First, we need to index chests to find items
        currentState = State.IDLE;
    }

    public void startRandomize(List<BlockPos> foundChests) {
        reset();
        currentOperation = Operation.RANDOMIZE;
        chestQueue.addAll(foundChests);
        // Shuffle the queue order so we visit chests in random order
        List<BlockPos> shuffled = new ArrayList<>(chestQueue);
        java.util.Collections.shuffle(shuffled);
        chestQueue.clear();
        chestQueue.addAll(shuffled);
        currentPhase = Phase.EXECUTING;
        currentState = State.IDLE;
    }

    private void reset() {
        chestQueue.clear();
        chestMap.clear();
        categoryAssignments.clear();
        currentTargetPos = null;
        tickCounter = 0;
        sameTargetRetryCount = 0;
        lastTargetPos = null;
        currentExecutionMode = ExecutionMode.NONE;
        // Fetch state
        fetchQuery = "";
        fetchAmountRemaining = 0;
        fetchTargetChests.clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        INSTANCE.tick();
    }

    private void tick() {
        if (currentPhase == Phase.FINISHED)
            return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
            return;

        tickCounter++;

        switch (currentState) {
            case IDLE:
                if (currentOperation == Operation.REORGANIZE)
                    processReorganizeIdle(mc);
                else if (currentOperation == Operation.FETCH)
                    processFetchIdle(mc);
                else if (currentOperation == Operation.RANDOMIZE)
                    processRandomizeIdle(mc);
                else
                    processSortIdle(mc);
                break;

            case MOVING_TO_CHEST:
                if (mc.player.blockPosition().distSqr(currentTargetPos) < 25) {
                    BaritoneController.cancel();
                    currentState = State.WAITING_FOR_OPEN;
                    tickCounter = 0;
                    BlockHitResult hitResult = new BlockHitResult(Vec3.atCenterOf(currentTargetPos), Direction.UP,
                            currentTargetPos, false);
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hitResult);
                } else {
                    if (tickCounter > 100) {
                        LOGGER.warn("Movement stuck. Retrying...");
                        tickCounter = 0;
                        BaritoneController.moveTo(currentTargetPos);
                    }
                }
                break;

            case WAITING_FOR_OPEN:
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen) {
                    currentState = State.PROCESSING_CHEST;
                    tickCounter = 0;
                    sortSlotIndex = 0;
                } else if (tickCounter > 20) {
                    LOGGER.warn("Failed to open chest at {}. Skipping.", currentTargetPos);
                    mc.player.displayClientMessage(
                            Component.literal("Could not open chest at " + currentTargetPos + ". Skipping."), false);
                    currentState = State.IDLE;
                    // If we skip a chest during INDEXING, we remove it from queue? It's already
                    // polled.
                    // If we skip during EXECUTION, we just continue?
                    // If we fail to open, we can't use it.
                }
                break;

            case PROCESSING_CHEST:
                if (tickCounter > 2) {
                    if (currentOperation == Operation.REORGANIZE) {
                        if (currentPhase == Phase.INDEXING)
                            performIndexing(mc);
                        else if (currentPhase == Phase.EXECUTING)
                            performExecution(mc);
                    } else if (currentOperation == Operation.FETCH) {
                        if (currentPhase == Phase.INDEXING)
                            performFetchIndexing(mc);
                        else if (currentPhase == Phase.EXECUTING)
                            performFetchWithdraw(mc);
                    } else if (currentOperation == Operation.RANDOMIZE) {
                        performRandomizeShuffle(mc);
                    } else {
                        performInPlaceSort(mc);
                    }
                }
                break;

            case CLOSING:
                currentState = State.IDLE;
                break;
        }
    }

    private void processReorganizeIdle(Minecraft mc) {
        if (currentPhase == Phase.INDEXING) {
            if (chestQueue.isEmpty()) {
                startPlanning(mc);
            } else {
                currentTargetPos = chestQueue.poll();
                currentState = State.MOVING_TO_CHEST;
                BaritoneController.moveTo(currentTargetPos);
            }
        } else if (currentPhase == Phase.EXECUTING) {
            decideNextExecutionStep(mc);
            if (currentPhase == Phase.FINISHED) {
                mc.player.displayClientMessage(Component.literal("Reorganization Complete!"), false);
                printIndex(mc);
            } else if (currentTargetPos != null) {
                if (currentTargetPos.equals(lastTargetPos)) {
                    sameTargetRetryCount++;
                    if (sameTargetRetryCount > 3) {
                        currentPhase = Phase.FINISHED;
                        printIndex(mc);
                        return;
                    }
                } else {
                    sameTargetRetryCount = 0;
                }
                lastTargetPos = currentTargetPos;
                currentState = State.MOVING_TO_CHEST;
                BaritoneController.moveTo(currentTargetPos);
            }
        }
    }

    private void processSortIdle(Minecraft mc) {
        if (chestQueue.isEmpty()) {
            currentPhase = Phase.FINISHED;
            mc.player.displayClientMessage(Component.literal("Sorting Complete!"), false);
            return;
        }

        currentTargetPos = chestQueue.poll();
        currentState = State.MOVING_TO_CHEST;
        BaritoneController.moveTo(currentTargetPos);
    }

    // --- RANDOMIZE OPERATION ---
    private void processRandomizeIdle(Minecraft mc) {
        if (chestQueue.isEmpty()) {
            currentPhase = Phase.FINISHED;
            mc.player.displayClientMessage(Component.literal("§aRandomization Complete!"), false);
            return;
        }

        currentTargetPos = chestQueue.poll();
        currentState = State.MOVING_TO_CHEST;
        BaritoneController.moveTo(currentTargetPos);
    }

    private void performRandomizeShuffle(Minecraft mc) {
        if (mc.player.containerMenu == null)
            return;

        int inventoryStart = mc.player.containerMenu.slots.size() - 36;
        int windowId = mc.player.containerMenu.containerId;
        java.util.Random rand = new java.util.Random();

        // Batch process: do multiple shuffles per tick
        int shufflesPerTick = 8;
        for (int s = 0; s < shufflesPerTick; s++) {
            // Find two random non-empty slots and swap them
            List<Integer> nonEmptySlots = new ArrayList<>();
            for (int i = 0; i < inventoryStart; i++) {
                if (!mc.player.containerMenu.getSlot(i).getItem().isEmpty()) {
                    nonEmptySlots.add(i);
                }
            }

            if (nonEmptySlots.size() < 2) {
                // Not enough items to shuffle in this chest
                break;
            }

            // Pick two random slots
            int idx1 = rand.nextInt(nonEmptySlots.size());
            int idx2 = rand.nextInt(nonEmptySlots.size());
            while (idx2 == idx1) {
                idx2 = rand.nextInt(nonEmptySlots.size());
            }

            int slot1 = nonEmptySlots.get(idx1);
            int slot2 = nonEmptySlots.get(idx2);

            // Swap the items: pick up slot1, put in slot2, put back to slot1
            mc.gameMode.handleInventoryMouseClick(windowId, slot1, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(windowId, slot2, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(windowId, slot1, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
        }

        // After some shuffles, close and move to next chest
        // Do about 3 ticks worth of shuffling per chest (24 swaps)
        sortSlotIndex++;
        if (sortSlotIndex >= 3) {
            mc.player.closeContainer();
            currentState = State.IDLE;
            sortSlotIndex = 0;
        } else {
            tickCounter = 0;
        }
    }

    // --- FETCH OPERATION ---
    private void processFetchIdle(Minecraft mc) {
        if (currentPhase == Phase.INDEXING) {
            // Still indexing chests to find matching items
            if (chestQueue.isEmpty()) {
                // Done indexing, now find chests with matching items
                findMatchingChests(mc);
            } else {
                currentTargetPos = chestQueue.poll();
                currentState = State.MOVING_TO_CHEST;
                BaritoneController.moveTo(currentTargetPos);
            }
        } else if (currentPhase == Phase.EXECUTING) {
            // Fetch from the next chest with matching items
            if (fetchTargetChests.isEmpty() || (fetchAmountRemaining == 0)) {
                // Done!
                currentPhase = Phase.FINISHED;
                mc.player.displayClientMessage(Component.literal("§aFetch complete!"), false);
                return;
            }

            // Check if inventory is full
            if (mc.player.getInventory().getFreeSlot() == -1) {
                mc.player.displayClientMessage(Component.literal("§eInventory full. Stopping fetch."), false);
                currentPhase = Phase.FINISHED;
                return;
            }

            currentTargetPos = fetchTargetChests.remove(0);
            currentState = State.MOVING_TO_CHEST;
            BaritoneController.moveTo(currentTargetPos);
        }
    }

    private void findMatchingChests(Minecraft mc) {
        fetchTargetChests.clear();
        int totalFound = 0;

        for (Map.Entry<BlockPos, ChestData> entry : chestMap.entrySet()) {
            BlockPos pos = entry.getKey();
            ChestData data = entry.getValue();

            for (ItemStack stack : data.items) {
                if (!stack.isEmpty() && itemMatchesQuery(stack, fetchQuery)) {
                    if (!fetchTargetChests.contains(pos)) {
                        fetchTargetChests.add(pos);
                    }
                    totalFound += stack.getCount();
                }
            }
        }

        if (fetchTargetChests.isEmpty()) {
            mc.player.displayClientMessage(
                    Component.literal("§cNo items matching '" + fetchQuery + "' found."), false);
            currentPhase = Phase.FINISHED;
            return;
        }

        String amountStr = (fetchAmountRemaining > 0) ? String.valueOf(fetchAmountRemaining) : "all";
        mc.player.displayClientMessage(
                Component.literal("§aFound " + totalFound + " items in " + fetchTargetChests.size() +
                        " chest(s). Fetching " + amountStr + "..."),
                false);

        currentPhase = Phase.EXECUTING;
        currentState = State.IDLE;
    }

    private boolean itemMatchesQuery(ItemStack stack, String query) {
        // Match by item registry name (e.g., "diamond", "oak_log")
        String registryName = net.minecraftforge.registries.ForgeRegistries.ITEMS
                .getKey(stack.getItem()).getPath().toLowerCase();

        // Also match by display name
        String displayName = stack.getHoverName().getString().toLowerCase();

        // Also match by category
        String category = getCategoryFor(stack).toLowerCase();

        return registryName.contains(query) ||
                displayName.contains(query) ||
                category.contains(query);
    }

    private void performFetchIndexing(Minecraft mc) {
        // Same as regular indexing - just record what's in the chest
        if (mc.player.containerMenu != null) {
            int chestSlots = mc.player.containerMenu.slots.size() - 36;
            List<ItemStack> items = extractContainerItems(mc);
            ChestData data = new ChestData(items, chestSlots);

            chestMap.put(currentTargetPos, data);
            LOGGER.info("Fetch-indexed chest at {}. Slots: {}", currentTargetPos, chestSlots);
            mc.player.closeContainer();
            currentState = State.IDLE;
        }
    }

    private void performFetchWithdraw(Minecraft mc) {
        if (mc.player.containerMenu == null)
            return;

        boolean didWork = false;
        int inventoryStart = mc.player.containerMenu.slots.size() - 36;
        int windowId = mc.player.containerMenu.containerId;

        // Check if we still need items (0 means we're done for limited fetch)
        if (fetchAmountRemaining == 0) {
            mc.player.closeContainer();
            currentState = State.IDLE;
            return;
        }

        // Look for matching items in the chest
        for (int slotId = 0; slotId < inventoryStart; slotId++) {
            ItemStack stack = mc.player.containerMenu.getSlot(slotId).getItem();
            if (!stack.isEmpty() && itemMatchesQuery(stack, fetchQuery)) {
                int stackCount = stack.getCount();

                // Determine how many to take
                int toTake;
                if (fetchAmountRemaining < 0) {
                    // Unlimited - take all
                    toTake = stackCount;
                } else {
                    // Limited - take min of what we need and what's available
                    toTake = Math.min(fetchAmountRemaining, stackCount);
                }

                if (toTake >= stackCount) {
                    // Take entire stack with QUICK_MOVE
                    mc.gameMode.handleInventoryMouseClick(windowId, slotId, 0,
                            net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                } else {
                    // Take partial stack: pick up, then right-click 'toTake' times into inventory
                    // Actually simpler: pick up entire stack, put back what we don't need
                    mc.gameMode.handleInventoryMouseClick(windowId, slotId, 0,
                            net.minecraft.world.inventory.ClickType.PICKUP, mc.player);

                    // Put back (stackCount - toTake) items by right-clicking that many times
                    int putBack = stackCount - toTake;
                    for (int i = 0; i < putBack; i++) {
                        mc.gameMode.handleInventoryMouseClick(windowId, slotId, 1,
                                net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
                    }

                    // Now move remainder (what's in cursor) to inventory via any empty slot
                    int freeSlot = mc.player.getInventory().getFreeSlot();
                    if (freeSlot != -1) {
                        int containerFreeSlot = mapInventorySlotToContainerSlot(mc, freeSlot);
                        if (containerFreeSlot != -1) {
                            mc.gameMode.handleInventoryMouseClick(windowId, containerFreeSlot, 0,
                                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
                        }
                    }
                }

                didWork = true;

                // Update amount remaining
                if (fetchAmountRemaining > 0) {
                    fetchAmountRemaining -= toTake;
                    if (fetchAmountRemaining <= 0) {
                        fetchAmountRemaining = 0;
                        mc.player.closeContainer();
                        currentState = State.IDLE;
                        return;
                    }
                }

                // Check if inventory is full
                if (mc.player.getInventory().getFreeSlot() == -1) {
                    mc.player.closeContainer();
                    currentState = State.IDLE;
                    return;
                }

                break; // One item type per tick
            }
        }

        if (!didWork) {
            // No more matching items in this chest
            mc.player.closeContainer();
            currentState = State.IDLE;
        } else {
            tickCounter = 0;
        }
    }

    // --- INDEXING ---
    private void performIndexing(Minecraft mc) {
        if (mc.player.containerMenu != null) {
            int chestSlots = mc.player.containerMenu.slots.size() - 36;
            List<ItemStack> items = extractContainerItems(mc); // only container items
            ChestData data = new ChestData(items, chestSlots);

            chestMap.put(currentTargetPos, data);
            LOGGER.info("Indexed chest at {}. Slots: {}, Free: {}", currentTargetPos, chestSlots, data.freeSlots);
            mc.player.closeContainer();
            currentState = State.IDLE;
        }
    }

    // --- PLANNING (EXCLUSIVE CATEGORY ASSIGNMENT) ---
    private void startPlanning(Minecraft mc) {
        currentPhase = Phase.PLANNING;
        categoryAssignments.clear();

        // 1. Calculate Total Demand (Slots) per Category
        Map<String, Integer> categorySlotDemand = new HashMap<>();

        // Count from ALL chests (we'll reorganize everything)
        for (ChestData data : chestMap.values()) {
            for (ItemStack stack : data.items) {
                if (!stack.isEmpty()) {
                    String cat = getCategoryFor(stack);
                    categorySlotDemand.put(cat, categorySlotDemand.getOrDefault(cat, 0) + 1);
                }
            }
        }
        // Count from Player Inventory
        for (ItemStack stack : mc.player.getInventory().items) {
            if (!stack.isEmpty()) {
                String cat = getCategoryFor(stack);
                categorySlotDemand.put(cat, categorySlotDemand.getOrDefault(cat, 0) + 1);
            }
        }

        if (categorySlotDemand.isEmpty()) {
            LOGGER.info("No items to organize.");
            mc.player.displayClientMessage(Component.literal("No items found to organize."), false);
            currentPhase = Phase.FINISHED;
            return;
        }

        // 2. Sort chests by capacity (largest first) for optimal assignment
        List<BlockPos> availableChests = new ArrayList<>(chestMap.keySet());
        availableChests.sort((p1, p2) -> {
            int cap1 = chestMap.get(p1).totalSlots;
            int cap2 = chestMap.get(p2).totalSlots;
            return Integer.compare(cap2, cap1); // Descending
        });

        // 3. Sort categories by demand (largest first)
        List<String> sortedCats = new ArrayList<>(categorySlotDemand.keySet());
        sortedCats.sort((c1, c2) -> Integer.compare(categorySlotDemand.get(c2), categorySlotDemand.get(c1)));

        LOGGER.info("Planning: {} categories, {} chests available", sortedCats.size(), availableChests.size());
        mc.player.displayClientMessage(
                Component.literal(
                        "Planning: " + sortedCats.size() + " categories → " + availableChests.size() + " chests"),
                false);

        // 4. EXCLUSIVE ASSIGNMENT: Each category gets its own chest(s)
        // Only use additional chests if category items exceed one chest's capacity

        for (String cat : sortedCats) {
            int slotsNeeded = categorySlotDemand.get(cat);
            List<BlockPos> assignedToThisCategory = new ArrayList<>();

            while (slotsNeeded > 0 && !availableChests.isEmpty()) {
                // Take the first (largest) available chest
                BlockPos chest = availableChests.remove(0);
                assignedToThisCategory.add(chest);

                int chestCapacity = chestMap.get(chest).totalSlots;
                slotsNeeded -= chestCapacity;
            }

            if (!assignedToThisCategory.isEmpty()) {
                categoryAssignments.put(cat, assignedToThisCategory);
                LOGGER.info("Category '{}' assigned to {} chest(s): {}",
                        cat, assignedToThisCategory.size(), assignedToThisCategory);
            } else {
                // No chests left — this category has nowhere to go
                LOGGER.warn("No chests available for category: {} ({} slots needed)", cat, categorySlotDemand.get(cat));
                mc.player.displayClientMessage(
                        Component.literal("§cWarning: No space for category '" + cat + "'"), false);
            }
        }

        // Log summary
        int usedChests = chestMap.size() - availableChests.size();
        mc.player.displayClientMessage(
                Component.literal(
                        "§aAssigned " + categoryAssignments.size() + " categories to " + usedChests + " chests. "
                                + availableChests.size() + " chests unused."),
                false);

        // Log the assignments to chat for visibility
        for (Map.Entry<String, List<BlockPos>> entry : categoryAssignments.entrySet()) {
            mc.player.displayClientMessage(
                    Component.literal("  " + entry.getKey() + " → " + entry.getValue().size() + " chest(s)"),
                    false);
        }

        LOGGER.info("Planning Complete. Assignments: {}", categoryAssignments);
        currentPhase = Phase.EXECUTING;
        currentState = State.IDLE;
    }

    // --- EXECUTION (SMART) ---

    private void decideNextExecutionStep(Minecraft mc) {
        // 1. Inventory Check: Do I have items to deposit?

        Map<BlockPos, Integer> depositScores = new HashMap<>();
        boolean inventoryHasItems = false;

        for (ItemStack stack : mc.player.getInventory().items) {
            if (!stack.isEmpty()) {
                inventoryHasItems = true;
                String cat = getCategoryFor(stack);
                List<BlockPos> targets = categoryAssignments.get(cat);

                if (targets != null) {
                    // Find first target with space
                    for (BlockPos pos : targets) {
                        ChestData data = chestMap.get(pos);
                        // We assume data.freeSlots is updated after every interaction
                        if (data != null && data.freeSlots > 0) {
                            depositScores.put(pos, depositScores.getOrDefault(pos, 0) + stack.getCount());
                            break; // Found primary target for this item
                        }
                    }
                }
            }
        }

        if (!depositScores.isEmpty()) {
            BlockPos bestPos = Collections.max(depositScores.entrySet(), Map.Entry.comparingByValue()).getKey();
            currentTargetPos = bestPos;
            currentExecutionMode = ExecutionMode.DEPOSIT_ONLY;
            return;
        }

        // 2. Fetch Check: Do I have space to withdraw misplaced items?
        boolean hasInventorySpace = mc.player.getInventory().getFreeSlot() != -1;

        if (hasInventorySpace) {
            Map<BlockPos, Integer> withdrawScores = new HashMap<>();

            for (Map.Entry<BlockPos, ChestData> entry : chestMap.entrySet()) {
                BlockPos pos = entry.getKey();
                ChestData data = entry.getValue();

                // Which categories are allowed here?
                // Reverse lookup is expensive? No, let's cache it?
                // Or just iterate items.

                Set<String> allowedHere = new HashSet<>();
                // Build allowed set dynamically (or cache it in Planning)
                categoryAssignments.forEach((cat, list) -> {
                    if (list.contains(pos))
                        allowedHere.add(cat);
                });

                for (ItemStack stack : data.items) {
                    if (stack.isEmpty())
                        continue;
                    String cat = getCategoryFor(stack);
                    if (!allowedHere.contains(cat)) {
                        // Misplaced item. Valid destination elsewhere?
                        List<BlockPos> dests = categoryAssignments.get(cat);
                        if (dests != null && !dests.isEmpty()) {
                            withdrawScores.put(pos, withdrawScores.getOrDefault(pos, 0) + stack.getCount());
                        }
                    }
                }
            }

            if (!withdrawScores.isEmpty()) {
                BlockPos bestPos = Collections.max(withdrawScores.entrySet(), Map.Entry.comparingByValue()).getKey();
                currentTargetPos = bestPos;
                currentExecutionMode = ExecutionMode.WITHDRAW_MISPLACED;
                return;
            }
        }

        // 3. DEADLOCK BREAKER / STRANDED ITEMS
        // If we are here, it means:
        // - We have no valid Deposit targets (depositScores is empty).
        // - We have items in inventory (inventoryHasItems is true).
        // - We might have space to withdraw, but if we have items that are STUCK, we
        // should prioritize clearing them.

        // If we have items and nowhere to put them normally, we MUST dump them to avoid
        // leaving them on the player.
        // We only skip this if we are successfully withdrawing (which clears valid
        // chests).
        // But if we are just looping, we need to dump.

        // Logic: If (InventoryHasItems AND DepositScoresEmpty), we are holding
        // "Stranded Items".
        // We should find a 'Dump Chest' (any chest with space).

        if (inventoryHasItems && depositScores.isEmpty()) {
            LOGGER.info("Detected stranded items (no valid assigned chest). Enabling DUMP_ANYWHERE.");
            // Find emptiest chest
            BlockPos dumpPos = null;
            int maxFree = 0;

            for (Map.Entry<BlockPos, ChestData> entry : chestMap.entrySet()) {
                if (entry.getValue().freeSlots > maxFree) {
                    maxFree = entry.getValue().freeSlots;
                    dumpPos = entry.getKey();
                }
            }

            if (dumpPos != null) {
                currentTargetPos = dumpPos;
                currentExecutionMode = ExecutionMode.DUMP_ANYWHERE;
                return;
            } else {
                // Even worse: Inventory has items, no valid target, AND no chest has any space.
                if (!hasInventorySpace) {
                    LOGGER.error("CRITICAL: Inventory full and ALL chests full! Cannot proceed.");
                    currentPhase = Phase.FINISHED;
                    return;
                }
                // If we have inventory space, maybe we can at least try to withdraw others?
                // Fall through to None -> Finished logic?
                // No, usually we want to keep trying.
            }
        }

        currentPhase = Phase.FINISHED;
        currentTargetPos = null;
        currentExecutionMode = ExecutionMode.NONE;
    }

    private void performExecution(Minecraft mc) {
        ChestData currentData = chestMap.get(currentTargetPos);
        boolean didWork = false;

        Set<String> allowedCats = new HashSet<>();
        categoryAssignments.forEach((cat, list) -> {
            if (list.contains(currentTargetPos))
                allowedCats.add(cat);
        });

        // Safety: If currentData thinks it's full but we are here, we should re-check?
        // Or if we are DUMPING, we ignore logic.

        if (currentExecutionMode == ExecutionMode.DEPOSIT_ONLY) {
            for (int i = 0; i < mc.player.getInventory().items.size(); i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (!stack.isEmpty()) {
                    String cat = getCategoryFor(stack);
                    if (allowedCats.contains(cat)) {
                        // Double check currentData capacity
                        if (currentData != null && currentData.freeSlots <= 0) {
                            LOGGER.warn("Chest at {} marked full during execution. Stopping deposit.",
                                    currentTargetPos);
                            didWork = false; // Force re-scan or exit
                            break;
                        }

                        int containerSlot = mapInventorySlotToContainerSlot(mc, i);
                        if (containerSlot != -1) {
                            mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, containerSlot, 0,
                                    net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                            didWork = true;

                            // Speculative Decrement
                            if (currentData != null) {
                                currentData.freeSlots--;
                            }
                            break;
                        }
                    }
                }
            }
        } else if (currentExecutionMode == ExecutionMode.WITHDRAW_MISPLACED) {
            int inventoryStart = mc.player.containerMenu.slots.size() - 36;
            for (int slotId = 0; slotId < inventoryStart; slotId++) {
                ItemStack stack = mc.player.containerMenu.getSlot(slotId).getItem();
                if (!stack.isEmpty()) {
                    String itemCat = getCategoryFor(stack);
                    if (!allowedCats.contains(itemCat)) {
                        mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slotId, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                        didWork = true;
                        break;
                    }
                }
            }
        } else if (currentExecutionMode == ExecutionMode.DUMP_ANYWHERE) {
            for (int i = 0; i < mc.player.getInventory().items.size(); i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (!stack.isEmpty()) {
                    int containerSlot = mapInventorySlotToContainerSlot(mc, i);
                    if (containerSlot != -1) {
                        mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, containerSlot, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                        didWork = true;
                        if (currentData != null)
                            currentData.freeSlots--;
                        break;
                    }
                }
            }
        }

        // Always re-scan if we did nothing (maybe full?) OR periodically (every 10
        // ticks fast update)
        if (!didWork || tickCounter > 10) {
            List<ItemStack> newItems = extractContainerItems(mc);
            if (currentData == null) {
                currentData = new ChestData(newItems, mc.player.containerMenu.slots.size() - 36);
                chestMap.put(currentTargetPos, currentData);
            } else {
                currentData.items = newItems;
                currentData.recalculateFreeSlots();
            }

            // If we intended to deposit but chest is full, we must exit to let Decide loop
            // pick next chest
            if (currentExecutionMode == ExecutionMode.DEPOSIT_ONLY && currentData.freeSlots <= 0) {
                mc.player.closeContainer();
                currentState = State.IDLE;
                return;
            }

            // Standard close condition
            if (!didWork) {
                mc.player.closeContainer();
                currentState = State.IDLE;
            } else {
                tickCounter = 0;
            }
        } else {
            // Fast loop: continue processing this chest without closing
            tickCounter = 0;
        }
    }

    // --- HELPERS ---

    private void performInPlaceSort(Minecraft mc) {
        if (mc.player.containerMenu == null)
            return;
        List<ItemStack> containerItems = extractContainerItems(mc);
        int chestSize = containerItems.size();

        List<ItemStack> idealList = new ArrayList<>();
        for (ItemStack stack : containerItems) {
            if (!stack.isEmpty())
                idealList.add(stack.copy());
        }
        idealList.sort(this::compareItems);
        List<ItemStack> compactedList = compactList(idealList);
        while (compactedList.size() < chestSize) {
            compactedList.add(ItemStack.EMPTY);
        }

        if (sortSlotIndex >= chestSize) {
            mc.player.closeContainer();
            currentState = State.IDLE;
            return;
        }

        // BATCH PROCESSING: Process multiple swaps per tick for speed
        int swapsPerTick = 8; // Process up to 8 swaps per tick
        int swapsDone = 0;
        int windowId = mc.player.containerMenu.containerId;

        while (sortSlotIndex < chestSize && swapsDone < swapsPerTick) {
            ItemStack desired = compactedList.get(sortSlotIndex);
            ItemStack current = mc.player.containerMenu.getSlot(sortSlotIndex).getItem();

            if (ItemStack.isSameItemSameTags(desired, current) && desired.getCount() == current.getCount()) {
                // Slot already correct, skip
                sortSlotIndex++;
                continue;
            }

            // Find candidate to swap
            int candidateSlot = -1;
            for (int i = sortSlotIndex; i < chestSize; i++) {
                ItemStack stack = mc.player.containerMenu.getSlot(i).getItem();
                if (stack.isEmpty())
                    continue;

                if (candidateSlot == -1) {
                    candidateSlot = i;
                } else {
                    if (compareItems(stack, mc.player.containerMenu.getSlot(candidateSlot).getItem()) < 0) {
                        candidateSlot = i;
                    }
                }
            }

            if (candidateSlot != -1 && candidateSlot != sortSlotIndex) {
                // Perform swap: pick up -> put down at target -> put remainder back
                mc.gameMode.handleInventoryMouseClick(windowId, sortSlotIndex, 0,
                        net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(windowId, candidateSlot, 0,
                        net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
                mc.gameMode.handleInventoryMouseClick(windowId, sortSlotIndex, 0,
                        net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
                swapsDone++;
            }
            sortSlotIndex++;
        }

        tickCounter = 0;
    }

    private int compareItems(ItemStack s1, ItemStack s2) {
        if (s1.isEmpty() && s2.isEmpty())
            return 0;
        if (s1.isEmpty())
            return 1;
        if (s2.isEmpty())
            return -1;
        switch (currentSortMode) {
            case QUANTITY:
                return Integer.compare(s2.getCount(), s1.getCount());
            case ALPHABETICAL:
                return s1.getHoverName().getString().compareTo(s2.getHoverName().getString());
            case CATEGORY:
            default:
                String c1 = ItemCategorizer.getCategory(s1);
                String c2 = ItemCategorizer.getCategory(s2);
                int catComp = c1.compareTo(c2);
                if (catComp != 0)
                    return catComp;
                return s1.getHoverName().getString().compareTo(s2.getHoverName().getString());
        }
    }

    private List<ItemStack> compactList(List<ItemStack> list) {
        List<ItemStack> compacted = new ArrayList<>();
        for (ItemStack stack : list) {
            if (stack.isEmpty())
                continue;
            boolean merged = false;
            for (ItemStack exist : compacted) {
                if (ItemStack.isSameItemSameTags(stack, exist) && exist.getCount() < exist.getMaxStackSize()) {
                    int space = exist.getMaxStackSize() - exist.getCount();
                    int taking = Math.min(space, stack.getCount());
                    exist.grow(taking);
                    stack.shrink(taking);
                    if (stack.isEmpty()) {
                        merged = true;
                        break;
                    }
                }
            }
            if (!stack.isEmpty())
                compacted.add(stack);
        }
        return compacted;
    }

    private List<ItemStack> extractContainerItems(Minecraft mc) {
        List<ItemStack> items = new ArrayList<>();
        int chestSlotCount = mc.player.containerMenu.slots.size() - 36;
        for (int i = 0; i < chestSlotCount; i++) {
            items.add(mc.player.containerMenu.getSlot(i).getItem().copy());
        }
        return items;
    }

    private int mapInventorySlotToContainerSlot(Minecraft mc, int inventoryIndex) {
        int chestSlots = mc.player.containerMenu.slots.size() - 36;
        if (inventoryIndex >= 9 && inventoryIndex <= 35)
            return chestSlots + (inventoryIndex - 9);
        else if (inventoryIndex >= 0 && inventoryIndex <= 8)
            return chestSlots + 27 + inventoryIndex;
        return -1;
    }

    private void printIndex(Minecraft mc) {
        mc.player.displayClientMessage(Component.literal("--- Chest Index ---"), false);
        // Inverse the map for display: BlockPos -> Categories
        Map<BlockPos, Set<String>> displayMap = new HashMap<>();
        categoryAssignments.forEach((cat, list) -> {
            for (BlockPos pos : list)
                displayMap.computeIfAbsent(pos, k -> new HashSet<>()).add(cat);
        });

        for (Map.Entry<BlockPos, Set<String>> entry : displayMap.entrySet()) {
            BlockPos pos = entry.getKey();
            // Grouping display
            Set<String> displayProps = new HashSet<>();
            for (String c : entry.getValue()) {
                String[] p = c.split(":");
                if (p.length > 1)
                    displayProps.add(p[0] + ":*");
                else
                    displayProps.add(p[0]);
            }
            String loc = "[" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]";
            mc.player.displayClientMessage(Component.literal(displayProps + " -> " + loc), false);
        }
        mc.player.displayClientMessage(Component.literal("-------------------"), false);
    }
}

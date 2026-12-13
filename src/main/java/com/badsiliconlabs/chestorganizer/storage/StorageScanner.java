package com.badsiliconlabs.chestorganizer.storage;

import com.badsiliconlabs.chestorganizer.ChestOrganizer;
import com.badsiliconlabs.chestorganizer.Config;
import com.badsiliconlabs.chestorganizer.data.OrganizerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds storages: any block entity exposing NeoForge's item handler capability, vanilla or modded,
 * that looks like general-purpose storage rather than a machine.
 */
public final class StorageScanner {

    /** Blocks that always count as storage, even with few slots (e.g. drawers). */
    public static final TagKey<Block> FORCE_STORAGE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ChestOrganizer.MODID, "storage"));
    /** Blocks that never count as storage. */
    public static final TagKey<Block> IGNORED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ChestOrganizer.MODID, "ignored"));

    private StorageScanner() {
    }

    public static List<StorageRef> scan(ServerLevel level, BlockPos center, int radius) {
        return scan(level, new AABB(center).inflate(radius));
    }

    /** Scans every loaded chunk touching the box. Result is ordered so neighbours are filled together. */
    public static List<StorageRef> scan(ServerLevel level, AABB box) {
        OrganizerData data = OrganizerData.get(level);
        List<StorageRef> result = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();

        int minCx = SectionPos.blockToSectionCoord(box.minX);
        int maxCx = SectionPos.blockToSectionCoord(box.maxX);
        int minCz = SectionPos.blockToSectionCoord(box.minZ);
        int maxCz = SectionPos.blockToSectionCoord(box.maxZ);

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null)
                    continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos pos = be.getBlockPos();
                    if (!box.contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5))
                        continue;
                    BlockPos canonical = canonical(level, pos);
                    if (!seen.add(canonical))
                        continue;
                    StorageRef ref = inspect(level, canonical, data);
                    if (ref != null)
                        result.add(ref);
                }
            }
        }

        // Physical shelf order: walk along X, then Z, top to bottom inside each column.
        result.sort(Comparator.<StorageRef>comparingInt(r -> r.pos().getX())
                .thenComparingInt(r -> r.pos().getZ())
                .thenComparingInt(r -> -r.pos().getY()));
        return result;
    }

    /** Returns the storage at {@code pos} if it is one (ignoring the user's "ignored" list), else null. */
    public static StorageRef inspect(ServerLevel level, BlockPos canonical, OrganizerData data) {
        BlockState state = level.getBlockState(canonical);
        if (state.is(IGNORED) || data.isIgnored(canonical))
            return null;
        IItemHandler handler = handler(level, canonical);
        if (handler == null)
            return null;
        boolean dump = data.isDump(canonical);
        if (!dump && !state.is(FORCE_STORAGE) && !looksLikeStorage(handler))
            return null;
        return new StorageRef(canonical, handler.getSlots(), dump, dump ? null : data.lockOf(canonical));
    }

    /** The item handler of a storage, trying the side-less capability first, then each side. */
    public static IItemHandler handler(Level level, BlockPos pos) {
        IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (h != null)
            return h;
        for (Direction d : Direction.values()) {
            h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, d);
            if (h != null)
                return h;
        }
        return null;
    }

    private static boolean looksLikeStorage(IItemHandler handler) {
        int slots = handler.getSlots();
        int min = Config.MIN_SLOTS.get();
        if (slots < min)
            return false;
        ItemStack probe = new ItemStack(Items.COBBLESTONE);
        int accepting = 0;
        for (int i = 0; i < slots; i++) {
            if (handler.isItemValid(i, probe) && handler.getSlotLimit(i) > 1)
                accepting++;
        }
        return accepting >= min;
    }

    /**
     * Both halves of a double chest share one inventory; this returns the same position for either half,
     * so the pair is handled once. Works for any block extending {@link ChestBlock}, modded chests included.
     */
    public static BlockPos canonical(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            BlockState otherState = level.getBlockState(other);
            if (otherState.getBlock() == state.getBlock())
                return other.compareTo(pos) < 0 ? other.immutable() : pos.immutable();
        }
        return pos.immutable();
    }
}

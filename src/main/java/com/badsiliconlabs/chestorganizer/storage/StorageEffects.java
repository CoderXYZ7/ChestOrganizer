package com.badsiliconlabs.chestorganizer.storage;

import com.badsiliconlabs.chestorganizer.category.ItemCategorizer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Lids, sounds and tidying the inside of a storage. */
public final class StorageEffects {

    private StorageEffects() {
    }

    /** The box the player has to reach: the block, plus the other half of a double chest. */
    public static AABB reachBox(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos);
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
            box = box.minmax(new AABB(pos.relative(ChestBlock.getConnectedDirection(state))));
        }
        return box;
    }

    public static void setOpen(ServerLevel level, BlockPos pos, boolean open) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir())
            return;
        SoundEvent sound;
        if (state.getBlock() instanceof BarrelBlock) {
            sound = open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE;
        } else if (state.getBlock() instanceof ShulkerBoxBlock) {
            sound = open ? SoundEvents.SHULKER_BOX_OPEN : SoundEvents.SHULKER_BOX_CLOSE;
        } else {
            sound = open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE;
        }
        if (state.hasProperty(BlockStateProperties.OPEN)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.OPEN, open), 3);
        } else {
            // Chests and shulker boxes animate their lid on block event 1 with the number of viewers.
            level.blockEvent(pos, state.getBlock(), 1, open ? 1 : 0);
            BlockPos other = otherHalf(level, pos);
            if (other != null)
                level.blockEvent(other, state.getBlock(), 1, open ? 1 : 0);
        }
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.4f, level.random.nextFloat() * 0.1f + 0.9f);
    }

    private static BlockPos otherHalf(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE)
            return pos.relative(ChestBlock.getConnectedDirection(state));
        return null;
    }

    /**
     * Merges stacks and orders them by category and name. Only for storages that are plain
     * {@link Container}s, where every slot behaves the same; anything else is left alone.
     *
     * @param dryRun only report whether tidying would change anything
     * @return true if the storage was (or would be) changed
     */
    public static boolean tidy(ServerLevel level, BlockPos pos, boolean dryRun) {
        Container container = containerAt(level, pos);
        if (container == null)
            return false;
        int size = container.getContainerSize();

        List<ItemStack> merged = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            ItemStack s = container.getItem(i);
            if (s.isEmpty())
                continue;
            boolean added = false;
            for (ItemStack m : merged) {
                if (ItemStack.isSameItemSameComponents(m, s)) {
                    m.grow(s.getCount());
                    added = true;
                    break;
                }
            }
            if (!added)
                merged.add(s.copy());
        }

        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack m : merged) {
            int max = Math.max(1, container.getMaxStackSize(m));
            int left = m.getCount();
            while (left > 0) {
                int n = Math.min(max, left);
                stacks.add(m.copyWithCount(n));
                left -= n;
            }
        }
        if (stacks.size() > size)
            return false;
        stacks.sort(ItemCategorizer.STACK_ORDER);
        for (int i = 0; i < stacks.size(); i++)
            if (!container.canPlaceItem(i, stacks.get(i)))
                return false;

        boolean changes = false;
        for (int i = 0; i < size && !changes; i++) {
            ItemStack want = i < stacks.size() ? stacks.get(i) : ItemStack.EMPTY;
            ItemStack have = container.getItem(i);
            changes = !ItemStack.isSameItemSameComponents(want, have) || want.getCount() != have.getCount();
        }
        if (!changes || dryRun)
            return changes;

        for (int i = 0; i < size; i++)
            container.setItem(i, i < stacks.size() ? stacks.get(i) : ItemStack.EMPTY);
        container.setChanged();
        return true;
    }

    private static Container containerAt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chest) {
            return ChestBlock.getContainer(chest, state, level, pos, true);
        }
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof Container c ? c : null;
    }
}

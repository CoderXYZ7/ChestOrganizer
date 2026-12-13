package com.badsiliconlabs.chestorganizer.job;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What the sorter is carrying between storages. It only ever hands back what it picked up itself:
 * the player's own items are never touched.
 */
public abstract class Carrier {

    /** Items picked up and not yet delivered, merged by item and components. */
    protected final List<ItemStack> carried = new ArrayList<>();

    /** Takes as much of {@code stack} as fits; returns what did not fit. */
    public abstract ItemStack add(ItemStack stack);

    /** How much of {@code stack} would fit. */
    public abstract int roomFor(ItemStack stack);

    /** Gives back up to {@code amount} of items equal to {@code template}. */
    public abstract ItemStack take(ItemStack template, int amount);

    public abstract boolean hasFreeSlot();

    public List<ItemStack> contents() {
        List<ItemStack> copy = new ArrayList<>(carried.size());
        for (ItemStack s : carried)
            copy.add(s.copy());
        return copy;
    }

    public boolean isEmpty() {
        return carried.isEmpty();
    }

    public int totalItems() {
        return carried.stream().mapToInt(ItemStack::getCount).sum();
    }

    protected void track(ItemStack stack) {
        if (stack.isEmpty())
            return;
        for (ItemStack s : carried) {
            if (ItemStack.isSameItemSameComponents(s, stack)) {
                s.grow(stack.getCount());
                return;
            }
        }
        carried.add(stack.copy());
    }

    protected int untrack(ItemStack template, int amount) {
        Iterator<ItemStack> it = carried.iterator();
        while (it.hasNext()) {
            ItemStack s = it.next();
            if (ItemStack.isSameItemSameComponents(s, template)) {
                int n = Math.min(amount, s.getCount());
                s.shrink(n);
                if (s.isEmpty())
                    it.remove();
                return n;
            }
        }
        return 0;
    }

    /** Called when the job ends: anything still carried goes to the player. */
    public abstract void release(ServerPlayer player);

    /** Carries items in the player's backpack (the 27 main slots, never the hotbar). Used when walking. */
    public static final class Backpack extends Carrier {
        private final IItemHandler region;

        public Backpack(ServerPlayer player) {
            this.region = new RangedWrapper(new InvWrapper(player.getInventory()), 9, 36);
        }

        @Override
        public ItemStack add(ItemStack stack) {
            ItemStack left = ItemHandlerHelper.insertItemStacked(region, stack, false);
            int accepted = stack.getCount() - left.getCount();
            if (accepted > 0)
                track(stack.copyWithCount(accepted));
            return left;
        }

        @Override
        public int roomFor(ItemStack stack) {
            ItemStack left = ItemHandlerHelper.insertItemStacked(region, stack, true);
            return stack.getCount() - left.getCount();
        }

        @Override
        public ItemStack take(ItemStack template, int amount) {
            // Never give back more than we picked up, even if the player has more of the same item.
            int allowed = 0;
            for (ItemStack s : carried)
                if (ItemStack.isSameItemSameComponents(s, template))
                    allowed = s.getCount();
            int want = Math.min(amount, allowed);
            int got = 0;
            for (int slot = region.getSlots() - 1; slot >= 0 && got < want; slot--) {
                ItemStack in = region.getStackInSlot(slot);
                if (ItemStack.isSameItemSameComponents(in, template))
                    got += region.extractItem(slot, want - got, false).getCount();
            }
            // If the player moved or used some of the carried items, forget about the missing ones.
            untrack(template, got < want ? allowed : got);
            return got == 0 ? ItemStack.EMPTY : template.copyWithCount(got);
        }

        @Override
        public boolean hasFreeSlot() {
            for (int i = 0; i < region.getSlots(); i++)
                if (region.getStackInSlot(i).isEmpty())
                    return true;
            return false;
        }

        @Override
        public void release(ServerPlayer player) {
            carried.clear(); // the items already sit in the player's inventory
        }
    }

    /** Carries items invisibly with no size limit. Used for instant sorting. */
    public static final class Virtual extends Carrier {
        @Override
        public ItemStack add(ItemStack stack) {
            track(stack);
            return ItemStack.EMPTY;
        }

        @Override
        public int roomFor(ItemStack stack) {
            return stack.getCount();
        }

        @Override
        public ItemStack take(ItemStack template, int amount) {
            int n = untrack(template, amount);
            return n == 0 ? ItemStack.EMPTY : template.copyWithCount(n);
        }

        @Override
        public boolean hasFreeSlot() {
            return true;
        }

        @Override
        public void release(ServerPlayer player) {
            for (ItemStack s : carried) {
                ItemStack rest = s.copy();
                while (!rest.isEmpty()) {
                    ItemStack part = rest.split(Math.max(1, rest.getMaxStackSize()));
                    ItemHandlerHelper.giveItemToPlayer(player, part);
                }
            }
            carried.clear();
        }
    }
}

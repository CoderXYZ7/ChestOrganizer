package com.yourmod.chestorganizer;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InventoryMapper {

    public static Map<Item, List<BlockPos>> mapInventory(ServerLevel level, List<BlockPos> chestPositions) {
        Map<Item, List<BlockPos>> itemLocationMap = new HashMap<>();

        for (BlockPos pos : chestPositions) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null)
                continue;

            be.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handler -> {
                scanHandler(handler, pos, itemLocationMap);
            });
        }

        return itemLocationMap;
    }

    private static void scanHandler(IItemHandler handler, BlockPos pos, Map<Item, List<BlockPos>> map) {
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Item item = stack.getItem();
                map.computeIfAbsent(item, k -> new ArrayList<>()).add(pos);
            }
        }
    }
}

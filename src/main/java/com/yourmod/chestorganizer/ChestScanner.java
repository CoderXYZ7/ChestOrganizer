package com.yourmod.chestorganizer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

import java.util.ArrayList;
import java.util.List;

public class ChestScanner {

    public static List<BlockPos> scan(Level level, BlockPos startPos, int radius) {
        List<BlockPos> chests = new ArrayList<>();

        BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    mutablePos.set(startPos.getX() + x, startPos.getY() + y, startPos.getZ() + z);

                    // Basic bounds check to avoid loading chunks unnecessarily,
                    // though for a mod running on server thread this might be fine.
                    // Ideally we ensure chunk is loaded.
                    if (!level.hasChunkAt(mutablePos))
                        continue;

                    BlockEntity info = level.getBlockEntity(mutablePos);

                    if (isValidContainer(info)) {
                        // Double Chest Check:
                        // If it's a chest, check if it's the "Left" half (or primary).
                        // If it's the "Right" half, skipping it means we only record the pair once.
                        if (info instanceof ChestBlockEntity) {
                            if (!isPrimaryChestHalf((ChestBlockEntity) info)) {
                                continue;
                            }
                        }
                        chests.add(mutablePos.immutable());
                    }
                }
            }
        }

        return chests;
    }

    private static boolean isValidContainer(BlockEntity be) {
        if (be == null)
            return false;

        // Explicitly allowing standard storage containers
        return be instanceof ChestBlockEntity
                || be instanceof BarrelBlockEntity
                || be instanceof ShulkerBoxBlockEntity;
    }

    private static boolean isPrimaryChestHalf(ChestBlockEntity chest) {
        // In 1.20+, ChestBlockEntity doesn't inherently store "type" directly in a
        // simple way
        // that implies "I am the master".
        // But the BlockState does have chest properties.
        try {
            var state = chest.getBlockState();
            var type = state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE);
            // We only collect SINGLE or RIGHT (treating RIGHT as the primary of the pair,
            // skipping LEFT)
            // Or vice versa. Let's pick one.
            // TYPE can be SINGLE, LEFT, RIGHT.
            // If we assume standard facing, picking just one ensures we don't get
            // duplicates.
            return type != net.minecraft.world.level.block.state.properties.ChestType.LEFT;
        } catch (Exception e) {
            // Fallback for non-standard chests or errors
            return true;
        }
    }
}

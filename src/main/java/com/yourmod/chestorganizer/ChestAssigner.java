package com.yourmod.chestorganizer;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChestAssigner {

    public static Map<String, List<BlockPos>> assign(List<BlockPos> allChests,
            Map<String, Integer> categoryItemCounts) {
        Map<String, List<BlockPos>> assignments = new HashMap<>();
        List<BlockPos> availableChests = new ArrayList<>(allChests);

        // Sort categories by item count descending to prioritize heavy categories
        List<String> sortedCategories = new ArrayList<>(categoryItemCounts.keySet());
        sortedCategories.sort((c1, c2) -> categoryItemCounts.get(c2).compareTo(categoryItemCounts.get(c1)));

        // Simple assignment: 1 chest per category for now, until we run out
        // Enhancements: multiple chests for large categories
        for (String category : sortedCategories) {
            if (availableChests.isEmpty()) {
                // No more chests! Everything else maps to null (handled as "no space")
                break;
            }

            // For now, just take one chest.
            // Future logic: check volume and take N chests.
            BlockPos assigned = availableChests.remove(0);
            assignments.computeIfAbsent(category, k -> new ArrayList<>()).add(assigned);
        }

        // Assign 'misc' or leftovers if they weren't in the list?
        // If misc wasn't in categoryItemCounts explicitly (e.g. empty), we might skip
        // it.
        // But the caller should ensure all relevant categories are passed.

        return assignments;
    }
}

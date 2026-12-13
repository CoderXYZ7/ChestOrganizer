package com.badsiliconlabs.chestorganizer.storage;

import net.minecraft.core.BlockPos;

/**
 * A storage found by the scanner.
 *
 * @param pos    canonical position (one per double chest)
 * @param slots  number of slots when scanned
 * @param dump   a dump storage: must be empty when sorting finishes
 * @param locked category the player locked this storage to, or null
 */
public record StorageRef(BlockPos pos, int slots, boolean dump, String locked) {
}

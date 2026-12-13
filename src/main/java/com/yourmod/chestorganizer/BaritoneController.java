package com.yourmod.chestorganizer;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public class BaritoneController {

    public static void moveTo(BlockPos pos) {
        if (Minecraft.getInstance().player != null) {
            String command = String.format("#goto %d %d %d", pos.getX(), pos.getY(), pos.getZ());
            Minecraft.getInstance().player.connection.sendChat(command);
        }
    }

    public static void cancel() {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.connection.sendChat("#stop");
        }
    }

    // Stub method to satisfy ClientReorganizer calls until refactored, though calls
    // to this should have been removed.
    // However, ClientReorganizer actually REMOVED the call to isPathing() in the
    // last edit.
    // Wait, ClientReorganizer was updated to remove isPathing().
    // So we don't need isPathing().
}

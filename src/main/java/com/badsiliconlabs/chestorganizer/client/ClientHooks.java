package com.badsiliconlabs.chestorganizer.client;

import com.badsiliconlabs.chestorganizer.network.Network;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

/** Client side: tells the server whether Baritone is here, and forwards walking orders to it. */
public final class ClientHooks {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Baritone's mod id really is spelled this way. */
    private static final String BARITONE_ID = "baritoe";

    private ClientHooks() {
    }

    public static boolean hasBaritone() {
        return ModList.get().isLoaded(BARITONE_ID);
    }

    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        try {
            PacketDistributor.sendToServer(new Network.Hello(hasBaritone()));
        } catch (Exception e) {
            // Server without the mod: nothing to tell.
            LOGGER.debug("Server does not have Chest Organizer", e);
        }
    }

    public static void goTo(BlockPos pos) {
        if (hasBaritone())
            BaritoneBridge.goTo(pos);
    }

    public static void stop() {
        if (hasBaritone())
            BaritoneBridge.stop();
    }
}

package com.badsiliconlabs.chestorganizer.client;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalGetToBlock;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;

/**
 * The only class that touches Baritone. It is loaded only after checking Baritone is installed,
 * so the mod runs fine without it.
 */
final class BaritoneBridge {

    private static final Logger LOGGER = LogUtils.getLogger();

    private BaritoneBridge() {
    }

    static void goTo(BlockPos pos) {
        try {
            IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
            baritone.getCustomGoalProcess().setGoalAndPath(new GoalGetToBlock(pos));
        } catch (Throwable t) {
            LOGGER.warn("Baritone could not path to {}", pos, t);
        }
    }

    static void stop() {
        try {
            BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().cancelEverything();
        } catch (Throwable t) {
            LOGGER.warn("Baritone could not stop", t);
        }
    }
}

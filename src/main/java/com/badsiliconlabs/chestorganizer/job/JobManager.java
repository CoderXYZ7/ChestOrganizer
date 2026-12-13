package com.badsiliconlabs.chestorganizer.job;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps the running job of each player and drives walking jobs every server tick. */
public final class JobManager {

    private static final Map<UUID, SortJob> JOBS = new ConcurrentHashMap<>();
    private static final Set<UUID> BARITONE_CLIENTS = ConcurrentHashMap.newKeySet();

    private JobManager() {
    }

    public static void setClientHasBaritone(ServerPlayer player, boolean has) {
        if (has)
            BARITONE_CLIENTS.add(player.getUUID());
        else
            BARITONE_CLIENTS.remove(player.getUUID());
    }

    public static boolean clientHasBaritone(ServerPlayer player) {
        return BARITONE_CLIENTS.contains(player.getUUID());
    }

    public static SortJob get(ServerPlayer player) {
        SortJob job = JOBS.get(player.getUUID());
        return job == null || job.isFinished() ? null : job;
    }

    /** Starts a job, stopping any job the player already had. Instant jobs finish before this returns. */
    public static void start(ServerPlayer player, SortJob job) {
        stop(player);
        if (job.mode() == SortJob.Mode.INSTANT) {
            job.runToCompletion(player);
        } else {
            JOBS.put(player.getUUID(), job);
        }
    }

    public static boolean stop(ServerPlayer player) {
        SortJob job = JOBS.remove(player.getUUID());
        if (job != null && !job.isFinished()) {
            job.cancel(player);
            return true;
        }
        return false;
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        JOBS.entrySet().removeIf(e -> {
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            SortJob job = e.getValue();
            if (player == null)
                return true;
            job.tick(player);
            return job.isFinished();
        });
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            stop(sp);
            BARITONE_CLIENTS.remove(sp.getUUID());
        }
    }
}

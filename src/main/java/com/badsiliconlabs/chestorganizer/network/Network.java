package com.badsiliconlabs.chestorganizer.network;

import com.badsiliconlabs.chestorganizer.ChestOrganizer;
import com.badsiliconlabs.chestorganizer.job.JobManager;
import com.badsiliconlabs.chestorganizer.job.SortJob;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The three small messages between server and client. All optional: a client without the mod still works. */
public final class Network {

    private Network() {
    }

    /** Server to client: walk to this storage. */
    public record GoTo(BlockPos pos) implements CustomPacketPayload {
        public static final Type<GoTo> TYPE = new Type<>(id("goto"));
        public static final StreamCodec<ByteBuf, GoTo> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, GoTo::pos, GoTo::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: stop walking. */
    public record Stop() implements CustomPacketPayload {
        public static final Stop INSTANCE = new Stop();
        public static final Type<Stop> TYPE = new Type<>(id("stop"));
        public static final StreamCodec<ByteBuf, Stop> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server, on join: whether Baritone is installed, so the server knows if it can walk. */
    public record Hello(boolean hasBaritone) implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(id("hello"));
        public static final StreamCodec<ByteBuf, Hello> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Hello::hasBaritone, Hello::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ChestOrganizer.MODID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(GoTo.TYPE, GoTo.CODEC, (payload, ctx) -> {
            if (FMLEnvironment.dist.isClient())
                com.badsiliconlabs.chestorganizer.client.ClientHooks.goTo(payload.pos());
        });
        registrar.playToClient(Stop.TYPE, Stop.CODEC, (payload, ctx) -> {
            if (FMLEnvironment.dist.isClient())
                com.badsiliconlabs.chestorganizer.client.ClientHooks.stop();
        });
        registrar.playToServer(Hello.TYPE, Hello.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp)
                JobManager.setClientHasBaritone(sp, payload.hasBaritone());
        });
    }

    /** Sends walking orders to a player's client. */
    public static final SortJob.Navigator NAVIGATOR = new SortJob.Navigator() {
        @Override
        public void goTo(ServerPlayer player, BlockPos pos) {
            PacketDistributor.sendToPlayer(player, new GoTo(pos));
        }

        @Override
        public void stop(ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, Stop.INSTANCE);
        }
    };
}

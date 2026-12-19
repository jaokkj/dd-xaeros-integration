package com.ddminimaphud.network;

import com.ddminimaphud.DdMinimapHudMod;
import com.ddminimaphud.client.ClientPacketHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * Canal de rede próprio do mod (S → C). Pequeno pacote com o estado de dificuldade atual.
 */
public final class NetworkHandler {
    /** v2: inclui biomeId no snapshot (1.1.0). */
    private static final String PROTOCOL_VERSION = "2";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(DdMinimapHudMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private static boolean registered = false;

    private NetworkHandler() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        CHANNEL.registerMessage(
                0,
                DifficultySyncPacket.class,
                DifficultySyncPacket::encode,
                DifficultySyncPacket::new,
                (msg, ctx) -> {
                    ctx.get().enqueueWork(() -> ClientPacketHandler.handle(msg.snapshot()));
                    ctx.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendToPlayer(ServerPlayer player, DifficultySnapshot snapshot) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new DifficultySyncPacket(snapshot));
    }
}

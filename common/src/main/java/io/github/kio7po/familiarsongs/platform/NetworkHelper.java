package io.github.kio7po.familiarsongs.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Sends the mod's payloads. Payload types are registered by each loader. */
public interface NetworkHelper {
    /**
     * Sends the payload if the player's client can receive it. Otherwise it is dropped: a client without
     * the mod (or a game test's mock player) has no use for it.
     */
    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

    /** Client side only. */
    void sendToServer(CustomPacketPayload payload);
}

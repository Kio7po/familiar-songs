package io.github.kio7po.familiarsongs.notice;

import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Chat messages that must reach a player even if they are offline:
 * sent at once if the player is online, otherwise queued and sent when they log in.
 */
public final class Notices {
    private Notices() {
    }

    /** Registers the delivery of queued messages at login. */
    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> deliverQueued(handler.getPlayer()));
    }

    /** Sends the message to the player's chat now, or when they next log in if they are offline. */
    public static void send(MinecraftServer server, UUID player, Component message) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            online.sendSystemMessage(message);
        } else {
            NoticeStore.get(server).add(player, message);
        }
    }

    private static void deliverQueued(ServerPlayer player) {
        NoticeStore.get(player.server).take(player.getUUID()).forEach(player::sendSystemMessage);
    }
}

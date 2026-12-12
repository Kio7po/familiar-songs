package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.link.Note;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Entry point for what both minigames receive: the client's payloads and the server events.
 * A player plays at most one minigame at a time, so each call goes to the one the player is playing.
 */
public final class Minigames {
    private Minigames() {
    }

    public static boolean isPlaying(ServerPlayer player) {
        return SummonMinigame.isPlaying(player) || LinkingMinigame.isPlaying(player);
    }

    /** The client played a note. */
    public static void onNote(ServerPlayer player, Note note) {
        if (SummonMinigame.isPlaying(player)) {
            SummonMinigame.onNote(player, note);
        } else {
            LinkingMinigame.onNote(player, note);
        }
    }

    /** The player closed the screen. */
    public static void onStopPlaying(ServerPlayer player) {
        SummonMinigame.onStopPlaying(player);
        LinkingMinigame.onStopPlaying(player);
    }

    public static void onServerTick(MinecraftServer server) {
        SummonMinigame.onServerTick(server);
        LinkingMinigame.onServerTick(server);
    }

    public static void onPlayerLeave(ServerPlayer player) {
        SummonMinigame.onPlayerLeave(player);
        LinkingMinigame.onPlayerLeave(player);
    }

    public static void onServerStopping() {
        SummonMinigame.onServerStopping();
        LinkingMinigame.onServerStopping();
    }
}

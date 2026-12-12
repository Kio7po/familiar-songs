package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.item.OcarinaItem;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;

/** Holds common methods used by the summon and linking minigames. */
final class MinigameUtils {
    private MinigameUtils() {
    }

    static boolean holdsOcarina(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof OcarinaItem) {
                return true;
            }
        }
        return false;
    }

    /** The player's own client already played the note; everyone else hears it from here. */
    static void playNoteForOthers(ServerPlayer player, Note note) {
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), MinigameSounds.NOTE,
                SoundSource.PLAYERS, MinigameSounds.VOLUME, note.pitch());
    }

    static void playJingle(ServerPlayer player, Jingle jingle) {
        JinglePlayer.play(player.serverLevel(), player.position(), jingle);
    }

    static void closeScreen(ServerPlayer player) {
        Services.NETWORK.sendToPlayer(player, CloseOcarinaPayload.INSTANCE);
    }
}

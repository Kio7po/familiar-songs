package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.item.OcarinaItem;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/** Holds common methods used by the summon and linking minigames. */
final class MinigameUtils {
    private MinigameUtils() {
    }

    static boolean holdsOcarina(ServerPlayer player) {
        return ocarinaHand(player) != null;
    }

    /** The hand holding the ocarina (main hand first), or null. */
    private static InteractionHand ocarinaHand(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof OcarinaItem) {
                return hand;
            }
        }
        return null;
    }

    /** A minigame started: the player uses the ocarina, so every client shows them playing it. */
    static void startPlaying(ServerPlayer player) {
        InteractionHand hand = ocarinaHand(player);
        if (hand != null) {
            player.startUsingItem(hand);
        }
    }

    static void stopPlaying(ServerPlayer player) {
        if (OcarinaItem.isPlaying(player)) {
            player.stopUsingItem();
        }
    }

    /**
     * The player's own client already played the note; everyone else hears it from here. Everyone nearby, the
     * player included, sees a note particle in front of the player's face.
     */
    static void playNoteForOthers(ServerPlayer player, Note note) {
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), MinigameSounds.NOTE,
                SoundSource.PLAYERS, MinigameSounds.VOLUME, note.pitch());
        Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(0.5)).add(0, -0.1, 0);
        // With a count of 0, the x offset reaches the particle as its colour: a note block's note / 24.
        player.serverLevel().sendParticles(ParticleTypes.NOTE, at.x, at.y, at.z, 0, noteBlockNote(note) / 24.0, 0, 0, 1);
    }

    /** The note block note (0-24) with the same pitch, which gives the note particle the same colour. */
    private static int noteBlockNote(Note note) {
        return Math.round(12 + 12 * (float) (Math.log(note.pitch()) / Math.log(2)));
    }

    /** Plays an animation on the player's open ocarina screen. Sent before closing the screen, if it closes. */
    static void sendEffect(ServerPlayer player, OcarinaEffectPayload.Effect effect) {
        Services.NETWORK.sendToPlayer(player, new OcarinaEffectPayload(effect));
    }

    static void playJingle(ServerPlayer player, Jingle jingle) {
        JinglePlayer.play(player.serverLevel(), player.position(), jingle);
    }

    /** Ends the minigame on the client: closes the screen and stops showing the player playing. */
    static void closeScreen(ServerPlayer player) {
        stopPlaying(player);
        Services.NETWORK.sendToPlayer(player, CloseOcarinaPayload.INSTANCE);
    }
}

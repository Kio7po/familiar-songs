package io.github.kio7po.familiarsongs.minigame;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Plays {@link Jingle}s at a position, one tone per scheduled tick. Heard by every nearby player. */
public final class JinglePlayer {
    private static final List<Scheduled> SCHEDULED = new ArrayList<>();

    private JinglePlayer() {
    }

    public static void play(ServerLevel level, Vec3 pos, Jingle jingle) {
        long now = level.getServer().getTickCount();
        for (Jingle.Tone tone : jingle.tones()) {
            SCHEDULED.add(new Scheduled(level.dimension(), pos, tone, now + tone.delayTicks()));
        }
        onServerTick(level.getServer());
    }

    /** Called at the end of each server tick: plays the tones that are due. */
    public static void onServerTick(MinecraftServer server) {
        long now = server.getTickCount();
        for (Iterator<Scheduled> it = SCHEDULED.iterator(); it.hasNext(); ) {
            Scheduled s = it.next();
            if (s.tick() > now) {
                continue;
            }
            it.remove();
            ServerLevel level = server.getLevel(s.dimension());
            if (level != null) {
                level.playSound(null, s.pos().x, s.pos().y, s.pos().z, s.tone().sound(), SoundSource.PLAYERS,
                        MinigameSounds.VOLUME, s.tone().pitch());
            }
        }
    }

    public static void onServerStopping() {
        SCHEDULED.clear();
    }

    private record Scheduled(ResourceKey<Level> dimension, Vec3 pos, Jingle.Tone tone, long tick) {
    }
}

package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.item.OcarinaItem;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.network.OpenOcarinaPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;

/**
 * The summon minigame on the server (spec §7, §9). The server owns each player's session: the notes played,
 * the delay after each note and the inactivity timeout. The client only shows the notes and sends each one.
 * Times are real time ({@link Util#getMillis()}), like the chunk-load timeout.
 */
public final class SummonMinigame {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private SummonMinigame() {
    }

    /** The player used the ocarina: starts a session and tells the client to open the screen. */
    public static void start(ServerPlayer player) {
        if (SESSIONS.containsKey(player.getUUID())) {
            return;
        }
        SESSIONS.put(player.getUUID(), new Session(Util.getMillis()));
        Services.NETWORK.sendToPlayer(player, OpenOcarinaPayload.INSTANCE);
    }

    public static boolean isPlaying(ServerPlayer player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    /** The client played a note. Ignored if the player has no session (e.g. a late packet after it ended). */
    public static void onNote(ServerPlayer player, Note note) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (!holdsOcarina(player)) {
            end(player);
            return;
        }
        session.notes.add(note);
        session.lastActivity = Util.getMillis();
        // The player's own client already played it; everyone else hears it from here.
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), MinigameSounds.NOTE,
                SoundSource.PLAYERS, MinigameSounds.VOLUME, note.pitch());

        Melody played = new Melody(session.notes);
        session.outcome = MelodyMatcher.match(played, melodies(player), FsConfig.MELODY_LENGTH.get());
        switch (session.outcome) {
            case MATCH -> summon(player, played);
            case FAIL -> fail(player);
            case WAIT, MATCH_AFTER_DELAY -> {
            }
        }
    }

    /** The player closed the screen. */
    public static void onStopPlaying(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
    }

    /** Called at the end of each server tick: delayed matches, inactivity timeout, dead or missing players. */
    public static void onServerTick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        // Collected first: summon() and end() change SESSIONS.
        List<Runnable> actions = new ArrayList<>();
        for (Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Session> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null || !player.isAlive()) {
                it.remove();
            } else if (session.outcome == MelodyMatcher.Outcome.MATCH_AFTER_DELAY
                    && now - session.lastActivity >= FsConfig.NOTE_DELAY_MILLIS.get()) {
                Melody played = new Melody(session.notes);
                actions.add(() -> summon(player, played));
            } else if (now - session.lastActivity >= FsConfig.INACTIVITY_TIMEOUT_SECONDS.get() * 1000L) {
                actions.add(() -> end(player));
            }
        }
        actions.forEach(Runnable::run);
    }

    public static void onPlayerLeave(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
    }

    public static void onServerStopping() {
        SESSIONS.clear();
    }

    private static void summon(ServerPlayer player, Melody melody) {
        end(player);
        if (!holdsOcarina(player)) {
            return;
        }
        player.getCooldowns().addCooldown(FsItems.ocarina(), FsConfig.SUMMON_COOLDOWN_TICKS.get());
        MinecraftServer server = player.server;
        // The link can be removed during the summon (owner change), so the name is read now.
        Optional<Component> name = LinkStore.get(server).find(player.getUUID(), melody)
                .map(l -> LinkService.displayName(server, l.entity()));
        UUID playerId = player.getUUID();
        boolean started = LinkService.summon(player, melody, result -> {
            // The summon can finish ticks later: look the player up again.
            ServerPlayer online = server.getPlayerList().getPlayer(playerId);
            if (online == null) {
                return;
            }
            online.displayClientMessage(result.message(name.orElse(Component.empty())), true);
            playJingle(online, result.isSuccess() ? MinigameSounds.SUCCESS : MinigameSounds.ERROR);
        });
        if (!started) {
            playJingle(player, MinigameSounds.ERROR);
        }
    }

    private static void fail(ServerPlayer player) {
        end(player);
        playJingle(player, MinigameSounds.ERROR);
    }

    private static void playJingle(ServerPlayer player, Jingle jingle) {
        JinglePlayer.play(player.serverLevel(), player.position(), jingle);
    }

    /** Ends the session and closes the client's screen. */
    private static void end(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
        Services.NETWORK.sendToPlayer(player, CloseOcarinaPayload.INSTANCE);
    }

    private static List<Melody> melodies(ServerPlayer player) {
        return LinkStore.get(player.server).links(player.getUUID()).stream().map(Link::melody).toList();
    }

    private static boolean holdsOcarina(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof OcarinaItem) {
                return true;
            }
        }
        return false;
    }

    private static final class Session {
        final List<Note> notes = new ArrayList<>();
        long lastActivity;
        MelodyMatcher.Outcome outcome = MelodyMatcher.Outcome.WAIT;

        Session(long startedAt) {
            this.lastActivity = startedAt;
        }
    }
}

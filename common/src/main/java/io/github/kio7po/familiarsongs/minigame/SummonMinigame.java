package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.network.OpenOcarinaPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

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
        if (Minigames.isPlaying(player)) {
            return;
        }
        SESSIONS.put(player.getUUID(), new Session(Util.getMillis()));
        Services.NETWORK.sendToPlayer(player, new OpenOcarinaPayload(Component.translatable("familiarsongs.minigame.summon"), 0));
        // After the screen payload: the client must have the screen open before it learns it is using the item,
        // or it would release the item at once (vanilla releases it when the use key is up and no screen is open).
        MinigameUtils.startPlaying(player);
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
        if (!MinigameUtils.holdsOcarina(player)) {
            end(player);
            return;
        }
        session.notes.add(note);
        session.lastActivity = Util.getMillis();
        MinigameUtils.playNoteForOthers(player, note);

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
        if (SESSIONS.remove(player.getUUID()) != null) {
            MinigameUtils.stopPlaying(player);
        }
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
        if (!MinigameUtils.holdsOcarina(player)) {
            end(player);
            return;
        }
        SESSIONS.remove(player.getUUID());
        player.getCooldowns().addCooldown(FsItems.ocarina(), FsConfig.SUMMON_COOLDOWN_TICKS.get());
        MinecraftServer server = player.server;
        // The link can be removed during the summon (owner change), so the name is read now.
        Component name = LinkStore.get(server).find(player.getUUID(), melody)
                .map(l -> LinkService.displayName(server, l.entity()))
                .orElse(Component.empty());
        UUID playerId = player.getUUID();
        boolean started = LinkService.summon(player, melody, FamiliarEffects.SUMMON,
                waiting -> waiting.displayClientMessage(Component.translatable("familiarsongs.summon.waiting", name), true),
                result -> {
            // The summon can finish ticks later: look the player up again.
            ServerPlayer online = server.getPlayerList().getPlayer(playerId);
            if (online == null) {
                return;
            }
            online.displayClientMessage(result.message(name), true);
            MinigameUtils.playJingle(online, result.isSuccess() ? MinigameSounds.SUCCESS : MinigameSounds.ERROR);
        });
        // The melody was right: the screen celebrates it even if the summon fails later (no spot, owner changed...).
        MinigameUtils.sendEffect(player, started ? OcarinaEffectPayload.Effect.SUCCESS : OcarinaEffectPayload.Effect.ERROR);
        MinigameUtils.closeScreen(player);
        if (!started) {
            MinigameUtils.playJingle(player, MinigameSounds.ERROR);
        }
    }

    private static void fail(ServerPlayer player) {
        MinigameUtils.sendEffect(player, OcarinaEffectPayload.Effect.ERROR);
        end(player);
        MinigameUtils.playJingle(player, MinigameSounds.ERROR);
    }

    /** Ends the session and closes the client's screen. */
    private static void end(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
        MinigameUtils.closeScreen(player);
    }

    private static List<Melody> melodies(ServerPlayer player) {
        return LinkStore.get(player.server).links(player.getUUID()).stream().map(Link::melody).toList();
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

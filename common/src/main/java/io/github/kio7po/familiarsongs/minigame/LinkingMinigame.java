package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.OcarinaStatusPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * The linking minigame on the server (spec §6, §9): the player plays a melody of the configured length,
 * then plays it again to confirm. The server owns each session; the client only shows the notes and sends each one.
 * Times are real time ({@link Util#getMillis()}), like in {@link SummonMinigame}.
 */
public final class LinkingMinigame {
    /** The session is cancelled if the entity gets farther than this from the player (pushed, carried by water...). */
    static final double MAX_DISTANCE = 8.0;

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private LinkingMinigame() {
    }

    /**
     * The player sneak-used the ocarina on the entity. Starts a session if the entity can be linked (spec §4),
     * otherwise tells the player why not.
     */
    public static void start(ServerPlayer player, Entity entity) {
        if (Minigames.isPlaying(player)) {
            return;
        }
        Component name = entity.getDisplayName();
        LinkResult canLink = LinkService.canLink(player, entity);
        if (canLink != LinkResult.OK) {
            player.displayClientMessage(failureMessage(player, canLink, name, null), true);
            return;
        }
        int length = FsConfig.MELODY_LENGTH.get();
        SESSIONS.put(player.getUUID(), new Session(entity.getUUID(), name, length, Util.getMillis()));
        Services.NETWORK.sendToPlayer(player,
                new OpenOcarinaPayload(Component.translatable("familiarsongs.minigame.link", name), length));
        // After the screen payload, as in SummonMinigame.start.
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
        if (session.notes.size() < session.length) {
            return;
        }
        Melody played = new Melody(session.notes);
        session.notes.clear();
        if (session.first == null) {
            onFirstMelody(player, session, played);
        } else if (played.equals(session.first)) {
            link(player, session);
        } else {
            // Spec §6: the player can try again to match the first melody.
            sendStatus(player, session, Component.translatable("familiarsongs.minigame.link.mismatch"));
            MinigameUtils.sendEffect(player, OcarinaEffectPayload.Effect.ERROR);
            MinigameUtils.playJingle(player, MinigameSounds.ERROR);
        }
    }

    /** The player closed the screen. */
    public static void onStopPlaying(ServerPlayer player) {
        if (SESSIONS.remove(player.getUUID()) != null) {
            MinigameUtils.stopPlaying(player);
        }
    }

    /**
     * Called at the end of each server tick: cancels sessions whose player or entity is gone, or whose entity is
     * too far, ends them on inactivity, and keeps the entity still (spec §6).
     */
    public static void onServerTick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        // Collected first: end() changes SESSIONS.
        List<Runnable> actions = new ArrayList<>();
        for (Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Session> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }
            // Looked up in the player's level: an entity in another dimension is out of reach too.
            Entity entity = player.serverLevel().getEntity(session.entity);
            if (entity == null || !entity.isAlive() || entity.distanceToSqr(player) > MAX_DISTANCE * MAX_DISTANCE) {
                actions.add(() -> cancel(player, session));
            } else if (now - session.lastActivity >= FsConfig.INACTIVITY_TIMEOUT_SECONDS.get() * 1000L) {
                actions.add(() -> end(player));
            } else {
                holdStill(entity, player);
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

    /** Spec §13: a melody already in use is warned about right after the first play, before the confirmation. */
    private static void onFirstMelody(ServerPlayer player, Session session, Melody melody) {
        session.first = melody;
        Optional<Component> owner = currentOwner(player, melody);
        session.replaceWarned = owner.isPresent();
        if (owner.isPresent()) {
            sendStatus(player, session, Component.translatable("familiarsongs.minigame.link.in_use", owner.get()));
            MinigameUtils.playJingle(player, MinigameSounds.WARNING);
        } else {
            sendStatus(player, session, Component.translatable("familiarsongs.minigame.link.again"));
            MinigameUtils.playJingle(player, MinigameSounds.PROMPT);
        }
    }

    /** Both plays matched: link, checking every rule again ({@link LinkService#link}). */
    private static void link(ServerPlayer player, Session session) {
        SESSIONS.remove(player.getUUID());
        Entity entity = player.serverLevel().getEntity(session.entity);
        if (entity == null) {
            MinigameUtils.sendEffect(player, OcarinaEffectPayload.Effect.ERROR);
            MinigameUtils.closeScreen(player);
            player.displayClientMessage(Component.translatable("familiarsongs.minigame.link.out_of_reach", session.name), true);
            MinigameUtils.playJingle(player, MinigameSounds.ERROR);
            return;
        }
        Optional<Component> oldOwner = currentOwner(player, session.first);
        // Replacing is confirmed only if the player was warned; a melody taken since then is reported instead.
        LinkResult result = LinkService.link(player, entity, session.first, session.replaceWarned);
        Component message = switch (result) {
            case OK -> Component.translatable("familiarsongs.minigame.link.linked", session.name);
            case REPLACED -> Component.translatable("familiarsongs.minigame.link.replaced",
                    session.name, oldOwner.orElse(Component.empty()));
            default -> failureMessage(player, result, session.name, session.first);
        };
        if (result.isSuccess()) {
            FamiliarEffects.linked(entity, session.first);
        }
        MinigameUtils.sendEffect(player, result.isSuccess() ? OcarinaEffectPayload.Effect.SUCCESS : OcarinaEffectPayload.Effect.ERROR);
        MinigameUtils.closeScreen(player);
        player.displayClientMessage(message, true);
        MinigameUtils.playJingle(player, result.isSuccess() ? MinigameSounds.SUCCESS : MinigameSounds.ERROR);
    }

    private static void cancel(ServerPlayer player, Session session) {
        MinigameUtils.sendEffect(player, OcarinaEffectPayload.Effect.ERROR);
        end(player);
        player.displayClientMessage(Component.translatable("familiarsongs.minigame.link.out_of_reach", session.name), true);
        MinigameUtils.playJingle(player, MinigameSounds.ERROR);
    }

    /** Ends the session and closes the client's screen. */
    private static void end(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
        MinigameUtils.closeScreen(player);
    }

    /**
     * Sends a message to the player's open ocarina screen, shown under the staff. Once the first melody has been
     * played and {@code minigame.showFirstMelody} is on, the message also carries that melody as guide notes.
     */
    private static void sendStatus(ServerPlayer player, Session session, Component status) {
        List<Note> guide = FsConfig.SHOW_FIRST_MELODY.get() && session.first != null ? session.first.notes() : List.of();
        Services.NETWORK.sendToPlayer(player, new OcarinaStatusPayload(status, guide));
    }

    /**
     * Stops the entity's own movement and makes it look at the player. External forces (pushes, water)
     * still move it. Done every tick, not with the saved {@code NoAI} flag, so nothing stays frozen if the
     * session ends in an unexpected way.
     */
    private static void holdStill(Entity entity, ServerPlayer player) {
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(player);
        }
    }

    /** Display name of the entity whose link uses the melody, if any. */
    private static Optional<Component> currentOwner(ServerPlayer player, Melody melody) {
        MinecraftServer server = player.server;
        return LinkStore.get(server).find(player.getUUID(), melody).map(l -> LinkService.displayName(server, l.entity()));
    }

    /** Message for a result that is not a success; {@code melody} is only needed for {@link LinkResult#MELODY_IN_USE}. */
    private static Component failureMessage(ServerPlayer player, LinkResult result, Component name, Melody melody) {
        return switch (result) {
            case LIMIT_REACHED -> result.message(FsConfig.MAX_LINKS.get());
            case WRONG_LENGTH -> result.message(FsConfig.MELODY_LENGTH.get());
            case MELODY_IN_USE -> result.message(currentOwner(player, melody).orElse(Component.empty()));
            default -> result.message(name);
        };
    }

    private static final class Session {
        final UUID entity;
        /** Read at the start, so messages can name the entity even when it is gone. */
        final Component name;
        /** Melody length when the session started; {@link LinkService#link} checks it against the config again. */
        final int length;
        final List<Note> notes = new ArrayList<>();
        Melody first;
        boolean replaceWarned;
        long lastActivity;

        Session(UUID entity, Component name, int length, long startedAt) {
            this.entity = entity;
            this.name = name;
            this.length = length;
            this.lastActivity = startedAt;
        }
    }
}

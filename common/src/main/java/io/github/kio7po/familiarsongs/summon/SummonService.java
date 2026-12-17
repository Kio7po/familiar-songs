package io.github.kio7po.familiarsongs.summon;

import static io.github.kio7po.familiarsongs.summon.SummonResult.failure;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.tracking.KnownLocation;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import io.github.kio7po.familiarsongs.tracking.EntityTracker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Brings an entity next to a player.
 * <p>
 * Responsibility: get the real entity (never a copy) to the player. If it is loaded, it is moved at once.
 * If not, its last known chunk is loaded with a temporary ticket and the move happens on a later tick,
 * once the entity appears. Who may summon what (ownership, links) is not decided here.
 */
public final class SummonService {
    /** Temporary chunk ticket. Its own timeout is only a safety net: the ticket is always released explicitly. */
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create(FamiliarSongs.MOD_ID + ":summon", Comparator.comparingLong(ChunkPos::toLong), 20 * 60);
    private static final int TICKET_DISTANCE = 1;

    private static final List<PendingSummon> PENDING = new ArrayList<>();
    /** Ticks between two calls of a pending summon's {@code waiting} hook: a vanilla action-bar message stays fully visible for 40 ticks. */
    public static final int WAITING_INTERVAL_TICKS = 40;
    /** Places other than the world where an entity can be stored; see {@link EntityHolderCheck}. */
    private static final List<EntityHolderCheck> HOLDER_CHECKS = new ArrayList<>(List.of(new ShoulderHolderCheck()));
    /** Entities with a summon in progress, to reject a second summon of the same entity. */
    private static final Set<UUID> IN_PROGRESS = new HashSet<>();

    private SummonService() {
    }

    /** Called when the server is stopping: releases every ticket and forgets pending summons. */
    public static void onServerStopping() {
        for (PendingSummon p : PENDING) {
            p.releaseTicket();
        }
        PENDING.clear();
        IN_PROGRESS.clear();
    }

    /** Adds a place where entities can be held outside the world (e.g. another mod's capture item). */
    public static void addHolderCheck(EntityHolderCheck check) {
        HOLDER_CHECKS.add(check);
    }

    /** Same as {@link #summon(ServerPlayer, UUID, SummonCheck, Consumer)} with no extra check. */
    public static void summon(ServerPlayer player, UUID target, Consumer<SummonResult> callback) {
        summon(player, target, SummonCheck.NONE, callback);
    }

    /** Same as {@link #summon(ServerPlayer, UUID, SummonCheck, SummonEffects, Consumer)} with no effects. */
    public static void summon(ServerPlayer player, UUID target, SummonCheck check, Consumer<SummonResult> callback) {
        summon(player, target, check, SummonEffects.NONE, callback);
    }

    /** Same as {@link #summon(ServerPlayer, UUID, SummonCheck, SummonEffects, Consumer, Consumer)} with no waiting hook. */
    public static void summon(ServerPlayer player, UUID target, SummonCheck check, SummonEffects effects,
                              Consumer<SummonResult> callback) {
        summon(player, target, check, effects, p -> { }, callback);
    }

    /**
     * Summons the entity with UUID {@code target} next to {@code player}.
     * {@code check} runs on the loaded entity right before it is moved; {@code effects} are shown once it has moved.
     * The callback is always called exactly once: immediately, or on a later tick if the entity's chunk must be loaded.
     * In the second case {@code waiting} is called with the player when the wait starts, then every
     * {@link #WAITING_INTERVAL_TICKS} ticks until the summon finishes; it is never called when the result is immediate.
     */
    public static void summon(ServerPlayer player, UUID target, SummonCheck check, SummonEffects effects,
                              Consumer<ServerPlayer> waiting, Consumer<SummonResult> callback) {
        if (!IN_PROGRESS.add(target)) {
            callback.accept(failure(SummonFailure.ALREADY_IN_PROGRESS));
            return;
        }
        Consumer<SummonResult> done = result -> {
            IN_PROGRESS.remove(target);
            callback.accept(result);
        };
        MinecraftServer server = player.server;

        Entity loaded = EntityTracker.findLoaded(server, target);
        if (loaded != null) {
            done.accept(moveToPlayer(loaded, player, check, effects));
            return;
        }
        if (isHeldOutsideTheWorld(server, target)) {
            done.accept(failure(SummonFailure.UNAVAILABLE));
            return;
        }

        KnownLocation location = TrackedEntityStore.get(server).location(target);
        if (location == null) {
            done.accept(failure(SummonFailure.UNKNOWN));
            return;
        }
        if (!location.dimension().equals(player.level().dimension()) && !FsConfig.ALLOW_CROSS_DIMENSION.get()) {
            done.accept(failure(SummonFailure.OTHER_DIMENSION));
            return;
        }
        ServerLevel level = server.getLevel(location.dimension());
        if (level == null) {
            done.accept(failure(SummonFailure.NOT_FOUND));
            return;
        }
        ChunkPos chunk = new ChunkPos(location.pos());
        level.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_DISTANCE, chunk);
        long deadline = Util.getMillis() + FsConfig.CHUNK_LOAD_TIMEOUT_SECONDS.get() * 1000L;
        PENDING.add(new PendingSummon(player.getUUID(), target, check, effects, waiting, level, chunk, deadline, done));
        waiting.accept(player);
    }

    /** Called at the end of each server tick: polls pending summons; finished ones release their ticket and report their result. */
    public static void onServerTick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        // Iterate over a copy: callbacks may start new summons.
        for (PendingSummon p : new ArrayList<>(PENDING)) {
            Optional<SummonResult> result = p.poll(server);
            if (result.isPresent()) {
                PENDING.remove(p);
                p.releaseTicket();
                p.callback.accept(result.get());
            }
        }
    }

    /**
     * Moves a loaded entity to a free spot next to the player.
     * Only the entity travels: it leaves its vehicle and passengers behind, and its leash breaks.
     */
    static SummonResult moveToPlayer(Entity entity, ServerPlayer player, SummonCheck check, SummonEffects effects) {
        if (entity.isRemoved() || !entity.isAlive()) {
            return failure(SummonFailure.NOT_FOUND);
        }
        Optional<SummonFailure> rejected = check.check(entity);
        if (rejected.isPresent()) {
            return failure(rejected.get());
        }
        ServerLevel targetLevel = player.serverLevel();
        boolean crossDimension = entity.level() != targetLevel;
        if (crossDimension && !FsConfig.ALLOW_CROSS_DIMENSION.get()) {
            return failure(SummonFailure.OTHER_DIMENSION);
        }
        Optional<Vec3> spot = SpotFinder.find(targetLevel, player, entity,
                FsConfig.SUMMON_SEARCH_RADIUS.get(), FsConfig.REQUIRE_SOLID_GROUND.get());
        if (spot.isEmpty()) {
            return failure(SummonFailure.NO_ROOM);
        }
        if (!detach(entity)) {
            return failure(SummonFailure.CANNOT_SUMMON);
        }
        if (crossDimension) {
            // Vanilla breaks the leash WITHOUT dropping the item when an entity changes dimension.
            // Break it here first so the item drops (where the entity was).
            breakLeash(entity);
        }

        Vec3 pos = spot.get();
        float facingPlayer = yawTowards(pos, player.position());
        UUID uuid = entity.getUUID();
        ServerLevel from = (ServerLevel) entity.level();
        AABB box = entity.getBoundingBox();
        boolean moved = entity.teleportTo(targetLevel, pos.x, pos.y, pos.z, Set.of(), facingPlayer, entity.getXRot());
        // A cross-dimension teleport replaces the Java object (same UUID), so look it up again.
        Entity arrived = targetLevel.getEntity(uuid);
        if (!moved || arrived == null || arrived.isRemoved()) {
            FamiliarSongs.LOGGER.warn("Summon of {} failed: teleport did not complete", uuid);
            return failure(SummonFailure.CANNOT_SUMMON);
        }
        // Same dimension: break the leash after the move, in the same tick, so the item drops next to the player.
        breakLeash(arrived);
        stopMotion(arrived);
        faceTowards(arrived, facingPlayer);
        if (!crossDimension) {
            restartTracking(targetLevel, arrived);
        }
        TrackedEntityStore.get(player.server).updateIfTracked(uuid, TrackedEntity.of(arrived));
        effects.departed(from, box);
        effects.arrived(arrived);
        return SummonResult.SUCCESS;
    }

    /** The yaw of something at {@code from} looking at {@code to}, on the horizontal plane. */
    private static float yawTowards(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** Turns the entity's body and head to {@code yaw}: teleporting sets only the entity's rotation. */
    private static void faceTowards(Entity entity, float yaw) {
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        if (entity instanceof LivingEntity living) {
            living.setYBodyRot(yaw);
            living.yBodyRotO = yaw;
            living.yHeadRotO = yaw;
        }
    }

    /**
     * Makes players see the entity at its new position, after a same-dimension teleport.
     * <p>
     * When a player starts seeing an entity, vanilla spawns it on the client at the last position it sent
     * for it, which is only updated while the entity is in entity-ticking range. An entity moved from a chunk
     * that was not (e.g. one just loaded by our ticket) would appear at its old, far position, and the client
     * never moves it from there: the entity is heard but not seen until the client reloads.
     * Removing and adding it to the tracker sends it from scratch, at its current position and state.
     * A cross-dimension teleport does not need this: it creates a new entity.
     */
    private static void restartTracking(ServerLevel level, Entity entity) {
        level.getChunkSource().removeEntity(entity);
        level.getChunkSource().addEntity(entity);
    }

    /** Whether any registered {@link EntityHolderCheck} says the entity is held outside the world. */
    private static boolean isHeldOutsideTheWorld(MinecraftServer server, UUID entity) {
        for (EntityHolderCheck check : HOLDER_CHECKS) {
            if (check.isHeld(server, entity)) {
                return true;
            }
        }
        return false;
    }

    /** Leaves the vehicle and ejects passengers. Returns false if the entity is still attached to another one. */
    private static boolean detach(Entity entity) {
        if (entity.isPassenger()) {
            entity.stopRiding();
        }
        if (entity.isVehicle()) {
            entity.ejectPassengers();
        }
        return !entity.isPassenger() && !entity.isVehicle();
    }

    /**
     * Breaks the leash, if any, dropping the item through the normal leash logic.
     * The item is not hardcoded here, so mods that change what a leash drops keep working.
     */
    private static void breakLeash(Entity entity) {
        if (entity instanceof Leashable leashable && leashable.isLeashed()) {
            leashable.dropLeash(true, true);
        }
    }

    /** Clears momentum, fall distance and pathfinding so the entity stays where it was placed. */
    private static void stopMotion(Entity entity) {
        entity.setDeltaMovement(Vec3.ZERO);
        entity.resetFallDistance();
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
        }
    }

    /** A summon waiting for the entity's chunk to load. */
    private static final class PendingSummon {
        private final UUID player;
        private final UUID target;
        private final SummonCheck check;
        private final SummonEffects effects;
        private final Consumer<ServerPlayer> waiting;
        private final ServerLevel level;
        private final ChunkPos chunk;
        /** Real-time deadline ({@link Util#getMillis()}), so it behaves the same with /tick sprint. */
        private final long deadline;
        private final Consumer<SummonResult> callback;
        private boolean ticketReleased;
        private int waitedTicks;

        PendingSummon(UUID player, UUID target, SummonCheck check, SummonEffects effects, Consumer<ServerPlayer> waiting,
                      ServerLevel level, ChunkPos chunk, long deadline, Consumer<SummonResult> callback) {
            this.player = player;
            this.target = target;
            this.check = check;
            this.effects = effects;
            this.waiting = waiting;
            this.level = level;
            this.chunk = chunk;
            this.deadline = deadline;
            this.callback = callback;
        }

        /** Returns the final result if the summon is finished, or empty to keep waiting. */
        Optional<SummonResult> poll(MinecraftServer server) {
            ServerPlayer p = server.getPlayerList().getPlayer(player);
            if (p == null || !p.isAlive() || p.hasDisconnected()) {
                return Optional.of(failure(SummonFailure.CANCELLED));
            }
            Entity entity = EntityTracker.findLoaded(server, target);
            if (entity != null) {
                return Optional.of(moveToPlayer(entity, p, check, effects));
            }
            if (level.areEntitiesLoaded(chunk.toLong())) {
                // The chunk's entities are loaded and the entity is not among them.
                return Optional.of(failure(SummonFailure.NOT_FOUND));
            }
            if (Util.getMillis() >= deadline) {
                return Optional.of(failure(SummonFailure.TIMEOUT));
            }
            if (++waitedTicks % WAITING_INTERVAL_TICKS == 0) {
                waiting.accept(p);
            }
            return Optional.empty();
        }

        void releaseTicket() {
            if (!ticketReleased) {
                ticketReleased = true;
                level.getChunkSource().removeRegionTicket(TICKET, chunk, TICKET_DISTANCE, chunk);
            }
        }
    }
}

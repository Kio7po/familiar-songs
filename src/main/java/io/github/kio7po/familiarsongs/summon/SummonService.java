package io.github.kio7po.familiarsongs.summon;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.tracking.KnownLocation;
import io.github.kio7po.familiarsongs.tracking.LocationStore;
import io.github.kio7po.familiarsongs.tracking.LocationTracker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.Util;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Moves the real entity (never a copy) next to a player. If the entity is not loaded,
 * its last known chunk is loaded with a temporary ticket and the summon completes
 * asynchronously once the entity appears.
 */
public final class SummonService {
    /** Temporary ticket; the timeout is a safety net in case it is never removed. */
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create(FamiliarSongs.MOD_ID + ":summon", Comparator.comparingLong(ChunkPos::toLong), 20 * 60);
    private static final int TICKET_DISTANCE = 1;

    private static final List<PendingSummon> PENDING = new ArrayList<>();
    private static final Set<UUID> IN_PROGRESS = new HashSet<>();

    private SummonService() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(SummonService::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (PendingSummon p : PENDING) {
                p.releaseTicket();
            }
            PENDING.clear();
            IN_PROGRESS.clear();
        });
    }

    /**
     * Starts a summon. The callback is always called exactly once, possibly on a later tick.
     */
    public static void summon(ServerPlayer player, UUID target, Consumer<SummonResult> callback) {
        if (!IN_PROGRESS.add(target)) {
            callback.accept(SummonResult.ALREADY_IN_PROGRESS);
            return;
        }
        Consumer<SummonResult> done = result -> {
            IN_PROGRESS.remove(target);
            callback.accept(result);
        };
        MinecraftServer server = player.server;

        Entity loaded = LocationTracker.findLoaded(server, target);
        if (loaded != null) {
            done.accept(moveToPlayer(loaded, player));
            return;
        }

        KnownLocation location = LocationStore.get(server).get(target);
        if (location == null) {
            done.accept(SummonResult.UNKNOWN);
            return;
        }
        if (!location.dimension().equals(player.level().dimension()) && !FsConfig.ALLOW_CROSS_DIMENSION.get()) {
            done.accept(SummonResult.OTHER_DIMENSION);
            return;
        }
        ServerLevel level = server.getLevel(location.dimension());
        if (level == null) {
            done.accept(SummonResult.NOT_FOUND);
            return;
        }
        ChunkPos chunk = new ChunkPos(location.pos());
        level.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_DISTANCE, chunk);
        PENDING.add(new PendingSummon(player.getUUID(), target, level, chunk,
                Util.getMillis() + FsConfig.CHUNK_LOAD_TIMEOUT_SECONDS.get() * 1000L, done));
    }

    private static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        // Copy: callbacks may start new summons.
        for (PendingSummon p : new ArrayList<>(PENDING)) {
            Optional<SummonResult> result = p.poll(server);
            if (result.isPresent()) {
                PENDING.remove(p);
                p.releaseTicket();
                p.callback.accept(result.get());
            }
        }
    }

    /** Moves a loaded entity next to the player. */
    static SummonResult moveToPlayer(Entity entity, ServerPlayer player) {
        if (entity.isRemoved() || !entity.isAlive()) {
            return SummonResult.NOT_FOUND;
        }
        ServerLevel targetLevel = player.serverLevel();
        if (entity.level() != targetLevel && !FsConfig.ALLOW_CROSS_DIMENSION.get()) {
            return SummonResult.OTHER_DIMENSION;
        }
        Optional<Vec3> spot = SpotFinder.find(targetLevel, player, entity,
                FsConfig.SUMMON_SEARCH_RADIUS.get(), FsConfig.REQUIRE_SOLID_GROUND.get());
        if (spot.isEmpty()) {
            return SummonResult.NO_ROOM;
        }

        // Only the entity travels: no vehicle, no passengers.
        if (entity.isPassenger()) {
            entity.stopRiding();
        }
        if (entity.isVehicle()) {
            entity.ejectPassengers();
        }
        if (entity.isPassenger() || entity.isVehicle()) {
            return SummonResult.CANNOT_SUMMON;
        }

        // The leash breaks; the lead is dropped at the summon spot so it is not lost far away.
        boolean dropLead = false;
        if (entity instanceof Leashable leashable && leashable.isLeashed()) {
            leashable.dropLeash(true, false);
            dropLead = true;
        }

        Vec3 pos = spot.get();
        UUID uuid = entity.getUUID();
        boolean moved = entity.teleportTo(targetLevel, pos.x, pos.y, pos.z, Set.of(), entity.getYRot(), entity.getXRot());
        // A cross-dimension move replaces the Java object (same UUID), so look it up again.
        Entity result = targetLevel.getEntity(uuid);
        if (!moved || result == null || result.isRemoved()) {
            FamiliarSongs.LOGGER.warn("Summon of {} failed: teleport did not complete", uuid);
            return SummonResult.CANNOT_SUMMON;
        }
        result.setDeltaMovement(Vec3.ZERO);
        result.resetFallDistance();
        if (result instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        if (dropLead) {
            result.spawnAtLocation(Items.LEAD);
        }
        LocationStore.get(player.server).updateIfTracked(uuid, KnownLocation.of(result));
        return SummonResult.SUCCESS;
    }

    private static final class PendingSummon {
        private final UUID player;
        private final UUID target;
        private final ServerLevel level;
        private final ChunkPos chunk;
        /** Real-time deadline in {@link Util#getMillis()} milliseconds. */
        private final long deadline;
        private final Consumer<SummonResult> callback;
        private boolean ticketReleased;

        PendingSummon(UUID player, UUID target, ServerLevel level, ChunkPos chunk, long deadline,
                      Consumer<SummonResult> callback) {
            this.player = player;
            this.target = target;
            this.level = level;
            this.chunk = chunk;
            this.deadline = deadline;
            this.callback = callback;
        }

        Optional<SummonResult> poll(MinecraftServer server) {
            ServerPlayer p = server.getPlayerList().getPlayer(player);
            if (p == null || !p.isAlive() || p.hasDisconnected()) {
                return Optional.of(SummonResult.CANCELLED);
            }
            Entity entity = LocationTracker.findLoaded(server, target);
            if (entity != null) {
                return Optional.of(moveToPlayer(entity, p));
            }
            if (level.areEntitiesLoaded(chunk.toLong())) {
                // Chunk entities are loaded and the entity is not there.
                return Optional.of(SummonResult.NOT_FOUND);
            }
            if (Util.getMillis() >= deadline) {
                return Optional.of(SummonResult.TIMEOUT);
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

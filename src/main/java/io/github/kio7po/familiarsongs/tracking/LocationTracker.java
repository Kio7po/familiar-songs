package io.github.kio7po.familiarsongs.tracking;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Keeps {@link LocationStore} up to date for tracked entities:
 * on load, on unload (chunk unload) and periodically while loaded,
 * so the stored position is reasonably fresh even after a crash.
 */
public final class LocationTracker {
    private static final int REFRESH_INTERVAL_TICKS = 100;

    private LocationTracker() {
    }

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> record(entity));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            Entity.RemovalReason reason = entity.getRemovalReason();
            // Death and discard are handled by the link rules (increment 2).
            // CHANGED_DIMENSION: the new instance fires ENTITY_LOAD in the target level.
            if (reason == null || !reason.shouldSave() && reason != Entity.RemovalReason.UNLOADED_WITH_PLAYER) {
                return;
            }
            record(entity);
        });
        ServerTickEvents.END_SERVER_TICK.register(LocationTracker::refresh);
    }

    private static void record(Entity entity) {
        if (entity.level() instanceof ServerLevel level) {
            LocationStore.get(level.getServer()).updateIfTracked(entity.getUUID(), KnownLocation.of(entity));
        }
    }

    private static void refresh(MinecraftServer server) {
        if (server.getTickCount() % REFRESH_INTERVAL_TICKS != 0) {
            return;
        }
        LocationStore store = LocationStore.get(server);
        for (var uuid : store.all().keySet().toArray(new java.util.UUID[0])) {
            Entity entity = findLoaded(server, uuid);
            if (entity != null) {
                store.put(uuid, KnownLocation.of(entity));
            }
        }
    }

    /** Finds a loaded, non-removed entity by UUID in any dimension. */
    public static Entity findLoaded(MinecraftServer server, java.util.UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null && !entity.isRemoved()) {
                return entity;
            }
        }
        return null;
    }
}

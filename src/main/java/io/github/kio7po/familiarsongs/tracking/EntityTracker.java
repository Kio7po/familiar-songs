package io.github.kio7po.familiarsongs.tracking;

import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Keeps {@link TrackedEntityStore} up to date for tracked entities:
 * on load, on unload (chunk unload) and periodically while loaded,
 * so the stored position is reasonably fresh even after a crash.
 */
public final class EntityTracker {
    private static final int REFRESH_INTERVAL_TICKS = 100;

    private EntityTracker() {
    }

    /** Registers the entity load/unload listeners and the periodic refresh. */
    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> record(entity));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (isStoredAway(entity.getRemovalReason())) {
                record(entity);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(EntityTracker::refresh);
    }

    /**
     * Whether the entity left the world but still exists in storage: saved with its chunk, or saved
     * inside the data of a player who logged out while riding it.
     * Other reasons are ignored here: death and discard are handled by the link rules (increment 2),
     * and on CHANGED_DIMENSION the new instance fires ENTITY_LOAD in the target level.
     */
    private static boolean isStoredAway(Entity.RemovalReason reason) {
        return reason == Entity.RemovalReason.UNLOADED_TO_CHUNK || reason == Entity.RemovalReason.UNLOADED_WITH_PLAYER;
    }

    /** Stores the entity's current location if it is tracked. */
    private static void record(Entity entity) {
        if (entity.level() instanceof ServerLevel level) {
            TrackedEntityStore.get(level.getServer()).updateIfTracked(entity.getUUID(), TrackedEntity.of(entity));
        }
    }

    /** Every {@value #REFRESH_INTERVAL_TICKS} ticks, stores the location of every tracked entity that is loaded. */
    private static void refresh(MinecraftServer server) {
        if (server.getTickCount() % REFRESH_INTERVAL_TICKS != 0) {
            return;
        }
        TrackedEntityStore store = TrackedEntityStore.get(server);
        for (UUID uuid : store.all().keySet().toArray(new UUID[0])) {
            Entity entity = findLoaded(server, uuid);
            if (entity != null) {
                store.put(uuid, TrackedEntity.of(entity));
            }
        }
    }

    /** Finds a loaded, non-removed entity by UUID in any dimension. */
    public static Entity findLoaded(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null && !entity.isRemoved()) {
                return entity;
            }
        }
        return null;
    }
}

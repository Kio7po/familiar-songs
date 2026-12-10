package io.github.kio7po.familiarsongs.tracking;

import java.util.UUID;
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

    /** Called when an entity is added to a server level: stores its location if it is tracked. */
    public static void onEntityLoad(Entity entity) {
        record(entity);
    }

    /** Called when an entity is removed from a server level: stores its location if it is tracked and still exists in storage. */
    public static void onEntityUnload(Entity entity) {
        if (isStoredAway(entity.getRemovalReason())) {
            record(entity);
        }
    }

    /**
     * Whether the entity left the world but still exists in storage: saved with its chunk, or saved
     * inside the data of a player who logged out while riding it.
     * Other reasons are ignored here: death and discard are handled by the link rules (increment 2),
     * and on CHANGED_DIMENSION the new instance is loaded in the target level.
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

    /** Called at the end of each server tick. Every {@value #REFRESH_INTERVAL_TICKS} ticks, stores the location of every tracked entity that is loaded. */
    public static void onServerTick(MinecraftServer server) {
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

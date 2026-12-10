package io.github.kio7po.familiarsongs.tracking;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * World data: what is known about every tracked entity (location, type, name), by entity UUID.
 * Stored once per world, in the overworld's data storage.
 */
public final class TrackedEntityStore extends SavedData {
    private static final String NAME = "familiarsongs_tracked_entities";
    private static final Factory<TrackedEntityStore> FACTORY =
            new Factory<>(TrackedEntityStore::new, TrackedEntityStore::fromTag, null);

    private final Map<UUID, TrackedEntity> entities = new HashMap<>();

    /** Returns the world's store, creating it if missing. */
    public static TrackedEntityStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Whether the entity is being tracked. */
    public boolean isTracked(UUID entity) {
        return entities.containsKey(entity);
    }

    /** What is known about the entity, or null if it is not tracked. */
    public @Nullable TrackedEntity get(UUID entity) {
        return entities.get(entity);
    }

    /** Last known location of the entity, or null if it is not tracked. */
    public @Nullable KnownLocation location(UUID entity) {
        TrackedEntity tracked = entities.get(entity);
        return tracked == null ? null : tracked.location();
    }

    /** Read-only view of every tracked entity. */
    public Map<UUID, TrackedEntity> all() {
        return Collections.unmodifiableMap(entities);
    }

    /** Starts tracking the entity, or updates what is known about it if already tracked. */
    public void put(UUID entity, TrackedEntity info) {
        TrackedEntity old = entities.put(entity, info);
        if (!Objects.equals(old, info)) {
            setDirty();
        }
    }

    /** Updates the entity only if it is already tracked. */
    public void updateIfTracked(UUID entity, TrackedEntity info) {
        if (entities.containsKey(entity)) {
            put(entity, info);
        }
    }

    /** Stops tracking the entity. Returns false if it was not tracked. */
    public boolean remove(UUID entity) {
        boolean removed = entities.remove(entity) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag entries = new CompoundTag();
        entities.forEach((uuid, info) -> entries.put(uuid.toString(), info.toTag(registries)));
        tag.put("entities", entries);
        return tag;
    }

    /** Reads data written by {@link #save}. Used when the world loads, and by tests. */
    public static TrackedEntityStore fromTag(CompoundTag tag, HolderLookup.Provider registries) {
        TrackedEntityStore store = new TrackedEntityStore();
        CompoundTag entries = tag.getCompound("entities");
        for (String key : entries.getAllKeys()) {
            try {
                TrackedEntity info = TrackedEntity.fromTag(entries.getCompound(key), registries);
                if (info != null) {
                    store.entities.put(UUID.fromString(key), info);
                }
            } catch (IllegalArgumentException ignored) {
                // Malformed UUID: skip the entry.
            }
        }
        return store;
    }
}

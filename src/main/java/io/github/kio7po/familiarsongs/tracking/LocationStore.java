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

/**
 * World data: last known location of every tracked entity, by entity UUID.
 * Stored once per world (in the overworld's data storage).
 */
public final class LocationStore extends SavedData {
    private static final String NAME = "familiarsongs_locations";
    private static final Factory<LocationStore> FACTORY = new Factory<>(LocationStore::new, LocationStore::load, null);

    private final Map<UUID, KnownLocation> locations = new HashMap<>();

    public static LocationStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public boolean isTracked(UUID entity) {
        return locations.containsKey(entity);
    }

    public KnownLocation get(UUID entity) {
        return locations.get(entity);
    }

    public Map<UUID, KnownLocation> all() {
        return Collections.unmodifiableMap(locations);
    }

    public void put(UUID entity, KnownLocation location) {
        KnownLocation old = locations.put(entity, location);
        if (!Objects.equals(old, location)) {
            setDirty();
        }
    }

    /** Updates the location only if the entity is already tracked. */
    public void updateIfTracked(UUID entity, KnownLocation location) {
        if (locations.containsKey(entity)) {
            put(entity, location);
        }
    }

    public boolean remove(UUID entity) {
        boolean removed = locations.remove(entity) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag entries = new CompoundTag();
        locations.forEach((uuid, loc) -> entries.put(uuid.toString(), loc.toTag()));
        tag.put("locations", entries);
        return tag;
    }

    private static LocationStore load(CompoundTag tag, HolderLookup.Provider registries) {
        LocationStore store = new LocationStore();
        CompoundTag entries = tag.getCompound("locations");
        for (String key : entries.getAllKeys()) {
            try {
                KnownLocation loc = KnownLocation.fromTag(entries.getCompound(key));
                if (loc != null) {
                    store.locations.put(UUID.fromString(key), loc);
                }
            } catch (IllegalArgumentException ignored) {
                // Malformed UUID: skip entry.
            }
        }
        return store;
    }
}

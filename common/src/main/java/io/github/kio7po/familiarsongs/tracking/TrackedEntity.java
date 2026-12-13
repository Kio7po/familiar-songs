package io.github.kio7po.familiarsongs.tracking;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

/**
 * What is known about a tracked entity while it may be unloaded: where it was last seen,
 * its type, its custom name (if any) and its {@link Appearance} (empty if not known yet).
 */
public record TrackedEntity(KnownLocation location, ResourceLocation type, @Nullable Component customName,
                            CompoundTag appearance) {

    public TrackedEntity {
        appearance = appearance.copy();
    }

    /** Snapshot of a loaded entity. */
    public static TrackedEntity of(Entity entity) {
        return new TrackedEntity(KnownLocation.of(entity), EntityType.getKey(entity.getType()), entity.getCustomName(),
                Appearance.capture(entity));
    }

    @Override
    public CompoundTag appearance() {
        return appearance.copy();
    }

    /** Custom name if it has one, otherwise the translated name of its entity type. */
    public Component displayName() {
        if (customName != null) {
            return customName;
        }
        Optional<EntityType<?>> entityType = BuiltInRegistries.ENTITY_TYPE.getOptional(type);
        return entityType.map(EntityType::getDescription).orElseGet(() -> Component.literal(type.toString()));
    }

    public CompoundTag toTag(HolderLookup.Provider registries) {
        CompoundTag tag = location.toTag();
        tag.putString("type", type.toString());
        if (customName != null) {
            tag.putString("name", Component.Serializer.toJson(customName, registries));
        }
        tag.put("appearance", appearance.copy());
        return tag;
    }

    /** Reads an entry written by {@link #toTag}; returns null if it is malformed. */
    public static @Nullable TrackedEntity fromTag(CompoundTag tag, HolderLookup.Provider registries) {
        KnownLocation location = KnownLocation.fromTag(tag);
        ResourceLocation type = ResourceLocation.tryParse(tag.getString("type"));
        if (location == null || type == null) {
            return null;
        }
        Component name = tag.contains("name") ? Component.Serializer.fromJson(tag.getString("name"), registries) : null;
        // Missing in data saved before v0.6.0: empty until the entity is next seen loaded.
        return new TrackedEntity(location, type, name, tag.getCompound("appearance"));
    }
}

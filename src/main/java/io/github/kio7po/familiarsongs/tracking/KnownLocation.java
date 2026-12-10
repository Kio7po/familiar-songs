package io.github.kio7po.familiarsongs.tracking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Last known position of an entity: dimension + block position. */
public record KnownLocation(ResourceKey<Level> dimension, BlockPos pos) {

    /** Current location of a loaded entity. */
    public static KnownLocation of(Entity entity) {
        return new KnownLocation(entity.level().dimension(), entity.blockPosition());
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dimension.location().toString());
        tag.putLong("pos", pos.asLong());
        return tag;
    }

    /** Reads a location written by {@link #toTag()}; returns null if the dimension id is malformed. */
    public static KnownLocation fromTag(CompoundTag tag) {
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
        if (dim == null) {
            return null;
        }
        return new KnownLocation(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(tag.getLong("pos")));
    }
}

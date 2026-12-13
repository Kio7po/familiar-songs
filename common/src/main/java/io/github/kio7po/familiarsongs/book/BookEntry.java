package io.github.kio7po.familiarsongs.book;

import io.github.kio7po.familiarsongs.link.Melody;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * One page of the music sheet book: a link as the client shows it (spec §8).
 *
 * @param name       custom name, or the entity type's name
 * @param type       entity type id
 * @param dimension  where the entity was last seen
 * @param pos        where it was last seen; empty if the server does not show coordinates
 * @param appearance the entity's look ({@link io.github.kio7po.familiarsongs.tracking.Appearance}); empty if unknown
 */
public record BookEntry(Melody melody, Component name, ResourceLocation type, ResourceKey<Level> dimension,
                        Optional<BlockPos> pos, CompoundTag appearance) {
}

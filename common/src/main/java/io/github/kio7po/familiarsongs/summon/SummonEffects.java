package io.github.kio7po.familiarsongs.summon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * Effects to show when a summon moves an entity. {@link SummonService} shows none itself: the caller decides.
 * Both methods are called only after the entity was moved, in the same tick.
 */
public interface SummonEffects {
    /** Shows nothing. */
    SummonEffects NONE = new SummonEffects() {
    };

    /** The entity has left {@code box} (its bounding box before the move) in {@code level}. */
    default void departed(ServerLevel level, AABB box) {
    }

    /** The entity has arrived next to the player. */
    default void arrived(Entity entity) {
    }
}

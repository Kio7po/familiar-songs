package io.github.kio7po.familiarsongs.summon;

import net.minecraft.network.chat.Component;

/**
 * Outcome of a summon: {@link Success} or {@link Failure} with its reason.
 * Both are records, so results compare by value (e.g. {@code failure(NO_ROOM).equals(failure(NO_ROOM))}).
 */
public sealed interface SummonResult {
    /** The entity was moved next to the player. */
    SummonResult SUCCESS = new Success();

    /** A failed summon with this reason. */
    static SummonResult failure(SummonFailure reason) {
        return new Failure(reason);
    }

    /** Message for the player, with the entity's name as argument. */
    Component message(Component entityName);

    default boolean isSuccess() {
        return this instanceof Success;
    }

    record Success() implements SummonResult {
        @Override
        public Component message(Component entityName) {
            return Component.translatable("familiarsongs.summon.success", entityName);
        }
    }

    record Failure(SummonFailure reason) implements SummonResult {
        @Override
        public Component message(Component entityName) {
            return reason.message(entityName);
        }
    }
}

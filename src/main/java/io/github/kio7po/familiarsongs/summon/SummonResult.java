package io.github.kio7po.familiarsongs.summon;

import net.minecraft.network.chat.Component;

/** Outcome of a summon. Each value has a translated message (key {@code familiarsongs.summon.<key>}). */
public enum SummonResult {
    SUCCESS("success"),
    /** No loaded entity and no known location. */
    UNKNOWN("unknown"),
    /** The chunk was loaded but the entity was not there (or it is stored inside another player's data). */
    NOT_FOUND("not_found"),
    /** The entity is in another dimension and cross-dimension summoning is disabled. */
    OTHER_DIMENSION("other_dimension"),
    /** No valid spot near the player (see {@link SpotFinder}). */
    NO_ROOM("no_room"),
    /** The entity exists but is held outside the world (e.g. a parrot on a shoulder); see {@link EntityHolderCheck}. */
    UNAVAILABLE("unavailable"),
    /** The summoning player no longer owns the entity. */
    NOT_OWNER("not_owner"),
    /** Generic failure (e.g. could not be dismounted). */
    CANNOT_SUMMON("cannot_summon"),
    ALREADY_IN_PROGRESS("in_progress"),
    /** The chunk could not be loaded in time. */
    TIMEOUT("timeout"),
    /** The summoning player disconnected or died while waiting. */
    CANCELLED("cancelled");

    private final String key;

    SummonResult(String key) {
        this.key = key;
    }

    /** Message for the player, with the entity's name as argument. */
    public Component message(Component entityName) {
        return Component.translatable("familiarsongs.summon." + key, entityName);
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }
}

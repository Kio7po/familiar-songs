package io.github.kio7po.familiarsongs.summon;

import net.minecraft.network.chat.Component;

public enum SummonResult {
    SUCCESS("success"),
    /** No loaded entity and no known location. */
    UNKNOWN("unknown"),
    /** The chunk was loaded but the entity was not there (or it is stored inside another player's data). */
    NOT_FOUND("not_found"),
    OTHER_DIMENSION("other_dimension"),
    NO_ROOM("no_room"),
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

    public Component message(Component entityName) {
        return Component.translatable("familiarsongs.summon." + key, entityName);
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }
}

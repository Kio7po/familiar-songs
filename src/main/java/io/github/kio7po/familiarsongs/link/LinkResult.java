package io.github.kio7po.familiarsongs.link;

import net.minecraft.network.chat.Component;

/** Outcome of a link check or operation. Each value has a translated message ({@code familiarsongs.link.<key>}). */
public enum LinkResult {
    OK("ok"),
    /** Linked, replacing the link that used the same melody. */
    REPLACED("replaced"),
    /** The entity has no owner (wild, trap skeleton horse, fox, allay...). */
    NOT_LINKABLE("not_linkable"),
    /** The entity belongs to someone else. */
    NOT_YOUR_PET("not_your_pet"),
    ALREADY_LINKED("already_linked"),
    /** The player has as many links as the config allows (or more, if the max was lowered). */
    LIMIT_REACHED("limit_reached"),
    /** The melody does not have the current configured length. */
    WRONG_LENGTH("wrong_length"),
    /** Another link uses this melody; linking needs the player's confirmation to replace it. */
    MELODY_IN_USE("melody_in_use");

    private final String key;

    LinkResult(String key) {
        this.key = key;
    }

    public boolean isSuccess() {
        return this == OK || this == REPLACED;
    }

    /** Message for the player. Arguments depend on the result (see the lang files). */
    public Component message(Object... args) {
        return Component.translatable("familiarsongs.link." + key, args);
    }
}

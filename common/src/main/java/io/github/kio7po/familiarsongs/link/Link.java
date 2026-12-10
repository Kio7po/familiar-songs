package io.github.kio7po.familiarsongs.link;

import java.util.UUID;

/** A player's link: playing {@code melody} summons the entity with UUID {@code entity}. */
public record Link(UUID entity, Melody melody) {
}

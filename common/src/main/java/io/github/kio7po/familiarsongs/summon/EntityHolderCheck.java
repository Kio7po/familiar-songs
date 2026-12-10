package io.github.kio7po.familiarsongs.summon;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * Detects entities that exist but are stored inside something else instead of the world
 * (for example a parrot on a player's shoulder), so they cannot be summoned right now.
 * <p>
 * Implementations are registered with {@link SummonService#addHolderCheck}. Other mods' "pet in an item"
 * mechanics can be supported by adding a check for them.
 */
@FunctionalInterface
public interface EntityHolderCheck {
    /** Whether the entity with this UUID is currently held outside the world. */
    boolean isHeld(MinecraftServer server, UUID entity);
}

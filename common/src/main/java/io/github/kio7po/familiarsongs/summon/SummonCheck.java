package io.github.kio7po.familiarsongs.summon;

import java.util.Optional;
import net.minecraft.world.entity.Entity;

/**
 * Extra condition checked on the loaded entity right before it is moved (for example, ownership).
 * It lets callers add their own rules without {@link SummonService} knowing about them.
 */
@FunctionalInterface
public interface SummonCheck {
    /** Accepts every entity. */
    SummonCheck NONE = entity -> Optional.empty();

    /** Returns the reason to stop the summon, or empty to let it go ahead. A check cannot report a success. */
    Optional<SummonFailure> check(Entity entity);
}

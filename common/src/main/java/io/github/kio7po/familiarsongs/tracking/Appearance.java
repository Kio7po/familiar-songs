package io.github.kio7po.familiarsongs.tracking;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/**
 * What an entity looks like, for its picture in the music sheet book: its saved data without the keys that do not
 * change how it looks, or that change all the time (position, health, AI state...).
 * Removing the volatile keys also avoids marking the tracking data as changed on every refresh.
 */
public final class Appearance {
    /** Vanilla keys left out. Unknown (modded) keys are kept, since they may be what makes the entity look as it does. */
    private static final Set<String> LEFT_OUT = Set.of(
            "UUID", "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround", "PortalCooldown",
            "Invulnerable", "Health", "HurtTime", "HurtByTimestamp", "DeathTime", "AbsorptionAmount", "FallFlying",
            "Attributes", "active_effects", "Brain", "Items", "Leash", "Passengers", "Owner", "InLove", "LoveCause",
            "Temper", "AngerTime", "AngryAt", "CanPickUpLoot", "PersistenceRequired", "HandDropChances",
            "ArmorDropChances", "body_armor_drop_chance", "CustomName", "CustomNameVisible", "Tags");

    private Appearance() {
    }

    /** The entity's look; empty if its data cannot be saved. */
    public static CompoundTag capture(Entity entity) {
        CompoundTag tag = new CompoundTag();
        try {
            entity.saveWithoutId(tag);
        } catch (RuntimeException e) {
            return new CompoundTag();
        }
        LEFT_OUT.forEach(tag::remove);
        return tag;
    }
}

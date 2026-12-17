package io.github.kio7po.familiarsongs.particle;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import java.util.function.BiConsumer;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;

/** The mod's particle types. Each loader calls {@link #register} at its particle type registration time. */
public final class FsParticles {
    public static final ResourceLocation FAMILIAR_NOTE_ID = FamiliarSongs.id("familiar_note");

    private static SimpleParticleType familiarNote;

    private FsParticles() {
    }

    /** Creates the particle types and passes each one to the loader's registry. */
    public static void register(BiConsumer<ResourceLocation, ParticleType<?>> registry) {
        // The constructor is protected: an empty subclass makes it reachable.
        familiarNote = new SimpleParticleType(false) {
        };
        registry.accept(FAMILIAR_NOTE_ID, familiarNote);
    }

    /**
     * A note that rises slowly above a creature, like the taming hearts. Sent with a count of 0, its x offset
     * is its colour, as for vanilla's note particle: a note block's note / 24.
     */
    public static SimpleParticleType familiarNote() {
        if (familiarNote == null) {
            throw new IllegalStateException("Particle types are not registered yet");
        }
        return familiarNote;
    }
}

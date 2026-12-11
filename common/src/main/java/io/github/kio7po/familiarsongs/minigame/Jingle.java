package io.github.kio7po.familiarsongs.minigame;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

/** A short sequence of sounds, such as the error and success sounds. */
public record Jingle(List<Tone> tones) {
    public Jingle {
        tones = List.copyOf(tones);
    }

    public static Jingle of(Tone... tones) {
        return new Jingle(List.of(tones));
    }

    /** One sound of a jingle, played {@code delayTicks} after the jingle starts. */
    public record Tone(Holder<SoundEvent> sound, float pitch, int delayTicks) {
    }
}

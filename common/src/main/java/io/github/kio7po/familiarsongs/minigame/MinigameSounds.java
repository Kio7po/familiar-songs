package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.minigame.Jingle.Tone;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Every sound of the minigame, in one place so they are easy to change (spec §13: provisional). */
public final class MinigameSounds {
    /** Instrument of the ocarina notes; each note's pitch is {@link Note#pitch()}. */
    public static final Holder<SoundEvent> NOTE = SoundEvents.NOTE_BLOCK_FLUTE;
    public static final float VOLUME = 1.0F;

    /** No melody matched: two low notes going down. */
    public static final Jingle ERROR = Jingle.of(
            new Tone(SoundEvents.NOTE_BLOCK_BASS, 0.707F, 0),
            new Tone(SoundEvents.NOTE_BLOCK_BASS, 0.5F, 4));

    /** The entity was summoned: three notes going up. */
    public static final Jingle SUCCESS = Jingle.of(
            new Tone(SoundEvents.NOTE_BLOCK_CHIME, 1.0F, 0),
            new Tone(SoundEvents.NOTE_BLOCK_CHIME, 1.26F, 3),
            new Tone(SoundEvents.NOTE_BLOCK_CHIME, 1.498F, 6));

    /** Linking: the first melody was played; play it again. Two notes going up. */
    public static final Jingle PROMPT = Jingle.of(
            new Tone(SoundEvents.NOTE_BLOCK_CHIME, 1.0F, 0),
            new Tone(SoundEvents.NOTE_BLOCK_CHIME, 1.26F, 3));

    /** Linking: the melody is already used by another link; playing it again replaces that link. */
    public static final Jingle WARNING = Jingle.of(
            new Tone(SoundEvents.NOTE_BLOCK_BIT, 0.84F, 0),
            new Tone(SoundEvents.NOTE_BLOCK_BIT, 0.84F, 4));

    private MinigameSounds() {
    }
}

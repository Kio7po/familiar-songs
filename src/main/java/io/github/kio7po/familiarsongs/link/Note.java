package io.github.kio7po.familiarsongs.link;

/**
 * The five ocarina notes. Played one octave above the Zelda ocarina (D5–D6) because vanilla
 * limits sound pitch to 0.5–2.0 and the flute sound cannot go below F#4 (spec §13).
 * <p>
 * The order of the values is part of the saved data: melodies are saved in the text form of
 * {@link #digit()}, which comes from {@link #ordinal()}. Reordering or inserting values would silently
 * change the melody of every saved link. Only append new values at the end.
 */
public enum Note {
    D5(0.794F),
    F5(0.944F),
    A5(1.189F),
    B5(1.335F),
    D6(1.587F);

    /** Pitch for the vanilla flute note-block sound (1.0 = F#5). */
    private final float pitch;

    Note(float pitch) {
        this.pitch = pitch;
    }

    public float pitch() {
        return pitch;
    }

    /** Digit used to write this note in commands and saved data: 1 (D5) to 5 (D6). */
    public char digit() {
        return (char) ('1' + ordinal());
    }

    /** Note for a digit from {@link #digit()}, or null if the character is not one. */
    public static Note fromDigit(char c) {
        int index = c - '1';
        Note[] values = values();
        return index >= 0 && index < values.length ? values[index] : null;
    }
}

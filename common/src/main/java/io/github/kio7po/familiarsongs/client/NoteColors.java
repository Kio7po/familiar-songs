package io.github.kio7po.familiarsongs.client;

import io.github.kio7po.familiarsongs.link.Note;

/** The colour of each note on the staves. */
public final class NoteColors {
    private NoteColors() {
    }

    /** The note's colour, as opaque ARGB. */
    public static int of(Note note) {
        return switch (note) {
            case D5 -> 0xFF4678DC;
            case F5 -> 0xFF3CAA5A;
            case A5 -> 0xFFDC4646;
            case B5 -> 0xFFE6B428;
            case D6 -> 0xFFA050C8;
        };
    }
}

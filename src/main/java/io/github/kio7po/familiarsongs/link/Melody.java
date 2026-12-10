package io.github.kio7po.familiarsongs.link;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A sequence of notes. Rhythm is not part of a melody (spec §2).
 * Its text form has one character per note, as defined by {@link Note#digit()}.
 */
public record Melody(List<Note> notes) {

    public Melody {
        notes = List.copyOf(notes);
    }

    public int length() {
        return notes.size();
    }

    /** Whether {@code prefix} is the start of this melody (a melody is a prefix of itself). */
    public boolean startsWith(Melody prefix) {
        return prefix.length() <= length() && notes.subList(0, prefix.length()).equals(prefix.notes);
    }

    /** Parses the text form; empty if the text is empty or has a character that is not a note (see {@link Note#fromDigit}). */
    public static Optional<Melody> parse(String text) {
        if (text.isEmpty()) {
            return Optional.empty();
        }
        List<Note> notes = new ArrayList<>(text.length());
        for (char c : text.toCharArray()) {
            Note note = Note.fromDigit(c);
            if (note == null) {
                return Optional.empty();
            }
            notes.add(note);
        }
        return Optional.of(new Melody(notes));
    }

    /** Text form, one character per note, as accepted by {@link #parse(String)}. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(length());
        notes.forEach(n -> sb.append(n.digit()));
        return sb.toString();
    }
}

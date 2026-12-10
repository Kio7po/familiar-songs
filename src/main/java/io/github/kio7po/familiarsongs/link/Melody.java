package io.github.kio7po.familiarsongs.link;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A sequence of notes. Rhythm is not part of a melody (spec §2).
 * Written as digits 1–5, one per note (see {@link Note#digit()}), e.g. {@code "135135"}.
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

    /** Parses digits 1–5; empty if the text is empty or has any other character. */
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

    /** Digits 1–5, as accepted by {@link #parse(String)}. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(length());
        notes.forEach(n -> sb.append(n.digit()));
        return sb.toString();
    }
}

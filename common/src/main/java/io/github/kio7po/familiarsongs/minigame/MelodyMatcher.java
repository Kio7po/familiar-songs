package io.github.kio7po.familiarsongs.minigame;

import io.github.kio7po.familiarsongs.link.Melody;
import java.util.Collection;

/** Decides what the notes played so far mean, given the player's melodies (spec §7). No state, no side effects. */
public final class MelodyMatcher {
    public enum Outcome {
        /** No match yet: wait for more notes. */
        WAIT,
        /** Matches a melody that no longer melody starts with: summon now. */
        MATCH,
        /** Matches a melody, but a longer one starts with it: summon only if no note follows within the delay. */
        MATCH_AFTER_DELAY,
        /** Reached the length limit without a match. */
        FAIL
    }

    private MelodyMatcher() {
    }

    /**
     * @param played        the notes played so far (at least one)
     * @param melodies      the player's linked melodies (may be empty: free play)
     * @param defaultLength the configured length of new melodies
     */
    public static Outcome match(Melody played, Collection<Melody> melodies, int defaultLength) {
        boolean exact = melodies.contains(played);
        boolean longerStartsWithIt = melodies.stream()
                .anyMatch(m -> m.length() > played.length() && m.startsWith(played));
        if (exact) {
            return longerStartsWithIt ? Outcome.MATCH_AFTER_DELAY : Outcome.MATCH;
        }
        return played.length() >= lengthLimit(melodies, defaultLength) ? Outcome.FAIL : Outcome.WAIT;
    }

    /** The longest stored melody, or the default length if it is longer (spec §7). */
    public static int lengthLimit(Collection<Melody> melodies, int defaultLength) {
        return Math.max(defaultLength, melodies.stream().mapToInt(Melody::length).max().orElse(0));
    }
}

package io.github.kio7po.familiarsongs.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.kio7po.familiarsongs.link.Note;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.KeyMapping;

/**
 * One rebindable key per note (spec §13). Default layout follows the N64 ocarina: Space = D5 and
 * S, D, A, W = the other four. They are only read while the ocarina screen is open, so they can share
 * keys with movement. Each loader registers {@link #all()}.
 */
public final class FsKeyMappings {
    public static final String CATEGORY = "key.categories.familiarsongs";

    private static final Map<Note, KeyMapping> BY_NOTE = new EnumMap<>(Note.class);

    static {
        bind(Note.D5, InputConstants.KEY_SPACE);
        bind(Note.F5, InputConstants.KEY_S);
        bind(Note.A5, InputConstants.KEY_D);
        bind(Note.B5, InputConstants.KEY_A);
        bind(Note.D6, InputConstants.KEY_W);
    }

    private FsKeyMappings() {
    }

    private static void bind(Note note, int defaultKey) {
        String name = "key.familiarsongs.note." + note.name().toLowerCase(Locale.ROOT);
        BY_NOTE.put(note, new KeyMapping(name, InputConstants.Type.KEYSYM, defaultKey, CATEGORY));
    }

    public static KeyMapping forNote(Note note) {
        return BY_NOTE.get(note);
    }

    public static Collection<KeyMapping> all() {
        return BY_NOTE.values();
    }
}

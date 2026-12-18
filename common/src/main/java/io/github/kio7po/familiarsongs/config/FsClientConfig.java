package io.github.kio7po.familiarsongs.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client-side configuration: each player's own preferences, never sent to the server.
 */
public final class FsClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.EnumValue<IndexStyle> INDEX_STYLE;

    /** How the music sheet book's index shows the links. */
    public enum IndexStyle {
        /** A picture of each creature with its name below. */
        GRID,
        /** One line per link: its name and its page number. */
        LIST
    }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.translation(FsConfig.key("book")).push("book");
        INDEX_STYLE = b
                .comment("How the music sheet book's index shows the links: GRID (a picture and the name of each creature)",
                        "or LIST (the name and page number of each link, more links per page).")
                .translation(FsConfig.key("indexStyle"))
                .defineEnum("indexStyle", IndexStyle.GRID);
        b.pop();
        SPEC = b.build();
    }

    private FsClientConfig() {
    }
}

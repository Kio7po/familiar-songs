package io.github.kio7po.familiarsongs.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server-side configuration (synced to clients by Forge Config API Port).
 */
public final class FsConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue SUMMON_SEARCH_RADIUS;
    public static final ModConfigSpec.BooleanValue REQUIRE_SOLID_GROUND;
    public static final ModConfigSpec.BooleanValue ALLOW_CROSS_DIMENSION;
    public static final ModConfigSpec.IntValue CHUNK_LOAD_TIMEOUT_SECONDS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("summon");
        SUMMON_SEARCH_RADIUS = b
                .comment("Max distance (blocks) from the player where a free spot for the summoned entity is searched.")
                .defineInRange("searchRadius", 4, 1, 16);
        REQUIRE_SOLID_GROUND = b
                .comment("If true, the summoned entity must be placed on a block with a solid top face.")
                .define("requireSolidGround", false);
        ALLOW_CROSS_DIMENSION = b
                .comment("If true, entities can be summoned from another dimension.")
                .define("allowCrossDimension", false);
        CHUNK_LOAD_TIMEOUT_SECONDS = b
                .comment("Max real time (seconds) to wait for an unloaded entity's chunk to load before giving up.",
                        "Real time, not ticks, so it behaves the same with /tick sprint.")
                .defineInRange("chunkLoadTimeoutSeconds", 10, 1, 60);
        b.pop();
        SPEC = b.build();
    }

    private FsConfig() {
    }
}

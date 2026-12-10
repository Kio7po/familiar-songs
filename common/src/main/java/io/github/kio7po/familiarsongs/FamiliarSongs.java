package io.github.kio7po.familiarsongs;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Constants shared by both loaders. The loader entry points are in the {@code fabric} and {@code neoforge} modules. */
public final class FamiliarSongs {
    public static final String MOD_ID = "familiarsongs";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private FamiliarSongs() {
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}

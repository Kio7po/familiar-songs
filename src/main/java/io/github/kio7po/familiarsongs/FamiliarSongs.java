package io.github.kio7po.familiarsongs;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import io.github.kio7po.familiarsongs.command.FsCommands;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.notice.Notices;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.EntityTracker;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FamiliarSongs implements ModInitializer {
    public static final String MOD_ID = "familiarsongs";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        NeoForgeConfigRegistry.INSTANCE.register(MOD_ID, ModConfig.Type.SERVER, FsConfig.SPEC);
        EntityTracker.register();
        SummonService.register();
        Notices.register();
        LinkService.register();
        FsCommands.register();
    }
}

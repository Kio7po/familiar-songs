package io.github.kio7po.familiarsongs.fabric;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.ServerEvents;
import io.github.kio7po.familiarsongs.config.FsConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.neoforged.fml.config.ModConfig;

/** Fabric entry point: registers the config through Forge Config API Port and forwards Fabric events to {@link ServerEvents}. */
public final class FamiliarSongsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        NeoForgeConfigRegistry.INSTANCE.register(FamiliarSongs.MOD_ID, ModConfig.Type.SERVER, FsConfig.SPEC);

        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> ServerEvents.onEntityLoad(entity));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> ServerEvents.onEntityUnload(entity));
        ServerTickEvents.END_SERVER_TICK.register(ServerEvents::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerEvents.onServerStopping());
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> ServerEvents.onLivingDeath(entity));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerEvents.onPlayerJoin(handler.getPlayer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> ServerEvents.registerCommands(dispatcher));
    }
}

package io.github.kio7po.familiarsongs.fabric;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.ServerEvents;
import io.github.kio7po.familiarsongs.book.MusicSheetBook;
import io.github.kio7po.familiarsongs.config.FsClientConfig;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.particle.FsParticles;
import io.github.kio7po.familiarsongs.item.OcarinaEntityUse;
import io.github.kio7po.familiarsongs.minigame.Minigames;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.network.NotePlayedPayload;
import io.github.kio7po.familiarsongs.network.OcarinaStatusPayload;
import io.github.kio7po.familiarsongs.network.OpenBookPayload;
import io.github.kio7po.familiarsongs.network.OpenOcarinaPayload;
import io.github.kio7po.familiarsongs.network.RemoveLinkPayload;
import io.github.kio7po.familiarsongs.network.StopPlayingPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.fml.config.ModConfig;

/**
 * Fabric entry point: registers the server and client configs (through Forge Config API Port), items, particle types and payloads,
 * and forwards Fabric events to {@link ServerEvents}.
 */
public final class FamiliarSongsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        NeoForgeConfigRegistry.INSTANCE.register(FamiliarSongs.MOD_ID, ModConfig.Type.SERVER, FsConfig.SPEC);
        NeoForgeConfigRegistry.INSTANCE.register(FamiliarSongs.MOD_ID, ModConfig.Type.CLIENT, FsClientConfig.SPEC);

        FsItems.register((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        FsParticles.register((id, type) -> Registry.register(BuiltInRegistries.PARTICLE_TYPE, id, type));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(FsItems.ocarina());
            entries.accept(FsItems.unfiredOcarina());
        });

        PayloadTypeRegistry.playC2S().register(NotePlayedPayload.TYPE, NotePlayedPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StopPlayingPayload.TYPE, StopPlayingPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RemoveLinkPayload.TYPE, RemoveLinkPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenOcarinaPayload.TYPE, OpenOcarinaPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OcarinaStatusPayload.TYPE, OcarinaStatusPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CloseOcarinaPayload.TYPE, CloseOcarinaPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OcarinaEffectPayload.TYPE, OcarinaEffectPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenBookPayload.TYPE, OpenBookPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(NotePlayedPayload.TYPE, (payload, context) -> Minigames.onNote(context.player(), payload.note()));
        ServerPlayNetworking.registerGlobalReceiver(StopPlayingPayload.TYPE, (payload, context) -> Minigames.onStopPlaying(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(RemoveLinkPayload.TYPE, (payload, context) -> MusicSheetBook.onRemove(context.player(), payload.melody()));

        // Fired on both client and server.
        UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> OcarinaEntityUse.onUseEntity(player, hand, entity));

        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> ServerEvents.onEntityLoad(entity));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> ServerEvents.onEntityUnload(entity));
        ServerTickEvents.END_SERVER_TICK.register(ServerEvents::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerEvents.onServerStopping());
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> ServerEvents.onLivingDeath(entity));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ServerEvents.onPlayerJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ServerEvents.onPlayerLeave(handler.getPlayer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> ServerEvents.registerCommands(dispatcher));
    }
}

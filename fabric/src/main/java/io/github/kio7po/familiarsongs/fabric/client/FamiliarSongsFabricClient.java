package io.github.kio7po.familiarsongs.fabric.client;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.client.ConfigScreenFactoryRegistry;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.client.FamiliarNoteParticle;
import io.github.kio7po.familiarsongs.client.FsKeyMappings;
import io.github.kio7po.familiarsongs.client.OcarinaClient;
import io.github.kio7po.familiarsongs.client.OcarinaPose;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.network.OcarinaStatusPayload;
import io.github.kio7po.familiarsongs.network.OpenBookPayload;
import io.github.kio7po.familiarsongs.network.OpenOcarinaPayload;
import io.github.kio7po.familiarsongs.particle.FsParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.object.builder.v1.client.model.FabricModelPredicateProviderRegistry;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/** Fabric client entry point: the config screen (shown by Mod Menu, through Forge Config API Port), key mappings, the ocarina's playing model property, the particle providers and the client side of the ocarina payloads. */
public final class FamiliarSongsFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ConfigScreenFactoryRegistry.INSTANCE.register(FamiliarSongs.MOD_ID, ConfigurationScreen::new);
        FsKeyMappings.all().forEach(KeyBindingHelper::registerKeyBinding);
        FabricModelPredicateProviderRegistry.register(FsItems.ocarina(), OcarinaPose.PLAYING_PROPERTY, OcarinaPose::playingProperty);
        ParticleFactoryRegistry.getInstance().register(FsParticles.familiarNote(), FamiliarNoteParticle.Provider::new);
        ClientPlayNetworking.registerGlobalReceiver(OpenOcarinaPayload.TYPE, (payload, context) -> OcarinaClient.onOpen(payload.title(), payload.attemptLength()));
        ClientPlayNetworking.registerGlobalReceiver(OcarinaStatusPayload.TYPE, (payload, context) -> OcarinaClient.onStatus(payload.status(), payload.guide()));
        ClientPlayNetworking.registerGlobalReceiver(OpenBookPayload.TYPE, (payload, context) -> OcarinaClient.onOpenBook(payload.entries()));
        ClientPlayNetworking.registerGlobalReceiver(OcarinaEffectPayload.TYPE, (payload, context) -> OcarinaClient.onEffect(payload.effect()));
        ClientPlayNetworking.registerGlobalReceiver(CloseOcarinaPayload.TYPE, (payload, context) -> OcarinaClient.onClose());
    }
}

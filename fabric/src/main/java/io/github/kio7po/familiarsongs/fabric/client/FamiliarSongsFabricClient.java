package io.github.kio7po.familiarsongs.fabric.client;

import io.github.kio7po.familiarsongs.client.FsKeyMappings;
import io.github.kio7po.familiarsongs.client.OcarinaClient;
import io.github.kio7po.familiarsongs.client.OcarinaPose;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.network.OcarinaStatusPayload;
import io.github.kio7po.familiarsongs.network.OpenBookPayload;
import io.github.kio7po.familiarsongs.network.OpenOcarinaPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.client.model.FabricModelPredicateProviderRegistry;

/** Fabric client entry point: key mappings, the ocarina's playing model property and the client side of the ocarina payloads. */
public final class FamiliarSongsFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FsKeyMappings.all().forEach(KeyBindingHelper::registerKeyBinding);
        FabricModelPredicateProviderRegistry.register(FsItems.ocarina(), OcarinaPose.PLAYING_PROPERTY, OcarinaPose::playingProperty);
        ClientPlayNetworking.registerGlobalReceiver(OpenOcarinaPayload.TYPE, (payload, context) -> OcarinaClient.onOpen(payload.title(), payload.attemptLength()));
        ClientPlayNetworking.registerGlobalReceiver(OcarinaStatusPayload.TYPE, (payload, context) -> OcarinaClient.onStatus(payload.status(), payload.guide()));
        ClientPlayNetworking.registerGlobalReceiver(OpenBookPayload.TYPE, (payload, context) -> OcarinaClient.onOpenBook(payload.entries()));
        ClientPlayNetworking.registerGlobalReceiver(OcarinaEffectPayload.TYPE, (payload, context) -> OcarinaClient.onEffect(payload.effect()));
        ClientPlayNetworking.registerGlobalReceiver(CloseOcarinaPayload.TYPE, (payload, context) -> OcarinaClient.onClose());
    }
}

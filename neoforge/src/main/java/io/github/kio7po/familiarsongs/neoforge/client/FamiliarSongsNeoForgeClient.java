package io.github.kio7po.familiarsongs.neoforge.client;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.client.FamiliarNoteParticle;
import io.github.kio7po.familiarsongs.client.FsKeyMappings;
import io.github.kio7po.familiarsongs.client.OcarinaPose;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.particle.FsParticles;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** NeoForge client entry point: key mappings, the ocarina's playing model property, its client extensions (its pose) and the particle providers. */
@Mod(value = FamiliarSongs.MOD_ID, dist = Dist.CLIENT)
public final class FamiliarSongsNeoForgeClient {
    public FamiliarSongsNeoForgeClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> FsKeyMappings.all().forEach(e::register));
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() ->
                ItemProperties.register(FsItems.ocarina(), OcarinaPose.PLAYING_PROPERTY, OcarinaPose::playingProperty)));
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(new OcarinaClientExtensions(), FsItems.ocarina()));
        modBus.addListener((RegisterParticleProvidersEvent e) -> e.registerSpriteSet(FsParticles.familiarNote(), FamiliarNoteParticle.Provider::new));
    }
}

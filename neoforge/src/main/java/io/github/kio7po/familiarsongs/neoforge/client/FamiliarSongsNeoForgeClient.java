package io.github.kio7po.familiarsongs.neoforge.client;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.client.FsKeyMappings;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** NeoForge client entry point: key mappings. */
@Mod(value = FamiliarSongs.MOD_ID, dist = Dist.CLIENT)
public final class FamiliarSongsNeoForgeClient {
    public FamiliarSongsNeoForgeClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> FsKeyMappings.all().forEach(e::register));
    }
}

package io.github.kio7po.familiarsongs.clienttest.fabric;

import com.terraformersmc.modmenu.ModMenu;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.clienttest.FamiliarSongsClientTests;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTestRunner;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Runs the client tests on Fabric, at the end of each client tick. The config screen is opened through Mod Menu, as its mod list does. */
public final class FamiliarSongsClientTestsFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTestRunner runner = FamiliarSongsClientTests.runner(parent -> ModMenu.getConfigScreen(FamiliarSongs.MOD_ID, parent));
        if (runner != null) {
            ClientTickEvents.END_CLIENT_TICK.register(runner::tick);
        }
    }
}

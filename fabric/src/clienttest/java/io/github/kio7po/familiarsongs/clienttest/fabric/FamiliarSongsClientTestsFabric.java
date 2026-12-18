package io.github.kio7po.familiarsongs.clienttest.fabric;

import io.github.kio7po.familiarsongs.clienttest.FamiliarSongsClientTests;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTestRunner;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Runs the client tests on Fabric, at the end of each client tick. */
public final class FamiliarSongsClientTestsFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTestRunner runner = FamiliarSongsClientTests.runner();
        if (runner != null) {
            ClientTickEvents.END_CLIENT_TICK.register(runner::tick);
        }
    }
}

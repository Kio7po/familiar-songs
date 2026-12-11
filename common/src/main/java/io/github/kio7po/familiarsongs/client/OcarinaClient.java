package io.github.kio7po.familiarsongs.client;

import net.minecraft.client.Minecraft;

/** Client handlers of the server's ocarina payloads. */
public final class OcarinaClient {
    private OcarinaClient() {
    }

    public static void onOpen() {
        Minecraft.getInstance().setScreen(new OcarinaScreen());
    }

    public static void onClose() {
        if (Minecraft.getInstance().screen instanceof OcarinaScreen screen) {
            screen.closeFromServer();
        }
    }
}

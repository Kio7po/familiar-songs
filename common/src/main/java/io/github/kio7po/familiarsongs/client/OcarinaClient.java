package io.github.kio7po.familiarsongs.client;

import io.github.kio7po.familiarsongs.link.Note;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Client handlers of the server's ocarina payloads. */
public final class OcarinaClient {
    private OcarinaClient() {
    }

    public static void onOpen(Component title, int attemptLength) {
        Minecraft.getInstance().setScreen(new OcarinaScreen(title, attemptLength));
    }

    public static void onStatus(Component status, List<Note> guide) {
        if (Minecraft.getInstance().screen instanceof OcarinaScreen screen) {
            screen.setStatus(status, guide);
        }
    }

    public static void onClose() {
        if (Minecraft.getInstance().screen instanceof OcarinaScreen screen) {
            screen.closeFromServer();
        }
    }
}

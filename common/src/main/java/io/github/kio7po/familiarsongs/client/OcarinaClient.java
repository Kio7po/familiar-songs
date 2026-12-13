package io.github.kio7po.familiarsongs.client;

import io.github.kio7po.familiarsongs.book.BookEntry;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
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

    /** Opens the book, or refreshes it on the same page (e.g. after a link was removed). */
    public static void onOpenBook(List<BookEntry> entries) {
        int page = Minecraft.getInstance().screen instanceof MusicSheetBookScreen book ? book.page() : 0;
        Minecraft.getInstance().setScreen(new MusicSheetBookScreen(entries, page));
    }

    public static void onEffect(OcarinaEffectPayload.Effect effect) {
        if (Minecraft.getInstance().screen instanceof OcarinaScreen screen) {
            screen.playEffect(effect);
        }
    }

    public static void onClose() {
        if (Minecraft.getInstance().screen instanceof OcarinaScreen screen) {
            screen.closeFromServer();
        }
    }
}

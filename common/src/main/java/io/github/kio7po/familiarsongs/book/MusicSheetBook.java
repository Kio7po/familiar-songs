package io.github.kio7po.familiarsongs.book;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.network.OpenBookPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The music sheet book on the server (spec §8): sends the player's links to the client, and removes a link
 * when the player confirms it in the book. Works with the entities unloaded, from the tracking data.
 */
public final class MusicSheetBook {
    private MusicSheetBook() {
    }

    /** Opens the book on the player's client, or refreshes it if it is open. */
    public static void open(ServerPlayer player) {
        Services.NETWORK.sendToPlayer(player, new OpenBookPayload(entries(player)));
    }

    /**
     * The player's links as book pages, in the order they were made. Coordinates are left out if
     * {@code book.showCoordinates} is off. A link whose entity has no tracking data is skipped.
     */
    public static List<BookEntry> entries(ServerPlayer player) {
        MinecraftServer server = player.server;
        TrackedEntityStore tracking = TrackedEntityStore.get(server);
        boolean showCoordinates = FsConfig.SHOW_COORDINATES.get();
        List<BookEntry> entries = new ArrayList<>();
        for (Link link : LinkStore.get(server).links(player.getUUID())) {
            TrackedEntity tracked = tracking.get(link.entity());
            if (tracked == null) {
                continue;
            }
            entries.add(new BookEntry(link.melody(), tracked.displayName(), tracked.type(), tracked.location().dimension(),
                    showCoordinates ? Optional.of(tracked.location().pos()) : Optional.empty(), tracked.appearance()));
        }
        return entries;
    }

    /**
     * The player confirmed removing the link with this melody. Only the player's own links can be removed
     * (they are looked up by the player's UUID). The book is sent again with the remaining links.
     */
    public static void onRemove(ServerPlayer player, Melody melody) {
        MinecraftServer server = player.server;
        Optional<Component> name = LinkStore.get(server).find(player.getUUID(), melody)
                .map(l -> LinkService.displayName(server, l.entity()));
        LinkService.unlink(player, melody);
        name.ifPresent(n -> player.displayClientMessage(Component.translatable("familiarsongs.link.unlinked", n), true));
        open(player);
    }
}

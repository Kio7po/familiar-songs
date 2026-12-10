package io.github.kio7po.familiarsongs.link;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * World data: every player's links, and notices waiting for players who were offline.
 * Only stores data; the rules live in {@link LinkService}.
 */
public final class LinkStore extends SavedData {
    private static final String NAME = "familiarsongs_links";
    private static final Factory<LinkStore> FACTORY = new Factory<>(LinkStore::new, LinkStore::fromTag, null);

    /** Links by player, in creation order. */
    private final Map<UUID, List<Link>> links = new HashMap<>();
    /** Index entity → player that linked it. Derived from {@link #links}, not saved. */
    private final Map<UUID, UUID> linkedBy = new HashMap<>();
    /** Messages for players who were offline when they happened. */
    private final Map<UUID, List<Component>> pendingNotices = new HashMap<>();

    /** A link together with the player it belongs to. */
    public record OwnedLink(UUID player, Link link) {
    }

    /** Returns the world's store, creating it if missing. */
    public static LinkStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** The player's links in creation order (read-only). */
    public List<Link> links(UUID player) {
        return List.copyOf(links.getOrDefault(player, List.of()));
    }

    /** The player's link with exactly this melody. */
    public Optional<Link> find(UUID player, Melody melody) {
        return links.getOrDefault(player, List.of()).stream().filter(l -> l.melody().equals(melody)).findFirst();
    }

    /** The link of this entity and the player it belongs to, if the entity is linked. */
    public Optional<OwnedLink> findByEntity(UUID entity) {
        UUID player = linkedBy.get(entity);
        if (player == null) {
            return Optional.empty();
        }
        return links.get(player).stream().filter(l -> l.entity().equals(entity)).findFirst()
                .map(l -> new OwnedLink(player, l));
    }

    /** Adds a link. The caller must have checked the rules (no duplicated entity or melody). */
    public void add(UUID player, Link link) {
        links.computeIfAbsent(player, k -> new ArrayList<>()).add(link);
        linkedBy.put(link.entity(), player);
        setDirty();
    }

    /** Removes the player's link with this melody, returning it. */
    public Optional<Link> remove(UUID player, Melody melody) {
        Optional<Link> link = find(player, melody);
        link.ifPresent(l -> remove(player, l));
        return link;
    }

    /** Removes the link of this entity, whoever it belongs to, returning it. */
    public Optional<OwnedLink> removeByEntity(UUID entity) {
        Optional<OwnedLink> owned = findByEntity(entity);
        owned.ifPresent(o -> remove(o.player(), o.link()));
        return owned;
    }

    private void remove(UUID player, Link link) {
        List<Link> playerLinks = links.get(player);
        playerLinks.remove(link);
        if (playerLinks.isEmpty()) {
            links.remove(player);
        }
        linkedBy.remove(link.entity());
        setDirty();
    }

    /** Queues a message for a player who is offline. */
    public void addNotice(UUID player, Component message) {
        pendingNotices.computeIfAbsent(player, k -> new ArrayList<>()).add(message);
        setDirty();
    }

    /** Returns and clears the player's queued messages. */
    public List<Component> takeNotices(UUID player) {
        List<Component> notices = pendingNotices.remove(player);
        if (notices == null) {
            return List.of();
        }
        setDirty();
        return notices;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag players = new CompoundTag();
        links.forEach((player, playerLinks) -> {
            ListTag list = new ListTag();
            for (Link link : playerLinks) {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("entity", link.entity());
                entry.putString("melody", link.melody().toString());
                list.add(entry);
            }
            players.put(player.toString(), list);
        });
        tag.put("links", players);

        CompoundTag notices = new CompoundTag();
        pendingNotices.forEach((player, messages) -> {
            ListTag list = new ListTag();
            messages.forEach(m -> list.add(StringTag.valueOf(Component.Serializer.toJson(m, registries))));
            notices.put(player.toString(), list);
        });
        tag.put("notices", notices);
        return tag;
    }

    /** Reads data written by {@link #save}. Used when the world loads, and by tests. */
    public static LinkStore fromTag(CompoundTag tag, HolderLookup.Provider registries) {
        LinkStore store = new LinkStore();
        CompoundTag players = tag.getCompound("links");
        for (String key : players.getAllKeys()) {
            UUID player = parseUuid(key);
            if (player == null) {
                continue;
            }
            for (Tag t : players.getList(key, Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) t;
                Optional<Melody> melody = Melody.parse(entry.getString("melody"));
                if (entry.hasUUID("entity") && melody.isPresent()) {
                    store.links.computeIfAbsent(player, k -> new ArrayList<>()).add(new Link(entry.getUUID("entity"), melody.get()));
                    store.linkedBy.put(entry.getUUID("entity"), player);
                }
            }
        }
        CompoundTag notices = tag.getCompound("notices");
        for (String key : notices.getAllKeys()) {
            UUID player = parseUuid(key);
            if (player == null) {
                continue;
            }
            for (Tag t : notices.getList(key, Tag.TAG_STRING)) {
                Component message = Component.Serializer.fromJson(t.getAsString(), registries);
                if (message != null) {
                    store.pendingNotices.computeIfAbsent(player, k -> new ArrayList<>()).add(message);
                }
            }
        }
        return store;
    }

    private static UUID parseUuid(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

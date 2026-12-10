package io.github.kio7po.familiarsongs.notice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** World data: messages waiting for players who were offline when they were sent. */
public final class NoticeStore extends SavedData {
    private static final String NAME = "familiarsongs_notices";
    private static final Factory<NoticeStore> FACTORY = new Factory<>(NoticeStore::new, NoticeStore::fromTag, null);

    private final Map<UUID, List<Component>> pending = new HashMap<>();

    /** Returns the world's store, creating it if missing. */
    public static NoticeStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Queues a message for the player. */
    public void add(UUID player, Component message) {
        pending.computeIfAbsent(player, k -> new ArrayList<>()).add(message);
        setDirty();
    }

    /** Returns and clears the player's queued messages, oldest first. */
    public List<Component> take(UUID player) {
        List<Component> messages = pending.remove(player);
        if (messages == null) {
            return List.of();
        }
        setDirty();
        return messages;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag players = new CompoundTag();
        pending.forEach((player, messages) -> {
            ListTag list = new ListTag();
            messages.forEach(m -> list.add(StringTag.valueOf(Component.Serializer.toJson(m, registries))));
            players.put(player.toString(), list);
        });
        tag.put("notices", players);
        return tag;
    }

    /** Reads data written by {@link #save}. Used when the world loads, and by tests. */
    public static NoticeStore fromTag(CompoundTag tag, HolderLookup.Provider registries) {
        NoticeStore store = new NoticeStore();
        CompoundTag players = tag.getCompound("notices");
        for (String key : players.getAllKeys()) {
            UUID player;
            try {
                player = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                continue;
            }
            for (Tag t : players.getList(key, Tag.TAG_STRING)) {
                Component message = Component.Serializer.fromJson(t.getAsString(), registries);
                if (message != null) {
                    store.pending.computeIfAbsent(player, k -> new ArrayList<>()).add(message);
                }
            }
        }
        return store;
    }
}

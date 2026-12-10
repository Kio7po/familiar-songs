package io.github.kio7po.familiarsongs.link;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.summon.SummonCheck;
import io.github.kio7po.familiarsongs.summon.SummonResult;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;

/**
 * Link rules (spec §5): who can link what, limits, unique melodies, unlinking,
 * summoning by melody, and what happens when a linked entity dies or changes owner.
 * <p>
 * Every linked entity is also tracked in {@link TrackedEntityStore}, so it can be found while unloaded.
 * The two stores are kept in sync here.
 */
public final class LinkService {
    private LinkService() {
    }

    /** Registers the death and login listeners. */
    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> onDeath(entity));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> deliverNotices(handler.getPlayer()));
    }

    /**
     * Checks whether the player can start linking this entity, before any melody is played (spec §4, §5).
     * Returns {@link LinkResult#OK} or the reason it cannot.
     */
    public static LinkResult canLink(ServerPlayer player, Entity entity) {
        UUID owner = entity instanceof OwnableEntity ownable ? ownable.getOwnerUUID() : null;
        if (owner == null || !entity.isAlive()) {
            return LinkResult.NOT_LINKABLE;
        }
        if (!owner.equals(player.getUUID())) {
            return LinkResult.NOT_YOUR_PET;
        }
        LinkStore store = LinkStore.get(player.server);
        boolean linkedByThisPlayer = store.findByEntity(entity.getUUID())
                .filter(o -> o.player().equals(player.getUUID())).isPresent();
        if (linkedByThisPlayer) {
            return LinkResult.ALREADY_LINKED;
        }
        if (store.links(player.getUUID()).size() >= FsConfig.MAX_LINKS.get()) {
            return LinkResult.LIMIT_REACHED;
        }
        return LinkResult.OK;
    }

    /**
     * Checks a new melody for this player: it must have the configured length, and
     * {@link LinkResult#MELODY_IN_USE} means another link uses it (the player must confirm the replacement).
     */
    public static LinkResult checkMelody(ServerPlayer player, Melody melody) {
        if (melody.length() != FsConfig.MELODY_LENGTH.get()) {
            return LinkResult.WRONG_LENGTH;
        }
        if (LinkStore.get(player.server).find(player.getUUID(), melody).isPresent()) {
            return LinkResult.MELODY_IN_USE;
        }
        return LinkResult.OK;
    }

    /**
     * Links the entity to the melody, checking every rule again (the server never trusts earlier checks).
     * If the melody is in use, the old link is replaced only when {@code replaceConfirmed} is true.
     * If the entity was linked by a previous owner, that link is removed.
     */
    public static LinkResult link(ServerPlayer player, Entity entity, Melody melody, boolean replaceConfirmed) {
        LinkResult canLink = canLink(player, entity);
        if (canLink != LinkResult.OK) {
            return canLink;
        }
        LinkResult melodyCheck = checkMelody(player, melody);
        if (melodyCheck == LinkResult.WRONG_LENGTH || melodyCheck == LinkResult.MELODY_IN_USE && !replaceConfirmed) {
            return melodyCheck;
        }
        MinecraftServer server = player.server;
        LinkStore store = LinkStore.get(server);
        boolean replaced = melodyCheck == LinkResult.MELODY_IN_USE;
        if (replaced) {
            unlink(player, melody);
        }
        // canLink() passed, so a remaining link of this entity belongs to a previous owner.
        store.removeByEntity(entity.getUUID());

        store.add(player.getUUID(), new Link(entity.getUUID(), melody));
        TrackedEntityStore.get(server).put(entity.getUUID(), TrackedEntity.of(entity));
        return replaced ? LinkResult.REPLACED : LinkResult.OK;
    }

    /** Removes the player's link with this melody and stops tracking its entity. Returns the removed link. */
    public static Optional<Link> unlink(ServerPlayer player, Melody melody) {
        Optional<Link> removed = LinkStore.get(player.server).remove(player.getUUID(), melody);
        removed.ifPresent(link -> TrackedEntityStore.get(player.server).remove(link.entity()));
        return removed;
    }

    /**
     * Summons the entity linked to exactly this melody. Returns false (and does nothing) if no link matches.
     * If the player no longer owns the entity, the summon fails and the link is removed (spec §13).
     */
    public static boolean summon(ServerPlayer player, Melody melody, Consumer<SummonResult> callback) {
        Optional<Link> link = LinkStore.get(player.server).find(player.getUUID(), melody);
        if (link.isEmpty()) {
            return false;
        }
        SummonCheck ownership = entity -> isOwner(player, entity) ? Optional.empty() : Optional.of(SummonResult.NOT_OWNER);
        SummonService.summon(player, link.get().entity(), ownership, result -> {
            if (result == SummonResult.NOT_OWNER) {
                unlink(player, melody);
            }
            callback.accept(result);
        });
        return true;
    }

    /** Name to show for a linked entity: custom name, or its type. Works while the entity is unloaded. */
    public static Component displayName(MinecraftServer server, UUID entity) {
        TrackedEntity tracked = TrackedEntityStore.get(server).get(entity);
        return tracked != null ? tracked.displayName() : Component.literal(entity.toString());
    }

    private static boolean isOwner(ServerPlayer player, Entity entity) {
        return entity instanceof OwnableEntity ownable && player.getUUID().equals(ownable.getOwnerUUID());
    }

    /** A linked entity died: free the slot and tell its player, now or at next login (spec §5). */
    private static void onDeath(Entity entity) {
        if (entity.getServer() == null) {
            return;
        }
        MinecraftServer server = entity.getServer();
        LinkStore store = LinkStore.get(server);
        store.removeByEntity(entity.getUUID()).ifPresent(owned -> {
            TrackedEntityStore.get(server).remove(entity.getUUID());
            Component message = Component.translatable("familiarsongs.link.died", TrackedEntity.of(entity).displayName());
            ServerPlayer player = server.getPlayerList().getPlayer(owned.player());
            if (player != null) {
                player.sendSystemMessage(message);
            } else {
                store.addNotice(owned.player(), message);
            }
        });
    }

    /** Sends the messages queued while the player was offline. */
    private static void deliverNotices(ServerPlayer player) {
        LinkStore.get(player.server).takeNotices(player.getUUID()).forEach(player::sendSystemMessage);
    }
}

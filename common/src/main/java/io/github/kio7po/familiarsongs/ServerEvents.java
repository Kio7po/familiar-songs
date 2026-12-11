package io.github.kio7po.familiarsongs;

import com.mojang.brigadier.CommandDispatcher;
import io.github.kio7po.familiarsongs.command.FsCommands;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.minigame.JinglePlayer;
import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import io.github.kio7po.familiarsongs.notice.Notices;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.EntityTracker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * The server events the mod reacts to. Each loader forwards its own events here and does nothing else,
 * so what runs on each event, and in which order, is defined once for both loaders.
 */
public final class ServerEvents {
    private ServerEvents() {
    }

    /** An entity was added to a server level (loaded with its chunk, spawned, or arrived from another dimension). */
    public static void onEntityLoad(Entity entity) {
        EntityTracker.onEntityLoad(entity);
    }

    /** An entity was removed from a server level, for any reason; {@link Entity#getRemovalReason()} says which. */
    public static void onEntityUnload(Entity entity) {
        EntityTracker.onEntityUnload(entity);
    }

    /** End of a server tick. */
    public static void onServerTick(MinecraftServer server) {
        EntityTracker.onServerTick(server);
        SummonService.onServerTick(server);
        SummonMinigame.onServerTick(server);
        JinglePlayer.onServerTick(server);
    }

    public static void onServerStopping() {
        SummonService.onServerStopping();
        SummonMinigame.onServerStopping();
        JinglePlayer.onServerStopping();
    }

    /** A living entity died (after any cancellation by other mods, e.g. totems). */
    public static void onLivingDeath(LivingEntity entity) {
        LinkService.onDeath(entity);
    }

    public static void onPlayerJoin(ServerPlayer player) {
        Notices.onPlayerJoin(player);
    }

    public static void onPlayerLeave(ServerPlayer player) {
        SummonMinigame.onPlayerLeave(player);
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        FsCommands.register(dispatcher);
    }
}

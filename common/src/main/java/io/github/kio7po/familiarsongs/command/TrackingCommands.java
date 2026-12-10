package io.github.kio7po.familiarsongs.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.EntityTracker;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Debug subcommands for tracking entities and summoning them.
 */
final class TrackingCommands {
    private TrackingCommands() {
    }

    /** Adds {@code track}, {@code untrack}, {@code list} and {@code summon} to the debug node. */
    static void addTo(LiteralArgumentBuilder<CommandSourceStack> debug) {
        debug.then(literal("track")
                        .then(argument("target", EntityArgument.entity()).executes(TrackingCommands::track)))
                .then(literal("untrack")
                        .then(argument("uuid", UuidArgument.uuid()).executes(TrackingCommands::untrack)))
                .then(literal("list").executes(TrackingCommands::list))
                .then(literal("summon")
                        .then(argument("uuid", UuidArgument.uuid())
                                .executes(ctx -> summon(ctx, ctx.getSource().getPlayerOrException()))
                                .then(argument("player", EntityArgument.player())
                                        .executes(ctx -> summon(ctx, EntityArgument.getPlayer(ctx, "player"))))));
    }

    /** Starts tracking the target entity at its current location. Players are rejected. */
    private static int track(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(ctx, "target");
        if (entity instanceof ServerPlayer) {
            ctx.getSource().sendFailure(Component.translatable("familiarsongs.command.track.player"));
            return 0;
        }
        TrackedEntityStore.get(ctx.getSource().getServer()).put(entity.getUUID(), TrackedEntity.of(entity));
        ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.track.ok",
                entity.getDisplayName(), Component.literal(entity.getUUID().toString())), true);
        return 1;
    }

    /** Stops tracking the entity with the given UUID. */
    private static int untrack(CommandContext<CommandSourceStack> ctx) {
        UUID uuid = UuidArgument.getUuid(ctx, "uuid");
        boolean removed = TrackedEntityStore.get(ctx.getSource().getServer()).remove(uuid);
        if (!removed) {
            ctx.getSource().sendFailure(Component.translatable("familiarsongs.command.not_tracked"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.untrack.ok",
                Component.literal(uuid.toString())), true);
        return 1;
    }

    /** Lists tracked entities with their last known location and whether they are loaded. */
    private static int list(CommandContext<CommandSourceStack> ctx) {
        var server = ctx.getSource().getServer();
        var all = TrackedEntityStore.get(server).all();
        ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.list.header", all.size()), false);
        all.forEach((uuid, info) -> {
            var loc = info.location();
            boolean loaded = EntityTracker.findLoaded(server, uuid) != null;
            ctx.getSource().sendSuccess(() -> Component.literal(" - " + uuid + " @ " + loc.dimension().location()
                    + " " + loc.pos().toShortString() + (loaded ? " [loaded]" : " [unloaded]")), false);
        });
        return all.size();
    }

    /** Summons the entity to the player. The feedback is sent when the summon finishes, possibly ticks later. */
    private static int summon(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        UUID uuid = UuidArgument.getUuid(ctx, "uuid");
        CommandSourceStack source = ctx.getSource();
        Component name = Component.literal(uuid.toString());
        SummonService.summon(player, uuid, result -> {
            if (result.isSuccess()) {
                source.sendSuccess(() -> result.message(name), true);
            } else {
                source.sendFailure(result.message(name));
            }
        });
        return 1;
    }
}

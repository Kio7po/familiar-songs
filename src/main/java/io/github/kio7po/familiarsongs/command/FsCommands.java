package io.github.kio7po.familiarsongs.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.KnownLocation;
import io.github.kio7po.familiarsongs.tracking.LocationStore;
import io.github.kio7po.familiarsongs.tracking.LocationTracker;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Debug/admin commands (op level 2). Increment 1: tracking and summoning only.
 */
public final class FsCommands {
    private FsCommands() {
    }

    /** Registers the commands on the Fabric command callback. */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("familiarsongs")
                .requires(s -> s.hasPermission(2))
                .then(literal("debug")
                        .then(literal("track")
                                .then(argument("target", EntityArgument.entity()).executes(FsCommands::track)))
                        .then(literal("untrack")
                                .then(argument("uuid", UuidArgument.uuid()).executes(FsCommands::untrack)))
                        .then(literal("list").executes(FsCommands::list))
                        .then(literal("summon")
                                .then(argument("uuid", UuidArgument.uuid())
                                        .executes(ctx -> summon(ctx, ctx.getSource().getPlayerOrException()))
                                        .then(argument("player", EntityArgument.player())
                                                .executes(ctx -> summon(ctx, EntityArgument.getPlayer(ctx, "player"))))))));
    }

    /** Starts tracking the target entity at its current location. Players are rejected. */
    private static int track(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(ctx, "target");
        if (entity instanceof ServerPlayer) {
            ctx.getSource().sendFailure(Component.translatable("familiarsongs.command.track.player"));
            return 0;
        }
        LocationStore.get(ctx.getSource().getServer()).put(entity.getUUID(), KnownLocation.of(entity));
        ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.track.ok",
                entity.getDisplayName(), Component.literal(entity.getUUID().toString())), true);
        return 1;
    }

    private static int untrack(CommandContext<CommandSourceStack> ctx) {
        UUID uuid = UuidArgument.getUuid(ctx, "uuid");
        boolean removed = LocationStore.get(ctx.getSource().getServer()).remove(uuid);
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
        var all = LocationStore.get(server).all();
        ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.list.header", all.size()), false);
        all.forEach((uuid, loc) -> {
            boolean loaded = LocationTracker.findLoaded(server, uuid) != null;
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

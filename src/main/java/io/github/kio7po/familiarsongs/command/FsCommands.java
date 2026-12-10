package io.github.kio7po.familiarsongs.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import io.github.kio7po.familiarsongs.tracking.EntityTracker;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
                                                .executes(ctx -> summon(ctx, EntityArgument.getPlayer(ctx, "player"))))))
                        .then(literal("link")
                                .then(argument("target", EntityArgument.entity())
                                        .then(argument("melody", StringArgumentType.word())
                                                .executes(ctx -> link(ctx, false))
                                                .then(literal("replace").executes(ctx -> link(ctx, true))))))
                        .then(literal("unlink")
                                .then(argument("melody", StringArgumentType.word()).executes(FsCommands::unlink)))
                        .then(literal("links").executes(FsCommands::links))
                        .then(literal("play")
                                .then(argument("melody", StringArgumentType.word()).executes(FsCommands::play)))));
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

    /** Parses the melody argument; if it is invalid, tells the sender and returns empty. */
    private static Optional<Melody> parseMelody(CommandContext<CommandSourceStack> ctx) {
        Optional<Melody> melody = Melody.parse(StringArgumentType.getString(ctx, "melody"));
        if (melody.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("familiarsongs.command.invalid_melody"));
        }
        return melody;
    }

    /** Links the target entity to the melody as the player running the command, replacing a link if confirmed. */
    private static int link(CommandContext<CommandSourceStack> ctx, boolean replace) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Entity entity = EntityArgument.getEntity(ctx, "target");
        Optional<Melody> parsed = parseMelody(ctx);
        if (parsed.isEmpty()) {
            return 0;
        }
        Melody melody = parsed.get();
        MinecraftServer server = ctx.getSource().getServer();
        Optional<Component> oldName = LinkStore.get(server).find(player.getUUID(), melody)
                .map(l -> LinkService.displayName(server, l.entity()));
        Component name = entity.getDisplayName();

        LinkResult result = LinkService.link(player, entity, melody, replace);
        switch (result) {
            case OK -> ctx.getSource().sendSuccess(
                    () -> result.message(name, Component.literal(melody.toString())), true);
            case REPLACED -> ctx.getSource().sendSuccess(
                    () -> result.message(name, Component.literal(melody.toString()), oldName.orElseThrow()), true);
            case MELODY_IN_USE -> {
                ctx.getSource().sendFailure(result.message(oldName.orElseThrow()));
                ctx.getSource().sendFailure(Component.translatable("familiarsongs.command.link.confirm_hint"));
            }
            case LIMIT_REACHED -> ctx.getSource().sendFailure(result.message(FsConfig.MAX_LINKS.get()));
            case WRONG_LENGTH -> ctx.getSource().sendFailure(result.message(FsConfig.MELODY_LENGTH.get()));
            case NOT_LINKABLE, NOT_YOUR_PET, ALREADY_LINKED -> ctx.getSource().sendFailure(result.message(name));
        }
        return result.isSuccess() ? 1 : 0;
    }

    /** Removes the player's link with the melody. */
    private static int unlink(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<Melody> parsed = parseMelody(ctx);
        if (parsed.isEmpty()) {
            return 0;
        }
        Melody melody = parsed.get();
        MinecraftServer server = ctx.getSource().getServer();
        Optional<Component> name = LinkStore.get(server).find(player.getUUID(), melody)
                .map(l -> LinkService.displayName(server, l.entity()));
        if (LinkService.unlink(player, melody).isEmpty()) {
            ctx.getSource().sendFailure(
                    Component.translatable("familiarsongs.command.no_match", Component.literal(melody.toString())));
            return 0;
        }
        ctx.getSource().sendSuccess(
                () -> Component.translatable("familiarsongs.link.unlinked", name.orElseThrow()), true);
        return 1;
    }

    /** Lists the player's links with their melodies. */
    private static int links(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();
        List<Link> links = LinkStore.get(server).links(player.getUUID());
        ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.links.header",
                player.getDisplayName(), links.size(), FsConfig.MAX_LINKS.get()), false);
        for (Link link : links) {
            ctx.getSource().sendSuccess(() -> Component.translatable("familiarsongs.command.links.entry",
                    link.melody().toString(), LinkService.displayName(server, link.entity())), false);
        }
        return links.size();
    }

    /** Summons the entity linked to the melody to the player. The feedback is sent when the summon finishes. */
    private static int play(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<Melody> parsed = parseMelody(ctx);
        if (parsed.isEmpty()) {
            return 0;
        }
        Melody melody = parsed.get();
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        // The link can be removed during the summon, so the name is read now.
        Optional<Component> name = LinkStore.get(server).find(player.getUUID(), melody)
                .map(l -> LinkService.displayName(server, l.entity()));
        boolean started = name.isPresent() && LinkService.summon(player, melody, result -> {
            if (result.isSuccess()) {
                source.sendSuccess(() -> result.message(name.get()), true);
            } else {
                source.sendFailure(result.message(name.get()));
            }
        });
        if (!started) {
            source.sendFailure(
                    Component.translatable("familiarsongs.command.no_match", Component.literal(melody.toString())));
            return 0;
        }
        return 1;
    }
}

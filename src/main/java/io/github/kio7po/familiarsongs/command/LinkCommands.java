package io.github.kio7po.familiarsongs.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.link.Note;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Debug subcommands for linking entities to melodies and playing those melodies.
 */
final class LinkCommands {
    private LinkCommands() {
    }

    /** Adds {@code link}, {@code unlink}, {@code links} and {@code play} to the debug node. */
    static void addTo(LiteralArgumentBuilder<CommandSourceStack> debug) {
        debug.then(literal("link")
                        .then(argument("target", EntityArgument.entity())
                                .then(argument("melody", StringArgumentType.word())
                                        .executes(ctx -> link(ctx, false))
                                        .then(literal("replace").executes(ctx -> link(ctx, true))))))
                .then(literal("unlink")
                        .then(argument("melody", StringArgumentType.word()).executes(LinkCommands::unlink)))
                .then(literal("links").executes(LinkCommands::links))
                .then(literal("play")
                        .then(argument("melody", StringArgumentType.word()).executes(LinkCommands::play)));
    }

    /** Parses the melody argument; if it is invalid, tells the sender the valid characters and returns empty. */
    private static Optional<Melody> parseMelody(CommandContext<CommandSourceStack> ctx) {
        Optional<Melody> melody = Melody.parse(StringArgumentType.getString(ctx, "melody"));
        if (melody.isEmpty()) {
            String validNotes = Arrays.stream(Note.values())
                    .map(n -> n.digit() + " = " + n.name())
                    .collect(Collectors.joining(", "));
            ctx.getSource().sendFailure(
                    Component.translatable("familiarsongs.command.invalid_melody", Component.literal(validNotes)));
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

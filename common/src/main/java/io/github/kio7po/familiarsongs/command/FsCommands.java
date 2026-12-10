package io.github.kio7po.familiarsongs.command;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;

/**
 * Root of the debug/admin commands (op level 2). Each module adds its own subcommands under {@code debug}.
 */
public final class FsCommands {
    private FsCommands() {
    }

    /** Adds the {@code /familiarsongs} command tree to the dispatcher. */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var debug = literal("debug");
        TrackingCommands.addTo(debug);
        LinkCommands.addTo(debug);
        dispatcher.register(literal("familiarsongs")
                .requires(s -> s.hasPermission(2))
                .then(debug));
    }
}

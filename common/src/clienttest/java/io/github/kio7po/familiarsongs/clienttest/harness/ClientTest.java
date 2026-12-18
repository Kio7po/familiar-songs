package io.github.kio7po.familiarsongs.clienttest.harness;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.server.MinecraftServer;

/**
 * A client test: a named list of steps, run one after another on the client's ticks.
 * A step that throws fails the test; the runner then goes on with the next test.
 */
public final class ClientTest {
    private final String name;
    private final List<Step> steps = new ArrayList<>();

    private ClientTest(String name) {
        this.name = name;
    }

    public static ClientTest named(String name) {
        return new ClientTest(name);
    }

    /** Runs an action (or a check) in one tick. */
    public ClientTest run(Consumer<TestContext> action) {
        steps.add(new Step("run", ctx -> {
            action.accept(ctx);
            return true;
        }));
        return this;
    }

    /** Lets the game run for this many ticks, e.g. so a screen change takes effect. */
    public ClientTest waitTicks(int ticks) {
        int[] left = {ticks};
        steps.add(new Step("wait " + ticks + " ticks", ctx -> --left[0] <= 0));
        return this;
    }

    /** Waits until the condition holds; the test times out if it never does. */
    public ClientTest waitUntil(String what, Predicate<TestContext> condition) {
        steps.add(new Step("wait until " + what, condition::test));
        return this;
    }

    /** Runs an action on the integrated server's thread and waits until it has run. */
    public ClientTest onServer(Consumer<MinecraftServer> action) {
        CompletableFuture<?>[] done = {null};
        steps.add(new Step("run on the server", ctx -> {
            if (done[0] == null) {
                MinecraftServer server = ctx.minecraft().getSingleplayerServer();
                if (server == null) {
                    throw new AssertionError("no integrated server");
                }
                done[0] = server.submit(() -> action.accept(server));
            }
            if (!done[0].isDone()) {
                return false;
            }
            done[0].join();
            return true;
        }));
        return this;
    }

    public String name() {
        return name;
    }

    List<Step> steps() {
        return steps;
    }

    /** One step: called on each tick until it returns true. */
    record Step(String description, Predicate<TestContext> tick) {
    }
}

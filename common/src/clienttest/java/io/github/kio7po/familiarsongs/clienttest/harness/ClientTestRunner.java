package io.github.kio7po.familiarsongs.clienttest.harness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.apache.logging.log4j.LogManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs client tests in a real client. The loader calls {@link #tick} at the end of every client tick.
 * <p>
 * It skips the first-launch screens, creates a fresh flat creative world (or fails the run if that takes more than
 * {@link #STARTUP_TIMEOUT_TICKS}), runs the tests one after another,
 * logs a summary and writes it to {@code clienttest-report.txt} in the game directory. Then it closes the game
 * normally if every test passed, or stops the process with exit code 1 if any failed, so the launching task fails.
 */
public final class ClientTestRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger("ClientTests");
    private static final String WORLD = "clienttest";
    /** Ticks a test may take before it fails as timed out. */
    private static final int TEST_TIMEOUT_TICKS = 1200;
    /** Ticks the game may take to load and open the test world (loose: about 5 minutes) before the run fails. */
    static final int STARTUP_TIMEOUT_TICKS = 6000;
    /** Ticks to let the world settle after it opens. */
    private static final int SETTLE_TICKS = 20;

    private enum Phase { STARTING, OPENING_WORLD, SETTLING, RUNNING, DONE }

    private final List<ClientTest> tests;
    private final List<String> results = new ArrayList<>();
    private Phase phase = Phase.STARTING;
    private int settleTicks;
    private int startupTicks;
    private int testIndex = -1;
    private TestContext context;
    private int stepIndex;
    private int testTicks;
    private int failed;

    public ClientTestRunner(List<ClientTest> tests) {
        this.tests = List.copyOf(tests);
    }

    public void tick(Minecraft minecraft) {
        if (phase != Phase.RUNNING && phase != Phase.DONE && ++startupTicks > STARTUP_TIMEOUT_TICKS) {
            failed++;
            String result = "FAIL startup: the test world did not open within " + STARTUP_TIMEOUT_TICKS + " ticks (" + phase + ")";
            LOGGER.error(result);
            results.add(result);
            finish(minecraft);
            return;
        }
        switch (phase) {
            case STARTING -> start(minecraft);
            case OPENING_WORLD -> {
                if (minecraft.level != null && minecraft.player != null && minecraft.screen == null) {
                    phase = Phase.SETTLING;
                }
            }
            case SETTLING -> {
                if (++settleTicks >= SETTLE_TICKS) {
                    phase = Phase.RUNNING;
                }
            }
            case RUNNING -> runTests(minecraft);
            case DONE -> { }
        }
    }

    /** Once the game has loaded: skips the first-launch screens and creates a fresh world. */
    private void start(Minecraft minecraft) {
        if (minecraft.getOverlay() != null || minecraft.screen == null) {
            return;
        }
        minecraft.options.onboardAccessibility = false;
        minecraft.options.pauseOnLostFocus = false;
        minecraft.options.save();
        deleteWorld(minecraft.getLevelSource().getBaseDir().resolve(WORLD));
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(0, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(),
                new TitleScreen());
        phase = Phase.OPENING_WORLD;
    }

    private void runTests(Minecraft minecraft) {
        if (context == null && !nextTest(minecraft)) {
            finish(minecraft);
            return;
        }
        ClientTest test = tests.get(testIndex);
        List<ClientTest.Step> steps = test.steps();
        try {
            if (++testTicks > TEST_TIMEOUT_TICKS) {
                throw new AssertionError("timed out at step " + (stepIndex + 1) + " (" + steps.get(stepIndex).description() + ")");
            }
            if (steps.get(stepIndex).tick().test(context)) {
                stepIndex++;
            }
            if (stepIndex == steps.size()) {
                endTest(minecraft, "PASS " + test.name());
            }
        } catch (Throwable t) {
            failed++;
            LOGGER.error("Client test failed: {}", test.name(), t);
            endTest(minecraft, "FAIL " + test.name() + ": " + t);
        }
    }

    private boolean nextTest(Minecraft minecraft) {
        if (++testIndex >= tests.size()) {
            return false;
        }
        context = new TestContext(minecraft, tests.get(testIndex).name());
        stepIndex = 0;
        testTicks = 0;
        return true;
    }

    private void endTest(Minecraft minecraft, String result) {
        results.add(result);
        LOGGER.info(result);
        context = null;
        minecraft.setScreen(null);
        KeyMapping.releaseAll();
    }

    private void finish(Minecraft minecraft) {
        phase = Phase.DONE;
        String summary = testIndex < 0 ? "No client test ran"
                : (tests.size() - failed) + " of " + tests.size() + " client tests passed";
        List<String> report = new ArrayList<>(results);
        report.add(summary);
        try {
            Files.write(minecraft.gameDirectory.toPath().resolve("clienttest-report.txt"), report);
        } catch (IOException e) {
            LOGGER.error("Cannot write the client test report", e);
        }
        if (failed == 0) {
            LOGGER.info(summary);
            minecraft.stop();
        } else {
            LOGGER.error(summary);
            LogManager.shutdown();
            Runtime.getRuntime().halt(1);
        }
    }

    private static void deleteWorld(Path world) {
        if (!Files.exists(world)) {
            return;
        }
        try (Stream<Path> files = Files.walk(world)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot delete the previous test world " + world, e);
        }
    }
}

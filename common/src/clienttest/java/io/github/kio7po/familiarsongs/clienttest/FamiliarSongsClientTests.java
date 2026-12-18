package io.github.kio7po.familiarsongs.clienttest;

import io.github.kio7po.familiarsongs.clienttest.harness.ClientTest;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTestRunner;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.screens.Screen;

/** The mod's client tests. Each loader's test mod creates the runner when the client test run asks for it. */
public final class FamiliarSongsClientTests {
    /** Set by the {@code runClientTest} tasks; without it the test mod does nothing. */
    public static final String ENABLED_PROPERTY = "familiarsongs.clienttest";

    private FamiliarSongsClientTests() {
    }

    /** @param configScreen the loader's config screen for the mod, as its mod list opens it (see {@link ConfigClientTests}) */
    public static List<ClientTest> all(UnaryOperator<Screen> configScreen) {
        List<ClientTest> tests = new ArrayList<>(BookClientTests.all());
        tests.addAll(OcarinaClientTests.all());
        tests.addAll(ConfigClientTests.all(configScreen));
        return tests;
    }

    /** A runner for every test, or null if this is not a client test run. */
    public static ClientTestRunner runner(UnaryOperator<Screen> configScreen) {
        return Boolean.getBoolean(ENABLED_PROPERTY) ? new ClientTestRunner(all(configScreen)) : null;
    }
}

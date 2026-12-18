package io.github.kio7po.familiarsongs.clienttest;

import io.github.kio7po.familiarsongs.clienttest.harness.ClientTest;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTestRunner;
import java.util.ArrayList;
import java.util.List;

/** The mod's client tests. Each loader's test mod creates the runner when the client test run asks for it. */
public final class FamiliarSongsClientTests {
    /** Set by the {@code runClientTest} tasks; without it the test mod does nothing. */
    public static final String ENABLED_PROPERTY = "familiarsongs.clienttest";

    private FamiliarSongsClientTests() {
    }

    public static List<ClientTest> all() {
        List<ClientTest> tests = new ArrayList<>(BookClientTests.all());
        tests.addAll(OcarinaClientTests.all());
        return tests;
    }

    /** A runner for every test, or null if this is not a client test run. */
    public static ClientTestRunner runner() {
        return Boolean.getBoolean(ENABLED_PROPERTY) ? new ClientTestRunner(all()) : null;
    }
}

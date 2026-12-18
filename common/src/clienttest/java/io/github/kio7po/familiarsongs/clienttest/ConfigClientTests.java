package io.github.kio7po.familiarsongs.clienttest;

import static io.github.kio7po.familiarsongs.clienttest.harness.TestContext.assertEquals;
import static io.github.kio7po.familiarsongs.clienttest.harness.TestContext.assertTrue;

import io.github.kio7po.familiarsongs.clienttest.harness.ClientTest;
import io.github.kio7po.familiarsongs.clienttest.harness.TestContext;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/** The config screen, opened the way the loader's mod list opens it. */
final class ConfigClientTests {
    private ConfigClientTests() {
    }

    /**
     * @param configScreen the loader's config screen for the mod, given the screen to return to; null if the loader
     *                     has none registered
     */
    static List<ClientTest> all(UnaryOperator<Screen> configScreen) {
        return List.of(ClientTest.named("config screen: the mod list opens it, with the client and server settings")
                .run(TestContext::closeScreen)
                .run(ctx -> {
                    Screen screen = configScreen.apply(null);
                    assertTrue(screen != null, "no config screen registered");
                    ctx.minecraft().setScreen(screen);
                })
                .waitTicks(2)
                .run(ctx -> {
                    assertEquals("Familiar Songs Configuration", ctx.minecraft().screen.getTitle().getString(), "screen title");
                    // In a singleplayer world both configs are loaded and can be edited.
                    assertActive(ctx.widget("Client Settings..."));
                    assertActive(ctx.widget("Server Settings..."));
                    ctx.screenshot("open");
                }));
    }

    private static void assertActive(AbstractWidget widget) {
        assertTrue(widget.active, "\"" + widget.getMessage().getString() + "\" is disabled");
    }
}

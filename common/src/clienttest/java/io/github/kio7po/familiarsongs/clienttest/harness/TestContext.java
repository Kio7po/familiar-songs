package io.github.kio7po.familiarsongs.clienttest.harness;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

/** What a test step can do: look at the open screen, click its widgets, take screenshots, and assert. */
public final class TestContext {
    private final Minecraft minecraft;
    private final String testName;

    TestContext(Minecraft minecraft, String testName) {
        this.minecraft = minecraft;
        this.testName = testName;
    }

    public Minecraft minecraft() {
        return minecraft;
    }

    /** The open screen, which must be of this type. */
    public <T extends Screen> T screen(Class<T> type) {
        Screen screen = minecraft.screen;
        if (!type.isInstance(screen)) {
            throw new AssertionError("Expected a " + type.getSimpleName() + " to be open, but it is "
                    + (screen == null ? "no screen" : screen.getClass().getSimpleName()));
        }
        return type.cast(screen);
    }

    public void closeScreen() {
        minecraft.setScreen(null);
    }

    /**
     * The visible widgets of the open screen, in the order the screen added them, including those inside containers
     * (e.g. the buttons in a list's entries), each after its container.
     */
    public List<AbstractWidget> widgets() {
        Screen screen = minecraft.screen;
        List<AbstractWidget> found = new ArrayList<>();
        if (screen != null) {
            collectWidgets(screen.children(), found);
        }
        return found;
    }

    private static void collectWidgets(List<? extends GuiEventListener> listeners, List<AbstractWidget> found) {
        for (GuiEventListener listener : listeners) {
            if (listener instanceof AbstractWidget widget) {
                if (!widget.visible) {
                    continue;
                }
                found.add(widget);
            }
            if (listener instanceof ContainerEventHandler container) {
                collectWidgets(container.children(), found);
            }
        }
    }

    /** The only visible widget whose message is this text. */
    public AbstractWidget widget(String text) {
        List<AbstractWidget> found = widgets().stream().filter(w -> w.getMessage().getString().equals(text)).toList();
        if (found.size() != 1) {
            throw new AssertionError("Expected one visible widget \"" + text + "\", found " + found.size());
        }
        return found.get(0);
    }

    /** The visible widgets of this type. */
    public <T extends AbstractWidget> List<T> widgets(Class<T> type) {
        return widgets().stream().filter(type::isInstance).map(type::cast).toList();
    }

    /** Clicks the centre of a widget through the screen, as a mouse click would. */
    public void click(AbstractWidget widget) {
        Screen screen = Objects.requireNonNull(minecraft.screen, "no screen open");
        double x = widget.getX() + widget.getWidth() / 2.0;
        double y = widget.getY() + widget.getHeight() / 2.0;
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    /** Presses and releases a key in the open screen, as typing it would (without the character it types). */
    public void pressKey(int keyCode) {
        Screen screen = Objects.requireNonNull(minecraft.screen, "no screen open");
        screen.keyPressed(keyCode, 0, 0);
        screen.keyReleased(keyCode, 0, 0);
    }

    /** Presses and releases the keyboard key a key mapping is bound to, in the open screen. */
    public void pressKey(KeyMapping mapping) {
        pressKey(keyOf(mapping).getValue());
    }

    /**
     * Clicks a key mapping in the game (no screen open), e.g. the use key for a right-click: the game handles it on
     * its next tick, as a real click.
     */
    public void click(KeyMapping mapping) {
        KeyMapping.click(keyOf(mapping));
    }

    /** Holds a key mapping down, or lets it go (e.g. sneak). The runner releases every key mapping after each test. */
    public void hold(KeyMapping mapping, boolean down) {
        mapping.setDown(down);
    }

    /** The key a mapping is bound to. KeyMapping has no public getter for it; its saved name is public. */
    private static InputConstants.Key keyOf(KeyMapping mapping) {
        return InputConstants.getKey(mapping.saveString());
    }

    /** Saves a screenshot in the game directory's {@code screenshots} folder. */
    public void screenshot(String name) {
        String file = "clienttest_" + testName.replaceAll("[^A-Za-z0-9]+", "_") + "_" + name + ".png";
        Screenshot.grab(minecraft.gameDirectory, file, minecraft.getMainRenderTarget(), message -> { });
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertEquals(Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }
}

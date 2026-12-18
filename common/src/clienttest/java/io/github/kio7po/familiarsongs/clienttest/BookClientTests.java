package io.github.kio7po.familiarsongs.clienttest;

import static io.github.kio7po.familiarsongs.clienttest.harness.TestContext.assertEquals;
import static io.github.kio7po.familiarsongs.clienttest.harness.TestContext.assertTrue;

import io.github.kio7po.familiarsongs.book.BookEntry;
import io.github.kio7po.familiarsongs.client.MusicSheetBookScreen;
import io.github.kio7po.familiarsongs.client.OcarinaClient;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTest;
import io.github.kio7po.familiarsongs.clienttest.harness.TestContext;
import io.github.kio7po.familiarsongs.config.FsClientConfig.IndexStyle;
import io.github.kio7po.familiarsongs.config.FsClientConfig;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.link.Note;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

/** The music sheet book's index (increment 8), in both styles. Page numbers are counted from 1, as the book shows them. */
final class BookClientTests {
    private static final String[] TYPES = {"wolf", "cat", "horse", "parrot"};

    private BookClientTests() {
    }

    static List<ClientTest> all() {
        return List.of(
                openBook("grid: links and the back arrow", 30, IndexStyle.GRID)
                        .run(ctx -> assertLinksShown(ctx, 9))
                        .run(ctx -> clickLink(ctx, "Pet 03", 7))
                        .run(ctx -> ctx.click(ctx.widget("Back to index")))
                        .run(ctx -> assertEquals(1, page(ctx), "page after the back arrow"))
                        .run(ctx -> turnForward(ctx, 1))
                        .run(ctx -> assertLinksShown(ctx, 9))
                        .run(ctx -> clickLink(ctx, "Pet 18", 22))
                        .run(ctx -> ctx.screenshot("link_page")),
                openBook("list: links and the back arrow", 30, IndexStyle.LIST)
                        // The first index page has the title, so it holds one row less than the others.
                        .run(ctx -> assertLinksShown(ctx, 11))
                        .run(ctx -> clickLink(ctx, "Pet 03", 6))
                        .run(ctx -> ctx.click(ctx.widget("Back to index")))
                        .run(ctx -> turnForward(ctx, 1))
                        .run(ctx -> assertLinksShown(ctx, 12))
                        .run(ctx -> clickLink(ctx, "Pet 23", 26)),
                openBook("grid: 64 links take 8 index pages", 64, IndexStyle.GRID)
                        .run(ctx -> ctx.screenshot("index"))
                        .run(ctx -> turnForward(ctx, 7))
                        .run(ctx -> clickLink(ctx, "Pet 64", 72)),
                openBook("list: 64 links take 6 index pages", 64, IndexStyle.LIST)
                        .run(ctx -> ctx.screenshot("index"))
                        .run(ctx -> turnForward(ctx, 5))
                        .run(ctx -> clickLink(ctx, "Pet 64", 70)),
                openBook("one link: the index is still shown", 1, IndexStyle.GRID)
                        .run(ctx -> assertEquals(1, page(ctx), "opening page"))
                        .run(ctx -> clickLink(ctx, "Pet 01", 2)),
                openBook("keyboard: Tab reaches a link and Enter opens it", 30, IndexStyle.GRID)
                        .run(BookClientTests::openLinkWithKeyboard),
                openBook("empty book: no trash button and no page arrows", 0, IndexStyle.GRID)
                        .run(ctx -> assertTrue(ctx.widgets(ImageButton.class).isEmpty(), "the trash button is visible"))
                        .run(ctx -> assertTrue(ctx.widgets(PageButton.class).isEmpty(), "a page arrow is visible")));
    }

    /** Starts a test with the book open on its first page, with this many links and this index style. */
    private static ClientTest openBook(String name, int links, IndexStyle style) {
        return ClientTest.named(name)
                .run(ctx -> {
                    ctx.closeScreen();
                    FsClientConfig.INDEX_STYLE.set(style);
                    OcarinaClient.onOpenBook(links(links));
                })
                .waitTicks(2)
                .run(ctx -> ctx.screen(MusicSheetBookScreen.class));
    }

    /** Tabs to the first link of the index page, presses Enter, and checks that the link's page opened. */
    private static void openLinkWithKeyboard(TestContext ctx) {
        MusicSheetBookScreen screen = ctx.screen(MusicSheetBookScreen.class);
        for (int i = 0; i < 20 && !isLink(screen.getFocused()); i++) {
            ctx.pressKey(GLFW.GLFW_KEY_TAB);
        }
        assertTrue(isLink(screen.getFocused()), "Tab never reached a link");
        String name = ((AbstractWidget) screen.getFocused()).getMessage().getString();
        ctx.pressKey(GLFW.GLFW_KEY_ENTER);
        // 30 links in the grid: 4 index pages, then link n on page 4 + n.
        assertEquals(4 + Integer.parseInt(name.substring("Pet ".length())), page(ctx), "page opened by Enter on " + name);
    }

    private static boolean isLink(GuiEventListener listener) {
        return listener instanceof AbstractWidget widget && widget.getMessage().getString().startsWith("Pet ");
    }

    /** Checks how many links the open index page shows. */
    private static void assertLinksShown(TestContext ctx, int expected) {
        long shown = ctx.widgets().stream().filter(w -> w.getMessage().getString().startsWith("Pet ")).count();
        assertEquals((long) expected, shown, "links shown on index page " + page(ctx));
    }

    private static void clickLink(TestContext ctx, String name, int expectedPage) {
        ctx.click(ctx.widget(name));
        assertEquals(expectedPage, page(ctx), "page opened by " + name);
    }

    private static void turnForward(TestContext ctx, int times) {
        int start = page(ctx);
        for (int i = 0; i < times; i++) {
            // The forward arrow is the page arrow on the right.
            AbstractWidget forward = ctx.widgets(PageButton.class).stream().max(Comparator.comparingInt(AbstractWidget::getX))
                    .orElseThrow(() -> new AssertionError("no page arrow"));
            ctx.click(forward);
        }
        assertEquals(start + times, page(ctx), "page after turning " + times + " pages");
    }

    private static int page(TestContext ctx) {
        return ctx.screen(MusicSheetBookScreen.class).page() + 1;
    }

    /** Links named "Pet 01", "Pet 02"... of a few creature types, with their default look. */
    private static List<BookEntry> links(int count) {
        List<BookEntry> links = new ArrayList<>();
        Note[] notes = Note.values();
        for (int i = 0; i < count; i++) {
            List<Note> melody = new ArrayList<>();
            for (int j = 0; j < 6; j++) {
                melody.add(notes[(i + j * 3) % notes.length]);
            }
            links.add(new BookEntry(new Melody(melody), Component.literal(String.format("Pet %02d", i + 1)),
                    ResourceLocation.withDefaultNamespace(TYPES[i % TYPES.length]), Level.OVERWORLD,
                    Optional.of(new BlockPos(i * 100, 64, 0)), new CompoundTag()));
        }
        return links;
    }
}

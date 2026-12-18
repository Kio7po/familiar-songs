package io.github.kio7po.familiarsongs.clienttest;

import static io.github.kio7po.familiarsongs.clienttest.harness.TestContext.assertEquals;
import static io.github.kio7po.familiarsongs.clienttest.harness.TestContext.assertTrue;

import io.github.kio7po.familiarsongs.client.FsKeyMappings;
import io.github.kio7po.familiarsongs.client.MusicSheetBookScreen;
import io.github.kio7po.familiarsongs.client.OcarinaScreen;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTest;
import io.github.kio7po.familiarsongs.clienttest.harness.TestContext;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.link.Note;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** The ocarina in hand: starting the summon minigame, the ocarina screen, and opening the book (increments 3, 5 and 7). */
final class OcarinaClientTests {
    /** The ocarina screen's error animation (the staff shakes) lasts 350 ms; the screen stays open until it ends. */
    private static final long ERROR_ANIMATION_MILLIS = 350;
    /** Default melody length (server config): this many notes with no link matching end the minigame with an error. */
    private static final int MELODY_LENGTH = 6;

    private OcarinaClientTests() {
    }

    static List<ClientTest> all() {
        AtomicBoolean swung = new AtomicBoolean();
        AtomicLong lastNote = new AtomicLong();
        return List.of(
                withOcarina("summon minigame: right-click opens it without swinging the arm")
                        .run(ctx -> ctx.click(ctx.minecraft().options.keyUse))
                        .waitUntil("the ocarina screen opens", ctx -> {
                            assertNotSwinging(ctx);
                            return ctx.minecraft().screen instanceof OcarinaScreen;
                        })
                        .waitTicks(5)
                        .run(OcarinaClientTests::assertNotSwinging),
                withOcarina("book: sneak + right-click opens it and swings the arm")
                        .run(ctx -> ctx.hold(ctx.minecraft().options.keyShift, true))
                        .waitUntil("the player sneaks", ctx -> ctx.minecraft().player.isShiftKeyDown())
                        .waitTicks(5)
                        .run(ctx -> {
                            swung.set(false);
                            ctx.click(ctx.minecraft().options.keyUse);
                        })
                        .waitUntil("the book opens", ctx -> {
                            swung.compareAndSet(false, ctx.minecraft().player.swinging);
                            return ctx.minecraft().screen instanceof MusicSheetBookScreen;
                        })
                        .run(ctx -> assertTrue(swung.get(), "the arm did not swing")),
                withOcarina("summon minigame: a wrong melody closes the screen after its animation")
                        .run(ctx -> ctx.click(ctx.minecraft().options.keyUse))
                        .waitUntil("the ocarina screen opens", ctx -> ctx.minecraft().screen instanceof OcarinaScreen)
                        .run(ctx -> {
                            for (int i = 0; i < MELODY_LENGTH; i++) {
                                ctx.pressKey(FsKeyMappings.forNote(Note.values()[i % Note.values().length]));
                            }
                            lastNote.set(Util.getMillis());
                        })
                        .waitUntil("the ocarina screen closes", ctx -> !(ctx.minecraft().screen instanceof OcarinaScreen))
                        .run(ctx -> {
                            long open = Util.getMillis() - lastNote.get();
                            assertTrue(open >= ERROR_ANIMATION_MILLIS, "closed " + open + " ms after the last note, before the animation ended");
                            // Far below the inactivity timeout (30 s): it was the wrong melody that closed it.
                            assertTrue(open < 5000, "closed only " + open + " ms after the last note");
                        }),
                withOcarina("ocarina screen: F1 hides it and shows it again")
                        .run(ctx -> ctx.click(ctx.minecraft().options.keyUse))
                        .waitUntil("the ocarina screen opens", ctx -> ctx.minecraft().screen instanceof OcarinaScreen)
                        .run(ctx -> {
                            OcarinaScreen screen = ctx.screen(OcarinaScreen.class);
                            assertTrue(!screen.isHidden(), "hidden when opened");
                            ctx.pressKey(GLFW.GLFW_KEY_F1);
                            assertTrue(screen.isHidden(), "not hidden after F1");
                            ctx.pressKey(GLFW.GLFW_KEY_F1);
                            assertTrue(!screen.isHidden(), "still hidden after a second F1");
                            assertEquals(screen, ctx.minecraft().screen, "open screen after F1");
                        }));
    }

    /** Starts a test with the player holding only an ocarina, looking straight ahead, with no screen open. */
    private static ClientTest withOcarina(String name) {
        return ClientTest.named(name)
                .run(TestContext::closeScreen)
                .onServer(server -> {
                    ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FsItems.ocarina()));
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                })
                .waitUntil("the client sees the ocarina", ctx -> ctx.minecraft().player.getMainHandItem().is(FsItems.ocarina()))
                .run(ctx -> ctx.minecraft().player.setXRot(0))
                // Let the item cooldown and vanilla's delay between right-clicks run out.
                .waitTicks(10);
    }

    private static void assertNotSwinging(TestContext ctx) {
        assertTrue(!ctx.minecraft().player.swinging, "the arm swung");
    }
}

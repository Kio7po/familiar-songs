package io.github.kio7po.familiarsongs.test;

import static io.github.kio7po.familiarsongs.test.TestSupport.arena;
import static io.github.kio7po.familiarsongs.test.TestSupport.assertNear;
import static io.github.kio7po.familiarsongs.test.TestSupport.removePlayer;
import static io.github.kio7po.familiarsongs.test.TestSupport.spawn;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.minigame.MelodyMatcher;
import io.github.kio7po.familiarsongs.minigame.MelodyMatcher.Outcome;
import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;

/**
 * Increment 3: the summon minigame on the server (spec §7, §9), driven as the client's payloads would.
 * The minigame's delay and timeout are real time, and the test server runs ticks far faster than 50 ms,
 * so tests that wait for them get a large tick budget ({@link #REAL_TIME_BUDGET_TICKS}).
 */
public final class MinigameGameTests {
    /** Enough ticks for several seconds of real time even on a fast test server. */
    private static final int REAL_TIME_BUDGET_TICKS = 1_000_000;

    private static Melody melody(String digits) {
        return Melody.parse(digits).orElseThrow();
    }

    /** A mock player holding the ocarina, in an arena. */
    private static ServerPlayer ocarinaPlayer(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FsItems.ocarina()));
        return player;
    }

    /** A wolf owned by the player, far enough away that being near the player means it was summoned. */
    private static Wolf farWolf(ServerLevel level, ServerPlayer owner, int dz) {
        Wolf wolf = spawn(level, EntityType.WOLF, owner.position().add(24, 0, dz));
        wolf.tame(owner);
        return wolf;
    }

    private static void link(GameTestHelper helper, ServerPlayer player, Wolf wolf, Melody melody) {
        helper.assertValueEqual(LinkService.link(player, wolf, melody, false), LinkResult.OK, "link " + melody);
    }

    private static void play(ServerPlayer player, String digits) {
        melody(digits).notes().forEach(note -> SummonMinigame.onNote(player, note));
    }

    private static boolean isFar(Wolf wolf, ServerPlayer player) {
        return wolf.position().distanceTo(player.position()) > 10;
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_matcher")
    public void matcherOutcomes(GameTestHelper helper) {
        Melody shortOne = melody("123");
        Melody longOne = melody("123451");
        List<Melody> both = List.of(shortOne, longOne);
        helper.assertValueEqual(MelodyMatcher.match(melody("12"), both, 6), Outcome.WAIT, "prefix of both");
        helper.assertValueEqual(MelodyMatcher.match(shortOne, both, 6), Outcome.MATCH_AFTER_DELAY, "short, longer exists");
        helper.assertValueEqual(MelodyMatcher.match(longOne, both, 6), Outcome.MATCH, "long");
        helper.assertValueEqual(MelodyMatcher.match(shortOne, List.of(shortOne), 6), Outcome.MATCH, "short alone");
        helper.assertValueEqual(MelodyMatcher.match(melody("55"), both, 6), Outcome.WAIT, "no match, below limit");
        helper.assertValueEqual(MelodyMatcher.match(melody("555555"), both, 6), Outcome.FAIL, "no match, at limit");
        helper.assertValueEqual(MelodyMatcher.match(melody("555555"), List.of(), 6), Outcome.FAIL, "free play");
        helper.assertValueEqual(MelodyMatcher.match(melody("555555"), List.of(melody("12345123")), 6), Outcome.WAIT,
                "a longer stored melody raises the limit");
        helper.assertValueEqual(MelodyMatcher.lengthLimit(List.of(melody("1234")), 6), 6, "default is longer");
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_summon")
    public void fullMelodySummonsAndEndsTheSession(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = farWolf(level, player, 0);
        link(helper, player, wolf, melody("123451"));

        SummonMinigame.start(player);
        helper.assertTrue(SummonMinigame.isPlaying(player), "session started");
        play(player, "12345");
        helper.assertTrue(isFar(wolf, player), "not summoned before the last note");
        play(player, "1");

        helper.assertFalse(SummonMinigame.isPlaying(player), "session ended");
        assertNear(helper, wolf, player, 5);
        helper.assertTrue(player.getCooldowns().isOnCooldown(FsItems.ocarina()), "cooldown");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_delay", timeoutTicks = REAL_TIME_BUDGET_TICKS)
    public void melodyThatStartsALongerOneIsSummonedAfterThePause(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf shortWolf = farWolf(level, player, 0);
        Wolf longWolf = farWolf(level, player, 4);
        linkShortAndLong(helper, player, shortWolf, longWolf);

        int originalDelay = FsConfig.NOTE_DELAY_MILLIS.get();
        FsConfig.NOTE_DELAY_MILLIS.set(200);
        SummonMinigame.start(player);
        play(player, "123");
        helper.assertTrue(SummonMinigame.isPlaying(player), "waits for the pause");
        helper.assertTrue(isFar(shortWolf, player), "not summoned at once");
        helper.succeedWhen(() -> {
            helper.assertFalse(SummonMinigame.isPlaying(player), "session ended after the pause");
            assertNear(helper, shortWolf, player, 5);
            helper.assertTrue(isFar(longWolf, player), "the longer melody's wolf stays");
            FsConfig.NOTE_DELAY_MILLIS.set(originalDelay);
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_longer")
    public void playingOnWithoutPausePlaysTheLongerMelody(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf shortWolf = farWolf(level, player, 0);
        Wolf longWolf = farWolf(level, player, 4);
        linkShortAndLong(helper, player, shortWolf, longWolf);

        SummonMinigame.start(player);
        play(player, "123451");
        helper.assertFalse(SummonMinigame.isPlaying(player), "session ended");
        assertNear(helper, longWolf, player, 5);
        helper.assertTrue(isFar(shortWolf, player), "the prefix melody's wolf stays");
        removePlayer(player);
        helper.succeed();
    }

    /** Links "123" (made when the melody length was 3) and "123451" (current length 6). */
    private static void linkShortAndLong(GameTestHelper helper, ServerPlayer player, Wolf shortWolf, Wolf longWolf) {
        int originalLength = FsConfig.MELODY_LENGTH.get();
        try {
            FsConfig.MELODY_LENGTH.set(3);
            link(helper, player, shortWolf, melody("123"));
        } finally {
            FsConfig.MELODY_LENGTH.set(originalLength);
        }
        link(helper, player, longWolf, melody("123451"));
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_fail")
    public void noMatchAtTheLengthLimitEndsTheSession(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = farWolf(level, player, 0);
        link(helper, player, wolf, melody("123451"));

        SummonMinigame.start(player);
        play(player, "55555");
        helper.assertTrue(SummonMinigame.isPlaying(player), "a wrong note does not end it before the limit");
        play(player, "5");
        helper.assertFalse(SummonMinigame.isPlaying(player), "ended at the limit");
        helper.assertTrue(isFar(wolf, player), "nothing summoned");
        helper.assertFalse(player.getCooldowns().isOnCooldown(FsItems.ocarina()), "no cooldown without a summon");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_free")
    public void freePlayWithoutLinksEndsAtTheDefaultLength(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        SummonMinigame.start(player);
        play(player, "12345");
        helper.assertTrue(SummonMinigame.isPlaying(player), "still playing");
        play(player, "1");
        helper.assertFalse(SummonMinigame.isPlaying(player), "ended at the default length");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_hand")
    public void noteWithoutTheOcarinaInHandEndsTheSession(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = farWolf(level, player, 0);
        link(helper, player, wolf, melody("123451"));

        SummonMinigame.start(player);
        play(player, "12345");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FsItems.ocarina()));
        play(player, "1");
        helper.assertFalse(SummonMinigame.isPlaying(player), "off-hand works");
        assertNear(helper, wolf, player, 5);

        player.getCooldowns().removeCooldown(FsItems.ocarina());
        SummonMinigame.start(player);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        play(player, "1");
        helper.assertFalse(SummonMinigame.isPlaying(player), "ended without the ocarina");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_stop")
    public void closingTheScreenEndsTheSessionAndLateNotesAreIgnored(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = farWolf(level, player, 0);
        link(helper, player, wolf, melody("123451"));

        SummonMinigame.start(player);
        play(player, "12345");
        SummonMinigame.onStopPlaying(player);
        helper.assertFalse(SummonMinigame.isPlaying(player), "ended");
        play(player, "1");
        helper.assertFalse(SummonMinigame.isPlaying(player), "a late note does not start a session");
        helper.assertTrue(isFar(wolf, player), "nothing summoned");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_timeout", timeoutTicks = REAL_TIME_BUDGET_TICKS)
    public void inactivityEndsTheSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        int original = FsConfig.INACTIVITY_TIMEOUT_SECONDS.get();
        FsConfig.INACTIVITY_TIMEOUT_SECONDS.set(5);
        SummonMinigame.start(player);
        play(player, "12");
        helper.succeedWhen(() -> {
            helper.assertFalse(SummonMinigame.isPlaying(player), "timed out");
            FsConfig.INACTIVITY_TIMEOUT_SECONDS.set(original);
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_mg_leave")
    public void leavingEndsTheSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        SummonMinigame.start(player);
        removePlayer(player);
        helper.succeedWhen(() -> helper.assertFalse(SummonMinigame.isPlaying(player), "ended"));
    }
}

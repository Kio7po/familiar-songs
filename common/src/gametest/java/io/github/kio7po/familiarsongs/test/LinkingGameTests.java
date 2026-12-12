package io.github.kio7po.familiarsongs.test;

import static io.github.kio7po.familiarsongs.test.TestSupport.arena;
import static io.github.kio7po.familiarsongs.test.TestSupport.removePlayer;
import static io.github.kio7po.familiarsongs.test.TestSupport.spawn;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.item.OcarinaEntityUse;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.minigame.LinkingMinigame;
import io.github.kio7po.familiarsongs.minigame.Minigames;
import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Increment 4: the linking minigame on the server (spec §4, §6, §9), driven as the client's payloads would.
 * Melody length is the default, 6.
 */
public final class LinkingGameTests {
    /** Enough ticks for several seconds of real time even on a fast test server. */
    private static final int REAL_TIME_BUDGET_TICKS = 1_000_000;
    private static final String MELODY = "123451";

    private static Melody melody(String digits) {
        return Melody.parse(digits).orElseThrow();
    }

    /** A sneaking mock player holding the ocarina, in an arena. */
    private static ServerPlayer ocarinaPlayer(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FsItems.ocarina()));
        player.setShiftKeyDown(true);
        return player;
    }

    /** A wolf owned by the player, two blocks away. */
    private static Wolf ownWolf(GameTestHelper helper, ServerPlayer owner) {
        Wolf wolf = spawn(helper.getLevel(), EntityType.WOLF, owner.position().add(2, 0, 0));
        wolf.tame(owner);
        return wolf;
    }

    private static InteractionResult use(ServerPlayer player, Wolf wolf) {
        return OcarinaEntityUse.onUseEntity(player, InteractionHand.MAIN_HAND, wolf);
    }

    private static void play(ServerPlayer player, String digits) {
        melody(digits).notes().forEach(note -> Minigames.onNote(player, note));
    }

    private static Optional<UUID> linkedEntity(ServerPlayer player, String digits) {
        return LinkStore.get(player.server).find(player.getUUID(), melody(digits)).map(Link::entity);
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_link")
    public void twoMatchingPlaysLinkTheEntity(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);

        helper.assertValueEqual(use(player, wolf), InteractionResult.SUCCESS, "ocarina takes the click");
        helper.assertTrue(LinkingMinigame.isPlaying(player), "session started");
        play(player, MELODY);
        helper.assertTrue(LinkingMinigame.isPlaying(player), "waits for the second play");
        helper.assertTrue(linkedEntity(player, MELODY).isEmpty(), "not linked after the first play");
        play(player, MELODY);

        helper.assertFalse(LinkingMinigame.isPlaying(player), "session ended");
        helper.assertValueEqual(linkedEntity(player, MELODY), Optional.of(wolf.getUUID()), "linked");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_use")
    public void onlyASneakUseWithTheOcarinaOnACreatureStartsLinking(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);

        player.setShiftKeyDown(false);
        helper.assertValueEqual(use(player, wolf), InteractionResult.PASS, "not sneaking");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        helper.assertValueEqual(use(player, wolf), InteractionResult.PASS, "no ocarina in that hand");
        ArmorStand stand = spawn(helper.getLevel(), EntityType.ARMOR_STAND, player.position().add(0, 0, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FsItems.ocarina()));
        helper.assertValueEqual(OcarinaEntityUse.onUseEntity(player, InteractionHand.MAIN_HAND, stand),
                InteractionResult.PASS, "not a creature");
        helper.assertFalse(Minigames.isPlaying(player), "no session so far");

        // Only the hook itself: in game, vanilla tries the main hand first, and an empty main hand already makes
        // an owned wolf sit, so the off-hand is never asked for wolves.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FsItems.ocarina()));
        helper.assertValueEqual(OcarinaEntityUse.onUseEntity(player, InteractionHand.OFF_HAND, wolf),
                InteractionResult.SUCCESS, "off-hand");
        helper.assertTrue(LinkingMinigame.isPlaying(player), "off-hand starts a session");
        stand.discard();
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_mismatch")
    public void aMismatchKeepsTheSessionAndARetryLinks(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);

        use(player, wolf);
        play(player, MELODY);
        play(player, "555555");
        helper.assertTrue(LinkingMinigame.isPlaying(player), "still playing after a mismatch");
        helper.assertTrue(linkedEntity(player, "555555").isEmpty(), "the wrong melody is not linked");
        play(player, MELODY);
        helper.assertValueEqual(linkedEntity(player, MELODY), Optional.of(wolf.getUUID()), "linked on retry");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_replace")
    public void aMelodyInUseIsReplacedByTheSecondPlay(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf oldWolf = ownWolf(helper, player);
        Wolf newWolf = ownWolf(helper, player);
        helper.assertValueEqual(LinkService.link(player, oldWolf, melody(MELODY), false), LinkResult.OK, "old link");

        use(player, newWolf);
        play(player, MELODY);
        helper.assertValueEqual(linkedEntity(player, MELODY), Optional.of(oldWolf.getUUID()), "kept after the warning");
        play(player, MELODY);

        helper.assertValueEqual(linkedEntity(player, MELODY), Optional.of(newWolf.getUUID()), "replaced");
        helper.assertTrue(LinkStore.get(player.server).findByEntity(oldWolf.getUUID()).isEmpty(), "old wolf unlinked");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_rules")
    public void entitiesThatCannotBeLinkedStartNoSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        Wolf othersWolf = ownWolf(helper, other);
        Wolf wildWolf = spawn(helper.getLevel(), EntityType.WOLF, player.position().add(-2, 0, 0));
        Wolf linkedWolf = ownWolf(helper, player);
        LinkService.link(player, linkedWolf, melody("111111"), false);

        helper.assertValueEqual(use(player, othersWolf), InteractionResult.SUCCESS, "the click is taken, with a message");
        helper.assertFalse(Minigames.isPlaying(player), "not your pet");
        use(player, wildWolf);
        helper.assertFalse(Minigames.isPlaying(player), "no owner");
        use(player, linkedWolf);
        helper.assertFalse(Minigames.isPlaying(player), "already linked");

        int originalMax = FsConfig.MAX_LINKS.get();
        FsConfig.MAX_LINKS.set(1);
        use(player, ownWolf(helper, player));
        helper.assertFalse(Minigames.isPlaying(player), "limit reached");
        FsConfig.MAX_LINKS.set(originalMax);
        removePlayer(other);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_far")
    public void anEntityOutOfReachCancelsTheSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);
        use(player, wolf);
        play(player, MELODY);
        wolf.teleportTo(wolf.getX() + 10, wolf.getY(), wolf.getZ());
        helper.succeedWhen(() -> {
            helper.assertFalse(LinkingMinigame.isPlaying(player), "cancelled");
            helper.assertTrue(linkedEntity(player, MELODY).isEmpty(), "not linked");
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_death")
    public void theEntityDyingCancelsTheSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);
        use(player, wolf);
        wolf.kill();
        helper.succeedWhen(() -> {
            helper.assertFalse(LinkingMinigame.isPlaying(player), "cancelled");
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_still")
    public void theEntityIsHeldStill(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);
        use(player, wolf);
        // A path is only found once the newly spawned wolf stands on the ground.
        helper.runAfterDelay(10, () -> {
            Vec3 start = wolf.position();
            helper.assertTrue(wolf.getNavigation().moveTo(wolf.getX() - 5, wolf.getY(), wolf.getZ() + 4, 1.0), "path found");
            // Walking, the wolf would cover several blocks in 40 ticks.
            helper.runAfterDelay(40, () -> {
                double moved = wolf.position().distanceTo(start);
                helper.assertTrue(moved < 0.5, "the wolf moved " + moved + " blocks");
                helper.assertTrue(LinkingMinigame.isPlaying(player), "still playing");
                removePlayer(player);
                helper.succeed();
            });
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_one")
    public void onlyOneMinigameAtATime(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);
        use(player, wolf);
        SummonMinigame.start(player);
        helper.assertFalse(SummonMinigame.isPlaying(player), "no summon while linking");
        Minigames.onStopPlaying(player);
        helper.assertFalse(Minigames.isPlaying(player), "closing the screen ends it");

        SummonMinigame.start(player);
        use(player, wolf);
        helper.assertFalse(LinkingMinigame.isPlaying(player), "no linking while summoning");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_end")
    public void aNoteWithoutTheOcarinaOrLeavingEndsTheSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);
        use(player, wolf);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        play(player, "1");
        helper.assertFalse(LinkingMinigame.isPlaying(player), "ended without the ocarina");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FsItems.ocarina()));
        use(player, wolf);
        Minigames.onPlayerLeave(player);
        helper.assertFalse(LinkingMinigame.isPlaying(player), "ended on leave");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_lk_idle", timeoutTicks = REAL_TIME_BUDGET_TICKS)
    public void inactivityEndsTheSession(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper);
        Wolf wolf = ownWolf(helper, player);
        int originalTimeout = FsConfig.INACTIVITY_TIMEOUT_SECONDS.get();
        FsConfig.INACTIVITY_TIMEOUT_SECONDS.set(5);
        use(player, wolf);
        helper.succeedWhen(() -> {
            helper.assertFalse(LinkingMinigame.isPlaying(player), "timed out");
            FsConfig.INACTIVITY_TIMEOUT_SECONDS.set(originalTimeout);
            removePlayer(player);
        });
    }
}

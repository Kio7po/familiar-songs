package io.github.kio7po.familiarsongs.test;

import static io.github.kio7po.familiarsongs.test.TestSupport.arena;
import static io.github.kio7po.familiarsongs.test.TestSupport.removePlayer;
import static io.github.kio7po.familiarsongs.test.TestSupport.spawn;

import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.item.OcarinaItem;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.minigame.LinkingMinigame;
import io.github.kio7po.familiarsongs.minigame.Minigames;
import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;

/** Increment 7: the player is shown playing the ocarina while a minigame lasts. */
public final class EffectsGameTests {
    private static ServerPlayer ocarinaPlayer(GameTestHelper helper, InteractionHand hand) {
        ServerPlayer player = arena(helper, 6);
        player.setItemInHand(hand, new ItemStack(FsItems.ocarina()));
        return player;
    }

    private static void play(ServerPlayer player, String digits) {
        Melody.parse(digits).orElseThrow().notes().forEach(note -> Minigames.onNote(player, note));
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_fx_summon")
    public void summonMinigameShowsThePlayerPlayingUntilItEnds(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper, InteractionHand.MAIN_HAND);
        helper.assertFalse(OcarinaItem.isPlaying(player), "not playing before");
        SummonMinigame.start(player);
        helper.assertTrue(OcarinaItem.isPlaying(player), "playing during the minigame");
        // No links: free play ends at the default length (6) with the error.
        play(player, "123451");
        helper.assertFalse(SummonMinigame.isPlaying(player), "minigame ended");
        helper.assertFalse(OcarinaItem.isPlaying(player), "not playing after it ended");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_fx_offhand")
    public void offHandOcarinaIsTheOneUsed(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper, InteractionHand.OFF_HAND);
        SummonMinigame.start(player);
        helper.assertTrue(OcarinaItem.isPlaying(player), "playing");
        helper.assertValueEqual(player.getUsedItemHand(), InteractionHand.OFF_HAND, "hand in use");
        SummonMinigame.onStopPlaying(player);
        helper.assertFalse(OcarinaItem.isPlaying(player), "closing the screen stops it");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_fx_link")
    public void linkingShowsThePlayerPlayingUntilTheDefinitiveEnd(GameTestHelper helper) {
        ServerPlayer player = ocarinaPlayer(helper, InteractionHand.MAIN_HAND);
        Wolf wolf = spawn(helper.getLevel(), EntityType.WOLF, player.position().add(2, 0, 0));
        wolf.tame(player);
        LinkingMinigame.start(player, wolf);
        helper.assertTrue(OcarinaItem.isPlaying(player), "playing during linking");
        play(player, "123451");
        helper.assertTrue(OcarinaItem.isPlaying(player), "still playing between the plays");
        play(player, "123452");
        helper.assertTrue(OcarinaItem.isPlaying(player), "still playing after a mismatch");
        play(player, "123451");
        helper.assertFalse(LinkingMinigame.isPlaying(player), "linked");
        helper.assertFalse(OcarinaItem.isPlaying(player), "not playing after linking");
        removePlayer(player);
        helper.succeed();
    }
}

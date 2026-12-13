package io.github.kio7po.familiarsongs.test;

import static io.github.kio7po.familiarsongs.test.TestSupport.arena;
import static io.github.kio7po.familiarsongs.test.TestSupport.removePlayer;
import static io.github.kio7po.familiarsongs.test.TestSupport.spawn;

import io.github.kio7po.familiarsongs.book.BookEntry;
import io.github.kio7po.familiarsongs.book.MusicSheetBook;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Increment 5: the music sheet book on the server (spec §8). */
public final class BookGameTests {
    private static Melody melody(String digits) {
        return Melody.parse(digits).orElseThrow();
    }

    private static Wolf ownWolf(GameTestHelper helper, ServerPlayer owner, int dx) {
        Wolf wolf = spawn(helper.getLevel(), EntityType.WOLF, owner.position().add(dx, 0, 2));
        wolf.tame(owner);
        return wolf;
    }

    /** Dyes the collar as the owner would (the setter is private). */
    private static void dye(ServerPlayer owner, Wolf wolf, Item dye) {
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(dye));
        wolf.interact(owner, InteractionHand.MAIN_HAND);
    }

    private static void link(GameTestHelper helper, ServerPlayer player, Wolf wolf, String digits) {
        helper.assertValueEqual(LinkService.link(player, wolf, melody(digits), false), LinkResult.OK, "link " + digits);
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_book_entries")
    public void entriesDescribeEachLinkInOrder(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        Wolf rex = ownWolf(helper, player, 2);
        rex.setCustomName(Component.literal("Rex"));
        Wolf plain = ownWolf(helper, player, -2);
        link(helper, player, rex, "123451");
        link(helper, player, plain, "543215");

        List<BookEntry> entries = MusicSheetBook.entries(player);
        helper.assertValueEqual(entries.size(), 2, "one page per link");
        BookEntry first = entries.get(0);
        helper.assertValueEqual(first.melody(), melody("123451"), "creation order");
        helper.assertValueEqual(first.name().getString(), "Rex", "custom name");
        helper.assertValueEqual(entries.get(1).name().getString(), EntityType.WOLF.getDescription().getString(), "type name");
        helper.assertValueEqual(first.type(), EntityType.getKey(EntityType.WOLF), "type");
        helper.assertValueEqual(first.dimension(), Level.OVERWORLD, "dimension");
        helper.assertValueEqual(first.pos().orElseThrow(), rex.blockPosition(), "coordinates");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_book_coords")
    public void coordinatesAreLeftOutWhenTheConfigSaysSo(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        link(helper, player, ownWolf(helper, player, 2), "123451");
        boolean original = FsConfig.SHOW_COORDINATES.get();
        FsConfig.SHOW_COORDINATES.set(false);
        BookEntry entry = MusicSheetBook.entries(player).get(0);
        FsConfig.SHOW_COORDINATES.set(original);
        helper.assertTrue(entry.pos().isEmpty(), "no coordinates");
        helper.assertValueEqual(entry.dimension(), Level.OVERWORLD, "dimension still sent");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_book_remove")
    public void removingDeletesOnlyThePlayersOwnLink(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        Wolf wolf = ownWolf(helper, player, 2);
        Wolf othersWolf = ownWolf(helper, other, -2);
        link(helper, player, wolf, "123451");
        link(helper, other, othersWolf, "123451");

        MusicSheetBook.onRemove(player, melody("555555"));
        helper.assertValueEqual(MusicSheetBook.entries(player).size(), 1, "an unknown melody removes nothing");
        MusicSheetBook.onRemove(player, melody("123451"));

        helper.assertTrue(MusicSheetBook.entries(player).isEmpty(), "removed");
        helper.assertFalse(TrackedEntityStore.get(player.server).isTracked(wolf.getUUID()), "no longer tracked");
        helper.assertTrue(LinkStore.get(player.server).find(other.getUUID(), melody("123451")).isPresent(),
                "the other player's link with the same melody stays");
        removePlayer(other);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_book_look")
    public void theSavedAppearanceRecreatesTheLook(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        ServerLevel level = helper.getLevel();
        Wolf wolf = ownWolf(helper, player, 2);
        dye(player, wolf, Items.LIME_DYE);
        wolf.setOrderedToSit(true);
        Cat cat = spawn(level, EntityType.CAT, player.position().add(-2, 0, 2));
        cat.tame(player);
        cat.setBaby(true);

        CompoundTag wolfLook = TrackedEntity.of(wolf).appearance();
        for (String key : List.of("UUID", "Pos", "Health", "Owner", "Brain")) {
            helper.assertFalse(wolfLook.contains(key), "left out: " + key);
        }
        Wolf wolfCopy = EntityType.WOLF.create(level);
        wolfCopy.load(wolfLook);
        helper.assertValueEqual(wolfCopy.getCollarColor(), DyeColor.LIME, "collar colour");
        helper.assertTrue(wolfCopy.isInSittingPose(), "sitting");
        helper.assertValueEqual(wolfCopy.getVariant(), wolf.getVariant(), "wolf variant");

        Cat catCopy = EntityType.CAT.create(level);
        catCopy.load(TrackedEntity.of(cat).appearance());
        helper.assertValueEqual(catCopy.getVariant(), cat.getVariant(), "cat variant");
        helper.assertTrue(catCopy.isBaby(), "baby");
        cat.discard();
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_book_saved")
    public void theAppearanceIsSavedWithTheTrackingData(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 6);
        Wolf wolf = ownWolf(helper, player, 2);
        dye(player, wolf, Items.BLUE_DYE);
        TrackedEntity tracked = TrackedEntity.of(wolf);
        CompoundTag saved = tracked.toTag(helper.getLevel().registryAccess());
        TrackedEntity read = TrackedEntity.fromTag(saved, helper.getLevel().registryAccess());
        helper.assertValueEqual(read, tracked, "round trip");

        saved.remove("appearance");
        TrackedEntity old = TrackedEntity.fromTag(saved, helper.getLevel().registryAccess());
        helper.assertTrue(old != null && old.appearance().isEmpty(), "data saved before v0.6.0 reads with no appearance");
        removePlayer(player);
        helper.succeed();
    }
}

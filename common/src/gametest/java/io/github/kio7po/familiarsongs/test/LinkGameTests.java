package io.github.kio7po.familiarsongs.test;

import static io.github.kio7po.familiarsongs.test.TestSupport.arena;
import static io.github.kio7po.familiarsongs.test.TestSupport.assertNear;
import static io.github.kio7po.familiarsongs.test.TestSupport.removePlayer;
import static io.github.kio7po.familiarsongs.test.TestSupport.spawn;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.link.Link;
import io.github.kio7po.familiarsongs.link.LinkResult;
import io.github.kio7po.familiarsongs.link.LinkService;
import io.github.kio7po.familiarsongs.link.LinkStore;
import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.notice.NoticeStore;
import io.github.kio7po.familiarsongs.summon.SummonFailure;
import io.github.kio7po.familiarsongs.summon.SummonResult;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec3;

/**
 * Increment 2: link rules (spec §5) through {@link LinkService}.
 * Every mock player has a random UUID, so data left in the reused test world never collides.
 */
public final class LinkGameTests {
    private static final Melody MELODY_A = melody("123451");
    private static final Melody MELODY_B = melody("543215");

    private static Melody melody(String digits) {
        return Melody.parse(digits).orElseThrow();
    }

    /** A wolf owned by {@code owner}, a few blocks away from it. */
    private static Wolf ownedWolf(ServerLevel level, ServerPlayer owner) {
        Wolf wolf = spawn(level, EntityType.WOLF, owner.position().add(3, 0, 0));
        wolf.tame(owner);
        return wolf;
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_basic")
    public void linkOwnPetTracksItAndRejectsOthers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        Wolf wolf = ownedWolf(level, player);
        Wolf wild = spawn(level, EntityType.WOLF, player.position().add(-3, 0, 0));
        Wolf someoneElses = spawn(level, EntityType.WOLF, player.position().add(0, 0, 3));
        someoneElses.setTame(true, false);
        someoneElses.setOwnerUUID(UUID.randomUUID());

        helper.assertValueEqual(LinkService.link(player, wolf, MELODY_A, false), LinkResult.OK, "own wolf");
        helper.assertTrue(TrackedEntityStore.get(level.getServer()).isTracked(wolf.getUUID()), "linked wolf is tracked");
        helper.assertValueEqual(LinkService.canLink(player, wolf), LinkResult.ALREADY_LINKED, "same wolf again");
        helper.assertValueEqual(LinkService.link(player, wild, MELODY_B, false), LinkResult.NOT_LINKABLE, "wild wolf");
        helper.assertValueEqual(LinkService.link(player, someoneElses, MELODY_B, false), LinkResult.NOT_YOUR_PET,
                "someone else's wolf");
        helper.assertValueEqual(LinkService.link(player, player, MELODY_B, false), LinkResult.NOT_LINKABLE, "a player");
        helper.assertValueEqual(LinkStore.get(level.getServer()).links(player.getUUID()).size(), 1, "links");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_limit")
    public void limitIsCheckedAndLoweringItKeepsLinks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        Wolf first = ownedWolf(level, player);
        Wolf second = ownedWolf(level, player);
        Wolf third = ownedWolf(level, player);
        int originalMax = FsConfig.MAX_LINKS.get();
        try {
            FsConfig.MAX_LINKS.set(2);
            helper.assertValueEqual(LinkService.link(player, first, MELODY_A, false), LinkResult.OK, "1st");
            helper.assertValueEqual(LinkService.link(player, second, MELODY_B, false), LinkResult.OK, "2nd");
            helper.assertValueEqual(LinkService.canLink(player, third), LinkResult.LIMIT_REACHED, "3rd over the max");
            // Full: rejected even when the melody would replace an existing link (spec: checked before the minigame).
            helper.assertValueEqual(LinkService.link(player, third, MELODY_A, true), LinkResult.LIMIT_REACHED,
                    "replacement while full");

            FsConfig.MAX_LINKS.set(1);
            helper.assertValueEqual(LinkStore.get(level.getServer()).links(player.getUUID()).size(), 2,
                    "lowering the max keeps existing links");
            helper.assertValueEqual(LinkService.canLink(player, third), LinkResult.LIMIT_REACHED, "still over the max");
        } finally {
            FsConfig.MAX_LINKS.set(originalMax);
        }
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_replace")
    public void reusedMelodyNeedsConfirmationAndReplacesTheOldLink(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        Wolf oldWolf = ownedWolf(level, player);
        Wolf newWolf = ownedWolf(level, player);
        LinkStore store = LinkStore.get(level.getServer());
        TrackedEntityStore tracked = TrackedEntityStore.get(level.getServer());

        LinkService.link(player, oldWolf, MELODY_A, false);
        helper.assertValueEqual(LinkService.checkMelody(player, MELODY_A), LinkResult.MELODY_IN_USE, "check");
        helper.assertValueEqual(LinkService.link(player, newWolf, MELODY_A, false), LinkResult.MELODY_IN_USE,
                "without confirmation");
        helper.assertValueEqual(store.find(player.getUUID(), MELODY_A).map(Link::entity).orElse(null), oldWolf.getUUID(),
                "old link kept until confirmed");

        helper.assertValueEqual(LinkService.link(player, newWolf, MELODY_A, true), LinkResult.REPLACED, "confirmed");
        helper.assertValueEqual(store.find(player.getUUID(), MELODY_A).map(Link::entity).orElse(null), newWolf.getUUID(),
                "melody now summons the new wolf");
        helper.assertTrue(store.findByEntity(oldWolf.getUUID()).isEmpty(), "old wolf unlinked");
        helper.assertFalse(tracked.isTracked(oldWolf.getUUID()), "old wolf no longer tracked");
        helper.assertValueEqual(store.links(player.getUUID()).size(), 1, "links");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_length")
    public void onlyCurrentLengthCanBeCreatedButOldLengthsStayPlayable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        Wolf wolf = ownedWolf(level, player);
        Melody shortMelody = melody("1234");
        int originalLength = FsConfig.MELODY_LENGTH.get();
        try {
            helper.assertValueEqual(LinkService.link(player, wolf, shortMelody, false), LinkResult.WRONG_LENGTH,
                    "4 notes with the default length");
            FsConfig.MELODY_LENGTH.set(4);
            helper.assertValueEqual(LinkService.link(player, wolf, shortMelody, false), LinkResult.OK,
                    "4 notes when the length is 4");
        } finally {
            FsConfig.MELODY_LENGTH.set(originalLength);
        }
        wolf.teleportTo(wolf.getX() + 10, wolf.getY(), wolf.getZ());
        AtomicReference<SummonResult> result = new AtomicReference<>();
        boolean matched = LinkService.summon(player, shortMelody, result::set);
        helper.assertTrue(matched, "the old 4-note melody still matches after the length went back to 6");
        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        assertNear(helper, wolf, player, 4.5);
        helper.assertFalse(LinkService.summon(player, MELODY_B, r -> { }), "a melody without link matches nothing");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_death")
    public void deathFreesTheSlotAndQueuesNoticeForOfflineOwner(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        LinkStore store = LinkStore.get(level.getServer());
        TrackedEntityStore tracked = TrackedEntityStore.get(level.getServer());
        NoticeStore notices = NoticeStore.get(level.getServer());

        // Online owner.
        Wolf wolf = ownedWolf(level, player);
        LinkService.link(player, wolf, MELODY_A, false);
        wolf.kill();
        helper.assertTrue(store.links(player.getUUID()).isEmpty(), "slot freed after death");
        helper.assertFalse(tracked.isTracked(wolf.getUUID()), "dead wolf no longer tracked");
        helper.assertTrue(notices.take(player.getUUID()).isEmpty(), "online owner gets no queued notice");

        // Offline owner: the link is created directly in the store, as if made before the owner logged out.
        UUID offlineOwner = UUID.randomUUID();
        Wolf orphan = spawn(level, EntityType.WOLF, player.position().add(-3, 0, 0));
        orphan.setTame(true, false);
        orphan.setOwnerUUID(offlineOwner);
        orphan.setCustomName(Component.literal("Rex"));
        store.add(offlineOwner, new Link(orphan.getUUID(), MELODY_A));
        tracked.put(orphan.getUUID(), TrackedEntity.of(orphan));
        orphan.kill();
        List<Component> queued = notices.take(offlineOwner);
        helper.assertValueEqual(queued.size(), 1, "queued notices for the offline owner");
        helper.assertTrue(queued.get(0).getString().contains("Rex"), "notice names the entity: " + queued.get(0).getString());
        helper.assertTrue(store.links(offlineOwner).isEmpty(), "offline owner's slot freed");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_owner")
    public void ownerChangeRemovesLinkOnSummonAndOnRelink(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer first = arena(helper, 6);
        ServerPlayer second = helper.makeMockServerPlayerInLevel();
        second.teleportTo(first.getX(), first.getY(), first.getZ());
        LinkStore store = LinkStore.get(level.getServer());

        // Summon after the owner changed: fails and the link is removed.
        Wolf given = ownedWolf(level, first);
        LinkService.link(first, given, MELODY_A, false);
        given.setOwnerUUID(second.getUUID());
        AtomicReference<SummonResult> result = new AtomicReference<>();
        LinkService.summon(first, MELODY_A, result::set);
        helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.NOT_OWNER), "summon by the old owner");
        helper.assertTrue(store.links(first.getUUID()).isEmpty(), "old owner's link removed");

        // The new owner links an entity still linked by the old owner: the old link is removed.
        Wolf traded = ownedWolf(level, first);
        LinkService.link(first, traded, MELODY_B, false);
        traded.setOwnerUUID(second.getUUID());
        helper.assertValueEqual(LinkService.link(second, traded, MELODY_B, false), LinkResult.OK, "new owner links it");
        helper.assertTrue(store.links(first.getUUID()).isEmpty(), "old owner's link removed on relink");
        helper.assertValueEqual(store.findByEntity(traded.getUUID()).map(LinkStore.OwnedLink::player).orElse(null),
                second.getUUID(), "entity linked by the new owner");
        removePlayer(first);
        removePlayer(second);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_horse")
    public void horsesCanBeLinkedAndSummoned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        Horse horse = spawn(level, EntityType.HORSE, player.position().add(12, 0, 0));
        horse.tameWithName(player);
        helper.assertValueEqual(LinkService.link(player, horse, MELODY_A, false), LinkResult.OK, "link horse");
        AtomicReference<SummonResult> result = new AtomicReference<>();
        LinkService.summon(player, MELODY_A, result::set);
        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon horse");
        assertNear(helper, horse, player, 5.5);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_shoulder", timeoutTicks = 200)
    public void parrotOnShoulderCannotBeSummoned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        Parrot parrot = spawn(level, EntityType.PARROT, player.position().add(1, 0, 0));
        parrot.tame(player);
        LinkService.link(player, parrot, MELODY_A, false);

        AtomicReference<SummonResult> result = new AtomicReference<>();
        helper.onEachTick(() -> {
            // A parrot only lands on a player who is on the ground. On the server that flag comes from the
            // client, and a mock player has none, so set it as a client would report it.
            player.setOnGround(true);
            if (result.get() == null && !parrot.isRemoved() && parrot.setEntityOnShoulder(player)) {
                LinkService.summon(player, MELODY_A, result::set);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(result.get() != null, "waiting for the parrot to land on the shoulder");
            helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.UNAVAILABLE), "summon result");
            helper.assertTrue(LinkStore.get(level.getServer()).find(player.getUUID(), MELODY_A).isPresent(),
                    "link kept");
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_commands")
    public void debugLinkCommands(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        Wolf first = ownedWolf(level, player);
        Wolf second = ownedWolf(level, player);
        var source = player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        var commands = level.getServer().getCommands();
        LinkStore store = LinkStore.get(level.getServer());

        commands.performPrefixedCommand(source, "familiarsongs debug link " + first.getUUID() + " " + MELODY_A);
        helper.assertTrue(store.find(player.getUUID(), MELODY_A).isPresent(), "link command");
        commands.performPrefixedCommand(source, "familiarsongs debug link " + second.getUUID() + " 12x");
        helper.assertValueEqual(store.links(player.getUUID()).size(), 1, "invalid melody is rejected");
        commands.performPrefixedCommand(source, "familiarsongs debug link " + second.getUUID() + " " + MELODY_A);
        helper.assertValueEqual(store.find(player.getUUID(), MELODY_A).map(Link::entity).orElse(null), first.getUUID(),
                "reused melody without 'replace' keeps the old link");
        commands.performPrefixedCommand(source, "familiarsongs debug link " + second.getUUID() + " " + MELODY_A + " replace");
        helper.assertValueEqual(store.find(player.getUUID(), MELODY_A).map(Link::entity).orElse(null), second.getUUID(),
                "'replace' confirms the replacement");
        commands.performPrefixedCommand(source, "familiarsongs debug links");

        second.teleportTo(second.getX() + 10, second.getY(), second.getZ());
        commands.performPrefixedCommand(source, "familiarsongs debug play " + MELODY_A);
        assertNear(helper, second, player, 4.5);

        commands.performPrefixedCommand(source, "familiarsongs debug unlink " + MELODY_A);
        helper.assertTrue(store.links(player.getUUID()).isEmpty(), "unlink command");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_link_save")
    public void storesSurviveSaveAndLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var registries = level.registryAccess();
        UUID player = UUID.randomUUID();
        UUID entity = UUID.randomUUID();

        LinkStore links = new LinkStore();
        links.add(player, new Link(entity, MELODY_A));
        LinkStore loadedLinks = LinkStore.fromTag(links.save(new CompoundTag(), registries), registries);
        helper.assertValueEqual(loadedLinks.links(player), List.of(new Link(entity, MELODY_A)), "links after reload");
        helper.assertValueEqual(loadedLinks.findByEntity(entity).map(LinkStore.OwnedLink::player).orElse(null), player,
                "entity index rebuilt after reload");

        NoticeStore notices = new NoticeStore();
        Component notice = Component.translatable("familiarsongs.link.died", Component.literal("Rex"));
        notices.add(player, notice);
        NoticeStore loadedNotices = NoticeStore.fromTag(notices.save(new CompoundTag(), registries), registries);
        // Compare the rendered text: vanilla saves plain-text arguments as strings, so the components are not equal.
        List<String> reloaded = loadedNotices.take(player).stream().map(Component::getString).toList();
        helper.assertValueEqual(reloaded, List.of(notice.getString()), "notices after reload");

        Wolf wolf = spawn(level, EntityType.WOLF, Vec3.atBottomCenterOf(helper.absolutePos(net.minecraft.core.BlockPos.ZERO)));
        wolf.setCustomName(Component.literal("Rex"));
        TrackedEntity info = TrackedEntity.of(wolf);
        TrackedEntityStore entities = new TrackedEntityStore();
        entities.put(wolf.getUUID(), info);
        TrackedEntityStore loadedEntities = TrackedEntityStore.fromTag(entities.save(new CompoundTag(), registries), registries);
        helper.assertValueEqual(loadedEntities.get(wolf.getUUID()), info, "tracked entity after reload");
        helper.assertValueEqual(loadedEntities.get(wolf.getUUID()).displayName().getString(), "Rex", "custom name");
        wolf.discard();
        helper.succeed();
    }
}

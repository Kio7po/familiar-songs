package io.github.kio7po.familiarsongs.test;

import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.summon.SummonCheck;
import io.github.kio7po.familiarsongs.summon.SummonEffects;
import io.github.kio7po.familiarsongs.summon.SummonFailure;
import io.github.kio7po.familiarsongs.summon.SummonResult;
import io.github.kio7po.familiarsongs.summon.SummonService;
import io.github.kio7po.familiarsongs.tracking.KnownLocation;
import io.github.kio7po.familiarsongs.tracking.TrackedEntity;
import io.github.kio7po.familiarsongs.tracking.TrackedEntityStore;
import io.github.kio7po.familiarsongs.tracking.EntityTracker;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static io.github.kio7po.familiarsongs.test.TestSupport.arena;
import static io.github.kio7po.familiarsongs.test.TestSupport.assertNear;
import static io.github.kio7po.familiarsongs.test.TestSupport.countWithUuid;
import static io.github.kio7po.familiarsongs.test.TestSupport.removePlayer;
import static io.github.kio7po.familiarsongs.test.TestSupport.spawn;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Increment 1: summon mechanic. Each test has its own batch so arenas never overlap.
 */
public final class SummonGameTests {

    // ---------- helpers ----------

    /** Tracked entry for an entity that does not exist, at the given location. */
    private static TrackedEntity fakeEntry(net.minecraft.resources.ResourceKey<Level> dim, BlockPos pos) {
        return new TrackedEntity(new KnownLocation(dim, pos), EntityType.getKey(EntityType.WOLF), null, new CompoundTag());
    }

    /** Total number of lead items lying in the area. */
    private static int countLeads(ServerLevel level, AABB area) {
        return level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.LEAD))
                .stream().mapToInt(item -> item.getItem().getCount()).sum();
    }

    // ---------- tests ----------

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_loaded")
    public void summonLoadedSittingLeashedWolf(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        BlockPos fence = player.blockPosition().offset(12, 0, 0);
        level.setBlockAndUpdate(fence, Blocks.OAK_FENCE.defaultBlockState());

        Wolf wolf = spawn(level, EntityType.WOLF, Vec3.atBottomCenterOf(fence.offset(1, 0, 0)));
        wolf.tame(player);
        wolf.setOrderedToSit(true);
        wolf.setInSittingPose(true);
        wolf.setLeashedTo(LeashFenceKnotEntity.getOrCreateKnot(level, fence), true);
        helper.assertTrue(wolf.isLeashed(), "Precondition: wolf should be leashed");

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), result::set);

        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        assertNear(helper, wolf, player, 4.5);
        helper.assertFalse(wolf.isLeashed(), "Leash should be broken");
        helper.assertTrue(wolf.isOrderedToSit() && wolf.isInSittingPose(), "Wolf should still be sitting");
        helper.assertValueEqual(countWithUuid(level, wolf.getUUID()), 1, "entities with the wolf's UUID");
        helper.assertValueEqual(countLeads(level, wolf.getBoundingBox().inflate(2)), 1, "leads dropped at the summon spot");
        helper.assertValueEqual(countLeads(level, new AABB(fence).inflate(3)), 0, "leads dropped at the old position");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_effects")
    public void summonEffectsShowOnlyWhenTheEntityMoves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(12, 0, 0));
        wolf.tame(player);
        AABB before = wolf.getBoundingBox();
        AtomicReference<ServerLevel> departedLevel = new AtomicReference<>();
        AtomicReference<AABB> departedBox = new AtomicReference<>();
        AtomicReference<Entity> arrived = new AtomicReference<>();
        SummonEffects effects = new SummonEffects() {
            @Override
            public void departed(ServerLevel from, AABB box) {
                departedLevel.set(from);
                departedBox.set(box);
            }

            @Override
            public void arrived(Entity entity) {
                arrived.set(entity);
            }
        };

        AtomicReference<SummonResult> refused = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), entity -> Optional.of(SummonFailure.NOT_OWNER), effects, refused::set);
        helper.assertValueEqual(refused.get(), SummonResult.failure(SummonFailure.NOT_OWNER), "refused summon result");
        helper.assertTrue(departedBox.get() == null && arrived.get() == null, "a failed summon shows no effects");

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), SummonCheck.NONE, effects, result::set);
        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        helper.assertTrue(departedLevel.get() == level, "departure shown in the old level");
        helper.assertValueEqual(departedBox.get(), before, "departure shown at the old position");
        helper.assertTrue(arrived.get() == wolf, "arrival shown on the moved wolf");
        assertNear(helper, wolf, player, 4.5);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_waiting", timeoutTicks = 6000)
    public void waitingHookRunsOnlyWhileTheSummonWaits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(3, 0, 0));
        wolf.tame(player);
        AtomicInteger immediateCalls = new AtomicInteger();
        AtomicReference<SummonResult> immediate = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), SummonCheck.NONE, SummonEffects.NONE,
                p -> immediateCalls.incrementAndGet(), immediate::set);
        helper.assertValueEqual(immediate.get(), SummonResult.SUCCESS, "loaded summon result");
        SummonService.summon(player, UUID.randomUUID(), SummonCheck.NONE, SummonEffects.NONE,
                p -> immediateCalls.incrementAndGet(), immediate::set);
        helper.assertValueEqual(immediate.get(), SummonResult.failure(SummonFailure.UNKNOWN), "unknown summon result");
        helper.assertValueEqual(immediateCalls.get(), 0, "waiting calls when the result is immediate");

        // An entity last seen in a far chunk that is not loaded yet: the summon has to wait.
        UUID fake = UUID.randomUUID();
        TrackedEntityStore store = TrackedEntityStore.get(player.server);
        store.put(fake, fakeEntry(Level.OVERWORLD, player.blockPosition().offset(8000, 0, -8000)));
        AtomicInteger waitingCalls = new AtomicInteger();
        AtomicReference<ServerPlayer> waitingPlayer = new AtomicReference<>();
        AtomicReference<SummonResult> result = new AtomicReference<>();
        AtomicInteger callsAtResult = new AtomicInteger(-1);
        SummonService.summon(player, fake, SummonCheck.NONE, SummonEffects.NONE, p -> {
            waitingCalls.incrementAndGet();
            waitingPlayer.set(p);
        }, r -> {
            result.set(r);
            callsAtResult.set(waitingCalls.get());
        });
        helper.assertTrue(result.get() == null, "Summon should be pending");
        helper.assertValueEqual(waitingCalls.get(), 1, "waiting calls when the wait starts");
        helper.assertTrue(waitingPlayer.get() == player, "waiting hook gets the summoning player");
        AtomicInteger ticksAfterResult = new AtomicInteger();
        helper.onEachTick(() -> {
            if (result.get() != null) {
                ticksAfterResult.incrementAndGet();
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(ticksAfterResult.get() > SummonService.WAITING_INTERVAL_TICKS, "waiting past the result");
            helper.assertValueEqual(waitingCalls.get(), callsAtResult.get(), "waiting calls after the result");
            store.remove(fake);
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_in_front")
    public void summonPrefersASpotInFrontOfThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        player.setYRot(-90.0F); // facing +x
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(-10, 0, 0));
        wolf.tame(player);

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), result::set);

        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        Vec3 offset = wolf.position().subtract(player.position());
        helper.assertTrue(Math.abs(offset.x - 3) <= 0.5 && Math.abs(offset.z) <= 0.5 && Math.abs(offset.y) < 0.01,
                "wolf should be 3 blocks in front of the player, offset " + offset);
        // From the wolf, the player is towards -x: yaw 90.
        helper.assertTrue(Math.abs(Mth.wrapDegrees(wolf.getYRot() - 90)) < 1 && Math.abs(Mth.wrapDegrees(wolf.getYHeadRot() - 90)) < 1,
                "wolf should face the player, yaw " + wolf.getYRot() + ", head " + wolf.getYHeadRot());
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_wall_in_front")
    public void summonWithAWallInFrontLandsElsewhere(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        player.setYRot(-90.0F); // facing +x
        BlockPos feet = player.blockPosition();
        for (int dz = -6; dz <= 6; dz++) {
            for (int dy = -1; dy <= 6; dy++) {
                level.setBlockAndUpdate(feet.offset(2, dy, dz), Blocks.STONE.defaultBlockState());
            }
        }
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(-10, 0, 0));
        wolf.tame(player);

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), result::set);

        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        helper.assertTrue(wolf.getX() < feet.getX() + 2, "wolf should be on the player's side of the wall, x " + wolf.getX());
        assertNear(helper, wolf, player, 4.5);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_cliff")
    public void summonAtACliffEdgePrefersGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        player.setYRot(-90.0F); // facing +x
        BlockPos feet = player.blockPosition();
        // The floor ends 1 block in front of the player: a drop deeper than the search radius.
        for (int dx = 1; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                for (int dy = -1; dy >= -6; dy--) {
                    level.setBlockAndUpdate(feet.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(-10, 0, 0));
        wolf.tame(player);

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), result::set);

        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        BlockPos below = wolf.blockPosition().below();
        helper.assertTrue(level.getBlockState(below).isFaceSturdy(level, below, net.minecraft.core.Direction.UP),
                "wolf should stand on solid ground, at " + wolf.position());
        assertNear(helper, wolf, player, 4.5);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_in_the_air")
    public void summonWithNoGroundAroundLandsInTheAir(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        BlockPos feet = player.blockPosition();
        // The player is in the air (falling, say): no block within the search radius.
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int dy = -1; dy >= -6; dy--) {
                    level.setBlockAndUpdate(feet.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(-10, 0, 0));
        wolf.tame(player);

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), result::set);

        helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
        BlockPos below = wolf.blockPosition().below();
        helper.assertTrue(level.getBlockState(below).isAir(), "wolf should be in the air, at " + wolf.position());
        assertNear(helper, wolf, player, 4.5);
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_vehicle")
    public void summonLeavesVehicleAndPassengersBehind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        Vec3 far = player.position().add(12, 0, 0);

        Boat boat = spawn(level, EntityType.BOAT, far);
        Horse horse = spawn(level, EntityType.HORSE, far.add(0, 0, 4));
        horse.tameWithName(player);
        Chicken rider = spawn(level, EntityType.CHICKEN, far.add(0, 0, 4));
        helper.assertTrue(rider.startRiding(horse, true), "Precondition: chicken rides the horse");
        Wolf wolf = spawn(level, EntityType.WOLF, far);
        wolf.tame(player);
        helper.assertTrue(wolf.startRiding(boat, true), "Precondition: wolf in boat");

        AtomicReference<SummonResult> wolfResult = new AtomicReference<>();
        AtomicReference<SummonResult> horseResult = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), wolfResult::set);
        SummonService.summon(player, horse.getUUID(), horseResult::set);

        helper.assertValueEqual(wolfResult.get(), SummonResult.SUCCESS, "wolf summon result");
        helper.assertValueEqual(horseResult.get(), SummonResult.SUCCESS, "horse summon result");
        helper.assertFalse(wolf.isPassenger(), "Wolf should have left the boat");
        helper.assertFalse(horse.isVehicle(), "Horse should have no passengers");
        assertNear(helper, wolf, player, 4.5);
        assertNear(helper, horse, player, 5.5);
        helper.assertTrue(boat.position().distanceTo(far) < 2, "Boat should stay where it was");
        helper.assertTrue(rider.position().distanceTo(player.position()) > 6, "Chicken should not travel");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_noroom")
    public void noRoomLeavesEntityInPlace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        BlockPos feet = player.blockPosition();
        // Fill everything within the search radius except the player's own 1x2 cell.
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-5, -5, -5), feet.offset(5, 5, 5))) {
            if (!(p.getX() == feet.getX() && p.getZ() == feet.getZ() && (p.getY() == feet.getY() || p.getY() == feet.getY() + 1))) {
                level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            }
        }
        Vec3 start = player.position().add(12, 0, 0);
        Wolf wolf = spawn(level, EntityType.WOLF, start);
        wolf.tame(player);

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), result::set);

        helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.NO_ROOM), "summon result");
        helper.assertTrue(wolf.position().distanceTo(start) < 1, "Wolf must not move");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_sight")
    public void spotMustBeVisibleFromThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        BlockPos feet = player.blockPosition();
        // Closed glass box around the player's 1x2 cell. Outside it there is free space within the radius,
        // but it cannot be seen from inside (glass has collision).
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 2, 1))) {
            if (!(p.getX() == feet.getX() && p.getZ() == feet.getZ() && (p.getY() == feet.getY() || p.getY() == feet.getY() + 1))) {
                level.setBlockAndUpdate(p, Blocks.GLASS.defaultBlockState());
            }
        }
        Vec3 start = player.position().add(12, 0, 0);
        Wolf wolf = spawn(level, EntityType.WOLF, start);
        wolf.tame(player);

        AtomicReference<SummonResult> closed = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), closed::set);
        helper.assertValueEqual(closed.get(), SummonResult.failure(SummonFailure.NO_ROOM), "result with every free spot hidden");
        helper.assertTrue(wolf.position().distanceTo(start) < 1, "Wolf must not move");

        // Open one side: the wolf must appear on the visible side.
        BlockPos opening = feet.offset(1, 0, 0);
        level.setBlockAndUpdate(opening, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(opening.above(), Blocks.AIR.defaultBlockState());
        AtomicReference<SummonResult> open = new AtomicReference<>();
        SummonService.summon(player, wolf.getUUID(), open::set);
        helper.assertValueEqual(open.get(), SummonResult.SUCCESS, "result with an opening");
        helper.assertTrue(wolf.getX() > player.getX(), "Wolf should appear on the open (+X) side");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_holder")
    public void registeredHolderCheckMakesEntityUnavailable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 3);
        // Pretend another mod stores this entity in an item. The check only matches this test's UUID,
        // so it is harmless for other tests even though checks cannot be removed.
        UUID held = UUID.randomUUID();
        SummonService.addHolderCheck((server, entity) -> entity.equals(held));
        TrackedEntityStore.get(level.getServer()).put(held, fakeEntry(Level.OVERWORLD, player.blockPosition()));

        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, held, result::set);
        TrackedEntityStore.get(level.getServer()).remove(held);
        helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.UNAVAILABLE), "summon result");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_unknown")
    public void unknownEntity(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 3);
        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, UUID.randomUUID(), result::set);
        helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.UNKNOWN), "summon result");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_otherdim")
    public void otherDimensionRejectedByDefault(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 3);
        UUID fake = UUID.randomUUID();
        TrackedEntityStore store = TrackedEntityStore.get(player.server);
        store.put(fake, fakeEntry(Level.NETHER, BlockPos.ZERO));
        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, fake, result::set);
        store.remove(fake);
        helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.OTHER_DIMENSION), "summon result");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_notfound", timeoutTicks = 6000)
    public void notFoundWhenChunkHasNoEntity(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 3);
        UUID fake = UUID.randomUUID();
        BlockPos farPos = player.blockPosition().offset(6000, 0, 6000);
        // Generate the chunk first: in real play a last known location always points at an existing chunk.
        helper.getLevel().getChunk(farPos);
        TrackedEntityStore store = TrackedEntityStore.get(player.server);
        store.put(fake, fakeEntry(Level.OVERWORLD, farPos));
        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, fake, result::set);
        helper.succeedWhen(() -> {
            helper.assertTrue(result.get() != null, "waiting for result");
            store.remove(fake);
            helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.NOT_FOUND), "summon result");
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_crossdim", timeoutTicks = 6000)
    public void crossDimensionSummonWhenEnabled(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        ServerPlayer player = arena(helper, 6);
        // Fixed position, so the chunk is already generated after the first run. The test world is reused
        // between runs, so leads left by earlier runs may be there: the test compares counts before and after.
        BlockPos netherPos = new BlockPos(0, 64, 0);
        AABB netherArea = new AABB(netherPos).inflate(3);
        ChunkPos netherChunk = new ChunkPos(netherPos);
        nether.setChunkForced(netherChunk.x, netherChunk.z, true);
        nether.getChunk(netherPos);
        // Safe pocket: in vanilla a sitting wolf stands up when hurt (suffocation, lava...).
        for (BlockPos p : BlockPos.betweenClosed(netherPos.offset(-1, -1, -1), netherPos.offset(1, 2, 1))) {
            nether.setBlockAndUpdate(p, p.getY() < netherPos.getY() ? Blocks.OBSIDIAN.defaultBlockState()
                    : Blocks.AIR.defaultBlockState());
        }
        Wolf wolf = spawn(nether, EntityType.WOLF, Vec3.atBottomCenterOf(netherPos));
        wolf.tame(player);
        wolf.setOrderedToSit(true);
        wolf.setInSittingPose(true);
        BlockPos netherFence = netherPos.offset(1, 0, 0);
        nether.setBlockAndUpdate(netherFence, Blocks.OAK_FENCE.defaultBlockState());
        wolf.setLeashedTo(LeashFenceKnotEntity.getOrCreateKnot(nether, netherFence), true);
        UUID uuid = wolf.getUUID();

        AtomicInteger leadsBefore = new AtomicInteger();
        AtomicReference<SummonResult> disabled = new AtomicReference<>();
        AtomicReference<SummonResult> enabled = new AtomicReference<>();
        helper.onEachTick(() -> {
            // The forced ticket applies on a later tick; wait until the server sees the wolf.
            if (disabled.get() != null || nether.getEntity(uuid) == null) {
                return;
            }
            leadsBefore.set(countLeads(nether, netherArea));
            SummonService.summon(player, uuid, disabled::set);
            FsConfig.ALLOW_CROSS_DIMENSION.set(true);
            try {
                SummonService.summon(player, uuid, enabled::set);
            } finally {
                FsConfig.ALLOW_CROSS_DIMENSION.set(false);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(disabled.get() != null, "waiting for the wolf to be visible");
            helper.assertValueEqual(disabled.get(), SummonResult.failure(SummonFailure.OTHER_DIMENSION), "result with cross-dimension disabled");
            helper.assertValueEqual(enabled.get(), SummonResult.SUCCESS, "result with cross-dimension enabled");
            Entity summoned = level.getEntity(uuid);
            helper.assertTrue(summoned instanceof Wolf, "wolf should now be in the overworld");
            helper.assertTrue(((Wolf) summoned).isOrderedToSit(), "wolf should still be sitting");
            assertNear(helper, summoned, player, 4.5);
            helper.assertTrue(nether.getEntity(uuid) == null, "wolf must not remain in the nether");
            helper.assertValueEqual(countWithUuid(level, uuid), 1, "entities with the wolf's UUID");
            helper.assertFalse(((Wolf) summoned).isLeashed(), "leash should be broken");
            // Vanilla drops nothing on dimension change; the mod breaks the leash first, so it drops where the wolf was.
            helper.assertValueEqual(countLeads(nether, netherArea) - leadsBefore.get(), 1, "leads dropped in the nether");
            helper.assertValueEqual(countLeads(level, summoned.getBoundingBox().inflate(3)), 0, "leads dropped at the player");
            nether.setChunkForced(netherChunk.x, netherChunk.z, false);
            removePlayer(player);
        });
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_commands")
    public void debugCommandsTrackSummonUntrack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 14);
        Wolf wolf = spawn(level, EntityType.WOLF, player.position().add(12, 0, 0));
        wolf.tame(player);
        String uuid = wolf.getUUID().toString();
        var source = player.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        var commands = level.getServer().getCommands();
        TrackedEntityStore store = TrackedEntityStore.get(level.getServer());

        commands.performPrefixedCommand(source, "familiarsongs debug track " + uuid);
        helper.assertTrue(store.isTracked(wolf.getUUID()), "track command should store the wolf");
        commands.performPrefixedCommand(source, "familiarsongs debug list");
        commands.performPrefixedCommand(source, "familiarsongs debug summon " + uuid);
        assertNear(helper, wolf, player, 4.5);
        helper.assertTrue(store.location(wolf.getUUID()).pos().closerThan(player.blockPosition(), 6),
                "stored location should be updated after the summon");
        commands.performPrefixedCommand(source, "familiarsongs debug untrack " + uuid);
        helper.assertFalse(store.isTracked(wolf.getUUID()), "untrack command should remove the wolf");

        // Without permission the command must not exist for the player.
        var noPerm = player.createCommandSourceStack().withPermission(0).withSuppressedOutput();
        commands.performPrefixedCommand(noPerm, "familiarsongs debug track " + uuid);
        helper.assertFalse(store.isTracked(wolf.getUUID()), "non-op players cannot use the debug commands");
        removePlayer(player);
        helper.succeed();
    }

    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_cancel", timeoutTicks = 200)
    public void playerLeavingCancelsPendingSummon(GameTestHelper helper) {
        ServerPlayer player = arena(helper, 3);
        UUID fake = UUID.randomUUID();
        TrackedEntityStore store = TrackedEntityStore.get(player.server);
        store.put(fake, fakeEntry(Level.OVERWORLD, player.blockPosition().offset(-7000, 0, 7000)));
        AtomicReference<SummonResult> result = new AtomicReference<>();
        SummonService.summon(player, fake, result::set);
        helper.assertTrue(result.get() == null, "Summon should be pending");
        removePlayer(player);
        helper.succeedWhen(() -> {
            helper.assertTrue(result.get() != null, "waiting for result");
            store.remove(fake);
            helper.assertValueEqual(result.get(), SummonResult.failure(SummonFailure.CANCELLED), "summon result");
        });
    }

    /**
     * The real test of the feature: the wolf is in a chunk that gets unloaded,
     * then it is summoned from there. It must be the same entity (no copy) and appear only once.
     */
    @GameTest(template = TestSupport.EMPTY_STRUCTURE, batch = "fs_unloaded", timeoutTicks = 1200)
    public void summonFromUnloadedChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = arena(helper, 6);
        BlockPos column = player.blockPosition().offset(5000, 0, -5000);
        ChunkPos chunk = new ChunkPos(column);

        level.setChunkForced(chunk.x, chunk.z, true);
        level.getChunk(chunk.x, chunk.z); // load synchronously
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
        Wolf wolf = spawn(level, EntityType.WOLF, Vec3.atBottomCenterOf(new BlockPos(column.getX(), y, column.getZ())));
        wolf.tame(player);
        wolf.setCustomName(net.minecraft.network.chat.Component.literal("Unloaded Wolf"));
        UUID uuid = wolf.getUUID();
        TrackedEntityStore store = TrackedEntityStore.get(level.getServer());
        store.put(uuid, TrackedEntity.of(wolf));
        level.setChunkForced(chunk.x, chunk.z, false);

        AtomicInteger phase = new AtomicInteger(0);
        AtomicReference<SummonResult> result = new AtomicReference<>();
        AtomicReference<Vec3> sentPosition = new AtomicReference<>();
        helper.onEachTick(() -> {
            if (phase.get() == 0 && EntityTracker.findLoaded(level.getServer(), uuid) == null
                    && !level.areEntitiesLoaded(chunk.toLong())) {
                // Unloaded: the stored location must still point at the far chunk.
                helper.assertTrue(new ChunkPos(store.location(uuid).pos()).equals(chunk), "stored location chunk");
                phase.set(1);
                SummonService.summon(player, uuid, r -> {
                    // Read in the same tick as the move, before vanilla's tracking tick runs.
                    sentPosition.set(TestSupport.trackedPosition(level, level.getEntity(uuid)));
                    result.set(r);
                });
                helper.assertTrue(result.get() == null, "Summon from an unloaded chunk must be asynchronous");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(phase.get() == 1 && result.get() != null, "waiting for unload + summon");
            helper.assertValueEqual(result.get(), SummonResult.SUCCESS, "summon result");
            Entity summoned = level.getEntity(uuid);
            helper.assertTrue(summoned instanceof Wolf, "summoned entity should be the wolf");
            helper.assertValueEqual(summoned.getCustomName().getString(), "Unloaded Wolf", "custom name kept");
            assertNear(helper, summoned, player, 4.5);
            helper.assertTrue(sentPosition.get().distanceTo(player.position()) <= 4.5,
                    "A player who starts seeing the wolf must get its new position, not " + sentPosition.get());
            helper.assertValueEqual(countWithUuid(level, uuid), 1, "entities with the wolf's UUID");
            helper.assertTrue(level.getEntitiesOfClass(Wolf.class, new AABB(column).inflate(16)).isEmpty(),
                    "No wolf should remain at the old position");
            store.remove(uuid);
            removePlayer(player);
        });
    }
}

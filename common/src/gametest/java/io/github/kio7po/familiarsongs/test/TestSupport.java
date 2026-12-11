package io.github.kio7po.familiarsongs.test;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.lang.reflect.Field;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Helpers shared by the game tests. */
final class TestSupport {
    /** An 8×8×8 air structure shipped with the test resources; the tests build what they need themselves. */
    static final String EMPTY_STRUCTURE = "familiarsongs_gametest:empty";

    private TestSupport() {
    }

    /** Builds a stone floor with air above around the test origin and puts a mock player in the middle. */
    static ServerPlayer arena(GameTestHelper helper, int half) {
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(0, 1, 0));
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                level.setBlockAndUpdate(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy <= 6; dy++) {
                    level.setBlockAndUpdate(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        return player;
    }

    /** Removes a mock player from the server so it does not affect later tests. */
    static void removePlayer(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    /** Creates an entity of the type at the position and adds it to the level. */
    static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, Vec3 pos) {
        T entity = type.create(level);
        if (entity == null) {
            throw new IllegalStateException("Could not create " + type);
        }
        entity.moveTo(pos.x, pos.y, pos.z, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    /** Number of live entities with this UUID in all dimensions (1 means no duplicate). */
    static int countWithUuid(ServerLevel any, UUID uuid) {
        int count = 0;
        for (ServerLevel level : any.getServer().getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e.getUUID().equals(uuid) && !e.isRemoved()) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * The position the server sends when a player starts seeing the entity ({@code ServerEntity#getPositionBase}).
     * Read by reflection (development names): vanilla does not expose its entity tracker.
     */
    static Vec3 trackedPosition(ServerLevel level, Entity entity) {
        try {
            Field entityMap = ChunkMap.class.getDeclaredField("entityMap");
            entityMap.setAccessible(true);
            Object tracked = ((Int2ObjectMap<?>) entityMap.get(level.getChunkSource().chunkMap)).get(entity.getId());
            Field serverEntity = tracked.getClass().getDeclaredField("serverEntity");
            serverEntity.setAccessible(true);
            return ((ServerEntity) serverEntity.get(tracked)).getPositionBase();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read the entity tracker", e);
        }
    }

    /** Fails if the entity is more than {@code max} blocks from the player. */
    static void assertNear(GameTestHelper helper, Entity entity, Entity player, double max) {
        double dist = entity.position().distanceTo(player.position());
        helper.assertTrue(dist <= max, "Entity is " + dist + " blocks from the player (max " + max + ")");
    }
}

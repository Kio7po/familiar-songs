package io.github.kio7po.familiarsongs.summon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Finds a free spot near a player where an entity can be placed.
 * <p>
 * A spot is valid when the entity's bounding box fits there without colliding with blocks,
 * does not overlap the player, and the player can see it (no block with collision between the
 * player's eyes and the center of the box). Fluids, lava and whether the player is flying or
 * swimming are intentionally not checked (spec §7.2).
 */
public final class SpotFinder {
    private SpotFinder() {
    }

    /**
     * Returns the closest valid spot (feet position of the entity) within {@code radius} blocks of the player.
     *
     * @param requireSolidGround if true, the block below the spot must have a solid top face
     */
    public static Optional<Vec3> find(ServerLevel level, Player player, Entity entity, int radius, boolean requireSolidGround) {
        AABB playerBox = player.getBoundingBox();
        Vec3 eyes = player.getEyePosition();
        for (BlockPos pos : candidates(player.blockPosition(), radius)) {
            if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos)) {
                continue;
            }
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(feet);
            if (box.intersects(playerBox)
                    || !level.noCollision(entity, box)
                    || requireSolidGround && !hasSolidGround(level, pos)
                    || !isVisible(level, player, eyes, box.getCenter())) {
                continue;
            }
            return Optional.of(feet);
        }
        return Optional.empty();
    }

    /** Block positions within a sphere of {@code radius}, closest first; ties prefer the player's own height. */
    private static List<BlockPos> candidates(BlockPos origin, int radius) {
        List<BlockPos> candidates = new ArrayList<>();
        int radiusSq = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                        candidates.add(origin.offset(dx, dy, dz));
                    }
                }
            }
        }
        candidates.sort(Comparator
                .comparingInt((BlockPos p) -> p.distManhattan(origin))
                .thenComparingInt(p -> Math.abs(p.getY() - origin.getY())));
        return candidates;
    }

    /** Whether the block below {@code pos} has a solid top face. */
    private static boolean hasSolidGround(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    /**
     * Whether no block with collision is between the player's eyes and {@code target}.
     * Uses collision shapes, so glass blocks the view but grass and flowers do not.
     */
    private static boolean isVisible(ServerLevel level, Player player, Vec3 eyes, Vec3 target) {
        ClipContext ray = new ClipContext(eyes, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        return level.clip(ray).getType() == HitResult.Type.MISS;
    }
}

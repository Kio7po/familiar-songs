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
 * Finds a free spot near a player where an entity can be placed, preferably in front of the player and on
 * solid ground.
 * <p>
 * A spot is valid when the entity's bounding box fits there without colliding with blocks,
 * does not overlap the player, and the player can see it (no block with collision between the
 * player's eyes and the center of the box). Fluids, lava and whether the player is flying or
 * swimming are intentionally not checked (spec §7.2).
 */
public final class SpotFinder {
    /** Distance in front of the player of the preferred spot, in blocks (at most the search radius). */
    static final double PREFERRED_DISTANCE = 3.0;

    private SpotFinder() {
    }

    /**
     * Returns the valid spot (feet position of the entity) within {@code radius} blocks of the player that is closest
     * to the point {@link #PREFERRED_DISTANCE} blocks in front of the player, at the height of the player's feet.
     * Only the horizontal direction the player faces counts. Spots on solid ground come first; without one, a spot
     * in the air is used, unless {@code requireSolidGround}.
     *
     * @param requireSolidGround if true, the block below the spot must have a solid top face
     */
    public static Optional<Vec3> find(ServerLevel level, Player player, Entity entity, int radius, boolean requireSolidGround) {
        Vec3 preferred = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(Math.min(PREFERRED_DISTANCE, radius)));
        List<BlockPos> candidates = candidates(player.blockPosition(), radius, preferred);
        Optional<Vec3> grounded = find(level, player, entity, candidates, true);
        return grounded.isPresent() || requireSolidGround ? grounded : find(level, player, entity, candidates, false);
    }

    /** The first valid spot among {@code candidates}; with {@code onGround}, only spots on solid ground are valid. */
    private static Optional<Vec3> find(ServerLevel level, Player player, Entity entity, List<BlockPos> candidates, boolean onGround) {
        AABB playerBox = player.getBoundingBox();
        Vec3 eyes = player.getEyePosition();
        for (BlockPos pos : candidates) {
            if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos)) {
                continue;
            }
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(feet);
            if (box.intersects(playerBox)
                    || !level.noCollision(entity, box)
                    || onGround && !hasSolidGround(level, pos)
                    || !isVisible(level, player, eyes, box.getCenter())) {
                continue;
            }
            return Optional.of(feet);
        }
        return Optional.empty();
    }

    /**
     * Block positions within a sphere of {@code radius} around {@code origin}, closest to {@code preferred} first;
     * ties prefer the player's own height.
     */
    private static List<BlockPos> candidates(BlockPos origin, int radius, Vec3 preferred) {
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
                .comparingDouble((BlockPos p) -> Vec3.atBottomCenterOf(p).distanceToSqr(preferred))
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

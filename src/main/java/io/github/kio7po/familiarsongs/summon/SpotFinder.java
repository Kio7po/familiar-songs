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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Finds a free spot near a player where an entity's bounding box fits.
 * Fluids, lava and the player flying/swimming are intentionally not checked (spec §7.2).
 */
public final class SpotFinder {
    private SpotFinder() {
    }

    public static Optional<Vec3> find(ServerLevel level, Player player, Entity entity, int radius, boolean requireSolidGround) {
        BlockPos origin = player.blockPosition();
        List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                        candidates.add(origin.offset(dx, dy, dz));
                    }
                }
            }
        }
        // Closest first; on ties, prefer the player's own height.
        candidates.sort(Comparator
                .comparingInt((BlockPos p) -> p.distManhattan(origin))
                .thenComparingInt(p -> Math.abs(p.getY() - origin.getY())));

        AABB playerBox = player.getBoundingBox();
        for (BlockPos pos : candidates) {
            if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos)) {
                continue;
            }
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(feet);
            if (box.intersects(playerBox)) {
                continue;
            }
            if (!level.noCollision(entity, box)) {
                continue;
            }
            if (requireSolidGround) {
                BlockPos below = pos.below();
                if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                    continue;
                }
            }
            return Optional.of(feet);
        }
        return Optional.empty();
    }
}

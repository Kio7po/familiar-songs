package io.github.kio7po.familiarsongs.summon;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A parrot on a shoulder is not an entity in the world: vanilla stores it inside the player's data
 * until it jumps off. Only online players can be checked; offline players' data is not read.
 */
public final class ShoulderHolderCheck implements EntityHolderCheck {

    @Override
    public boolean isHeld(MinecraftServer server, UUID entity) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (hasUuid(player.getShoulderEntityLeft(), entity) || hasUuid(player.getShoulderEntityRight(), entity)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasUuid(CompoundTag shoulderEntity, UUID entity) {
        return shoulderEntity.hasUUID("UUID") && shoulderEntity.getUUID("UUID").equals(entity);
    }
}

package io.github.kio7po.familiarsongs.item;

import io.github.kio7po.familiarsongs.minigame.LinkingMinigame;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Sneak + right-click on an entity with the ocarina starts the linking minigame (spec §4), before the entity's
 * own action. Each loader calls this from its "player uses an entity" event, on both client and server, once per
 * hand (main hand first), so an item in the main hand keeps its vanilla priority.
 */
public final class OcarinaEntityUse {
    private OcarinaEntityUse() {
    }

    /**
     * Returns {@link InteractionResult#CONSUME} when the ocarina takes the click (the server starts the minigame or
     * says why the entity cannot be linked), or {@link InteractionResult#PASS} to let vanilla handle it. Consumed
     * rather than succeeded so that neither side swings the arm: the player goes straight into the playing pose.
     */
    public static InteractionResult onUseEntity(Player player, InteractionHand hand, Entity entity) {
        if (player.isSpectator() || !player.isShiftKeyDown()
                || !(player.getItemInHand(hand).getItem() instanceof OcarinaItem)) {
            return InteractionResult.PASS;
        }
        // Only creatures: boats, minecarts, item frames and armor stands keep their own action.
        if (!(entity instanceof Mob) && !(entity instanceof OwnableEntity)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            LinkingMinigame.start(serverPlayer, entity);
        }
        return InteractionResult.CONSUME;
    }
}

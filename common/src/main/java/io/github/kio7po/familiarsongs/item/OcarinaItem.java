package io.github.kio7po.familiarsongs.item;

import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The ocarina (placeholder texture): right-click opens the summon minigame.
 * Blocks and entities with their own right-click action keep priority, because vanilla runs them before
 * {@link #use}. Sneak + right-click on an entity (linking) is handled by {@link OcarinaEntityUse}.
 */
public class OcarinaItem extends Item {
    public OcarinaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }
        // The screen opens when the server confirms the session (OpenOcarinaPayload), so the client opens nothing here.
        if (player instanceof ServerPlayer serverPlayer) {
            SummonMinigame.start(serverPlayer);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}

package io.github.kio7po.familiarsongs.item;

import io.github.kio7po.familiarsongs.book.MusicSheetBook;
import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The ocarina (placeholder texture): right-click opens the summon minigame, sneak + right-click the music sheet book.
 * Blocks and entities with their own right-click action keep priority, because vanilla runs them before
 * {@link #use} (when sneaking, vanilla skips the block's action). Sneak + right-click on an entity (linking) is
 * handled by {@link OcarinaEntityUse}.
 */
public class OcarinaItem extends Item {
    public OcarinaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Each screen opens when the server sends its payload, so the client opens nothing here.
        if (player instanceof ServerPlayer serverPlayer) {
            if (player.isShiftKeyDown()) {
                MusicSheetBook.open(serverPlayer);
            } else {
                SummonMinigame.start(serverPlayer);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}

package io.github.kio7po.familiarsongs.item;

import io.github.kio7po.familiarsongs.book.MusicSheetBook;
import io.github.kio7po.familiarsongs.minigame.SummonMinigame;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * The ocarina (placeholder texture): right-click opens the summon minigame, sneak + right-click the music sheet book.
 * Blocks and entities with their own right-click action keep priority, because vanilla runs them before
 * {@link #use} (when sneaking, vanilla skips the block's action). Sneak + right-click on an entity (linking) is
 * handled by {@link OcarinaEntityUse}.
 * <p>
 * While a minigame lasts the server makes the player use the ocarina ({@link #isPlaying}), which every
 * client then shows with the ocarina pose ({@code OcarinaPose}).
 */
public class OcarinaItem extends Item {
    /** Longer than any minigame: the server stops the use when the minigame ends. */
    private static final int USE_DURATION = 72000;

    public OcarinaItem(Properties properties) {
        super(properties);
    }

    /**
     * Whether the entity is playing the ocarina in a minigame. Every client knows it: vanilla syncs the hand in use.
     * The item is read from that hand, not from {@link LivingEntity#getUseItem()}: a client that starts tracking a
     * player who is already playing receives the hand in use before the held items, and keeps an empty use item.
     */
    public static boolean isPlaying(LivingEntity entity) {
        return entity.isUsingItem() && entity.getItemInHand(entity.getUsedItemHand()).getItem() instanceof OcarinaItem;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        // The pose is custom; without its hooks, vanilla holds the item as usual.
        return UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Each screen opens when the server sends its payload, so the client opens nothing here.
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer serverPlayer) {
                MusicSheetBook.open(serverPlayer);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (player instanceof ServerPlayer serverPlayer) {
            SummonMinigame.start(serverPlayer);
        }
        // Consumed without the arm swing (on either side): the player goes straight into the playing pose.
        return InteractionResultHolder.consume(stack);
    }
}

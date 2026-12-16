package io.github.kio7po.familiarsongs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.item.OcarinaItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * How a player playing the ocarina looks. Each loader calls these from its own hooks; this class only uses vanilla.
 * <p>
 * Third person: both hands bring the ocarina to the mouth, following the head's pitch and yaw, and hold still (no
 * idle sway, as with the spyglass). First person: the ocarina alone, centred, with its mouthpiece below the
 * crosshair. While played, the ocarina switches to its {@code ocarina_playing} item model
 * (through {@link #PLAYING_PROPERTY}), whose display transforms hold it level in both views.
 */
public final class OcarinaPose {
    /** Item model property: 1 for the ocarina being played, 0 otherwise. */
    public static final ResourceLocation PLAYING_PROPERTY = FamiliarSongs.id("playing");
    /** Arm pitch above hanging straight down, so the hands reach the mouth (the vanilla horn pose uses about 85°). */
    private static final float ARM_RAISE = 1.45F;
    /** Yaw of each arm towards the middle, so both hands meet in front of the mouth. */
    private static final float ARM_INWARDS = 0.5F;
    /** The same limit the vanilla horn pose puts on the head's pitch. */
    private static final float MAX_HEAD_PITCH = 1.2F;
    /** First-person position of the ocarina, in the units of the vanilla held-item transform. */
    private static final float FIRST_PERSON_Y = -0.43F;
    private static final float FIRST_PERSON_Z = -0.72F;

    private OcarinaPose() {
    }

    /** Whether the entity is playing the ocarina with this hand. */
    public static boolean isPlayingWith(LivingEntity entity, InteractionHand hand) {
        return OcarinaItem.isPlaying(entity) && entity.getUsedItemHand() == hand;
    }

    /** Whether the entity is playing the ocarina held in this arm. */
    public static boolean isPlayingWith(LivingEntity entity, HumanoidArm arm) {
        if (!OcarinaItem.isPlaying(entity)) {
            return false;
        }
        HumanoidArm used = entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? entity.getMainArm() : entity.getMainArm().getOpposite();
        return used == arm;
    }

    /**
     * Whether the item (or, in first person, the bare arm) of this hand is hidden: while playing, only the hand with
     * the ocarina is drawn, as vanilla does while a bow is drawn.
     */
    public static boolean hidesHand(LivingEntity entity, InteractionHand hand) {
        return OcarinaItem.isPlaying(entity) && entity.getUsedItemHand() != hand;
    }

    /** Same as {@link #hidesHand(LivingEntity, InteractionHand)}, by arm (third person). */
    public static boolean hidesArm(LivingEntity entity, HumanoidArm arm) {
        return OcarinaItem.isPlaying(entity) && !isPlayingWith(entity, arm);
    }

    /** The {@link #PLAYING_PROPERTY} value: whether this stack is the ocarina the entity is playing. */
    public static float playingProperty(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
        return entity != null && OcarinaItem.isPlaying(entity) && entity.getItemInHand(entity.getUsedItemHand()) == stack ? 1.0F : 0.0F;
    }

    /** Whether the entity's arms skip vanilla's idle sway: while playing they hold the ocarina still. */
    public static boolean holdsArmsStill(LivingEntity entity) {
        return OcarinaItem.isPlaying(entity);
    }

    /** Poses both arms. Called once the head has its rotation, in place of posing the arm that uses the item. */
    public static void poseArms(HumanoidModel<?> model) {
        float pitch = Mth.clamp(model.head.xRot, -MAX_HEAD_PITCH, MAX_HEAD_PITCH) - ARM_RAISE;
        model.rightArm.xRot = pitch;
        model.rightArm.yRot = model.head.yRot - ARM_INWARDS;
        model.rightArm.zRot = 0.0F;
        model.leftArm.xRot = pitch;
        model.leftArm.yRot = model.head.yRot + ARM_INWARDS;
        model.leftArm.zRot = 0.0F;
    }

    /**
     * Moves the first-person ocarina to the middle of the view, in place of the vanilla held-item transform. The item is
     * then rendered with its first-person display context, which the playing model sets.
     */
    public static void applyFirstPersonTransform(PoseStack poseStack, HumanoidArm arm, float equipProgress) {
        poseStack.translate(0.0F, FIRST_PERSON_Y + equipProgress * -0.6F, FIRST_PERSON_Z);
    }
}

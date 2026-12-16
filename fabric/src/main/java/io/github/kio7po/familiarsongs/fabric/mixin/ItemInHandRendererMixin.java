package io.github.kio7po.familiarsongs.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.kio7po.familiarsongs.client.OcarinaPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First person while playing: the ocarina is rendered with {@link OcarinaPose}'s transform instead of the vanilla one,
 * and the other hand (its item or bare arm) is not rendered.
 */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Shadow
    public abstract void renderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack poseStack, MultiBufferSource buffer, int light);

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void familiarsongs$renderOcarina(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
            float swingProgress, ItemStack stack, float equipProgress, PoseStack poseStack, MultiBufferSource buffer,
            int light, CallbackInfo ci) {
        if (player.isScoping()) {
            return;
        }
        if (OcarinaPose.hidesHand(player, hand)) {
            ci.cancel();
            return;
        }
        if (!OcarinaPose.isPlayingWith(player, hand)) {
            return;
        }
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;
        poseStack.pushPose();
        OcarinaPose.applyFirstPersonTransform(poseStack, arm, equipProgress);
        renderItem(player, stack, right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                !right, poseStack, buffer, light);
        poseStack.popPose();
        ci.cancel();
    }
}

package io.github.kio7po.familiarsongs.fabric.mixin;

import io.github.kio7po.familiarsongs.client.OcarinaPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person ocarina pose. While an entity uses an item, vanilla only poses the arm that holds it, so posing both
 * arms there leaves the rest of the model setup (crouching, bobbing) as vanilla does it.
 */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Inject(method = "poseRightArm", at = @At("HEAD"), cancellable = true)
    private void familiarsongs$poseRightArm(LivingEntity entity, CallbackInfo ci) {
        familiarsongs$pose(entity, ci);
    }

    @Inject(method = "poseLeftArm", at = @At("HEAD"), cancellable = true)
    private void familiarsongs$poseLeftArm(LivingEntity entity, CallbackInfo ci) {
        familiarsongs$pose(entity, ci);
    }

    private void familiarsongs$pose(LivingEntity entity, CallbackInfo ci) {
        if (OcarinaPose.isPlayingWith(entity, entity.getUsedItemHand())) {
            OcarinaPose.poseArms((HumanoidModel<?>) (Object) this);
            ci.cancel();
        }
    }
}

package io.github.kio7po.familiarsongs.neoforge.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.kio7po.familiarsongs.client.OcarinaPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Skips vanilla's idle arm sway while playing the ocarina, as vanilla does for the spyglass. NeoForge has no hook after
 * the model setup, where the sway is added; the pose itself comes through {@code OcarinaClientExtensions}.
 */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @WrapWithCondition(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/AnimationUtils;bobModelPart(Lnet/minecraft/client/model/geom/ModelPart;FF)V"))
    private boolean familiarsongs$swayArm(ModelPart arm, float ageInTicks, float direction, @Local(argsOnly = true) LivingEntity entity) {
        return !OcarinaPose.holdsArmsStill(entity);
    }
}

package io.github.kio7po.familiarsongs.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.kio7po.familiarsongs.client.OcarinaPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** Connects {@link OcarinaPose} to NeoForge: a custom arm pose and the first-person hand transform. */
public final class OcarinaClientExtensions implements IClientItemExtensions {
    /** The ocarina arm pose, added to {@link HumanoidModel.ArmPose} through {@code META-INF/enumextensions.json}. */
    @SuppressWarnings("unused")
    public static final EnumProxy<HumanoidModel.ArmPose> ARM_POSE = new EnumProxy<>(HumanoidModel.ArmPose.class,
            true, (IArmPoseTransformer) (model, entity, arm) -> OcarinaPose.poseArms(model));

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        return OcarinaPose.isPlayingWith(entity, hand) ? ARM_POSE.getValue() : null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm, ItemStack stack,
            float partialTick, float equipProgress, float swingProgress) {
        if (!OcarinaPose.isPlayingWith(player, arm)) {
            return false;
        }
        OcarinaPose.applyFirstPersonTransform(poseStack, arm, equipProgress);
        return true;
    }
}

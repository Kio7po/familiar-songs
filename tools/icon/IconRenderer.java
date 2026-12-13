package io.github.kio7po.familiarsongs.neoforge.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import io.github.kio7po.familiarsongs.item.FsItems;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Throwaway client code that renders the ocarina item in 3D to {@code <game dir>/icons/ocarina.png} (1024x1024,
 * transparent background) once the title screen is shown, then closes the game. Not part of the build: see README.md.
 */
final class IconRenderer {
    private static final int SIZE = 1024;
    /** Degrees; negative turns the ocarina to the left. */
    private static final float YAW = -30;
    /** Degrees seen from above. */
    private static final float PITCH = 30;
    private static int ticks;

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) || ++ticks != 40) {
            return;
        }
        File dir = new File(mc.gameDirectory, "icons");
        dir.mkdirs();
        TextureTarget target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-0.8F, 0.8F, -0.8F, 0.8F, -10, 10), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack pose = new PoseStack();
        pose.mulPose(Axis.XP.rotationDegrees(PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(YAW));
        Lighting.setupFor3DItems();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        mc.getItemRenderer().renderStatic(new ItemStack(FsItems.ocarina()), ItemDisplayContext.NONE, 0xF000F0,
                OverlayTexture.NO_OVERLAY, pose, buffers, null, 0);
        buffers.endBatch();
        try (NativeImage image = new NativeImage(SIZE, SIZE, false)) {
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
            image.writeToFile(new File(dir, "ocarina.png"));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        RenderSystem.setProjectionMatrix(projection, VertexSorting.ORTHOGRAPHIC_Z);
        target.destroyBuffers();
        mc.getMainRenderTarget().bindWrite(true);
        mc.stop();
    }
}

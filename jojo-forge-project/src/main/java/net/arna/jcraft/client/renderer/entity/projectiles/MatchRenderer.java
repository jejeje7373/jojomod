package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.projectile.MatchProjectile;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class MatchRenderer extends EntityRenderer<MatchProjectile> {
   private static final ResourceLocation texture = JCraft.id("textures/entity/projectiles/match.png");

   public MatchRenderer(Context context) {
      super(context);
   }

   protected int getBlockLightLevel(@NotNull MatchProjectile entity, @NotNull BlockPos pos) {
      return 15;
   }

   public void render(
      MatchProjectile entity, float entityYaw, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int packedLight
   ) {
      if (entity.tickCount >= 2 || !(this.entityRenderDispatcher.camera.getEntity().distanceToSqr(entity) < 12.25)) {
         poseStack.pushPose();
         poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
         poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
         VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(texture));
         Pose pose = poseStack.last();
         int frame = entity.tickCount % 4;
         float v0 = (float)frame * 0.25F;
         float v1 = v0 + 0.25F;
         float s = 0.25F;
         vc.vertex(pose.pose(), -s, -s, 0.0F)
            .color(255, 255, 255, 255)
            .uv(0.0F, v1)
            .overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(packedLight)
            .normal(pose.normal(), 0.0F, 0.0F, 1.0F)
            .endVertex();
         vc.vertex(pose.pose(), s, -s, 0.0F)
            .color(255, 255, 255, 255)
            .uv(1.0F, v1)
            .overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(packedLight)
            .normal(pose.normal(), 0.0F, 0.0F, 1.0F)
            .endVertex();
         vc.vertex(pose.pose(), s, s, 0.0F)
            .color(255, 255, 255, 255)
            .uv(1.0F, v0)
            .overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(packedLight)
            .normal(pose.normal(), 0.0F, 0.0F, 1.0F)
            .endVertex();
         vc.vertex(pose.pose(), -s, s, 0.0F)
            .color(255, 255, 255, 255)
            .uv(0.0F, v0)
            .overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(packedLight)
            .normal(pose.normal(), 0.0F, 0.0F, 1.0F)
            .endVertex();
         poseStack.popPose();
         super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
      }
   }

   @NotNull
   public ResourceLocation getTextureLocation(@NotNull MatchProjectile match) {
      return texture;
   }
}

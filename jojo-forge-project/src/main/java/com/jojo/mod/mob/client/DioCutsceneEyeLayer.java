package com.jojo.mod.mob.client;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.mob.DioBossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders fierce glowing golden eyes and a sharp 3D half-face moonlight rim
 * on DIO during his Tusk Act 4 V-Hit dramatic Time Stop confrontation shot.
 */
public final class DioCutsceneEyeLayer extends RenderLayer<DioBossEntity, PlayerModel<DioBossEntity>> {
   private static final float EYE_OFFSET_X = 1.85F / 16.0F;
   private static final float EYE_OFFSET_Y = -4.10F / 16.0F;
   private static final float EYE_OFFSET_Z = -4.22F / 16.0F;

   public DioCutsceneEyeLayer(RenderLayerParent<DioBossEntity, PlayerModel<DioBossEntity>> parent) {
      super(parent);
   }

   @Override
   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      DioBossEntity entity,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (entity == null || entity.isInvisible()) {
         return;
      }

      TuskAct4VHitClientState.IntroEnemyPose introPose = TuskAct4VHitClientState.getEnemyIntroPose(entity, partialTick);
      if (introPose == null) {
         return;
      }

      PlayerModel<DioBossEntity> model = this.getParentModel();
      if (model.head == null || !model.head.visible) {
         return;
      }

      float age = introPose.age();
      float snapTick = (float)TuskAct4VHitClientState.ENEMY_SNAP_TICK;
      float snapBoost = age >= snapTick ? 1.28F : 1.0F;
      float vfxTime = TuskTimeStopHitClientSupport.getBarrageVfxTime(null, partialTick);
      float pulse = (0.92F + 0.08F * Mth.sin(vfxTime * 0.72F)) * snapBoost;

      poseStack.pushPose();
      try {
         model.head.translateAndRotate(poseStack);
         VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());

         // Both fierce glowing fiery-gold eyes piercing from the comic shadow
         for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            poseStack.translate((float)side * EYE_OFFSET_X, EYE_OFFSET_Y, EYE_OFFSET_Z);
            renderFierceGoldenEyeGlint(poseStack.last().pose(), consumer, vfxTime + (side < 0 ? 0.6F : 0.0F), pulse);
            poseStack.popPose();
         }

         // Harsh moonlight rim hugging one side of DIO's blocky face for split-lighting contrast
         renderHalfFaceMoonlightRim(poseStack.last().pose(), consumer, vfxTime);
      } finally {
         poseStack.popPose();
      }
   }

   private static void renderFierceGoldenEyeGlint(Matrix4f pose, VertexConsumer consumer, float time, float pulse) {
      float flicker = 0.90F + 0.10F * Mth.sin(time * 1.45F);
      float rx = 0.048F * pulse * flicker;
      float ry = 0.020F * pulse;
      // Outer warm amber-gold aura
      emitDiamond(pose, consumer, 0.0F, 0.0F, -0.002F, rx, ry, 1.0F, 0.68F, 0.10F, 0.85F);
      // Horizontal sharp anime eye-glint streak
      emitDiamond(pose, consumer, 0.0F, 0.0F, -0.005F, rx * 1.62F, ry * 0.36F, 1.0F, 0.92F, 0.42F, 0.96F);
      // Blazing white-gold pupil core
      emitDiamond(pose, consumer, 0.0F, 0.0F, -0.006F, rx * 0.44F, ry * 0.66F, 1.0F, 0.99F, 0.86F, 1.0F);
   }

   private static void renderHalfFaceMoonlightRim(Matrix4f pose, VertexConsumer consumer, float time) {
      float pulse = 0.86F + 0.14F * Mth.sin(time * 0.52F);
      float xRim = 4.06F / 16.0F;
      float yTop = -7.65F / 16.0F;
      float yBot = -0.35F / 16.0F;
      float zFront = -4.08F / 16.0F;
      float zMid = -1.65F / 16.0F;
      quadDoubleSided(
         pose, consumer,
         xRim, yTop, zFront,
         xRim, yTop, zMid,
         xRim, yBot, zMid,
         xRim, yBot, zFront,
         0.55F, 0.84F, 1.0F, 0.34F * pulse
      );
      quadDoubleSided(
         pose, consumer,
         xRim - 0.032F, yTop, zFront - 0.004F,
         xRim + 0.006F, yTop, zFront - 0.004F,
         xRim + 0.006F, yBot, zFront - 0.004F,
         xRim - 0.032F, yBot, zFront - 0.004F,
         0.92F, 0.97F, 1.0F, 0.44F * pulse
      );
   }

   private static void emitDiamond(
      Matrix4f pose,
      VertexConsumer consumer,
      float cx,
      float cy,
      float cz,
      float rx,
      float ry,
      float r,
      float g,
      float b,
      float alpha
   ) {
      quadDoubleSided(
         pose, consumer,
         cx, cy - ry, cz,
         cx + rx, cy, cz,
         cx, cy + ry, cz,
         cx - rx, cy, cz,
         r, g, b, alpha
      );
   }

   private static void quadDoubleSided(
      Matrix4f pose,
      VertexConsumer consumer,
      float x0,
      float y0,
      float z0,
      float x1,
      float y1,
      float z1,
      float x2,
      float y2,
      float z2,
      float x3,
      float y3,
      float z3,
      float r,
      float g,
      float b,
      float a
   ) {
      consumer.vertex(pose, x0, y0, z0).color(r, g, b, a).endVertex();
      consumer.vertex(pose, x1, y1, z1).color(r, g, b, a).endVertex();
      consumer.vertex(pose, x2, y2, z2).color(r, g, b, a).endVertex();
      consumer.vertex(pose, x3, y3, z3).color(r, g, b, a).endVertex();

      consumer.vertex(pose, x3, y3, z3).color(r, g, b, a).endVertex();
      consumer.vertex(pose, x2, y2, z2).color(r, g, b, a).endVertex();
      consumer.vertex(pose, x1, y1, z1).color(r, g, b, a).endVertex();
      consumer.vertex(pose, x0, y0, z0).color(r, g, b, a).endVertex();
   }
}

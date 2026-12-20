package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders Johnny Joestar's blue "Dark Determination" anime flame on one eye
 * during Tusk Act 4's Golden Rotation / time-stop confrontation sequences.
 */
public final class TuskDarkDeterminationEyeLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   private static final float EYE_OFFSET_X = 1.85F / 16.0F;
   private static final float EYE_OFFSET_Y = -4.10F / 16.0F;
   private static final float EYE_OFFSET_Z = -4.22F / 16.0F;

   private static final float OUTER_R = 0.04F;
   private static final float OUTER_G = 0.26F;
   private static final float OUTER_B = 1.0F;

   private static final float MID_R = 0.10F;
   private static final float MID_G = 0.72F;
   private static final float MID_B = 1.0F;

   private static final float CORE_R = 0.78F;
   private static final float CORE_G = 0.97F;
   private static final float CORE_B = 1.0F;

   public TuskDarkDeterminationEyeLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
      super(parent);
   }

   @Override
   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      AbstractClientPlayer player,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (player == null || player.isSpectator() || player.isInvisible()) {
         return;
      }

      boolean act4Active = TuskAct4VHitClientState.isActiveForAttacker(player)
         || TuskAct4VTimeStopClientData.isOwner(player.getUUID());
      RaceCinematicClientState.ActiveView cinView = RaceCinematicClientState.getActiveView();
      float cinAge = cinView != null ? RaceCinematicClientState.getAge(partialTick) : -1.0F;
      boolean act3CinFlame = cinView != null
         && cinView.sceneId() == 9
         && player.getId() == cinView.entityId0()
         && cinAge >= 84.0F
         && cinAge < 260.0F;
      if (!act4Active && !act3CinFlame) {
         return;
      }

      PlayerModel<AbstractClientPlayer> model = this.getParentModel();
      if (model.head == null || !model.head.visible) {
         return;
      }

      boolean inCloseup;
      float vfxTime;
      float intensity;
      float pulse;
      if (act4Active) {
         TuskAct4VHitClientState.IntroOwnerPose introPose = TuskAct4VHitClientState.getIntroOwnerPose(player, partialTick);
         inCloseup = introPose != null
            && introPose.age() >= (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK
            && introPose.age() <= (float)TuskAct4VHitClientState.INTRO_FIRE_TICK + 6.0F;
         vfxTime = TuskTimeStopHitClientSupport.getBarrageVfxTime(null, partialTick);
         intensity = inCloseup ? 1.24F : 1.0F;
         pulse = (0.92F + 0.08F * Mth.sin(vfxTime * 0.65F)) * intensity;
      } else {
         float igniteRaw = Mth.clamp((cinAge - 84.0F) / 18.0F, 0.0F, 1.0F);
         float ignite = igniteRaw * igniteRaw * (3.0F - 2.0F * igniteRaw);
         float flareSurge = 1.0F + 0.35F * Mth.sin(igniteRaw * (float)Math.PI);
         float endFade = cinAge > 246.0F ? Mth.clamp((260.0F - cinAge) / 14.0F, 0.0F, 1.0F) : 1.0F;
         inCloseup = cinAge >= 84.0F && cinAge < 158.0F;
         vfxTime = (float)player.tickCount + partialTick;
         intensity = (inCloseup ? 1.32F : 1.08F) * ignite * flareSurge * endFade;
         pulse = (0.92F + 0.08F * Mth.sin(vfxTime * 0.72F)) * intensity;
         if (intensity <= 0.015F) {
            return;
         }
      }

      poseStack.pushPose();
      try {
         model.head.translateAndRotate(poseStack);

         // Left eye: iconic blazing blue Dark Determination flame + fierce cyan-white glint
         poseStack.pushPose();
         poseStack.translate(EYE_OFFSET_X, EYE_OFFSET_Y, EYE_OFFSET_Z);
         Matrix4f leftPose = poseStack.last().pose();
         VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());

         renderEyeCoreFlare(leftPose, consumer, vfxTime, pulse);
         renderFierceEyeGlint(leftPose, consumer, vfxTime, pulse, inCloseup ? 1.0F : 0.65F);
         renderFlameTongue(leftPose, consumer, vfxTime, pulse, 0.34F * pulse, 0.056F * intensity, 0.0F, 0.0F);
         renderFlameTongue(leftPose, consumer, vfxTime + 1.4F, pulse, 0.22F * pulse, 0.036F * intensity, 0.048F, 0.014F);
         renderFlameTongue(leftPose, consumer, vfxTime + 2.9F, pulse, 0.16F * pulse, 0.028F * intensity, -0.026F, 0.010F);
         renderRisingSparks(leftPose, consumer, vfxTime);
         poseStack.popPose();

         // Right eye: fierce glowing cyan-white determination glare + horizontal anime eye-glint
         poseStack.pushPose();
         poseStack.translate(-EYE_OFFSET_X, EYE_OFFSET_Y, EYE_OFFSET_Z);
         Matrix4f rightPose = poseStack.last().pose();
         renderFierceEyeGlint(rightPose, consumer, vfxTime + 0.7F, pulse * 0.92F, inCloseup ? 0.96F : 0.62F);
         poseStack.popPose();

         // Subtle 3D moonlight/neon-cyan split rim light along one side of Johnny's face during the close-up
         if (inCloseup) {
            renderMoonlightHalfFaceRim(poseStack.last().pose(), consumer, vfxTime);
         }
      } finally {
         poseStack.popPose();
      }
   }

   private static void renderEyeCoreFlare(Matrix4f pose, VertexConsumer consumer, float time, float pulse) {
      float outerR = 0.046F * pulse;
      float coreR = 0.024F * pulse;
      float jitterX = Mth.sin(time * 0.92F) * 0.003F;
      float jitterY = Mth.cos(time * 1.15F) * 0.003F;

      emitDiamond(pose, consumer, jitterX, jitterY, 0.0F, outerR * 1.25F, outerR * 0.72F, MID_R, MID_G, MID_B, 0.90F);
      emitDiamond(pose, consumer, jitterX, jitterY, -0.004F, coreR * 1.15F, coreR * 0.65F, CORE_R, CORE_G, CORE_B, 0.98F);
   }

   private static void renderFierceEyeGlint(Matrix4f pose, VertexConsumer consumer, float time, float pulse, float alphaScale) {
      float flicker = 0.90F + 0.10F * Mth.sin(time * 1.35F);
      float rx = 0.044F * pulse * flicker;
      float ry = 0.018F * pulse;
      emitDiamond(pose, consumer, 0.0F, 0.0F, -0.002F, rx, ry, MID_R, MID_G, MID_B, 0.78F * alphaScale);
      emitDiamond(pose, consumer, 0.0F, 0.0F, -0.005F, rx * 1.55F, ry * 0.36F, CORE_R, CORE_G, CORE_B, 0.92F * alphaScale);
      emitDiamond(pose, consumer, 0.0F, 0.0F, -0.006F, rx * 0.42F, ry * 0.68F, 1.0F, 1.0F, 1.0F, 0.98F * alphaScale);
   }

   private static void renderMoonlightHalfFaceRim(Matrix4f pose, VertexConsumer consumer, float time) {
      float pulse = 0.85F + 0.15F * Mth.sin(time * 0.48F);
      float xRim = 4.06F / 16.0F;
      float yTop = -7.65F / 16.0F;
      float yBot = -0.35F / 16.0F;
      float zFront = -4.08F / 16.0F;
      float zMid = -1.65F / 16.0F;
      // Neon-cyan / silver moonlight edge catching the illuminated cheek & temple plane
      quadDoubleSided(
         pose, consumer,
         xRim, yTop, zFront,
         xRim, yTop, zMid,
         xRim, yBot, zMid,
         xRim, yBot, zFront,
         0.22F, 0.82F, 1.0F, 0.36F * pulse
      );
      // Thin crisp front-edge rim catching brow and cheekbone
      quadDoubleSided(
         pose, consumer,
         xRim - 0.032F, yTop, zFront - 0.004F,
         xRim + 0.006F, yTop, zFront - 0.004F,
         xRim + 0.006F, yBot, zFront - 0.004F,
         xRim - 0.032F, yBot, zFront - 0.004F,
         0.72F, 0.97F, 1.0F, 0.44F * pulse
      );
   }

   private static void renderFlameTongue(
      Matrix4f pose,
      VertexConsumer consumer,
      float time,
      float pulse,
      float height,
      float baseHalfWidth,
      float driftX,
      float driftZ
   ) {
      int segments = 10;
      float prevX = 0.0F;
      float prevY = 0.015F;
      float prevZ = 0.0F;
      float prevOuterW = baseHalfWidth;
      float prevMidW = baseHalfWidth * 0.68F;
      float prevCoreW = baseHalfWidth * 0.36F;

      for (int i = 1; i <= segments; i++) {
         float t = (float)i / (float)segments;
         float curY = 0.015F - height * t;
         float sway = Mth.sin(time * 0.58F - t * 4.4F) * (0.014F + 0.034F * t)
            + Mth.cos(time * 1.07F - t * 6.8F) * 0.010F * t;
         float curX = driftX * t + sway + t * 0.055F;
         float curZ = driftZ * t + Mth.cos(time * 0.49F - t * 3.8F) * 0.016F * t + t * 0.032F;

         float taper = (float)Math.pow((double)(1.0F - t * 0.94F), 0.72);
         float curOuterW = baseHalfWidth * taper * pulse;
         float curMidW = curOuterW * 0.68F;
         float curCoreW = curOuterW * 0.36F;

         float outerAlpha = 0.70F * (1.0F - t * 0.85F);
         float midAlpha = 0.92F * (1.0F - t * 0.78F);
         float coreAlpha = 0.98F * Math.max(0.0F, 1.0F - t * 1.15F);

         emitCrossedFlameBand(
            pose, consumer,
            prevX, prevY, prevZ, prevOuterW,
            curX, curY, curZ, curOuterW,
            OUTER_R, OUTER_G, OUTER_B, outerAlpha
         );
         emitCrossedFlameBand(
            pose, consumer,
            prevX, prevY, prevZ - 0.002F, prevMidW,
            curX, curY, curZ - 0.002F, curMidW,
            MID_R, MID_G, MID_B, midAlpha
         );
         if (coreAlpha > 0.02F) {
            emitCrossedFlameBand(
               pose, consumer,
               prevX, prevY, prevZ - 0.004F, prevCoreW,
               curX, curY, curZ - 0.004F, curCoreW,
               CORE_R, CORE_G, CORE_B, coreAlpha
            );
         }

         prevX = curX;
         prevY = curY;
         prevZ = curZ;
         prevOuterW = curOuterW;
         prevMidW = curMidW;
         prevCoreW = curCoreW;
      }
   }

   private static void renderRisingSparks(Matrix4f pose, VertexConsumer consumer, float time) {
      for (int i = 0; i < 4; i++) {
         float phase = ((time * 0.065F + (float)i * 0.25F) % 1.0F);
         float y = -0.04F - phase * 0.34F;
         float x = phase * 0.075F + Mth.sin(time * 0.45F + (float)i * 1.9F) * 0.028F;
         float z = phase * 0.035F + Mth.cos(time * 0.38F + (float)i * 2.1F) * 0.018F;
         float size = (0.014F + 0.006F * Mth.sin(phase * 3.1415927F)) * (1.0F - phase * 0.6F);
         float alpha = (1.0F - phase) * 0.92F;
         emitDiamond(pose, consumer, x, y, z, size, size * 1.4F, MID_R, MID_G, MID_B, alpha);
         emitDiamond(pose, consumer, x, y, z - 0.002F, size * 0.55F, size * 0.85F, CORE_R, CORE_G, CORE_B, alpha);
      }
   }

   private static void emitCrossedFlameBand(
      Matrix4f pose,
      VertexConsumer consumer,
      float x0,
      float y0,
      float z0,
      float w0,
      float x1,
      float y1,
      float z1,
      float w1,
      float r,
      float g,
      float b,
      float alpha
   ) {
      // Plane 1: facing camera / face front (X-spread)
      quadDoubleSided(
         pose, consumer,
         x0 - w0, y0, z0,
         x0 + w0, y0, z0,
         x1 + w1, y1, z1,
         x1 - w1, y1, z1,
         r, g, b, alpha
      );
      // Plane 2: angled depth plane so the flame looks volumetric from 3/4 angles
      float wx0 = w0 * 0.50F;
      float wz0 = w0 * 0.866F;
      float wx1 = w1 * 0.50F;
      float wz1 = w1 * 0.866F;
      quadDoubleSided(
         pose, consumer,
         x0 - wx0, y0, z0 - wz0,
         x0 + wx0, y0, z0 + wz0,
         x1 + wx1, y1, z1 + wz1,
         x1 - wx1, y1, z1 - wz1,
         r, g, b, alpha * 0.85F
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

package com.jojo.mod.client.effect;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.stand.TuskClientData;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Decoracion directa del brazo nativo de Minecraft para Johnny Joestar / Tusk (1a y 3a persona):
 * 1. Skin Overlay pixel-art de estrellas celestes y amarillas con borde oscuro (Part 7).
 * 2. Brazalete / armadura dorsal voxelizada 3D (caparazon plateado-celeste con costillas oseas).
 * 3. "Las unas arriba": 5 discos giratorios encima de las puntas de los dedos (indice principal
 *    con vortice concéntrico celeste/azul electrico a (ticks+partialTick)*45°, espirales de viento,
 *    particulas de estrellas despedidas y estelas radiales 3D; los otros 4 dedos mas pequenos).
 */
public final class TuskHandAnimeVfx {
   private static final ResourceLocation TEX_ARM_STAR_OVERLAY = new ResourceLocation("jojo", "textures/effect/tusk/tusk_arm_star_overlay.png");
   private static final ResourceLocation TEX_CARAPACE_ARMOR = new ResourceLocation("jojo", "textures/effect/tusk/tusk_carapace_armor.png");
   private static final ResourceLocation TEX_GALAXY_OUTER = new ResourceLocation("jojo", "textures/effect/tusk_galaxy_outer.png");
   private static final ResourceLocation TEX_GALAXY_INNER = new ResourceLocation("jojo", "textures/effect/tusk_galaxy_inner.png");
   private static final ResourceLocation TEX_CORE_GLOW = new ResourceLocation("jojo", "textures/effect/tusk_core_glow.png");

   private static final RenderType OVERLAY_TRANSLUCENT_TYPE = RenderType.entityTranslucent(TEX_ARM_STAR_OVERLAY);
   private static final RenderType OVERLAY_GLOW_TYPE = VfxRenderType.createTexturedAdditive("jojo_tusk_arm_star_glow", TEX_ARM_STAR_OVERLAY, false);
   private static final RenderType CARAPACE_TRANSLUCENT_TYPE = RenderType.entityTranslucent(TEX_CARAPACE_ARMOR);
   private static final RenderType GALAXY_OUTER_ADDITIVE_TYPE = VfxRenderType.createTexturedAdditive("jojo_tusk_galaxy_outer_additive", TEX_GALAXY_OUTER);
   private static final RenderType GALAXY_INNER_ADDITIVE_TYPE = VfxRenderType.createTexturedAdditive("jojo_tusk_galaxy_inner_additive", TEX_GALAXY_INNER);
   private static final RenderType CORE_GLOW_ADDITIVE_TYPE = VfxRenderType.createTexturedAdditive("jojo_tusk_core_glow_additive", TEX_CORE_GLOW);
   private static final RenderType GLOW_COLOR_ADDITIVE_TYPE = VfxRenderType.createColorAdditive("jojo_tusk_hand_glow_additive");

   private static final ModelPart CARAPACE_RIGHT_CLASSIC = buildCarapaceArmorPart(false, true);
   private static final ModelPart CARAPACE_RIGHT_SLIM = buildCarapaceArmorPart(true, true);
   private static final ModelPart CARAPACE_LEFT_CLASSIC = buildCarapaceArmorPart(false, false);
   private static final ModelPart CARAPACE_LEFT_SLIM = buildCarapaceArmorPart(true, false);

   private TuskHandAnimeVfx() {
   }

   public static void renderFirstPersonArm(PoseStack poseStack, MultiBufferSource buffer, HumanoidArm side, float partialTick) {
      renderFirstPersonArm(poseStack, buffer, side, partialTick, LightTexture.FULL_BRIGHT);
   }

   private static Vector3f computeFirstPersonMuzzleLocal(HumanoidArm side, boolean slim) {
      boolean isRight = side == HumanoidArm.RIGHT;
      float centerX = armCenterX(side, slim);
      float halfW = slim ? 0.09375F : 0.125F;
      float outSign = isRight ? -1.0F : 1.0F;
      float mx = centerX + outSign * (halfW * 0.20F);
      float my = 0.635F;
      float mz = -0.02F;
      return new Vector3f(mx, my, mz);
   }

   /**
    * Llamado directamente desde ItemInHandRenderer.renderPlayerArm usando el PoseStack
    * exacto de primera persona (bobbing, swing, equip o pose finger-gun al apuntar).
    */
   public static void renderFirstPersonArm(
      PoseStack poseStack, MultiBufferSource buffer, HumanoidArm side, float partialTick, int packedLight
   ) {
      if (poseStack == null || buffer == null || side == null) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.level == null || mc.player == null) {
         return;
      }
      AbstractClientPlayer player = mc.player;
      if (player.isSpectator() || player.isInvisible()) {
         return;
      }
      if (side != HumanoidArm.RIGHT && side != player.getMainArm()) {
         return;
      }
      EntityRenderer<? super AbstractClientPlayer> rawRenderer = mc.getEntityRenderDispatcher().getRenderer(player);
      if (!(rawRenderer instanceof PlayerRenderer playerRenderer)) {
         return;
      }
      PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
      ModelPart arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
      if (arm == null || !arm.visible) {
         return;
      }

      boolean slim = "slim".equals(player.getModelName());
      float p = TuskNativeArmState.getVisualProgress(player, partialTick);
      float fireT = TuskNativeArmState.getNailFireFlashProgress(player, side, partialTick);
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      boolean suppressed = (p <= 0.001F && fireT < 0.0F)
         || side != HumanoidArm.RIGHT
         || TuskAct4VHitClientState.getLocalCinematicView(partialTick) != null
         || (view != null && view.sceneId() == 8 && player.getId() == view.entityId0());

      poseStack.pushPose();
      boolean rendered = false;
      try {
         arm.translateAndRotate(poseStack);
         if (side == player.getMainArm() || side == HumanoidArm.RIGHT) {
            Vector3f muzzleLocal = computeFirstPersonMuzzleLocal(side, slim);
            Vector4f clip = new Vector4f(muzzleLocal.x(), muzzleLocal.y(), muzzleLocal.z(), 1.0F);
            poseStack.last().pose().transform(clip);
            RenderSystem.getModelViewMatrix().transform(clip);
            RenderSystem.getProjectionMatrix().transform(clip);
            if (Float.isFinite(clip.w) && clip.w > 1.0E-4F) {
               float ndcX = clip.x / clip.w;
               float ndcY = clip.y / clip.w;
               if (Float.isFinite(ndcX) && Float.isFinite(ndcY) && Math.abs(ndcX) <= 1.6F && Math.abs(ndcY) <= 1.6F) {
                  TuskAct1ShotClientEffects.recordFirstPersonArmTipNdc(ndcX, ndcY);
               }
            }
         }
         if (suppressed) {
            return;
         }
         rendered = true;
         int nails = TuskClientData.getRightNails();
         float clampedPartial = Mth.clamp(partialTick, 0.0F, 1.0F);
         float timeTicks = (float)player.tickCount + clampedPartial;
         float spinPhase = TuskNativeArmState.getSpinPhase(player, clampedPartial);
         boolean allowNewSparks = TuskNativeArmState.isSpawningSparks(player);
         float deactivationTick = TuskNativeArmState.getDeactivationTick(player);
         float aimProgress = TuskNativeArmState.getAimProgress(partialTick);

         if (p > 0.001F) {
            renderHandEffect(
               poseStack, buffer, side, slim, nails, timeTicks, spinPhase, true, p, p, aimProgress, allowNewSparks, deactivationTick, packedLight
            );
         }
         if (fireT >= 0.0F) {
            renderNailFireArmRingsAndBulb(
               poseStack, buffer, side, slim, fireT, TuskNativeArmState.isNailFireFlashBlue(player, HumanoidArm.RIGHT), true
            );
         }
      } finally {
         if (rendered) {
            flushIfBuffered(buffer);
            resetSafeGlState();
         }
         poseStack.popPose();
      }
   }

   public static void renderThirdPersonArmTracked(
      PoseStack poseStack,
      MultiBufferSource buffer,
      PlayerModel<AbstractClientPlayer> model,
      AbstractClientPlayer player,
      HumanoidArm side,
      boolean slim,
      int activeNails,
      float partialTick,
      float ageInTicks,
      int packedLight
   ) {
      if (poseStack == null || buffer == null || model == null || player == null || side == null) {
         return;
      }
      float p = TuskNativeArmState.getVisualProgress(player, partialTick);
      float fireT = TuskNativeArmState.getNailFireFlashProgress(player, side, partialTick);
      if (p <= 0.001F && fireT < 0.0F) {
         return;
      }
      ModelPart arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
      if (arm == null || !arm.visible) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      float clampedPartial = Mth.clamp(partialTick, 0.0F, 1.0F);
      float timeTicks = (float)player.tickCount + clampedPartial;
      float spinPhase = TuskNativeArmState.getSpinPhase(player, clampedPartial);
      boolean allowNewSparks = TuskNativeArmState.isSpawningSparks(player);
      float deactivationTick = TuskNativeArmState.getDeactivationTick(player);
      float aimProgress = (mc != null && player == mc.player && side == HumanoidArm.RIGHT)
         ? TuskNativeArmState.getAimProgress(partialTick)
         : 0.0F;

      poseStack.pushPose();
      try {
         arm.translateAndRotate(poseStack);
         if (p > 0.001F) {
            renderHandEffect(
               poseStack, buffer, side, slim, activeNails, timeTicks, spinPhase, false, p, p, aimProgress, allowNewSparks, deactivationTick, packedLight
            );
         }
         if (fireT >= 0.0F) {
            renderNailFireArmRingsAndBulb(
               poseStack, buffer, side, slim, fireT, TuskNativeArmState.isNailFireFlashBlue(player, side), false
            );
         }
      } finally {
         flushIfBuffered(buffer);
         resetSafeGlState();
         poseStack.popPose();
      }
   }

   public static void renderThirdPersonArm(
      PoseStack poseStack,
      MultiBufferSource buffer,
      PlayerModel<AbstractClientPlayer> model,
      AbstractClientPlayer player,
      HumanoidArm side,
      boolean slim,
      int activeNails,
      float ageInTicks
   ) {
      renderThirdPersonArmStaged(poseStack, buffer, model, player, side, slim, activeNails, ageInTicks, 1.0F, 1.0F, LightTexture.FULL_BRIGHT);
   }

   public static void renderThirdPersonArmStaged(
      PoseStack poseStack,
      MultiBufferSource buffer,
      PlayerModel<AbstractClientPlayer> model,
      AbstractClientPlayer player,
      HumanoidArm side,
      boolean slim,
      int activeNails,
      float ageInTicks,
      float starIntensity,
      float nailSpinIntensity
   ) {
      renderThirdPersonArmStaged(poseStack, buffer, model, player, side, slim, activeNails, ageInTicks, starIntensity, nailSpinIntensity, LightTexture.FULL_BRIGHT);
   }

   public static void renderThirdPersonArmStaged(
      PoseStack poseStack,
      MultiBufferSource buffer,
      PlayerModel<AbstractClientPlayer> model,
      AbstractClientPlayer player,
      HumanoidArm side,
      boolean slim,
      int activeNails,
      float ageInTicks,
      float starIntensity,
      float nailSpinIntensity,
      int packedLight
   ) {
      if (poseStack == null || buffer == null || model == null || player == null || side == null) {
         return;
      }
      if (starIntensity <= 0.001F && nailSpinIntensity <= 0.001F) {
         return;
      }
      ModelPart arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
      if (arm == null || !arm.visible) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      float aimProgress = (mc != null && player == mc.player && side == HumanoidArm.RIGHT)
         ? TuskNativeArmState.getAimProgress(mc.getFrameTime())
         : 0.0F;

      poseStack.pushPose();
      try {
         arm.translateAndRotate(poseStack);
         renderHandEffect(
            poseStack,
            buffer,
            side,
            slim,
            activeNails,
            ageInTicks,
            ageInTicks,
            false,
            starIntensity,
            nailSpinIntensity,
            aimProgress,
            nailSpinIntensity > 0.05F,
            -1.0F,
            packedLight
         );
      } finally {
         poseStack.popPose();
      }
   }

   /**
    * Una individual en espacio local del brazo (ej. Escena 9 de Tusk ACT 3 en TuskAct3BentArmLayer).
    */
   public static void renderSingleNailInArmSpace(
      PoseStack poseStack, MultiBufferSource buffer, HumanoidArm side, boolean slim, float ageInTicks
   ) {
      if (poseStack == null || buffer == null || side == null) {
         return;
      }
      float centerX = armCenterX(side, slim);
      boolean isRight = side == HumanoidArm.RIGHT;

      poseStack.pushPose();
      try {
         poseStack.translate(0.0F, 0.048F, 0.068F);
         renderGalaxySpiralNail(poseStack, buffer, centerX, 0.638F, 0.0F, isRight, false, 0, true, ageInTicks, ageInTicks, 1.45F, 1.0F);
         flushIfBuffered(buffer);
      } finally {
         resetSafeGlState();
         poseStack.popPose();
      }
   }

   private static void renderHandEffect(
      PoseStack poseStack,
      MultiBufferSource buffer,
      HumanoidArm side,
      boolean slim,
      int activeNails,
      float timeTicks,
      float spinPhase,
      boolean firstPerson,
      float starIntensity,
      float nailSpinIntensity,
      float aimProgress,
      boolean allowNewSparks,
      float deactivationTick,
      int packedLight
   ) {
      boolean isRight = side == HumanoidArm.RIGHT;
      float centerX = armCenterX(side, slim);
      float halfW = slim ? 0.09375F : 0.125F;

      try {
         if (starIntensity > 0.001F) {
            // 1. Capa de estrellas diminutas sobre el brazo nativo con fade escalonado por bandas
            renderNativeArmStarOverlay(poseStack, buffer, isRight, slim, timeTicks, starIntensity, packedLight);

            // 2. Brazalete / caparazon dorsal gris-celeste en la muneca/antebrazo con fade y ligero encogimiento
            renderDorsalTuskCarapace(poseStack, buffer, centerX, isRight, slim, starIntensity, packedLight);
         }

         // 3. "Las unas arriba": 5 mini galaxias espirales brillantes encima de la mano
         int count = Mth.clamp(activeNails, 0, 5);
         float nailAlpha = Mth.clamp(nailSpinIntensity, 0.0F, 1.0F);
         if (count > 0 && nailAlpha > 0.001F) {
            float widthScale = (firstPerson ? (slim ? 0.85F : 1.0F) : (slim ? 0.76F : 1.0F)) * 1.40F;
            float baseScale = widthScale * nailAlpha;
            if (firstPerson) {
               float outSign = isRight ? -1.0F : 1.0F;
               float rowHalfSpanZ = 0.132F;
               for (int i = 0; i < count; i++) {
                  float u = ((float)i - 2.0F) * 0.5F;
                  float arch = 1.0F - Math.abs(u) * 0.35F;
                  float fx = centerX + outSign * (halfW + 0.044F);
                  float fy = 0.592F + arch * 0.016F;
                  float fz = u * rowHalfSpanZ;
                  boolean isIndex = i == 0;
                  float fingerScale = isIndex ? baseScale * (1.0F + aimProgress * 0.16F) : baseScale;
                  renderGalaxySpiralNail(
                     poseStack, buffer, fx, fy, fz, isRight, true, i, isIndex, timeTicks, spinPhase, fingerScale, nailAlpha
                  );
               }
            } else {
               float rowHalfSpanX = halfW * 1.04F;
               float indexSignX = isRight ? -1.0F : 1.0F;
               for (int i = 0; i < count; i++) {
                  float u = ((float)i - 2.0F) * 0.5F;
                  float arch = 1.0F - Math.abs(u) * 0.35F;
                  float fx = centerX + indexSignX * u * rowHalfSpanX;
                  float fy = 0.652F + arch * 0.010F;
                  float fz = -0.056F + (1.0F - arch) * 0.018F;
                  boolean isIndex = i == 0;
                  float fingerScale = isIndex ? baseScale * (1.0F + aimProgress * 0.16F) : baseScale;
                  renderGalaxySpiralNail(
                     poseStack, buffer, fx, fy, fz, isRight, false, i, isIndex, timeTicks, spinPhase, fingerScale, nailAlpha
                  );
               }
            }
         }

         flushIfBuffered(buffer);
      } finally {
         resetSafeGlState();
      }
   }

   private static void renderNativeArmStarOverlay(
      PoseStack poseStack, MultiBufferSource buffer, boolean isRight, boolean slim, float timeTicks, float intensity, int packedLight
   ) {
      float a = Mth.clamp(intensity, 0.0F, 1.0F);
      if (a <= 0.001F) {
         return;
      }
      float w = slim ? 3.0F : 4.0F;
      float xBox = isRight ? (slim ? -2.0F : -3.0F) : -1.0F;
      float infl = 0.28F;
      float minX = (xBox - infl) / 16.0F;
      float maxX = (xBox + w + infl) / 16.0F;
      float minY = (-2.0F - infl) / 16.0F;
      float maxY = (10.0F + infl) / 16.0F;
      float minZ = (-2.0F - infl) / 16.0F;
      float maxZ = (2.0F + infl) / 16.0F;

      float baseU = slim ? 16.0F : 0.0F;
      float baseV = (isRight ? 0.0F : 16.0F) + 4.0F;

      float[] faceStartX = new float[]{minX, minX, maxX, maxX};
      float[] faceStartZ = new float[]{maxZ, minZ, minZ, maxZ};
      float[] faceEndX = new float[]{minX, maxX, maxX, minX};
      float[] faceEndZ = new float[]{minZ, minZ, maxZ, maxZ};
      float[] faceNormX = new float[]{-1.0F, 0.0F, 1.0F, 0.0F};
      float[] faceNormZ = new float[]{0.0F, -1.0F, 0.0F, 1.0F};
      float[] faceU0 = new float[]{baseU, baseU + 4.0F, baseU + 4.0F + w, baseU + 8.0F + w};
      float[] faceU1 = new float[]{baseU + 4.0F, baseU + 4.0F + w, baseU + 8.0F + w, baseU + 8.0F + 2.0F * w};
      float[] faceLag = new float[]{0.0F, 0.035F, 0.07F, 0.05F};

      float[] bandT = new float[]{0.0F, 45.0F / 96.0F, 62.5F / 96.0F, 1.0F};
      float[] bandLag = new float[]{0.20F, 0.10F, 0.0F};

      float pulse = 0.16F + 0.20F * (0.5F + 0.5F * Mth.sin(timeTicks * 0.24F));
      VertexConsumer baseBuf = buffer.getBuffer(OVERLAY_TRANSLUCENT_TYPE);
      VertexConsumer glowBuf = buffer.getBuffer(OVERLAY_GLOW_TYPE);
      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();

      for (int band = 0; band < 3; band++) {
         float t0 = bandT[band];
         float t1 = bandT[band + 1];
         float y0 = Mth.lerp(t0, minY, maxY);
         float y1 = Mth.lerp(t1, minY, maxY);
         float v0 = (baseV + t0 * 12.0F) / 32.0F;
         float v1 = (baseV + t1 * 12.0F) / 32.0F;

         for (int face = 0; face < 4; face++) {
            float lag = bandLag[band] + faceLag[face];
            float localP = TuskNativeArmState.smoothStep(Mth.clamp((a - lag) / (1.0F - lag), 0.0F, 1.0F));
            if (localP <= 0.001F) {
               continue;
            }
            float u0 = faceU0[face] / 32.0F;
            float u1 = faceU1[face] / 32.0F;
            drawArmOverlayBandQuad(
               pose,
               normal,
               baseBuf,
               faceStartX[face],
               y0,
               faceStartZ[face],
               faceEndX[face],
               y1,
               faceEndZ[face],
               faceNormX[face],
               faceNormZ[face],
               u0,
               u1,
               v0,
               v1,
               1.0F,
               1.0F,
               1.0F,
               0.98F * localP,
               packedLight
            );
            drawArmOverlayBandQuad(
               pose,
               normal,
               glowBuf,
               faceStartX[face],
               y0,
               faceStartZ[face],
               faceEndX[face],
               y1,
               faceEndZ[face],
               faceNormX[face],
               faceNormZ[face],
               u0,
               u1,
               v0,
               v1,
               0.72F,
               0.96F,
               1.0F,
               pulse * localP,
               LightTexture.FULL_BRIGHT
            );
         }
      }
   }

   private static void drawArmOverlayBandQuad(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer buf,
      float xA,
      float y0,
      float zA,
      float xB,
      float y1,
      float zB,
      float nx,
      float nz,
      float u0,
      float u1,
      float v0,
      float v1,
      float r,
      float g,
      float b,
      float a,
      int light
   ) {
      buf.vertex(pose, xA, y0, zA).color(r, g, b, a).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, nx, 0.0F, nz).endVertex();
      buf.vertex(pose, xA, y1, zA).color(r, g, b, a).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, nx, 0.0F, nz).endVertex();
      buf.vertex(pose, xB, y1, zB).color(r, g, b, a).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, nx, 0.0F, nz).endVertex();
      buf.vertex(pose, xB, y0, zB).color(r, g, b, a).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, nx, 0.0F, nz).endVertex();
   }

   private static void renderDorsalTuskCarapace(
      PoseStack poseStack, MultiBufferSource buffer, float centerX, boolean isRight, boolean slim, float intensity, int packedLight
   ) {
      float a = Mth.clamp(intensity, 0.0F, 1.0F);
      if (a <= 0.001F) {
         return;
      }
      ModelPart carapace = isRight
         ? (slim ? CARAPACE_RIGHT_SLIM : CARAPACE_RIGHT_CLASSIC)
         : (slim ? CARAPACE_LEFT_SLIM : CARAPACE_LEFT_CLASSIC);
      float shrink = Mth.lerp(a, 0.72F, 1.0F);
      poseStack.pushPose();
      poseStack.translate(centerX, 0.2625F, 0.0F);
      poseStack.scale(shrink, shrink, shrink);
      poseStack.translate(-centerX, -0.2625F, 0.0F);
      VertexConsumer armorBuf = buffer.getBuffer(CARAPACE_TRANSLUCENT_TYPE);
      carapace.render(poseStack, armorBuf, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, a);
      poseStack.popPose();
   }

   private static float computeNailVerticalBob(int fingerIndex, float timeTicks, float alphaMul) {
      return Mth.sin(timeTicks * 0.16F + (float)fingerIndex * 0.8F) * 0.0045F * alphaMul;
   }

   private static void applyNailBaseOrientation(
      PoseStack poseStack, float fx, float fy, float fz, boolean isRight, boolean firstPerson
   ) {
      poseStack.translate(fx, fy, fz);
      if (firstPerson) {
         float outSign = isRight ? -1.0F : 1.0F;
         poseStack.mulPose(Axis.YP.rotationDegrees(outSign * 90.0F));
         poseStack.mulPose(Axis.XP.rotationDegrees(18.0F));
      } else {
         poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
      }
   }

   /**
    * Mini galaxia espiral plana, afilada y luminosa encima de cada una (1a y 3a persona):
    * 1. Capa exterior: espiral azul electrico (#0055FF -> #00BFFF) girando a spinPhase * 35°
    * 2. Capa media (+0.002f): espiral cian brillante (#00FFFF), escala 0.75f, girando a spinPhase * 55°
    * 3. Nucleo (+0.004f): destello radial blanco puro, escala 0.35f
    * 4. Polvo estelar: 7 puntos blanco/cian orbitando dentro del disco plano.
    */
   private static void renderGalaxySpiralNail(
      PoseStack poseStack,
      MultiBufferSource buffer,
      float fx,
      float fy,
      float fz,
      boolean isRight,
      boolean firstPerson,
      int fingerIndex,
      boolean isIndex,
      float timeTicks,
      float spinPhase,
      float scaleMul,
      float intensity
   ) {
      float alphaMul = Mth.clamp(intensity, 0.0F, 1.0F);
      if (alphaMul <= 0.001F) {
         return;
      }
      float dirSign = isRight ? 1.0F : -1.0F;
      float verticalBob = computeNailVerticalBob(fingerIndex, timeTicks, alphaMul);
      float outerR = (isIndex ? 0.036F : 0.030F) * scaleMul;

      RenderSystem.depthMask(false);
      poseStack.pushPose();
      applyNailBaseOrientation(poseStack, fx, fy, fz, isRight, firstPerson);
      if (firstPerson) {
         poseStack.translate(0.0F, 0.0F, verticalBob);
         poseStack.scale(1.06F, 0.78F, 1.0F);
      } else {
         poseStack.translate(0.0F, 0.0F, verticalBob);
      }

      // 1. Capa exterior: espiral galactica azul electrico (#0055FF a #00BFFF) girando a 35° * p/tick
      float outerRot = (spinPhase * 35.0F + (float)fingerIndex * 43.0F) * dirSign;
      VertexConsumer outerBuf = buffer.getBuffer(GALAXY_OUTER_ADDITIVE_TYPE);
      poseStack.pushPose();
      poseStack.mulPose(Axis.ZP.rotationDegrees(outerRot));
      drawTexturedEmissiveQuad(poseStack.last().pose(), poseStack.last().normal(), outerBuf, outerR, 0.52F, 0.90F, 1.0F, 0.96F * alphaMul);
      poseStack.popPose();

      // 2. Capa media (+0.002f): espiral cian brillante (#00FFFF), escala 0.75f, girando a 55° * p/tick
      float innerRot = (spinPhase * 55.0F + (float)fingerIndex * 61.0F) * dirSign;
      VertexConsumer innerBuf = buffer.getBuffer(GALAXY_INNER_ADDITIVE_TYPE);
      poseStack.pushPose();
      poseStack.translate(0.0F, 0.0F, 0.002F);
      poseStack.mulPose(Axis.ZP.rotationDegrees(innerRot));
      drawTexturedEmissiveQuad(poseStack.last().pose(), poseStack.last().normal(), innerBuf, outerR * 0.75F, 0.0F, 1.0F, 1.0F, 0.98F * alphaMul);
      poseStack.popPose();

      // 3. Nucleo (+0.004f): destello radial blanco puro, escala 0.35f
      VertexConsumer coreBuf = buffer.getBuffer(CORE_GLOW_ADDITIVE_TYPE);
      poseStack.pushPose();
      poseStack.translate(0.0F, 0.0F, 0.004F);
      poseStack.mulPose(Axis.ZP.rotationDegrees(spinPhase * 18.0F * dirSign + (float)fingerIndex * 29.0F));
      drawTexturedEmissiveQuad(poseStack.last().pose(), poseStack.last().normal(), coreBuf, outerR * 0.35F, 1.0F, 1.0F, 1.0F, 1.0F * alphaMul);
      poseStack.popPose();

      // 4. Polvo estelar: 7 puntos diminutos blanco/cian orbitando dentro del disco plano
      VertexConsumer dustBuf = buffer.getBuffer(GLOW_COLOR_ADDITIVE_TYPE);
      poseStack.pushPose();
      poseStack.translate(0.0F, 0.0F, 0.003F);
      Matrix4f m = poseStack.last().pose();
      for (int d = 0; d < 7; d++) {
         float frac = (float)(d + 1) / 7.0F;
         float orbitR = outerR * Mth.lerp(frac, 0.30F, 0.88F);
         float ang = (spinPhase * (0.44F + 0.08F * (float)(d % 3)) + (float)(fingerIndex * 11 + d * 5) * 0.67F) * dirSign;
         float dx = Mth.cos(ang) * orbitR;
         float dy = Mth.sin(ang) * orbitR;
         float pulse = 0.65F + 0.35F * Mth.sin(timeTicks * 0.45F + (float)(d * 2 + fingerIndex));
         float ptR = outerR * ((d & 1) == 0 ? 0.055F : 0.042F);
         boolean white = (d & 1) == 0;
         float dr = white ? 1.0F : 0.0F;
         float dg = 1.0F;
         float db = 1.0F;
         float da = 0.92F * alphaMul * pulse;

         dustBuf.vertex(m, dx, dy - ptR, 0.0F).color(dr, dg, db, da).endVertex();
         dustBuf.vertex(m, dx + ptR, dy, 0.0F).color(dr, dg, db, da).endVertex();
         dustBuf.vertex(m, dx, dy + ptR, 0.0F).color(dr, dg, db, da).endVertex();
         dustBuf.vertex(m, dx - ptR, dy, 0.0F).color(dr, dg, db, da).endVertex();
      }
      poseStack.popPose();

      poseStack.popPose();
   }

   /**
    * Anillos azules/dorados finos rodeando la mano que dispara + bulb esferico en 1P,
    * visibles UNICAMENTE durante nailFireFlashTicks (~0.30s) y con fade-out suave.
    */
   private static void renderNailFireArmRingsAndBulb(
      PoseStack poseStack, MultiBufferSource buffer, HumanoidArm side, boolean slim, float fireT, boolean bluePalette, boolean firstPerson
   ) {
      float t = Mth.clamp(fireT, 0.0F, 1.0F);
      float fade = (1.0F - t) * (1.0F - t);
      if (fade <= 0.01F) {
         return;
      }
      boolean isRight = side == HumanoidArm.RIGHT;
      float dirSign = isRight ? 1.0F : -1.0F;
      float centerX = armCenterX(side, slim);
      float expand = Mth.sqrt(t);

      float outerR = bluePalette ? 0.0F : 1.0F;
      float outerG = bluePalette ? 0.75F : 0.78F;
      float outerB = bluePalette ? 1.0F : 0.14F;
      float midR = bluePalette ? 0.35F : 1.0F;
      float midG = bluePalette ? 0.92F : 0.92F;
      float midB = bluePalette ? 1.0F : 0.44F;

      RenderSystem.depthMask(false);
      VertexConsumer colorBuf = buffer.getBuffer(GLOW_COLOR_ADDITIVE_TYPE);

      // 3 anillos finos rodeando el contorno de la mano que dispara, expandiendose y desvaneciendose
      float baseR = slim ? 0.165F : 0.185F;
      float[] ringY = new float[]{0.560F, 0.500F, 0.440F};
      float[] radii = new float[]{baseR + 0.024F, baseR + 0.038F, baseR + 0.031F};
      float[] tiltX = new float[]{6.0F, 24.0F, -18.0F};
      float[] tiltZ = new float[]{-5.0F, 16.0F, -22.0F};
      float[] outerHalfs = new float[]{0.0085F, 0.0072F, 0.0058F};
      float[] coreHalfs = new float[]{0.0036F, 0.0030F, 0.0024F};
      int segs = 36;
      float step = Mth.TWO_PI / (float)segs;

      for (int i = 0; i < 3; i++) {
         float r = radii[i] * (1.0F + 0.16F * expand);
         float outerHalf = outerHalfs[i] * (1.0F - 0.25F * t);
         float coreHalf = coreHalfs[i] * (1.0F - 0.25F * t);
         float outerAlpha = (0.82F - 0.10F * (float)i) * fade;
         float coreAlpha = (0.98F - 0.08F * (float)i) * fade;

         poseStack.pushPose();
         poseStack.translate(centerX, ringY[i], 0.0F);
         poseStack.mulPose(Axis.XP.rotationDegrees(tiltX[i]));
         poseStack.mulPose(Axis.ZP.rotationDegrees(tiltZ[i] * dirSign));
         poseStack.mulPose(Axis.YP.rotationDegrees((t * (220.0F - 35.0F * (float)i) + (float)(i * 48)) * dirSign));
         Matrix4f m = poseStack.last().pose();

         for (int s = 0; s < segs; s++) {
            float a0 = (float)s * step;
            float a1 = (float)(s + 1) * step;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);

            float rIn = r - outerHalf;
            float rOut = r + outerHalf;
            colorBuf.vertex(m, c0 * rIn, 0.0F, s0 * rIn).color(outerR, outerG, outerB, outerAlpha).endVertex();
            colorBuf.vertex(m, c1 * rIn, 0.0F, s1 * rIn).color(outerR, outerG, outerB, outerAlpha).endVertex();
            colorBuf.vertex(m, c1 * rOut, 0.0F, s1 * rOut).color(outerR, outerG, outerB, outerAlpha).endVertex();
            colorBuf.vertex(m, c0 * rOut, 0.0F, s0 * rOut).color(outerR, outerG, outerB, outerAlpha).endVertex();

            colorBuf.vertex(m, c0 * r, -outerHalf, s0 * r).color(outerR, outerG, outerB, outerAlpha * 0.78F).endVertex();
            colorBuf.vertex(m, c1 * r, -outerHalf, s1 * r).color(outerR, outerG, outerB, outerAlpha * 0.78F).endVertex();
            colorBuf.vertex(m, c1 * r, outerHalf, s1 * r).color(outerR, outerG, outerB, outerAlpha * 0.78F).endVertex();
            colorBuf.vertex(m, c0 * r, outerHalf, s0 * r).color(outerR, outerG, outerB, outerAlpha * 0.78F).endVertex();

            float cIn = r - coreHalf;
            float cOut = r + coreHalf;
            colorBuf.vertex(m, c0 * cIn, 0.0005F, s0 * cIn).color(1.0F, 1.0F, 1.0F, coreAlpha).endVertex();
            colorBuf.vertex(m, c1 * cIn, 0.0005F, s1 * cIn).color(1.0F, 1.0F, 1.0F, coreAlpha).endVertex();
            colorBuf.vertex(m, c1 * cOut, 0.0005F, s1 * cOut).color(1.0F, 1.0F, 1.0F, coreAlpha).endVertex();
            colorBuf.vertex(m, c0 * cOut, 0.0005F, s0 * cOut).color(1.0F, 1.0F, 1.0F, coreAlpha).endVertex();

            colorBuf.vertex(m, c0 * r, -coreHalf, s0 * r).color(1.0F, 1.0F, 1.0F, coreAlpha * 0.82F).endVertex();
            colorBuf.vertex(m, c1 * r, -coreHalf, s1 * r).color(1.0F, 1.0F, 1.0F, coreAlpha * 0.82F).endVertex();
            colorBuf.vertex(m, c1 * r, coreHalf, s1 * r).color(1.0F, 1.0F, 1.0F, coreAlpha * 0.82F).endVertex();
            colorBuf.vertex(m, c0 * r, coreHalf, s0 * r).color(1.0F, 1.0F, 1.0F, coreAlpha * 0.82F).endVertex();
         }

         poseStack.popPose();
      }

      // Base redonda brillante pegada a la punta de la mano en 1a persona (~0.20s iniciales)
      if (firstPerson && t < 0.75F) {
         float bulbT = Mth.clamp(t / 0.75F, 0.0F, 1.0F);
         float bulbFade = (1.0F - bulbT) * (1.0F - bulbT);
         Vector3f muzzleLocal = computeFirstPersonMuzzleLocal(side, slim);
         float fx = muzzleLocal.x();
         float fy = muzzleLocal.y();
         float fz = muzzleLocal.z();
         float pulseScale = 1.05F - 0.38F * bulbT + 0.12F * Mth.sin(bulbT * Mth.PI);

         poseStack.pushPose();
         poseStack.translate(fx, fy, fz);
         for (int plane = 0; plane < 3; plane++) {
            poseStack.pushPose();
            if (plane == 1) {
               poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            } else if (plane == 2) {
               poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            }
            Matrix4f m = poseStack.last().pose();
            drawSmoothBulbDisc(m, colorBuf, 0.095F * pulseScale, outerR, outerG, outerB, 0.62F * bulbFade);
            drawSmoothBulbDisc(m, colorBuf, 0.062F * pulseScale, midR, midG, midB, 0.85F * bulbFade);
            drawSmoothBulbDisc(m, colorBuf, 0.034F * pulseScale, 1.0F, 1.0F, 1.0F, 0.98F * bulbFade);
            poseStack.popPose();
         }
         poseStack.popPose();
      }
   }

   private static void drawTexturedEmissiveQuad(
      Matrix4f pose, Matrix3f normal, VertexConsumer buf, float halfSize, float r, float g, float b, float a
   ) {
      int fullBright = LightTexture.FULL_BRIGHT;
      buf.vertex(pose, -halfSize, -halfSize, 0.0F)
         .color(r, g, b, a)
         .uv(0.0F, 1.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(fullBright)
         .normal(normal, 0.0F, 0.0F, 1.0F)
         .endVertex();
      buf.vertex(pose, halfSize, -halfSize, 0.0F)
         .color(r, g, b, a)
         .uv(1.0F, 1.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(fullBright)
         .normal(normal, 0.0F, 0.0F, 1.0F)
         .endVertex();
      buf.vertex(pose, halfSize, halfSize, 0.0F)
         .color(r, g, b, a)
         .uv(1.0F, 0.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(fullBright)
         .normal(normal, 0.0F, 0.0F, 1.0F)
         .endVertex();
      buf.vertex(pose, -halfSize, halfSize, 0.0F)
         .color(r, g, b, a)
         .uv(0.0F, 0.0F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(fullBright)
         .normal(normal, 0.0F, 0.0F, 1.0F)
         .endVertex();
   }

   private static void drawSmoothBulbDisc(Matrix4f pose, VertexConsumer buf, float radius, float r, float g, float b, float centerAlpha) {
      int segs = 20;
      float step = Mth.TWO_PI / (float)segs;
      for (int i = 0; i < segs; i++) {
         float t0 = (float)i * step;
         float t1 = (float)(i + 1) * step;
         float x0 = Mth.cos(t0) * radius;
         float y0 = Mth.sin(t0) * radius;
         float x1 = Mth.cos(t1) * radius;
         float y1 = Mth.sin(t1) * radius;
         buf.vertex(pose, 0.0F, 0.0F, 0.0F).color(r, g, b, centerAlpha).endVertex();
         buf.vertex(pose, x0, y0, 0.0F).color(r, g, b, 0.0F).endVertex();
         buf.vertex(pose, x1, y1, 0.0F).color(r, g, b, 0.0F).endVertex();
         buf.vertex(pose, 0.0F, 0.0F, 0.0F).color(r, g, b, centerAlpha).endVertex();
      }
   }

   private static void flushIfBuffered(MultiBufferSource buffer) {
      if (buffer instanceof BufferSource bs) {
         bs.endBatch(OVERLAY_TRANSLUCENT_TYPE);
         bs.endBatch(OVERLAY_GLOW_TYPE);
         bs.endBatch(CARAPACE_TRANSLUCENT_TYPE);
         bs.endBatch(GLOW_COLOR_ADDITIVE_TYPE);
         bs.endBatch(GALAXY_OUTER_ADDITIVE_TYPE);
         bs.endBatch(GALAXY_INNER_ADDITIVE_TYPE);
         bs.endBatch(CORE_GLOW_ADDITIVE_TYPE);
      }
   }

   private static void resetSafeGlState() {
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      RenderSystem.enableCull();
      RenderSystem.depthMask(true);
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableBlend();
   }

   private static float armCenterX(HumanoidArm side, boolean slim) {
      return (side == HumanoidArm.RIGHT ? (slim ? -0.5F : -1.0F) : (slim ? 0.5F : 1.0F)) / 16.0F;
   }

   private static ModelPart buildCarapaceArmorPart(boolean slim, boolean rightArm) {
      MeshDefinition mesh = new MeshDefinition();
      PartDefinition root = mesh.getRoot();
      // Placa segmentada y 3 costillas oseas en el antebrazo superior/medio para dejar la muneca libre con estrellas
      float outerX = rightArm ? (slim ? -2.75F : -3.75F) : (slim ? 1.85F : 2.85F);
      float ribX = rightArm ? (slim ? -3.15F : -4.15F) : (slim ? 2.05F : 3.05F);
      CubeListBuilder cubes = CubeListBuilder.create()
         // Placa dorsal segmentada (v=0..0.5 de tusk_carapace_armor.png)
         .texOffs(0, 0)
         .addBox(outerX, 2.2F, -1.35F, 0.9F, 4.0F, 2.7F)
         // 3 costillas / relieves oseos en el dorso del antebrazo (v=0.5..1.0)
         .texOffs(0, 8)
         .addBox(ribX, 2.5F, -1.55F, 1.1F, 0.7F, 3.1F)
         .texOffs(0, 8)
         .addBox(ribX, 4.0F, -1.55F, 1.1F, 0.7F, 3.1F)
         .texOffs(0, 8)
         .addBox(ribX, 5.5F, -1.55F, 1.1F, 0.7F, 3.1F);
      root.addOrReplaceChild("carapace", cubes, PartPose.ZERO);
      return LayerDefinition.create(mesh, 16, 16).bakeRoot().getChild("carapace");
   }

   private static final class VfxRenderType extends RenderType {
      private VfxRenderType(
         String name,
         VertexFormat format,
         Mode mode,
         int bufferSize,
         boolean affectsCrumbling,
         boolean sortOnUpload,
         Runnable setupState,
         Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
      }

      private static RenderType createTexturedAdditive(String name, ResourceLocation texture) {
         return createTexturedAdditive(name, texture, true);
      }

      private static RenderType createTexturedAdditive(String name, ResourceLocation texture, boolean blur) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(texture, blur, false))
            .setTransparencyState(ADDITIVE_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 512, false, true, state);
      }

      private static RenderType createColorAdditive(String name) {
         CompositeState state = CompositeState.builder()
            .setShaderState(POSITION_COLOR_SHADER)
            .setTransparencyState(ADDITIVE_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, Mode.QUADS, 512, false, true, state);
      }
   }
}

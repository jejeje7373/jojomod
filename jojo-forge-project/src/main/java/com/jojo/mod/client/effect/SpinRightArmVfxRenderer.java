package com.jojo.mod.client.effect;

import com.jojo.mod.cinematic.TuskAct2CinematicTiming;
import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.spin.SpinPlayerPresentationData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.util.GoldenRatioGeometry;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.tusk.TuskAnimationNames;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class SpinRightArmVfxRenderer {
   private static final double PHI = GoldenRatioGeometry.PHI;
   private static final float GOLD_OUTER_R = 1.0F;
   private static final float GOLD_OUTER_G = 0.29F;
   private static final float GOLD_OUTER_B = 0.035F;
   private static final float GOLD_CORE_R = 1.0F;
   private static final float GOLD_CORE_G = 0.8F;
   private static final float GOLD_CORE_B = 0.16F;
   private static final float SPRING_OUTER_R = 0.015F;
   private static final float SPRING_OUTER_G = 0.06F;
   private static final float SPRING_OUTER_B = 0.34F;
   private static final float SPRING_CORE_R = 0.08F;
   private static final float SPRING_CORE_G = 0.53F;
   private static final float SPRING_CORE_B = 1.0F;
   private static final double ARM_TOP_Y = -0.115625;
   private static final double ARM_BOTTOM_Y = 0.615625;
   private static final double HAND_TOP_Y = 0.375;
   private static final double HAND_BOTTOM_Y = 0.625;
   private static final double HAND_MIDPOINT_Y = 0.5;
   private static final double PALM_CENTER_Y = 0.5;

   private SpinRightArmVfxRenderer() {
   }

   public static SpinRightArmVfxRenderer.ArmMidpointAnchor captureArmMidpoint(
      PoseStack poseStack, PlayerModel<?> model, AbstractClientPlayer player, HumanoidArm hand, boolean slim, float partialTick
   ) {
      if (poseStack != null && model != null && player != null && hand != null) {
         poseStack.pushPose();

         Object var13;
         try {
            model.translateToHand(hand, poseStack);
            Matrix4f armPose = poseStack.last().pose();
            double centerX = armCenterX(hand, slim);
            double armMidpointY = 0.25;
            Vector3f renderPosition = new Vector3f((float)centerX, (float)armMidpointY, 0.0F);
            armPose.transformPosition(renderPosition);
            Vector3f renderNormal = new Vector3f(0.0F, -1.0F, 0.0F);
            armPose.transformDirection(renderNormal);
            if (finite(renderPosition) && finite(renderNormal) && !(renderNormal.lengthSquared() <= 1.0E-8F)) {
               renderNormal.normalize();
               return new SpinRightArmVfxRenderer.ArmMidpointAnchor(
                  new Vec3((double)renderPosition.x, (double)renderPosition.y, (double)renderPosition.z),
                  new Vec3((double)renderNormal.x, (double)renderNormal.y, (double)renderNormal.z)
               );
            }

            var13 = null;
         } finally {
            poseStack.popPose();
         }

         return (SpinRightArmVfxRenderer.ArmMidpointAnchor)var13;
      } else {
         return null;
      }
   }

   private static double armCenterX(HumanoidArm hand, boolean slim) {
      return (hand == HumanoidArm.RIGHT ? (slim ? -0.5 : -1.0) : (slim ? 0.5 : 1.0)) / 16.0;
   }

   private static boolean finite(Vector3f vector) {
      return vector != null && Float.isFinite(vector.x) && Float.isFinite(vector.y) && Float.isFinite(vector.z);
   }

   public static void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      PlayerModel<AbstractClientPlayer> model,
      AbstractClientPlayer player,
      boolean slim,
      float partialTick,
      float ageInTicks
   ) {
      render(poseStack, bufferSource, model, player, slim, partialTick, ageInTicks, LightTexture.FULL_BRIGHT);
   }

   public static void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      PlayerModel<AbstractClientPlayer> model,
      AbstractClientPlayer player,
      boolean slim,
      float partialTick,
      float ageInTicks,
      int packedLight
   ) {
      renderTuskFingertipNails(poseStack, bufferSource, model, player, slim, partialTick, ageInTicks, packedLight);
      if (player != null && !player.isSpectator()) {
         boolean lastShot = isLastShotAnimation(player);
         if (lastShot) {
            float springProgress = computeLastShotSpringProgress(player, partialTick);
            if (!(springProgress <= 0.001F)) {
               HumanoidArm selectedHand = getLastShotArm(model);
               ModelPart arm = selectedHand == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
               if (arm != null && arm.visible) {
                  poseStack.pushPose();

                  try {
                     model.translateToHand(selectedHand, poseStack);
                     Matrix4f pose = poseStack.last().pose();
                     VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
                     double armCenterX = armCenterX(selectedHand, slim);
                     renderArmSpringLastShot(pose, consumer, armCenterX, slim, springProgress, ageInTicks);
                  } finally {
                     poseStack.popPose();
                  }
               }
            }
         } else {
            RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
            boolean act2Cinematic = view != null && view.sceneId() == 8 && player.getId() == view.entityId0();
            if (SpinPlayerPresentationData.isSpinUser(player) || act2Cinematic) {
               Minecraft mc = Minecraft.getInstance();
               boolean isLocalPlayer = mc != null && player == mc.player;
               boolean localGoldenSpinCharge = isLocalPlayer && SpinClientData.isGoldenRectangleCharging();

               int gauge = Mth.clamp(SpinPlayerPresentationData.getSpinGauge(player), 0, 1000);
               float springProgress = linearStageProgress(gauge, 0, 250);
               float frameProgress = linearStageProgress(gauge, 250, 500);
               boolean unstable = gauge < 250;

               if (localGoldenSpinCharge) {
                  float goldenProgress = Mth.clamp((float)SpinClientData.getGoldenRectangleChargeTicks() / 24.0F, 0.08F, 1.0F);
                  springProgress = Math.max(springProgress, goldenProgress);
                  if (gauge == 0 && SpinClientData.getGoldenRectangleChargeTicks() < 12) {
                     unstable = true;
                  }
               }

               if (act2Cinematic) {
                  float cinematicSec = RaceCinematicClientState.getAge(partialTick) / 20.0F;
                  if (cinematicSec >= TuskAct2CinematicTiming.PHASE2_END && cinematicSec < TuskAct2CinematicTiming.TOTAL_SECONDS - 0.35F) {
                     float fadeIn = Mth.clamp((cinematicSec - TuskAct2CinematicTiming.PHASE2_END) / 0.45F, 0.0F, 1.0F);
                     float fadeOut = cinematicSec > TuskAct2CinematicTiming.PHASE3_END + 0.15F
                        ? Mth.clamp((TuskAct2CinematicTiming.TOTAL_SECONDS - 0.35F - cinematicSec) / 0.55F, 0.0F, 1.0F)
                        : 1.0F;
                     springProgress = fadeIn * fadeOut;
                     frameProgress = cinematicSec < TuskAct2CinematicTiming.PHASE3_END + 0.15F ? fadeIn : 0.0F;
                     unstable = false;
                  } else {
                     springProgress = 0.0F;
                     frameProgress = 0.0F;
                  }
               }

               if (gauge > 0 || localGoldenSpinCharge || act2Cinematic) {
                  boolean rightArmSelected = act2Cinematic || usesRightSpinArm(player);
                  HumanoidArm selectedHand = rightArmSelected ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
                  ModelPart arm = rightArmSelected ? model.rightArm : model.leftArm;
                  if (arm != null && arm.visible) {
                     poseStack.pushPose();

                     try {
                        model.translateToHand(selectedHand, poseStack);
                        Matrix4f pose = poseStack.last().pose();
                        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
                        double armCenterX = armCenterX(selectedHand, slim);
                        if (springProgress > 0.001F) {
                           renderArmSpring(pose, consumer, armCenterX, slim, unstable, springProgress, ageInTicks, true);
                        }

                        if (frameProgress > 0.001F) {
                           renderRotatingPalmRectangle(pose, consumer, armCenterX, frameProgress, ageInTicks);
                        }
                     } finally {
                        poseStack.popPose();
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean usesRightNailArm(AbstractClientPlayer player) {
      if (SpinPlayerPresentationData.isTuskOwned(player) && ClientPlayerAnimationHandler.hasActiveTuskArmAnimation(player)) {
         String animation = ClientPlayerAnimationHandler.getActiveTuskArmAnimationName(player);
         if (TuskAnimationNames.usesRightArm(animation)) {
            return true;
         }

         if (TuskAnimationNames.usesLeftArm(animation)) {
            return false;
         }
      }

      return !(player.getVehicle() instanceof Horse) && SpinPlayerPresentationData.isTuskOwned(player)
         ? SpinPlayerPresentationData.isActiveRightArm(player)
         : true;
   }

   private static void renderArmSpring(
      Matrix4f pose, VertexConsumer consumer, double armCenterX, boolean slim, boolean unstable, float progress, float age, boolean golden
   ) {
      double startY = -0.115625;
      double endY = 0.615625;
      double radiusX = (slim ? 2.45 : 2.75) / 16.0;
      double radiusZ = 0.209375;
      double turns = 5.35;
      int totalSegments = 88;
      int visibleSegments = Math.max(1, Mth.ceil((float)totalSegments * progress));
      double phase = (double)age * 0.082;
      double instability = unstable ? 1.0 - (double)progress : 0.0;
      float outerR = golden ? GOLD_OUTER_R : SPRING_OUTER_R;
      float outerG = golden ? GOLD_OUTER_G : SPRING_OUTER_G;
      float outerB = golden ? GOLD_OUTER_B : SPRING_OUTER_B;
      float coreR = golden ? GOLD_CORE_R : SPRING_CORE_R;
      float coreG = golden ? GOLD_CORE_G : SPRING_CORE_G;
      float coreB = golden ? GOLD_CORE_B : SPRING_CORE_B;
      Vec3 previous = null;

      for (int segment = 0; segment <= visibleSegments; segment++) {
         double t = (double)segment / (double)totalSegments;
         if (t > (double)progress) {
            t = (double)progress;
         }

         double angle = phase + t * turns * 3.141592653589793 * 2.0;
         double radialWave = 1.0 + Math.sin((double)age * 0.61 + (double)segment * 1.47) * 0.1 * instability;
         double yWave = Math.sin((double)age * 0.79 + (double)segment * 1.83) * 0.01 * instability;
         Vec3 point = new Vec3(
            armCenterX + Math.cos(angle) * radiusX * radialWave, Mth.lerp(t, startY, endY) + yWave, Math.sin(angle) * radiusZ * radialWave
         );
         if (previous != null) {
            drawCrossedTube(pose, consumer, previous, point, 0.0215F, outerR, outerG, outerB, 0.96F);
            drawCrossedTube(pose, consumer, previous, point, 0.008F, coreR, coreG, coreB, 1.0F);
         }

         previous = point;
         if (t >= (double)progress) {
            break;
         }
      }
   }

   private static void renderRotatingPalmRectangle(Matrix4f pose, VertexConsumer consumer, double armCenterX, float progress, float age) {
      float visible = Mth.clamp(progress, 0.0F, 1.0F);
      if (!(visible <= 0.001F)) {
         double width = 0.34;
         double height = width / PHI;
         double centerY = 0.5;
         Vec3 center = new Vec3(armCenterX, centerY, 0.0);
         double angle = (double)(-age) * 0.082;
         Vec3 horizontal = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
         Vec3 vertical = new Vec3(-Math.sin(angle), 0.0, Math.cos(angle));
         Vec3 planeNormal = new Vec3(0.0, 1.0, 0.0);
         Vec3 topLeft = center.add(horizontal.scale(-width * 0.5)).add(vertical.scale(height * 0.5));
         Vec3 topRight = center.add(horizontal.scale(width * 0.5)).add(vertical.scale(height * 0.5));
         Vec3 bottomRight = center.add(horizontal.scale(width * 0.5)).add(vertical.scale(-height * 0.5));
         Vec3 bottomLeft = center.add(horizontal.scale(-width * 0.5)).add(vertical.scale(-height * 0.5));
         Vec3[] starts = new Vec3[]{topLeft, topRight, bottomRight, bottomLeft};
         Vec3[] ends = new Vec3[]{topRight, bottomRight, bottomLeft, topLeft};
         float scaled = visible * 4.0F;
         float strength = 0.78F + visible * 0.22F;

         for (int edge = 0; edge < 4; edge++) {
            float edgeProgress = Mth.clamp(scaled - (float)edge, 0.0F, 1.0F);
            if (!(edgeProgress <= 0.0F)) {
               drawGoldenSegment(pose, consumer, starts[edge], starts[edge].lerp(ends[edge], (double)edgeProgress), planeNormal, strength);
            }
         }
      }
   }

   private static void drawGoldenSegment(Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float strength) {
      drawPlanarRibbon(pose, consumer, start, end, planeNormal, 0.0165F * strength, 1.0F, 0.29F, 0.035F, 0.98F);
      drawPlanarRibbon(pose, consumer, start, end, planeNormal, 0.006F * strength, 1.0F, 0.8F, 0.16F, 0.98F);
   }

   private static void drawPlanarRibbon(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float halfWidth, float red, float green, float blue, float alpha
   ) {
      Vec3 tangent = end.subtract(start);
      if (!(tangent.lengthSqr() < 1.0E-9)) {
         tangent = tangent.normalize();
         Vec3 side = planeNormal.cross(tangent);
         if (!(side.lengthSqr() < 1.0E-9)) {
            side = side.normalize().scale((double)halfWidth);
            quadDoubleSided(pose, consumer, start.add(side), end.add(side), end.subtract(side), start.subtract(side), red, green, blue, alpha);
         }
      }
   }

   private static void drawCrossedTube(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, float halfWidth, float red, float green, float blue, float alpha
   ) {
      Vec3 tangent = end.subtract(start);
      if (!(tangent.lengthSqr() < 1.0E-9)) {
         tangent = tangent.normalize();
         Vec3 sideA = tangent.cross(new Vec3(0.0, 0.0, 1.0));
         if (sideA.lengthSqr() < 1.0E-9) {
            sideA = tangent.cross(new Vec3(1.0, 0.0, 0.0));
         }

         sideA = sideA.normalize().scale((double)halfWidth);
         Vec3 sideB = tangent.cross(sideA).normalize().scale((double)halfWidth);
         quadDoubleSided(pose, consumer, start.add(sideA), end.add(sideA), end.subtract(sideA), start.subtract(sideA), red, green, blue, alpha);
         quadDoubleSided(pose, consumer, start.add(sideB), end.add(sideB), end.subtract(sideB), start.subtract(sideB), red, green, blue, alpha);
      }
   }

   private static void quadDoubleSided(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z).color(red, green, blue, alpha).endVertex();
   }

   private static float linearStageProgress(int gauge, int start, int end) {
      if (end <= start) {
         return gauge >= end ? 1.0F : 0.0F;
      } else {
         return Mth.clamp((float)(gauge - start) / (float)(end - start), 0.0F, 1.0F);
      }
   }

   public static void renderTuskFingertipNails(
      PoseStack poseStack, MultiBufferSource bufferSource, PlayerModel model, AbstractClientPlayer player, boolean slim, float partialTick, float ageInTicks
   ) {
      renderTuskFingertipNails(poseStack, bufferSource, model, player, slim, partialTick, ageInTicks, LightTexture.FULL_BRIGHT);
   }

   public static void renderTuskFingertipNails(
      PoseStack poseStack, MultiBufferSource bufferSource, PlayerModel model, AbstractClientPlayer player, boolean slim, float partialTick, float ageInTicks, int packedLight
   ) {
      if (poseStack != null && bufferSource != null && model != null && player != null && !player.isSpectator()) {
         RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
         if (view != null && player.getId() == view.entityId0()) {
            float age = RaceCinematicClientState.getAge(partialTick);
            if (view.sceneId() == 8) {
               float sec = age / 20.0F;
               if (sec < TuskAct2CinematicTiming.PHASE1_END) {
                  return;
               }
               float fadeOut = sec > TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS
                  ? Mth.clamp((TuskAct2CinematicTiming.TOTAL_SECONDS - sec) / Math.max(0.05F, TuskAct2CinematicTiming.FADE_OUT_SECONDS), 0.0F, 1.0F)
                  : 1.0F;
               float starIntensity = Mth.clamp((sec - TuskAct2CinematicTiming.PHASE1_END) / 0.45F, 0.0F, 1.0F) * fadeOut;
               float nailStart = TuskAct2CinematicTiming.PHASE1_END + TuskAct2CinematicTiming.STAND_STARS_TO_NAILS_DELAY_SECONDS;
               float nailSpinIntensity = sec < nailStart ? 0.0F : Mth.clamp((sec - nailStart) / 0.42F, 0.0F, 1.0F) * fadeOut;
               if (sec >= TuskAct2CinematicTiming.PHASE3_END) {
                  nailSpinIntensity *= 0.35F;
               }
               TuskHandAnimeVfx.renderThirdPersonArmStaged(
                  poseStack, bufferSource, model, player, HumanoidArm.RIGHT, slim, 5, ageInTicks, starIntensity, nailSpinIntensity, packedLight
               );
               return;
            }
            if (view.sceneId() == 9) {
               if (age < 200.0F) {
                  // Beats 1-3: manos en reposo; Beat 4 (114..158): la una giratoria la dibuja TuskAct3BentArmLayer en la punta del antebrazo;
                  // Beat 5 (158..200): sumergiendose en el agujero.
                  return;
               }
               HumanoidArm aimArm = view.entityId1() != 0 ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
               TuskHandAnimeVfx.renderThirdPersonArmStaged(poseStack, bufferSource, model, player, aimArm, slim, 1, ageInTicks, 1.0F, 1.0F, packedLight);
               return;
            }
         }

         if (isLastShotAnimation(player)) {
            HumanoidArm activeArm = getLastShotArm(model);
            TuskHandAnimeVfx.renderThirdPersonArmStaged(poseStack, bufferSource, model, player, activeArm, slim, 1, ageInTicks, 1.0F, 1.0F, packedLight);
         } else {
            float p = TuskNativeArmState.getVisualProgress(player, partialTick);
            if (p > 0.001F || TuskNativeArmState.hasActiveFireFlash(player, partialTick)) {
               TuskHandAnimeVfx.renderThirdPersonArmTracked(
                  poseStack,
                  bufferSource,
                  model,
                  player,
                  HumanoidArm.RIGHT,
                  slim,
                  SpinPlayerPresentationData.getRightNails(player),
                  partialTick,
                  ageInTicks,
                  packedLight
               );
               TuskHandAnimeVfx.renderThirdPersonArmTracked(
                  poseStack,
                  bufferSource,
                  model,
                  player,
                  HumanoidArm.LEFT,
                  slim,
                  SpinPlayerPresentationData.getLeftNails(player),
                  partialTick,
                  ageInTicks,
                  packedLight
               );
            }
         }
      }
   }

   private static boolean usesRightSpinArm(AbstractClientPlayer var0) {
      if (var0 == null) {
         return true;
      } else {
         boolean var1 = var0.getMainArm() == HumanoidArm.RIGHT;
         Item var2 = (Item)ModItems.STEEL_BALL.get();
         if (var2 != null) {
            ItemStack var3 = var0.getMainHandItem();
            if (var3 != null && var3.is(var2)) {
               return var1;
            }

            ItemStack var4 = var0.getOffhandItem();
            if (var4 != null && var4.is(var2)) {
               return !var1;
            }
         }

         if (ClientPlayerAnimationHandler.hasActiveTuskArmAnimation(var0)) {
            String var5 = ClientPlayerAnimationHandler.getActiveTuskArmAnimationName(var0);
            if (TuskAnimationNames.usesRightArm(var5)) {
               return true;
            }

            if (TuskAnimationNames.usesLeftArm(var5)) {
               return false;
            }
         }

         return var1;
      }
   }

   public static void renderSingleFingerSpiral(Matrix4f var0, VertexConsumer var1, double var2, boolean var4, int var5, float var6, boolean var7) {
      renderAnimeFingerSpin(var0, var1, var2, var4, var5, var6, var7);
   }

   private static void drawPixelCube(
      Matrix4f var0, VertexConsumer var1, float var2, float var3, float var4, float var5, double var6, float var8, float var9, float var10, float var11
   ) {
      float var12 = (float)Math.cos(var6);
      float var13 = (float)Math.sin(var6);
      float var14 = (var12 - var13) * var5;
      float var15 = (var13 + var12) * var5;
      float var16 = (-var12 - var13) * var5;
      float var17 = (-var13 + var12) * var5;
      float var18 = var2 + var16;
      float var19 = var4 + var17;
      float var20 = var2 + var14;
      float var21 = var4 + var15;
      float var22 = var2 - var16;
      float var23 = var4 - var17;
      float var24 = var2 - var14;
      float var25 = var4 - var15;
      float var26 = var3 - var5;
      float var27 = var3 + var5;
      pixelQuad(var0, var1, var18, var27, var19, var20, var27, var21, var22, var27, var23, var24, var27, var25, var8, var9, var10, var11);
      pixelQuad(
         var0, var1, var24, var26, var25, var22, var26, var23, var20, var26, var21, var18, var26, var19, var8 * 0.78F, var9 * 0.78F, var10 * 0.82F, var11
      );
      float var28 = var8 * 0.9F;
      float var29 = var9 * 0.9F;
      float var30 = var10 * 0.94F;
      float var31 = var8 * 0.76F;
      float var32 = var9 * 0.78F;
      float var33 = var10 * 0.86F;
      pixelQuad(var0, var1, var18, var26, var19, var20, var26, var21, var20, var27, var21, var18, var27, var19, var28, var29, var30, var11);
      pixelQuad(var0, var1, var20, var26, var21, var22, var26, var23, var22, var27, var23, var20, var27, var21, var31, var32, var33, var11);
      pixelQuad(var0, var1, var22, var26, var23, var24, var26, var25, var24, var27, var25, var22, var27, var23, var28, var29, var30, var11);
      pixelQuad(var0, var1, var24, var26, var25, var18, var26, var19, var18, var27, var19, var24, var27, var25, var31, var32, var33, var11);
   }

   private static void pixelQuad(
      Matrix4f var0,
      VertexConsumer var1,
      float var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      float var15,
      float var16,
      float var17
   ) {
      var1.vertex(var0, var2, var3, var4).color(var14, var15, var16, var17).endVertex();
      var1.vertex(var0, var5, var6, var7).color(var14, var15, var16, var17).endVertex();
      var1.vertex(var0, var8, var9, var10).color(var14, var15, var16, var17).endVertex();
      var1.vertex(var0, var11, var12, var13).color(var14, var15, var16, var17).endVertex();
   }

   public static void renderSingleNailInArmSpace(
      PoseStack poseStack, MultiBufferSource bufferSource, HumanoidArm armSide, boolean slim, float ageInTicks
   ) {
      TuskHandAnimeVfx.renderSingleNailInArmSpace(poseStack, bufferSource, armSide, slim, ageInTicks);
   }

   public static void renderHandNailsThirdPerson(
      PoseStack poseStack, MultiBufferSource bufferSource, PlayerModel model, HumanoidArm armSide, boolean slim, int nails, float ageInTicks
   ) {
      Minecraft mc = Minecraft.getInstance();
      AbstractClientPlayer player = mc != null ? mc.player : null;
      if (player != null) {
         TuskHandAnimeVfx.renderThirdPersonArm(poseStack, bufferSource, model, player, armSide, slim, nails, ageInTicks);
      }
   }

   public static void renderFirstPersonTuskNails(float var0, PoseStack var1, MultiBufferSource var2, AbstractClientPlayer var3) {
      // Manejado directamente en ItemInHandRenderer.renderPlayerArm via TuskHandAnimeVfx.renderFirstPersonArm
   }

   private static void renderFingerSpinOvals(PoseStack var0, MultiBufferSource var1, double var2, boolean var4, int var5, float var6, int var7, boolean var8) {
      ResourceLocation var9 = new ResourceLocation("jojo", "textures/effect/tusk/nail_spin_oval.png");
      RenderType var10 = TheWorldBarrageVfx.VfxRenderType.createSeeThroughTranslucent("jojo_nail_spin_oval_base", var9);
      RenderType var11 = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow("jojo_nail_spin_oval_glow", var9);
      boolean var12 = Math.abs(var2) < 0.045;
      double var13 = var4 ? -1.0 : 1.0;
      double var15 = var12 ? 0.09375 : 0.125;
      double var17 = var2 + var13 * var15;
      VertexConsumer var19 = var1.getBuffer(var10);

      for (int var20 = 0; var20 < var5 && var20 < 5; var20++) {
         double var21 = ((double)var20 - 2.0) / 2.0;
         double var23 = 1.0 - Math.abs(var21);
         double var25 = var17 + var13 * 0.012;
         double var27 = 0.515 + var23 * 0.048;
         double var29 = -0.02 + var21 * 0.068;
         float var31 = (float)(var25 + var13 * 0.018);
         float var32 = (float)(var27 + 0.036);
         float var33 = (float)var29;
         float var34 = 1.0F + 0.1F * (float)Math.sin((double)(var6 * 0.9F + (float)var20 * 1.15F));
         float var35 = (var6 * 42.0F + (float)var20 * 36.0F) * (var4 ? 1.0F : -1.0F);
         float var36 = 0.04F * var34;
         float var37 = 0.025F * var34;
         var0.pushPose();
         var0.translate(var31, var32, var33);
         if (var8) {
            var0.mulPose(Axis.YP.rotationDegrees(var4 ? 0.0F : 28.0F));
            var0.mulPose(Axis.XP.rotationDegrees(-82.0F));
         } else {
            var0.mulPose(Axis.YP.rotationDegrees(var4 ? -46.0F : 46.0F));
            var0.mulPose(Axis.XP.rotationDegrees(62.0F));
         }

         var0.pushPose();
         var0.mulPose(Axis.ZP.rotationDegrees(var35));
         drawOvalQuad(var0.last().pose(), var0.last().normal(), var19, var36, var37, 1.0F, 1.0F, 1.0F, 0.92F, 15728880);
         var0.popPose();
         var0.pushPose();
         var0.mulPose(Axis.XP.rotationDegrees(28.0F));
         var0.mulPose(Axis.ZP.rotationDegrees(var35 + 55.0F));
         drawOvalQuad(var0.last().pose(), var0.last().normal(), var19, var36 * 0.94F, var37 * 0.94F, 0.85F, 0.95F, 1.0F, 0.8F, 15728880);
         var0.popPose();
         var0.popPose();
      }

      if (var1 instanceof BufferSource) {
         BufferSource var39 = (BufferSource)var1;
         var39.endBatch(var10);
      }

      VertexConsumer var40 = var1.getBuffer(var11);

      for (int var41 = 0; var41 < var5 && var41 < 5; var41++) {
         double var22 = ((double)var41 - 2.0) / 2.0;
         double var24 = 1.0 - Math.abs(var22);
         double var26 = var17 + var13 * 0.012;
         double var28 = 0.515 + var24 * 0.048;
         double var30 = -0.02 + var22 * 0.068;
         float var43 = (float)(var26 + var13 * 0.018);
         float var44 = (float)(var28 + 0.036);
         float var45 = (float)var30;
         float var46 = 1.0F + 0.12F * (float)Math.sin((double)(var6 * 1.1F + (float)var41 * 1.15F));
         float var47 = (var6 * 42.0F + (float)var41 * 36.0F) * (var4 ? 1.0F : -1.0F);
         float var48 = 0.044F * var46;
         float var38 = 0.028F * var46;
         var0.pushPose();
         var0.translate(var43, var44, var45);
         if (var8) {
            var0.mulPose(Axis.YP.rotationDegrees(var4 ? 0.0F : 28.0F));
            var0.mulPose(Axis.XP.rotationDegrees(-82.0F));
         } else {
            var0.mulPose(Axis.YP.rotationDegrees(var4 ? -46.0F : 46.0F));
            var0.mulPose(Axis.XP.rotationDegrees(62.0F));
         }

         var0.mulPose(Axis.ZP.rotationDegrees(-var47 * 0.7F));
         drawOvalQuad(var0.last().pose(), var0.last().normal(), var40, var48, var38, 0.63F, 0.92F, 1.0F, 0.71F, 15728880);
         var0.popPose();
      }

      if (var1 instanceof BufferSource) {
         BufferSource var42 = (BufferSource)var1;
         var42.endBatch(var11);
      }
   }

   private static void drawOvalQuad(
      Matrix4f var0, Matrix3f var1, VertexConsumer var2, float var3, float var4, float var5, float var6, float var7, float var8, int var9
   ) {
      var2.vertex(var0, -var3, -var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(0.0F, 1.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, 1.0F)
         .endVertex();
      var2.vertex(var0, var3, -var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(1.0F, 1.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, 1.0F)
         .endVertex();
      var2.vertex(var0, var3, var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(1.0F, 0.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, 1.0F)
         .endVertex();
      var2.vertex(var0, -var3, var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(0.0F, 0.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, 1.0F)
         .endVertex();
      var2.vertex(var0, -var3, var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(0.0F, 0.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, -1.0F)
         .endVertex();
      var2.vertex(var0, var3, var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(1.0F, 0.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, -1.0F)
         .endVertex();
      var2.vertex(var0, var3, -var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(1.0F, 1.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, -1.0F)
         .endVertex();
      var2.vertex(var0, -var3, -var4, 0.0F)
         .color(var5, var6, var7, var8)
         .uv(0.0F, 1.0F)
         .overlayCoords(655360)
         .uv2(var9)
         .normal(var1, 0.0F, 0.0F, -1.0F)
         .endVertex();
   }

   private static boolean hasActiveTuskStand(AbstractClientPlayer var0) {
      Level var1 = var0.level();
      if (var1 == null) {
         return false;
      } else {
         List var2 = var1.getEntitiesOfClass(TuskStandEntity.class, var0.getBoundingBox().inflate(32.0));

         for (int var3 = 0; var3 < var2.size(); var3++) {
            TuskStandEntity var4 = (TuskStandEntity)var2.get(var3);
            if (var4 != null && var4.isAlive() && var4.getOwnerPlayer() == var0 && var4.getActionState() != StandActionState.DESUMMONING) {
               return true;
            }
         }

         return false;
      }
   }

   private static void renderAnimeFingerSpin(Matrix4f var0, VertexConsumer var1, double var2, boolean var4, int var5, float var6, boolean var7) {
      double var8 = Math.abs(var2) < 0.045 ? 0.09375 : 0.125;
      double var10 = var4 ? -1.0 : 1.0;
      double var12 = ((double)var5 - 2.0) / 2.0;
      double var14 = 1.0 - Math.abs(var12);
      float var16 = (float)(var2 + var10 * (var8 + -0.025));
      float var17 = (float)(0.538 + var14 * 0.048);
      float var18 = (float)(-0.02 + var12 * 0.068);
      var1.vertex(var0, var16 + -0.016F, var17 + 0.003999999F, var18 + -0.0F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + 0.016F, var17 + 0.003999999F, var18 + 0.0F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + 0.016F, var17 + 0.036F, var18 + 0.0F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + -0.016F, var17 + 0.036F, var18 + -0.0F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + -0.0F, var17 + 0.003999999F, var18 + -0.016F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + 0.0F, var17 + 0.003999999F, var18 + 0.016F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + 0.0F, var17 + 0.036F, var18 + 0.016F).color(220, 255, 255, 235).endVertex();
      var1.vertex(var0, var16 + -0.0F, var17 + 0.036F, var18 + -0.016F).color(220, 255, 255, 235).endVertex();

      for (int var19 = 0; var19 < 2; var19++) {
         for (int var20 = 0; var20 < 12; var20++) {
            double var21 = (double)var20 / 12.0;
            double var23 = (double)(var20 + 1) / 12.0;
            double var25 = (double)var6 * 1.35 + (double)var19 * 3.14159265 + (double)var5 * 1.2566;
            double var27 = var25 + var21 * 9.42477796;
            double var29 = var25 + var23 * 9.42477796;
            double var31 = 0.036 - var21 * 0.022;
            double var33 = 0.036 - var23 * 0.022;
            float var35 = var17 - 0.01F + (float)(var21 * 0.055);
            float var36 = var17 - 0.01F + (float)(var23 * 0.055);
            float var37 = var16 + (float)(Math.cos(var27) * var31);
            float var38 = var18 + (float)(Math.sin(var27) * var31);
            float var39 = var16 + (float)(Math.cos(var29) * var33);
            float var40 = var18 + (float)(Math.sin(var29) * var33);
            var1.vertex(var0, var37, var35 + -0.0055F, var38).color(210, 250, 255, 220).endVertex();
            var1.vertex(var0, var39, var36 + -0.0055F, var40).color(50, 210, 255, 190).endVertex();
            var1.vertex(var0, var39, var36 + 0.0055F, var40).color(20, 110, 255, 90).endVertex();
            var1.vertex(var0, var37, var35 + 0.0055F, var38).color(50, 210, 255, 190).endVertex();
         }
      }

      for (int var41 = 0; var41 < 3; var41++) {
         double var42 = (double)var6 * 1.85 + (double)var41 * 2.0943951 + (double)var5 * 0.7;
         double var43 = var42 + 0.95;
         float var46 = var16 + (float)(Math.cos(var42) * 0.044);
         float var47 = var18 + (float)(Math.sin(var42) * 0.044);
         float var48 = var16 + (float)(Math.cos(var43) * 0.04);
         float var49 = var18 + (float)(Math.sin(var43) * 0.04);
         float var44 = var17 + 0.012F;
         float var45 = var17 + 0.03F;
         var1.vertex(var0, var46, var44 + -0.0035F, var47).color(210, 250, 255, 220).endVertex();
         var1.vertex(var0, var48, var45 + -0.0035F, var49).color(180, 245, 255, 210).endVertex();
         var1.vertex(var0, var48, var45 + 0.0035F, var49).color(20, 110, 255, 90).endVertex();
         var1.vertex(var0, var46, var44 + 0.0035F, var47).color(180, 245, 255, 210).endVertex();
      }
   }

   private static void renderFirstPersonNailsAboveFingers(Matrix4f var0, MultiBufferSource var1, double var2, int var4, float var5) {
      ResourceLocation var6 = new ResourceLocation("jojo", "textures/effect/tusk/nail_spin_oval.png");
      RenderType var7 = TheWorldBarrageVfx.VfxRenderType.createSeeThroughTranslucent("jojo_nail_spin_oval_base", var6);
      RenderType var8 = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow("jojo_nail_spin_oval_glow", var6);
      PoseStack var9 = new PoseStack();
      int var10 = Math.min(var4, 5);

      for (int var11 = 0; var11 < var10; var11++) {
         float var12 = ((float)var11 - 2.0F) / 2.0F;
         float var13 = 1.0F - Math.abs(var12);
         float var14 = (float)var2 - 0.12F;
         float var15 = 0.59F;
         float var16 = -0.02F + var12 * 0.072F;
         Vector3f var17 = var0.transformPosition(new Vector3f(var14, var15, var16));
         var9.pushPose();
         var9.translate(var17.x + 0.008F, var17.y + 0.036F + var13 * 0.01F, var17.z + 0.015F);
         var9.mulPose(Axis.YP.rotationDegrees(-15.0F));
         var9.mulPose(Axis.XP.rotationDegrees(-15.0F));
         float var18 = var5 * 42.0F + (float)var11 * 36.0F;
         float var23 = 1.0F + 0.12F * (float)Math.sin((double)(var5 * 0.25F + (float)var11 * 1.15F));
         float var24 = 0.028F * var23;
         var9.pushPose();
         var9.mulPose(Axis.ZP.rotationDegrees(var18));
         drawOvalQuad(var9.last().pose(), var9.last().normal(), var1.getBuffer(var7), var24, var24, 1.0F, 1.0F, 1.0F, 0.92F, 15728880);
         drawOvalQuad(
            var9.last().pose(), var9.last().normal(), var1.getBuffer(var8), var24 * 0.94F, var24 * 0.94F, 0.85F, 0.95F, 1.0F, 0.85F, 15728880
         );
         var9.popPose();
         float var19 = var18 * -0.8F;
         var24 = 0.022F * var23;
         var9.pushPose();
         var9.translate(0.0F, 0.006F, 0.005F);
         var9.mulPose(Axis.ZP.rotationDegrees(var19));
         drawOvalQuad(var9.last().pose(), var9.last().normal(), var1.getBuffer(var7), var24, var24, 1.0F, 1.0F, 1.0F, 0.85F, 15728880);
         drawOvalQuad(
            var9.last().pose(), var9.last().normal(), var1.getBuffer(var8), var24 * 0.94F, var24 * 0.94F, 0.85F, 0.95F, 1.0F, 0.8F, 15728880
         );
         var9.popPose();
         Matrix4f var20 = var9.last().pose();
         Matrix3f var21 = var9.last().normal();
         VertexConsumer var22 = var1.getBuffer(var8);
         drawHorizontalAnimeRibbons(var20, var21, var22, var11, var5);
         var9.popPose();
      }

      if (var1 instanceof BufferSource) {
         ((BufferSource)var1).endBatch(var7);
         ((BufferSource)var1).endBatch(var8);
      }
   }

   private static void drawHorizontalAnimeRibbons(Matrix4f var0, Matrix3f var1, VertexConsumer var2, int var3, float var4) {
      for (int var5 = 0; var5 < 2; var5++) {
         for (int var6 = 0; var6 < 10; var6++) {
            double var7 = (double)var6 / 10.0;
            double var9 = (double)(var6 + 1) / 10.0;
            double var11 = (double)var4 * 1.35 + (double)var5 * 3.14159265 + (double)var3 * 1.2566;
            double var13 = var11 + var7 * 9.42477796;
            double var15 = var11 + var9 * 9.42477796;
            double var17 = 0.038 - var7 * 0.024;
            double var19 = 0.038 - var9 * 0.024;
            float var23 = (float)(Math.cos(var13) * var17);
            float var21 = (float)(Math.sin(var13) * var17 + var7 * 0.025);
            float var24 = (float)(var7 * 0.012);
            float var25 = (float)(Math.cos(var15) * var19);
            float var22 = (float)(Math.sin(var15) * var19 + var9 * 0.025);
            float var26 = (float)(var9 * 0.012);
            var2.vertex(var0, var23, var21 + -0.005F, var24)
               .color(210, 250, 255, 220)
               .uv(0.0F, 0.0F)
               .overlayCoords(OverlayTexture.NO_OVERLAY)
               .uv2(15728880)
               .normal(var1, 0.0F, 1.0F, 0.0F)
               .endVertex();
            var2.vertex(var0, var25, var22 + -0.005F, var26)
               .color(50, 210, 255, 190)
               .uv(1.0F, 0.0F)
               .overlayCoords(OverlayTexture.NO_OVERLAY)
               .uv2(15728880)
               .normal(var1, 0.0F, 1.0F, 0.0F)
               .endVertex();
            var2.vertex(var0, var25, var22 + 0.005F, var26)
               .color(20, 110, 255, 90)
               .uv(1.0F, 1.0F)
               .overlayCoords(OverlayTexture.NO_OVERLAY)
               .uv2(15728880)
               .normal(var1, 0.0F, 1.0F, 0.0F)
               .endVertex();
            var2.vertex(var0, var23, var21 + 0.005F, var24)
               .color(50, 210, 255, 190)
               .uv(0.0F, 1.0F)
               .overlayCoords(OverlayTexture.NO_OVERLAY)
               .uv2(15728880)
               .normal(var1, 0.0F, 1.0F, 0.0F)
               .endVertex();
         }
      }
   }

   private static boolean isLastShotAnimation(AbstractClientPlayer player) {
      return player == null
         ? false
         : TuskAct4VHitClientState.shouldPlayLastAnimation(player) || ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act_4_last");
   }

   private static HumanoidArm getLastShotArm(PlayerModel<?> model) {
      return model != null && model.rightArm != null && model.leftArm != null && Math.abs(model.rightArm.xRot) > Math.abs(model.leftArm.xRot)
         ? HumanoidArm.RIGHT
         : HumanoidArm.LEFT;
   }

   private static float computeLastShotSpringProgress(AbstractClientPlayer player, float partialTick) {
      if (player == null) {
         return 0.0F;
      } else {
         float seqAge = TuskTimeStopHitClientSupport.getTrackedAgeOrNegative(player.getId(), partialTick);
         if (seqAge >= 0.0F) {
            if (seqAge <= 280.0F) {
               return 1.0F;
            } else {
               return seqAge >= 520.0F ? 0.0F : Mth.clamp((520.0F - seqAge) / 240.0F, 0.0F, 1.0F);
            }
         } else {
            float animTick = ClientPlayerAnimationHandler.getActiveAnimationTick(player, partialTick);
            return animTick >= 0.0F ? Mth.clamp(1.0F - animTick / 180.0F, 0.0F, 1.0F) : 1.0F;
         }
      }
   }

   private static void renderArmSpringLastShot(Matrix4f pose, VertexConsumer consumer, double armCenterX, boolean slim, float progress, float age) {
      double startY = -0.115625;
      double endY = 0.615625;
      double radiusX = (slim ? 2.45 : 2.75) / 16.0;
      double radiusZ = 0.209375;
      double turns = 5.35;
      int totalSegments = 88;
      double minT = 1.0 - (double)Mth.clamp(progress, 0.0F, 1.0F);
      int startSegment = Math.min(totalSegments - 1, Math.max(0, (int)Math.floor(minT * (double)totalSegments)));
      double phase = (double)age * 0.082;
      double instability = (1.0 - (double)progress) * 0.45;
      float alphaScale = Mth.clamp(progress * 1.35F, 0.0F, 1.0F);
      Vec3 previous = null;

      for (int segment = startSegment; segment <= totalSegments; segment++) {
         double t = (double)segment / (double)totalSegments;
         if (t < minT) {
            t = minT;
         }

         double angle = phase + t * turns * 3.141592653589793 * 2.0;
         double radialWave = 1.0 + Math.sin((double)age * 0.61 + (double)segment * 1.47) * 0.1 * instability;
         double yWave = Math.sin((double)age * 0.79 + (double)segment * 1.83) * 0.01 * instability;
         Vec3 point = new Vec3(
            armCenterX + Math.cos(angle) * radiusX * radialWave, Mth.lerp(t, startY, endY) + yWave, Math.sin(angle) * radiusZ * radialWave
         );
         if (previous != null) {
            float localFade = Mth.clamp((float)((t - minT) / Math.max(0.08, (1.0 - minT) * 0.28)), 0.15F, 1.0F);
            float effAlpha = alphaScale * localFade;
            drawCrossedTube(pose, consumer, previous, point, 0.0215F, 0.015F, 0.06F, 0.34F, 0.96F * effAlpha);
            drawCrossedTube(pose, consumer, previous, point, 0.008F, 0.08F, 0.53F, 1.0F, 1.0F * effAlpha);
         }

         previous = point;
      }
   }

   public static record ArmMidpointAnchor(Vec3 renderPosition, Vec3 renderNormal) {
   }
}

package com.jojo.mod.client.effect;

import com.jojo.mod.client.camera.VampireFreezerHandAnchor;
import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class VampireBloodsuckingReferenceVfx {
   private static final int BLOOD_TENDRILS = 7;
   private static final int BLOOD_RIBBON_SEGMENTS = 42;
   private static final int BLOOD_PACKETS_PER_TENDRIL = 4;
   private static final int BLOOD_PACKET_SEGMENTS = 12;
   private static final float BLOOD_FLOW_SPEED = 0.058F;
   private static final int PALM_VACUUM_STREAKS = 10;
   private static final double BODY_SURFACE_DEPTH_BLOCKS = 0.128125;
   private static final int INK_FALLING_GLOBS = 15;
   private static final int INK_SPLASH_SHEETS = 7;
   private static final int INK_SPLASH_DROPS = 22;
   private static final float INK_SPLASH_LIFETIME_TICKS = 18.0F;
   private static final double INK_SPLASH_GRAVITY = 8.4;
   private static final int INK_PALM_CORE_SQUARES = 3;
   private static final int INK_FALLING_SQUARES = 18;
   private static final int INK_BURST_PARTICLES = 10;
   private static final float INK_FALL_CYCLE_TICKS = 24.0F;
   private static final float INK_BURST_LIFETIME_TICKS = 13.0F;
   private static final double INK_FALL_GRAVITY = 4.7;
   private static final double INK_BURST_GRAVITY = 8.8;
   private static final float INK_UNIFORM_ROTATION = 0.0F;
   private static final double[] PALM_SOURCE_OUT = new double[]{0.105, 0.135, 0.165, 0.12, 0.19, 0.145, 0.215};
   private static final double[] PALM_SOURCE_SIDE = new double[]{0.0, -0.115, 0.12, -0.175, 0.18, -0.07, 0.075};
   private static final double[] PALM_SOURCE_VERTICAL = new double[]{0.02, 0.125, -0.105, -0.185, 0.18, -0.035, 0.07};
   private static final double[] BLOOD_ORBIT_RADIUS = new double[]{0.66, 0.42, 0.5, 0.57, 0.46, 0.61, 0.53};
   private static final double[] CASTER_INTAKE_HEIGHT = new double[]{0.72, 0.58, 0.46, 0.36, 0.64};
   private static final double[] CASTER_INTAKE_SIDE = new double[]{-0.22, 0.24, -0.12, 0.18, 0.04};

   private VampireBloodsuckingReferenceVfx() {
   }

   static void renderBloodSuction(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Entity caster,
      LivingEntity target,
      Vec3 grip,
      double attachmentHeight,
      double frontDepth,
      Vec3 targetForward,
      Vec3 targetRight,
      Vec3 targetUp,
      Vec3 handForward,
      Vec3 handRight,
      Vec3 handUp,
      float age,
      float partialTick,
      Vector3f cameraRight,
      Vector3f cameraUp
   ) {
      if (caster != null
         && target != null
         && grip != null
         && targetForward != null
         && targetRight != null
         && targetUp != null
         && handForward != null
         && handRight != null
         && handUp != null) {
         float strength = visualStrength(age);
         if (!(strength <= 0.001F)) {
            Vec3 viewRight = safeDirection(new Vec3((double)cameraRight.x, (double)cameraRight.y, (double)cameraRight.z));
            Vec3 viewUp = safeDirection(new Vec3((double)cameraUp.x, (double)cameraUp.y, (double)cameraUp.z));
            Vec3 viewNormal = safeDirection(viewRight.cross(viewUp));
            Vec3 palmForward = safeDirection(handForward);
            Vec3 palmRight = safeDirection(handRight);
            Vec3 palmBack = safeDirection(handUp);
            float damagePulse = damageBurstAmount(age);
            float flowAge = age - 50.0F;

            for (int strand = 0; strand < 7; strand++) {
               boolean hero = strand == 0;
               VampireBloodsuckingReferenceVfx.FlowPath path = buildPalmFlowPath(
                  caster,
                  target,
                  grip,
                  attachmentHeight,
                  frontDepth,
                  targetForward,
                  targetRight,
                  targetUp,
                  palmForward,
                  palmRight,
                  palmBack,
                  viewRight,
                  viewUp,
                  partialTick,
                  age,
                  strand,
                  damagePulse
               );
               float phase = (float)strand * 1.71F + age * 0.045F;
               float lineWidth = hero ? 0.052F : 0.024F + (float)(strand % 3) * 0.004F;
               float lineAlpha = strength * (hero ? 0.98F : 0.76F) * (1.0F + damagePulse * 0.24F);
               renderCurveSection(
                  pose, normal, consumer, path, 0.0F, 1.0F, 42, viewNormal, viewUp, lineWidth * 1.75F, lineAlpha * 0.48F, 0.075F, 0.0F, 0.0F, phase, false
               );
               renderCurveSection(
                  pose, normal, consumer, path, 0.0F, 1.0F, 42, viewNormal, viewUp, lineWidth, lineAlpha, 0.86F, 0.004F, 0.006F, phase + 0.67F, false
               );

               for (int packet = 0; packet < 4; packet++) {
                  float raw = positiveModulo(flowAge * 0.058F + (float)strand * 0.117F - (float)packet / 4.0F, 1.0F);
                  float packetFade = smoothStep(raw / 0.065F) * smoothStep((1.0F - raw) / 0.08F);
                  float progress = suctionProgress(raw);
                  float intakeRush = smoothStep((progress - 0.48F) / 0.52F);
                  float trail = (hero ? 0.27F : 0.185F) + progress * (hero ? 0.105F : 0.075F) + intakeRush * (hero ? 0.19F : 0.125F) + damagePulse * 0.065F;
                  float start = Math.max(0.0F, progress - trail);
                  float end = Math.min(1.0F, progress + 0.034F + intakeRush * 0.018F);
                  float packetWidth = (hero ? 0.082F : 0.047F + (float)(strand % 2) * 0.006F) * (1.0F + damagePulse * 0.34F) * (1.0F - intakeRush * 0.38F);
                  float packetAlpha = strength * packetFade * (hero ? 1.0F : 0.92F) * (1.0F + intakeRush * 0.22F);
                  renderCurveSection(
                     pose,
                     normal,
                     consumer,
                     path,
                     start,
                     end,
                     12,
                     viewNormal,
                     viewUp,
                     packetWidth * 1.48F,
                     packetAlpha * 0.66F,
                     0.12F,
                     0.0F,
                     0.0F,
                     phase + (float)packet * 0.83F,
                     true
                  );
                  renderCurveSection(
                     pose,
                     normal,
                     consumer,
                     path,
                     start,
                     end,
                     12,
                     viewNormal,
                     viewUp,
                     packetWidth,
                     packetAlpha,
                     0.98F,
                     0.006F,
                     0.006F,
                     phase + (float)packet * 0.83F + 0.41F,
                     true
                  );
                  renderCurveSection(
                     pose,
                     normal,
                     consumer,
                     path,
                     start,
                     end,
                     12,
                     viewNormal,
                     viewUp,
                     packetWidth * 0.26F,
                     packetAlpha * 0.88F,
                     1.0F,
                     0.2F,
                     0.045F,
                     phase + (float)packet * 0.83F + 0.92F,
                     true
                  );
               }
            }

            renderBodyIntakeBurst(
               pose, normal, consumer, caster, grip, palmForward, palmRight, palmBack, viewNormal, viewUp, partialTick, age, strength, damagePulse
            );
         }
      }
   }

   static void renderInkSplash(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      LivingEntity target,
      Vec3 grip,
      double attachmentHeight,
      double frontDepth,
      Vec3 targetForward,
      Vec3 targetRight,
      Vec3 targetUp,
      Vec3 handForward,
      Vec3 handRight,
      Vec3 handUp,
      float age,
      Vector3f cameraRight,
      Vector3f cameraUp
   ) {
      if (target != null && grip != null && handForward != null && handRight != null && handUp != null) {
         float strength = visualStrength(age);
         if (!(strength <= 0.001F)) {
            Vec3 viewRight = safeDirection(new Vec3((double)cameraRight.x, (double)cameraRight.y, (double)cameraRight.z));
            Vec3 viewUp = safeDirection(new Vec3((double)cameraUp.x, (double)cameraUp.y, (double)cameraUp.z));
            Vec3 viewNormal = safeDirection(viewRight.cross(viewUp));
            Vec3 palmForward = safeDirection(handForward);
            Vec3 palmRight = safeDirection(handRight);
            Vec3 palmOut = safeDirection(handUp.scale(-1.0));
            Vec3 worldDown = new Vec3(0.0, -1.0, 0.0);
            Vec3 origin = grip.add(palmOut.scale(0.018));
            float flowAge = Math.max(0.0F, age - 50.0F);
            float damagePulse = damageBurstAmount(age);
            renderPalmBlackSquareCore(pose, normal, consumer, origin, flowAge, strength, damagePulse, viewNormal, viewRight, viewUp, palmForward, palmRight);
            renderFallingShrinkingBlackSquares(
               pose, normal, consumer, origin, flowAge, strength, viewNormal, viewRight, viewUp, palmForward, palmRight, worldDown
            );
            renderSmallInkParticleBurst(
               pose, normal, consumer, origin, age, strength, viewNormal, viewRight, viewUp, palmForward, palmRight, palmOut, worldDown
            );
         }
      }
   }

   private static void renderPalmBlackSquareCore(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      float flowAge,
      float strength,
      float damagePulse,
      Vec3 viewNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      Vec3 palmForward,
      Vec3 palmRight
   ) {
      for (int layer = 0; layer < 3; layer++) {
         float pulse = 0.5F + 0.5F * Mth.sin(flowAge * 0.28F + (float)layer * 2.17F);
         float halfSize = 0.105F + (float)layer * 0.017F + pulse * 0.011F + damagePulse * (0.05F - (float)layer * 0.006F);
         float side = (float)(layer - 1) * 0.022F + Mth.sin(flowAge * 0.17F + (float)layer * 1.63F) * 0.008F;
         float vertical = Mth.cos(flowAge * 0.14F + (float)layer * 1.29F) * 0.008F;
         Vec3 center = origin.add(viewRight.scale((double)side)).add(viewUp.scale((double)vertical));
         float alpha = strength * (0.62F + (float)layer * 0.12F) * (1.0F + damagePulse * 0.16F);
         renderSolidInkSquare(pose, normal, consumer, center, viewNormal, viewRight, viewUp, halfSize, alpha, 0.008F, 0.0F, 0.0F, 0.0F);
      }
   }

   private static void renderFallingShrinkingBlackSquares(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      float flowAge,
      float strength,
      Vec3 viewNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      Vec3 palmForward,
      Vec3 palmRight,
      Vec3 worldDown
   ) {
      for (int index = 0; index < 18; index++) {
         float randomA = pseudoRandom01(index * 149 + 17);
         float randomB = pseudoRandom01(index * 149 + 53);
         float randomC = pseudoRandom01(index * 149 + 97);
         float cycleTicks = 24.0F + randomA * 7.0F;
         float raw = positiveModulo(flowAge / cycleTicks + (float)index / 18.0F, 1.0F);
         float fadeIn = smoothStep(raw / 0.045F);
         float fadeOut = smoothStep((1.0F - raw) / 0.16F);
         float alpha = strength * fadeIn * fadeOut * (0.66F + randomB * 0.3F);
         float timeSeconds = raw * (0.58F + randomC * 0.24F);
         double sideVelocity = ((double)randomA * 2.0 - 1.0) * 0.13;
         double forwardVelocity = ((double)randomB * 2.0 - 1.0) * 0.075;
         double downDistance = 0.018 + (double)timeSeconds * (0.1 + (double)randomC * 0.12) + 2.35 * (double)timeSeconds * (double)timeSeconds;
         double wobble = (double)Mth.sin(flowAge * (0.2F + randomB * 0.07F) + (float)index * 1.73F)
            * (0.01 + (double)raw * 0.035)
            * (1.0 - (double)raw * 0.45);
         Vec3 center = origin.add(worldDown.scale(downDistance))
            .add(viewRight.scale(sideVelocity * (double)timeSeconds + wobble))
            .add(viewNormal.scale(forwardVelocity * (double)timeSeconds));
         float initialHalfSize = 0.09F + randomA * 0.05F;
         float shrink = 1.0F - smoothStep(raw);
         float halfSize = initialHalfSize * (0.13F + shrink * 0.87F);
         renderSolidInkSquare(pose, normal, consumer, center, viewNormal, viewRight, viewUp, halfSize, alpha, 0.012F, 0.0F, 0.0F, 0.0F);
      }
   }

   private static void renderSmallInkParticleBurst(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      float age,
      float strength,
      Vec3 viewNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      Vec3 palmForward,
      Vec3 palmRight,
      Vec3 palmOut,
      Vec3 worldDown
   ) {
      for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float elapsed = age - pulseTick;
         if (!(elapsed < 0.0F) && !(elapsed > 13.0F)) {
            float progress = Mth.clamp(elapsed / 13.0F, 0.0F, 1.0F);
            float appear = smoothStep((elapsed + 0.28F) / 0.55F);
            float disappear = smoothStep((13.0F - elapsed) / 4.8F);
            float fade = appear * disappear;
            float timeSeconds = elapsed / 20.0F;
            int pulseSeed = pulse * 1709 + 311;

            for (int particle = 0; particle < 10; particle++) {
               int seed = pulseSeed + particle * 127;
               float randomA = pseudoRandom01(seed + 11);
               float randomB = pseudoRandom01(seed + 43);
               float randomC = pseudoRandom01(seed + 79);
               float angle = (float)(6.283185307179586 * (double)((float)particle + (randomA - 0.5F) * 0.28F) / 10.0 + (double)pulse * 0.31);
               Vec3 radial = viewRight.scale((double)Mth.cos(angle)).add(viewUp.scale((double)Mth.sin(angle)));
               boolean heroFragment = particle < 4;
               double radialSpeed = (heroFragment ? 1.7 : 1.3) + (double)randomA * 0.95;
               double outwardSpeed = 0.48 + (double)randomB * 0.72;
               Vec3 velocity = radial.scale(radialSpeed).add(palmOut.scale(outwardSpeed));
               Vec3 center = origin.add(radial.scale(0.02 + (double)randomB * 0.035))
                  .add(velocity.scale((double)timeSeconds))
                  .add(worldDown.scale(4.4 * (double)timeSeconds * (double)timeSeconds));
               float impactPop = 1.0F + smoothStep((1.55F - elapsed) / 1.55F) * (heroFragment ? 0.62F : 0.42F);
               float shrink = 0.2F + (1.0F - progress) * 0.8F;
               float initialHalfSize = heroFragment ? 0.072F + randomB * 0.042F : 0.047F + randomB * 0.033F;
               float halfSize = initialHalfSize * impactPop * shrink;
               float alpha = strength * fade * (0.86F + randomC * 0.14F);
               renderSolidInkSquare(pose, normal, consumer, center, viewNormal, viewRight, viewUp, halfSize, alpha, 0.006F, 0.0F, 0.0F, 0.0F);
            }
         }
      }
   }

   private static VampireBloodsuckingReferenceVfx.FlowPath buildPalmFlowPath(
      Entity caster,
      LivingEntity target,
      Vec3 grip,
      double attachmentHeight,
      double frontDepth,
      Vec3 targetForward,
      Vec3 targetRight,
      Vec3 targetUp,
      Vec3 handForward,
      Vec3 handRight,
      Vec3 handUp,
      Vec3 viewRight,
      Vec3 viewUp,
      float partialTick,
      float age,
      int strand,
      float damagePulse
   ) {
      int index = Math.floorMod(strand, PALM_SOURCE_OUT.length);
      Vec3 palmOut = safeDirection(handUp.scale(-1.0));
      Vec3 palmVertical = safeDirection(handForward);
      Vec3 palmSide = safeDirection(handRight);
      Vec3 source = grip.add(palmOut.scale(PALM_SOURCE_OUT[index]))
         .add(palmSide.scale(PALM_SOURCE_SIDE[index]))
         .add(palmVertical.scale(PALM_SOURCE_VERTICAL[index]));
      Vec3 intakeSurface = vampireBodyIntake(caster, partialTick, strand);
      Vec3 suctionAxis = safeDirection(intakeSurface.subtract(source));
      double distance = Math.max(0.001, source.distanceTo(intakeSurface));
      Vec3 orbitRight = projectedAxis(palmSide, suctionAxis, viewRight);
      Vec3 orbitUp = projectedAxis(palmVertical, suctionAxis, viewUp);
      orbitUp = safeDirection(orbitUp.subtract(orbitRight.scale(orbitUp.dot(orbitRight))));
      float orbitAngle = (float)(6.283185307179586 * (double)strand / 7.0) + age * 0.012F + Mth.sin(age * 0.05F + (float)strand * 1.31F) * 0.055F;
      float twistAngle = orbitAngle + ((strand & 1) == 0 ? 1.14F : -1.14F);
      Vec3 radialStart = orbitRight.scale((double)Mth.cos(orbitAngle)).add(orbitUp.scale((double)Mth.sin(orbitAngle)));
      Vec3 radialEnd = orbitRight.scale((double)Mth.cos(twistAngle)).add(orbitUp.scale((double)Mth.sin(twistAngle)));
      double pulseScale = 1.0 + (double)damagePulse * (strand == 0 ? 0.24 : 0.15);
      double radius = BLOOD_ORBIT_RADIUS[index] * pulseScale;
      double startReach = Math.min(0.24, distance * 0.34);
      double endReach = Math.min(0.22, distance * 0.3);
      Vec3 control1 = source.add(suctionAxis.scale(startReach)).add(radialStart.scale(radius));
      Vec3 control2 = intakeSurface.subtract(suctionAxis.scale(endReach)).add(radialEnd.scale(radius * (strand == 0 ? 0.72 : 0.58)));
      if (strand == 0) {
         control1 = control1.add(orbitUp.scale(-0.19));
         control2 = control2.add(orbitUp.scale(-0.1));
      } else if (strand >= 5) {
         control1 = control1.add(radialStart.scale(0.16));
         control2 = control2.add(radialEnd.scale(0.11));
      }

      Vec3 intake = intakeSurface.add(suctionAxis.scale(0.035 + (double)damagePulse * 0.012));
      return new VampireBloodsuckingReferenceVfx.FlowPath(source, control1, control2, intake);
   }

   private static void renderBodyIntakeBurst(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Entity caster,
      Vec3 grip,
      Vec3 handForward,
      Vec3 handRight,
      Vec3 handUp,
      Vec3 viewNormal,
      Vec3 viewUp,
      float partialTick,
      float age,
      float strength,
      float damagePulse
   ) {
      if (!(damagePulse <= 0.015F)) {
         Vec3 palmOut = handUp.scale(-1.0);
         float rotation = age * 0.075F;

         for (int streak = 0; streak < 10; streak++) {
            float angle = (float)(6.283185307179586 * (double)streak / 10.0) + rotation;
            Vec3 radial = handRight.scale((double)Mth.cos(angle)).add(handForward.scale((double)Mth.sin(angle)));
            double ringRadius = 0.24 + (double)(streak % 3) * 0.035 + (double)damagePulse * 0.1;
            Vec3 start = grip.add(palmOut.scale(0.115 + (double)(streak % 2) * 0.018)).add(radial.scale(ringRadius));
            Vec3 intakeSurface = vampireBodyIntake(caster, partialTick, streak);
            Vec3 suctionAxis = safeDirection(intakeSurface.subtract(start));
            double distance = Math.max(0.001, start.distanceTo(intakeSurface));
            Vec3 control1 = start.add(suctionAxis.scale(Math.min(0.16, distance * 0.28))).add(radial.scale(0.09));
            Vec3 control2 = intakeSurface.subtract(suctionAxis.scale(Math.min(0.14, distance * 0.24))).add(radial.scale(0.035));
            Vec3 intake = intakeSurface.add(suctionAxis.scale(0.035));
            VampireBloodsuckingReferenceVfx.FlowPath path = new VampireBloodsuckingReferenceVfx.FlowPath(start, control1, control2, intake);
            float alpha = strength * damagePulse * (0.7F + (float)(streak % 3) * 0.09F);
            float width = 0.013F + (float)(streak % 3) * 0.0025F;
            renderCurveSection(
               pose,
               normal,
               consumer,
               path,
               0.0F,
               1.0F,
               8,
               viewNormal,
               viewUp,
               width * 1.7F,
               alpha * 0.6F,
               0.09F,
               0.0F,
               0.0F,
               (float)streak * 0.73F + age * 0.08F,
               true
            );
            renderCurveSection(
               pose,
               normal,
               consumer,
               path,
               0.0F,
               1.0F,
               8,
               viewNormal,
               viewUp,
               width,
               alpha,
               1.0F,
               0.008F,
               0.006F,
               (float)streak * 0.73F + age * 0.08F + 0.42F,
               true
            );
         }
      }
   }

   private static void renderFallingInkScatter(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      float age,
      float strength,
      Vec3 viewRight,
      Vec3 viewUp,
      Vec3 viewNormal,
      Vec3 surfaceNormal,
      Vec3 surfaceRight,
      Vec3 surfaceUp
   ) {
      float flowAge = age - 50.0F;
      Vec3 worldDown = new Vec3(0.0, -1.0, 0.0);
      Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 worldX = new Vec3(1.0, 0.0, 0.0);
      Vec3 worldZ = new Vec3(0.0, 0.0, 1.0);
      double gravity = 6.8;

      for (int index = 0; index < 15; index++) {
         float raw = positiveModulo(flowAge * (0.03F + (float)index * 0.0011F) + (float)index * 0.173F, 1.0F);
         float randomA = pseudoRandom01(index * 83 + 17);
         float randomB = pseudoRandom01(index * 83 + 41);
         float randomC = pseudoRandom01(index * 83 + 67);
         float angle = (float)((double)index * 2.39996323 + (double)randomA * 0.72);
         Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
         Vec3 start = origin.add(surfaceRight.scale((double)(randomA * 2.0F - 1.0F) * 0.045))
            .add(surfaceUp.scale((double)(randomB * 2.0F - 1.0F) * 0.028))
            .add(worldDown.scale((double)randomC * 0.02));
         Vec3 initialVelocity = radial.scale(0.18 + (double)randomB * 0.42)
            .add(surfaceNormal.scale(0.38 + (double)randomA * 0.38))
            .add(worldUp.scale(-0.1 + (double)randomC * 0.46));
         float timeSeconds = raw * (0.72F + randomA * 0.22F);
         Vec3 center = start.add(initialVelocity.scale((double)timeSeconds))
            .add(worldDown.scale(0.5 * gravity * (double)timeSeconds * (double)timeSeconds));
         Vec3 velocity = initialVelocity.add(worldDown.scale(gravity * (double)timeSeconds));
         float fade = smoothStep(raw / 0.065F) * smoothStep((1.0F - raw) / 0.16F);
         float alpha = strength * fade * (0.7F + randomB * 0.26F);
         float length = 0.085F + raw * 0.16F + randomA * 0.055F;
         float width = 0.02F + randomC * 0.017F;
         renderVelocityDrop(pose, normal, consumer, center, velocity, viewNormal, viewUp, length, width * 1.65F, alpha * 0.76F, 0.006F, 0.0F, 0.0F);
         renderVelocityDrop(pose, normal, consumer, center, velocity, viewNormal, viewUp, length * 0.86F, width, alpha, 0.11F, 0.0F, 0.0F);
         if (index % 3 == 0) {
            renderInkBillboard(
               pose, normal, consumer, center, viewNormal, viewRight, viewUp, width * 1.45F, width * (1.25F + raw * 0.55F), alpha * 0.88F, 0.045F, 0.0F, 0.0F
            );
         }
      }
   }

   private static void renderPulseSplashes(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      float age,
      float strength,
      Vec3 viewRight,
      Vec3 viewUp,
      Vec3 viewNormal,
      Vec3 surfaceNormal,
      Vec3 surfaceRight,
      Vec3 surfaceUp
   ) {
      Vec3 worldDown = new Vec3(0.0, -1.0, 0.0);
      Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 worldX = new Vec3(1.0, 0.0, 0.0);
      Vec3 worldZ = new Vec3(0.0, 0.0, 1.0);

      for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float elapsed = age - pulseTick;
         if (!(elapsed < 0.0F) && !(elapsed > 18.0F)) {
            float fadeIn = smoothStep((elapsed + 0.25F) / 0.5F);
            float fadeOut = smoothStep((18.0F - elapsed) / 4.5F);
            float splashAlpha = strength * fadeIn * fadeOut;
            float impact = smoothStep((5.0F - elapsed) / 5.0F);
            if (impact > 0.001F) {
               Vec3 blotCenter = origin.add(worldDown.scale(0.03 + (double)elapsed * 0.01));
               renderInkBillboard(
                  pose,
                  normal,
                  consumer,
                  blotCenter,
                  viewNormal,
                  viewRight,
                  viewUp,
                  0.31F + impact * 0.16F,
                  0.24F + impact * 0.12F,
                  strength * impact * 0.94F,
                  0.006F,
                  0.0F,
                  0.0F
               );
               renderInkBillboard(
                  pose,
                  normal,
                  consumer,
                  blotCenter.add(worldUp.scale(0.008)),
                  viewNormal,
                  viewRight,
                  viewUp,
                  0.21F + impact * 0.095F,
                  0.16F + impact * 0.075F,
                  strength * impact,
                  0.095F,
                  0.0F,
                  0.0F
               );
            }

            float timeSeconds = elapsed / 20.0F;
            int pulseSeed = pulse * 1009;
            float sheetFade = splashAlpha * smoothStep((12.0F - elapsed) / 3.5F) * smoothStep(elapsed / 0.55F);
            if (sheetFade > 0.002F) {
               for (int sheet = 0; sheet < 7; sheet++) {
                  int seed = pulseSeed + 4001 + sheet * 131;
                  float randomA = pseudoRandom01(seed + 13);
                  float randomB = pseudoRandom01(seed + 37);
                  float randomC = pseudoRandom01(seed + 71);
                  float angle = (float)((double)sheet * 2.39996323 + (double)randomA * 0.72);
                  Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
                  Vec3 sheetOrigin = origin.add(surfaceRight.scale((double)(randomA * 2.0F - 1.0F) * 0.042))
                     .add(surfaceUp.scale((double)(randomB * 2.0F - 1.0F) * 0.026));
                  Vec3 initialVelocity = radial.scale(0.85 + (double)randomB * 1.05)
                     .add(surfaceNormal.scale(0.52 + (double)randomA * 0.52))
                     .add(worldUp.scale(0.24 + (double)randomC * 0.92));
                  VampireBloodsuckingReferenceVfx.FlowPath sheetPath = ballisticPath(sheetOrigin, initialVelocity, timeSeconds, 8.4);
                  float width = 0.052F + randomA * 0.038F;
                  float alpha = sheetFade * (0.7F + randomC * 0.28F);
                  renderCurveSection(
                     pose,
                     normal,
                     consumer,
                     sheetPath,
                     0.0F,
                     1.0F,
                     10,
                     viewNormal,
                     viewUp,
                     width * 1.62F,
                     alpha * 0.78F,
                     0.004F,
                     0.0F,
                     0.0F,
                     (float)pulse * 1.71F + (float)sheet * 0.83F,
                     false
                  );
                  renderCurveSection(
                     pose,
                     normal,
                     consumer,
                     sheetPath,
                     0.0F,
                     1.0F,
                     10,
                     viewNormal,
                     viewUp,
                     width,
                     alpha,
                     0.085F,
                     0.0F,
                     0.0F,
                     (float)pulse * 1.71F + (float)sheet * 0.83F + 0.51F,
                     false
                  );
               }
            }

            for (int drop = 0; drop < 22; drop++) {
               int seed = pulseSeed + drop * 97;
               float randomA = pseudoRandom01(seed + 11);
               float randomB = pseudoRandom01(seed + 29);
               float randomC = pseudoRandom01(seed + 53);
               float angle = (float)((double)drop * 2.39996323 + (double)randomA * 0.58);
               Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
               double horizontalSpeed = 0.62 + (double)randomB * 1.15;
               double verticalSpeed = -0.38 + (double)randomC * 1.08;
               Vec3 dropOrigin = origin.add(surfaceRight.scale((double)(randomA * 2.0F - 1.0F) * 0.048))
                  .add(surfaceUp.scale((double)(randomB * 2.0F - 1.0F) * 0.03));
               Vec3 initialVelocity = radial.scale(horizontalSpeed)
                  .add(surfaceNormal.scale(0.48 + (double)randomA * 0.44))
                  .add(worldUp.scale(verticalSpeed));
               Vec3 center = dropOrigin.add(initialVelocity.scale((double)timeSeconds))
                  .add(worldDown.scale(4.2 * (double)timeSeconds * (double)timeSeconds));
               Vec3 currentVelocity = initialVelocity.add(worldDown.scale(8.4 * (double)timeSeconds));
               float length = 0.105F + randomA * 0.135F + elapsed * 0.006F;
               float width = 0.022F + randomB * 0.022F;
               float alpha = splashAlpha * (0.76F + randomC * 0.24F);
               renderVelocityDrop(pose, normal, consumer, center, currentVelocity, viewNormal, viewUp, length, width * 1.62F, alpha * 0.74F, 0.004F, 0.0F, 0.0F);
               renderVelocityDrop(pose, normal, consumer, center, currentVelocity, viewNormal, viewUp, length * 0.84F, width, alpha, 0.12F, 0.0F, 0.0F);
               if (drop % 3 == 0) {
                  renderInkBillboard(
                     pose,
                     normal,
                     consumer,
                     center,
                     viewNormal,
                     viewRight,
                     viewUp,
                     width * 1.55F,
                     width * (1.3F + elapsed * 0.025F),
                     alpha * 0.9F,
                     0.055F,
                     0.0F,
                     0.0F
                  );
               }
            }
         }
      }
   }

   private static VampireBloodsuckingReferenceVfx.FlowPath ballisticPath(Vec3 origin, Vec3 initialVelocity, float timeSeconds, double gravity) {
      double time = Math.max(0.001, (double)timeSeconds);
      Vec3 acceleration = new Vec3(0.0, -Math.abs(gravity), 0.0);
      Vec3 endVelocity = initialVelocity.add(acceleration.scale(time));
      Vec3 end = origin.add(initialVelocity.scale(time)).add(acceleration.scale(0.5 * time * time));
      Vec3 control1 = origin.add(initialVelocity.scale(time / 3.0));
      Vec3 control2 = end.subtract(endVelocity.scale(time / 3.0));
      return new VampireBloodsuckingReferenceVfx.FlowPath(origin, control1, control2, end);
   }

   private static void renderCurveSection(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      VampireBloodsuckingReferenceVfx.FlowPath path,
      float startProgress,
      float endProgress,
      int segments,
      Vec3 viewNormal,
      Vec3 viewUp,
      float baseHalfWidth,
      float alpha,
      float red,
      float green,
      float blue,
      float phase,
      boolean travellingPacket
   ) {
      float start = Mth.clamp(startProgress, 0.0F, 1.0F);
      float end = Mth.clamp(endProgress, 0.0F, 1.0F);
      int segmentCount = Math.max(1, segments);
      if (!(alpha <= 0.001F) && !(baseHalfWidth <= 0.0F) && !(end - start <= 0.001F)) {
         for (int segment = 0; segment < segmentCount; segment++) {
            float local0 = (float)segment / (float)segmentCount;
            float local1 = (float)(segment + 1) / (float)segmentCount;
            float t0 = Mth.lerp(local0, start, end);
            float t1 = Mth.lerp(local1, start, end);
            Vec3 center0 = path.point(t0);
            Vec3 center1 = path.point(t1);
            Vec3 side0 = ribbonSide(path.tangent(t0), viewNormal, viewUp);
            Vec3 side1 = ribbonSide(path.tangent(t1), viewNormal, viewUp);
            float width0 = baseHalfWidth * curveWidthEnvelope(t0, local0, phase, travellingPacket);
            float width1 = baseHalfWidth * curveWidthEnvelope(t1, local1, phase, travellingPacket);
            Vec3 offset0 = side0.scale((double)width0);
            Vec3 offset1 = side1.scale((double)width1);
            effectVertex(pose, normal, consumer, center0.subtract(offset0), viewNormal, red, green, blue, alpha, local0, 1.0F);
            effectVertex(pose, normal, consumer, center1.subtract(offset1), viewNormal, red, green, blue, alpha, local1, 1.0F);
            effectVertex(pose, normal, consumer, center1.add(offset1), viewNormal, red, green, blue, alpha, local1, 0.0F);
            effectVertex(pose, normal, consumer, center0.add(offset0), viewNormal, red, green, blue, alpha, local0, 0.0F);
         }
      }
   }

   private static float curveWidthEnvelope(float pathProgress, float localProgress, float phase, boolean travellingPacket) {
      if (travellingPacket) {
         float bulb = (float)Math.pow(Math.max(0.0, Math.sin(3.141592653589793 * (double)Mth.clamp(localProgress, 0.0F, 1.0F))), 0.52);
         return Math.max(0.035F, bulb * (0.72F + localProgress * 0.28F));
      } else {
         float t = Mth.clamp(pathProgress, 0.0F, 1.0F);
         float body = 0.14F + 0.86F * (float)Math.pow(Math.max(0.0, Math.sin(3.141592653589793 * (double)t)), 0.54);
         float intakeTaper = 1.0F - t * 0.38F;
         float irregular = 0.88F + 0.12F * Mth.sin(phase + t * 17.0F);
         return Math.max(0.045F, body * intakeTaper * irregular);
      }
   }

   private static void renderVelocityDrop(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 direction,
      Vec3 faceNormal,
      Vec3 viewUp,
      float length,
      float halfWidth,
      float alpha,
      float red,
      float green,
      float blue
   ) {
      if (!(alpha <= 0.001F) && !(length <= 0.0F) && !(halfWidth <= 0.0F)) {
         Vec3 along = safeDirection(direction);
         Vec3 side = ribbonSide(along, faceNormal, viewUp);
         Vec3 head = center.add(along.scale((double)length * 0.62));
         Vec3 tail = center.subtract(along.scale((double)length));
         Vec3 headWidth = side.scale((double)halfWidth);
         Vec3 tailWidth = side.scale((double)(halfWidth * 0.2F));
         effectVertex(pose, normal, consumer, head.subtract(headWidth), faceNormal, red, green, blue, alpha, 1.0F, 1.0F);
         effectVertex(pose, normal, consumer, tail.subtract(tailWidth), faceNormal, red, green, blue, alpha, 0.0F, 1.0F);
         effectVertex(pose, normal, consumer, tail.add(tailWidth), faceNormal, red, green, blue, alpha, 0.0F, 0.0F);
         effectVertex(pose, normal, consumer, head.add(headWidth), faceNormal, red, green, blue, alpha, 1.0F, 0.0F);
      }
   }

   private static void renderSolidInkSquare(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 faceNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      float halfSize,
      float alpha,
      float red,
      float green,
      float blue,
      float rotation
   ) {
      if (!(alpha <= 0.001F) && !(halfSize <= 0.0F)) {
         float cos = Mth.cos(rotation);
         float sin = Mth.sin(rotation);
         Vec3 rotatedRight = viewRight.scale((double)cos).add(viewUp.scale((double)sin));
         Vec3 rotatedUp = viewUp.scale((double)cos).subtract(viewRight.scale((double)sin));
         Vec3 right = rotatedRight.scale((double)halfSize);
         Vec3 up = rotatedUp.scale((double)halfSize);
         solidInkVertex(pose, consumer, center.subtract(right).add(up), red, green, blue, alpha);
         solidInkVertex(pose, consumer, center.subtract(right).subtract(up), red, green, blue, alpha);
         solidInkVertex(pose, consumer, center.add(right).subtract(up), red, green, blue, alpha);
         solidInkVertex(pose, consumer, center.add(right).add(up), red, green, blue, alpha);
      }
   }

   private static void solidInkVertex(Matrix4f pose, VertexConsumer consumer, Vec3 position, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)position.x, (float)position.y, (float)position.z)
         .color(red, green, blue, Mth.clamp(alpha, 0.0F, 1.0F))
         .endVertex();
   }

   private static void renderInkBillboard(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 faceNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      float halfWidth,
      float halfHeight,
      float alpha,
      float red,
      float green,
      float blue
   ) {
      if (!(alpha <= 0.001F) && !(halfWidth <= 0.0F) && !(halfHeight <= 0.0F)) {
         Vec3 right = viewRight.scale((double)halfWidth);
         Vec3 up = viewUp.scale((double)halfHeight);
         effectVertex(pose, normal, consumer, center.subtract(right).add(up), faceNormal, red, green, blue, alpha, 0.0F, 1.0F);
         effectVertex(pose, normal, consumer, center.subtract(right).subtract(up), faceNormal, red, green, blue, alpha, 0.0F, 0.0F);
         effectVertex(pose, normal, consumer, center.add(right).subtract(up), faceNormal, red, green, blue, alpha, 1.0F, 0.0F);
         effectVertex(pose, normal, consumer, center.add(right).add(up), faceNormal, red, green, blue, alpha, 1.0F, 1.0F);
      }
   }

   private static void effectVertex(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 position,
      Vec3 faceNormal,
      float red,
      float green,
      float blue,
      float alpha,
      float u,
      float v
   ) {
      consumer.vertex(pose, (float)position.x, (float)position.y, (float)position.z)
         .color(red, green, blue, Mth.clamp(alpha, 0.0F, 1.0F))
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(LightTexture.pack(15, 15))
         .normal(normal, (float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z)
         .endVertex();
   }

   private static Vec3 vampireBodyIntake(Entity caster, float partialTick, int strand) {
      if (caster == null) {
         return Vec3.ZERO;
      } else {
         int index = Math.floorMod(strand, CASTER_INTAKE_HEIGHT.length);
         if (caster instanceof Player player) {
            VampireFreezerHandAnchor.BodyTransform body = VampireFreezerHandAnchor.getFreshBodyTransform(player);
            if (body != null && body.surfaceCenter() != null && body.forward() != null && body.right() != null && body.up() != null) {
               double bodyWidth = Math.max(0.35, (double)caster.getBbWidth());
               double upOffset = (CASTER_INTAKE_HEIGHT[index] - 0.52) * 0.75;
               double sideOffset = bodyWidth * CASTER_INTAKE_SIDE[index];
               return body.surfacePoint(sideOffset, upOffset, -0.035);
            }
         }

         Vec3 feet = interpolatedPosition(caster, partialTick);
         double width = Math.max(0.35, (double)caster.getBbWidth());
         float yaw = caster.getYRot();
         if (caster instanceof Player playerx) {
            yaw = VampireFreezerPoseLockClientEffects.getRenderYaw(playerx, playerx.yBodyRot);
         } else if (caster instanceof LivingEntity living) {
            yaw = Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot);
         }

         Vec3 up = new Vec3(0.0, 1.0, 0.0);
         Vec3 front = horizontalDirection(yaw);
         Vec3 right = safeDirection(front.cross(up));
         Vec3 surfaceCenter = feet.add(up.scale(1.125)).add(front.scale(0.128125));
         double upOffset = (CASTER_INTAKE_HEIGHT[index] - 0.52) * 0.75;
         return surfaceCenter.add(up.scale(upOffset)).add(right.scale(width * CASTER_INTAKE_SIDE[index])).add(front.scale(-0.035));
      }
   }

   private static Vec3 projectedAxis(Vec3 preferred, Vec3 axis, Vec3 fallback) {
      Vec3 projected = preferred.subtract(axis.scale(preferred.dot(axis)));
      if (projected.lengthSqr() < 1.0E-6) {
         projected = fallback.subtract(axis.scale(fallback.dot(axis)));
      }

      if (projected.lengthSqr() < 1.0E-6) {
         projected = axis.cross(new Vec3(0.0, 1.0, 0.0));
      }

      return safeDirection(projected);
   }

   private static Vec3 ribbonSide(Vec3 tangent, Vec3 viewNormal, Vec3 viewUp) {
      Vec3 side = tangent.cross(viewNormal);
      if (side.lengthSqr() < 1.0E-6) {
         side = tangent.cross(viewUp);
      }

      return safeDirection(side);
   }

   private static float visualStrength(float age) {
      float appear = smoothStep((age - 50.0F) / 4.0F);
      float disappear = smoothStep(((float)VampireBloodsuckingClientEffects.ABSORB_VISUAL_END_TICK - age) / 6.0F);
      return Mth.clamp(appear * disappear, 0.0F, 1.0F);
   }

   private static float damageBurstAmount(float age) {
      float burst = 0.0F;

      for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float distance = Math.abs(age - pulseTick);
         burst = Math.max(burst, 1.0F - smoothStep(distance / 2.8F));
      }

      return Mth.clamp(burst, 0.0F, 1.0F);
   }

   private static float suctionProgress(float rawProgress) {
      float t = Mth.clamp(rawProgress, 0.0F, 1.0F);
      return (float)Math.pow((double)t, 2.55);
   }

   private static float pseudoRandom01(int seed) {
      int value = seed * 1103515245 + 12345;
      value ^= value >>> 16;
      return (float)(value & 2147483647) / 2.1474836E9F;
   }

   private static float positiveModulo(float value, float modulus) {
      if (modulus <= 0.0F) {
         return 0.0F;
      } else {
         float result = value % modulus;
         return result < 0.0F ? result + modulus : result;
      }
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      if (entity == null) {
         return Vec3.ZERO;
      } else {
         double x = Mth.lerp((double)partialTick, entity.xo, entity.getX());
         double y = Mth.lerp((double)partialTick, entity.yo, entity.getY());
         double z = Mth.lerp((double)partialTick, entity.zo, entity.getZ());
         return new Vec3(x, y, z);
      }
   }

   private static Vec3 safeDirection(Vec3 value) {
      return value != null && !(value.lengthSqr() < 1.0E-10) ? value.normalize() : new Vec3(0.0, 1.0, 0.0);
   }

   private static Vec3 horizontalDirection(float yawDegrees) {
      float radians = yawDegrees * 0.017453292F;
      return new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
   }

   private static Vec3 cubic(Vec3 start, Vec3 control1, Vec3 control2, Vec3 end, float progress) {
      double t = (double)Mth.clamp(progress, 0.0F, 1.0F);
      double inverse = 1.0 - t;
      return start.scale(inverse * inverse * inverse)
         .add(control1.scale(3.0 * inverse * inverse * t))
         .add(control2.scale(3.0 * inverse * t * t))
         .add(end.scale(t * t * t));
   }

   private static record FlowPath(Vec3 source, Vec3 sourceControl, Vec3 intakeControl, Vec3 intake) {
      private Vec3 point(float progress) {
         return VampireBloodsuckingReferenceVfx.cubic(this.source, this.sourceControl, this.intakeControl, this.intake, Mth.clamp(progress, 0.0F, 1.0F));
      }

      private Vec3 tangent(float progress) {
         float before = Mth.clamp(progress - 0.008F, 0.0F, 1.0F);
         float after = Mth.clamp(progress + 0.008F, 0.0F, 1.0F);
         return VampireBloodsuckingReferenceVfx.safeDirection(this.point(after).subtract(this.point(before)));
      }
   }
}

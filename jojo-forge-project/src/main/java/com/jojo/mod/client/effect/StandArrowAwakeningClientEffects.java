package com.jojo.mod.client.effect;

import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.network.S2CStandArrowAwakeningVfxPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StandArrowAwakeningClientEffects {
   private static final int START_TICK = 80;
   private static final int END_TICK = 200;
   private static final float DURATION = 120.0F;
   private static final int ORBIT_SEGMENTS = 72;
   private static final int SUCTION_STRANDS = 20;
   private static final int SUCTION_SEGMENTS = 12;
   private static final int SPARK_COUNT = 22;
   private static final int ARC_COUNT = 7;
   private static final int GALAXY_ARMS = 5;
   private static final int GALAXY_SEGMENTS = 68;
   private static final int GALAXY_DUST_KNOTS = 38;
   private static final Map<Integer, StandArrowAwakeningClientEffects.ActiveEffect> ACTIVE = new HashMap<>();
   private static final float MINT_R = 0.38F;
   private static final float MINT_G = 1.0F;
   private static final float MINT_B = 0.84F;
   private static final float CYAN_R = 0.22F;
   private static final float CYAN_G = 0.86F;
   private static final float CYAN_B = 1.0F;
   private static final float PURPLE_R = 0.76F;
   private static final float PURPLE_G = 0.25F;
   private static final float PURPLE_B = 1.0F;

   private StandArrowAwakeningClientEffects() {
   }

   public static void start(S2CStandArrowAwakeningVfxPacket packet) {
      if (packet != null) {
         if (packet.durationTicks() <= 0) {
            ACTIVE.remove(packet.casterId());
         } else {
            int initialAge = 0;
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null && minecraft.player.getId() == packet.casterId() && StandArrowUseSequence.isActiveFor(minecraft.player)) {
               initialAge = Mth.clamp(StandArrowUseSequence.getTick() - 80, 0, Math.max(0, packet.durationTicks() - 1));
            }

            ACTIVE.put(
               packet.casterId(),
               new StandArrowAwakeningClientEffects.ActiveEffect(new Vec3(packet.x(), packet.y(), packet.z()), packet.yaw(), packet.durationTicks(), initialAge)
            );
         }
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            ACTIVE.clear();
         } else {
            Iterator<Entry<Integer, StandArrowAwakeningClientEffects.ActiveEffect>> iterator = ACTIVE.entrySet().iterator();

            while (iterator.hasNext()) {
               StandArrowAwakeningClientEffects.ActiveEffect effect = iterator.next().getValue();
               effect.age++;
               if (effect.age >= effect.durationTicks) {
                  iterator.remove();
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         Player localPlayer = minecraft.player;
         if (minecraft.level != null && localPlayer != null) {
            boolean localFallback = StandArrowUseSequence.isActiveFor(localPlayer) && !ACTIVE.containsKey(localPlayer.getId());
            if (!ACTIVE.isEmpty() || localFallback) {
               Camera camera = minecraft.gameRenderer.getMainCamera();
               Vec3 cameraPosition = camera.getPosition();
               Vec3 cameraRight = rotatedCameraAxis(camera, 1.0F, 0.0F, 0.0F);
               Vec3 cameraUp = rotatedCameraAxis(camera, 0.0F, 1.0F, 0.0F);
               Vec3 cameraNormal = safeDirection(cameraRight.cross(cameraUp));
               PoseStack poseStack = event.getPoseStack();
               poseStack.pushPose();
               poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
               Matrix4f pose = poseStack.last().pose();
               BufferSource buffers = minecraft.renderBuffers().bufferSource();
               RenderType renderType = RenderType.lightning();
               VertexConsumer consumer = buffers.getBuffer(renderType);
               float partialTick = event.getPartialTick();

               for (StandArrowAwakeningClientEffects.ActiveEffect effect : ACTIVE.values()) {
                  renderEffectGeometry(
                     pose, consumer, effect.feetPosition, effect.lockedYaw, (float)effect.age + partialTick, cameraRight, cameraUp, cameraNormal
                  );
               }

               if (localFallback) {
                  float localAge = (float)StandArrowUseSequence.getTick() + partialTick - 80.0F;
                  renderEffectGeometry(
                     pose,
                     consumer,
                     StandArrowUseSequence.getLockedFeetPosition(),
                     StandArrowUseSequence.getLockedYaw(),
                     localAge,
                     cameraRight,
                     cameraUp,
                     cameraNormal
                  );
               }

               buffers.endBatch(renderType);
               poseStack.popPose();
            }
         }
      }
   }

   private static void renderEffectGeometry(
      Matrix4f pose, VertexConsumer consumer, Vec3 feet, float lockedYaw, float age, Vec3 cameraRight, Vec3 cameraUp, Vec3 cameraNormal
   ) {
      if (!(age < 0.0F) && !(age >= 120.0F)) {
         float globalFade = smoothStep(Mth.clamp(age / 4.0F, 0.0F, 1.0F)) * smoothStep(Mth.clamp((120.0F - age) / 8.0F, 0.0F, 1.0F));
         if (!(globalFade <= 0.001F)) {
            float yawRadians = lockedYaw * 0.017453292F;
            Vec3 forward = safeDirection(new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians)));
            Vec3 right = safeDirection(new Vec3(forward.z, 0.0, -forward.x));
            Vec3 up = new Vec3(0.0, 1.0, 0.0);
            Vec3 center = feet.add(0.0, 1.03, 0.0);
            Vec3 chest = center.add(0.0, 0.13, 0.0);
            float breath = 0.93F + 0.07F * Mth.sin(age * 0.22F);
            float intensity = globalFade * breath;
            renderCoreBloom(pose, consumer, chest, cameraRight, cameraUp, age, intensity);
            renderOpeningAndEndingGlyphs(pose, consumer, chest, right, up, forward, cameraRight, cameraUp, age, globalFade);
            renderPersistentPlanetaryVortex(pose, consumer, chest, right, up, forward, age, intensity);
            renderExpandingGalaxyVortex(pose, consumer, chest, right, up, forward, cameraRight, cameraUp, age, intensity);
            renderExpandingAuraWaves(pose, consumer, chest, right, up, forward, age, intensity);
            renderSuctionRibbons(pose, consumer, chest, right, up, forward, cameraNormal, cameraUp, age, intensity);
            renderElectricArcs(pose, consumer, chest, right, up, forward, cameraNormal, cameraUp, age, intensity);
            renderSparkField(pose, consumer, chest, right, up, forward, cameraRight, cameraUp, age, intensity);
         }
      }
   }

   private static void renderCoreBloom(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 cameraRight, Vec3 cameraUp, float age, float strength) {
      float pulse = 0.78F + 0.22F * Mth.sin(age * 0.52F);
      float spin = age * 0.026F;
      StandArrowAwakeningClientEffects.Axes axes = rotateAxes(cameraRight, cameraUp, spin);
      renderFourPointStar(pose, consumer, center, axes.a, axes.b, 0.72F * pulse, 0.19F, 0.38F, 1.0F, 0.84F, 0.18F * strength);
      renderFourPointStar(pose, consumer, center, axes.a, axes.b, 0.48F * pulse, 0.095F, 1.0F, 1.0F, 1.0F, 0.64F * strength);
      StandArrowAwakeningClientEffects.Axes reverse = rotateAxes(cameraRight, cameraUp, -spin * 1.75F + 0.55F);
      renderFourPointStar(pose, consumer, center, reverse.a, reverse.b, 0.34F * pulse, 0.055F, 0.76F, 0.72F, 1.0F, 0.78F * strength);
   }

   private static void renderOpeningAndEndingGlyphs(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, Vec3 forward, Vec3 cameraRight, Vec3 cameraUp, float age, float globalFade
   ) {
      float opening = burstEnvelope(age, 0.0F, 24.0F);
      float ending = burstEnvelope(age, 98.0F, 120.0F);
      if (opening > 0.001F) {
         float p = Mth.clamp(age / 24.0F, 0.0F, 1.0F);
         renderBurstGlyph(pose, consumer, center, right, up, forward, cameraRight, cameraUp, age, p, opening * globalFade, false);
      }

      if (ending > 0.001F) {
         float local = age - 98.0F;
         float p = Mth.clamp(local / 22.0F, 0.0F, 1.0F);
         renderBurstGlyph(pose, consumer, center, right, up, forward, cameraRight, cameraUp, age + 31.0F, p, ending * globalFade, true);
      }
   }

   private static void renderBurstGlyph(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 right,
      Vec3 up,
      Vec3 forward,
      Vec3 cameraRight,
      Vec3 cameraUp,
      float age,
      float progress,
      float strength,
      boolean finale
   ) {
      float eased = smoothStep(progress);
      float starScale = Mth.lerp(eased, finale ? 3.15F : 3.55F, 0.48F);
      float starSpin = age * (finale ? -0.105F : 0.092F);
      StandArrowAwakeningClientEffects.Axes starAxes = rotateAxes(cameraRight, cameraUp, starSpin);
      float flash = 0.88F + 0.12F * Mth.sin(progress * 3.1415927F);
      renderFourPointStar(pose, consumer, center, starAxes.a, starAxes.b, starScale, starScale * 0.14F, 0.38F, 1.0F, 0.84F, 0.24F * strength * flash);
      renderFourPointStar(pose, consumer, center, starAxes.a, starAxes.b, starScale * 0.76F, starScale * 0.048F, 1.0F, 1.0F, 1.0F, 0.94F * strength * flash);
      StandArrowAwakeningClientEffects.Axes diagonal = rotateAxes(cameraRight, cameraUp, starSpin + 0.7853982F);
      renderFourPointStar(pose, consumer, center, diagonal.a, diagonal.b, starScale * 0.57F, starScale * 0.036F, 0.76F, 0.55F, 1.0F, 0.7F * strength);
      float ringRadius = Mth.lerp(eased, 0.46F, finale ? 3.65F : 3.35F);
      float ringAlpha = strength * (0.86F - 0.34F * progress);
      float counterSpin = -age * (finale ? 0.094F : 0.082F);
      Vec3 planeB1 = safeDirection(up.scale(0.72).add(forward.scale(0.69)));
      Vec3 planeB2 = safeDirection(up.scale(0.78).add(right.scale(-0.62)));
      Vec3 planeB3 = safeDirection(up.scale(0.62).add(forward.scale(-0.78)));
      renderBrokenEllipse(
         pose, consumer, center, right, planeB1, ringRadius * 1.14F, ringRadius * 0.52F, 0.092F, counterSpin, 0.38F, 1.0F, 0.84F, 0.34F * ringAlpha, 3, 0.58F
      );
      renderBrokenEllipse(
         pose,
         consumer,
         center,
         right,
         planeB1,
         ringRadius * 1.14F,
         ringRadius * 0.52F,
         0.026F,
         counterSpin + 0.018F,
         1.0F,
         1.0F,
         1.0F,
         0.94F * ringAlpha,
         3,
         0.58F
      );
      renderBrokenEllipse(
         pose,
         consumer,
         center,
         forward,
         planeB2,
         ringRadius * 0.96F,
         ringRadius * 0.62F,
         0.074F,
         -counterSpin * 0.81F + 1.2F,
         0.76F,
         0.25F,
         1.0F,
         0.34F * ringAlpha,
         4,
         0.48F
      );
      renderBrokenEllipse(
         pose,
         consumer,
         center,
         forward,
         planeB2,
         ringRadius * 0.96F,
         ringRadius * 0.62F,
         0.021F,
         -counterSpin * 0.81F + 1.2F,
         1.0F,
         0.78F,
         1.0F,
         0.72F * ringAlpha,
         4,
         0.48F
      );
      renderBrokenEllipse(
         pose,
         consumer,
         center,
         right,
         planeB3,
         ringRadius * 0.78F,
         ringRadius * 0.9F,
         0.052F,
         counterSpin * 1.24F - 0.7F,
         0.22F,
         0.86F,
         1.0F,
         0.38F * ringAlpha,
         5,
         0.42F
      );
   }

   private static void renderPersistentPlanetaryVortex(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, Vec3 forward, float age, float strength
   ) {
      float enter = smoothStep(Mth.clamp((age - 6.0F) / 16.0F, 0.0F, 1.0F));
      float exit = smoothStep(Mth.clamp((120.0F - age) / 12.0F, 0.0F, 1.0F));
      float alpha = strength * enter * exit;
      if (!(alpha <= 0.001F)) {
         float radiusPulse = 1.0F + 0.08F * Mth.sin(age * 0.18F);
         Vec3 tiltedUpA = safeDirection(up.scale(0.63).add(forward.scale(0.78)));
         Vec3 tiltedUpB = safeDirection(up.scale(0.76).add(right.scale(0.65)));
         Vec3 tiltedUpC = safeDirection(up.scale(0.83).add(forward.scale(-0.56)));
         float spinA = age * 0.052F;
         float spinB = -age * 0.043F + 1.7F;
         float spinC = age * 0.031F - 0.8F;
         renderBrokenEllipse(
            pose, consumer, center, right, tiltedUpA, 2.16F * radiusPulse, 1.05F * radiusPulse, 0.07F, spinA, 0.38F, 1.0F, 0.84F, 0.22F * alpha, 3, 0.54F
         );
         renderBrokenEllipse(
            pose, consumer, center, right, tiltedUpA, 2.16F * radiusPulse, 1.05F * radiusPulse, 0.018F, spinA, 1.0F, 1.0F, 1.0F, 0.72F * alpha, 3, 0.54F
         );
         renderBrokenEllipse(
            pose, consumer, center.add(0.0, 0.08, 0.0), forward, tiltedUpB, 1.78F, 1.32F, 0.064F, spinB, 0.76F, 0.25F, 1.0F, 0.22F * alpha, 4, 0.46F
         );
         renderBrokenEllipse(
            pose, consumer, center.add(0.0, 0.08, 0.0), forward, tiltedUpB, 1.78F, 1.32F, 0.017F, spinB, 1.0F, 0.74F, 1.0F, 0.67F * alpha, 4, 0.46F
         );
         renderBrokenEllipse(
            pose, consumer, center.add(0.0, -0.04, 0.0), right, tiltedUpC, 1.42F, 1.64F, 0.047F, spinC, 0.22F, 0.86F, 1.0F, 0.2F * alpha, 5, 0.38F
         );
      }
   }

   private static void renderExpandingGalaxyVortex(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, Vec3 forward, Vec3 cameraRight, Vec3 cameraUp, float age, float strength
   ) {
      float life = Mth.clamp(age / 120.0F, 0.0F, 1.0F);
      float enter = smoothStep(Mth.clamp(age / 12.0F, 0.0F, 1.0F));
      float exit = smoothStep(Mth.clamp((120.0F - age) / 13.0F, 0.0F, 1.0F));
      float alpha = strength * enter * exit;
      if (!(alpha <= 0.001F)) {
         float expansion = easeOutCubic(life);
         float outerRadius = Mth.lerp(expansion, 0.82F, 5.78F);
         float innerRadius = Mth.lerp(expansion, 0.16F, 0.42F);
         float slowPulse = 0.96F + 0.04F * Mth.sin(age * 0.13F);
         outerRadius *= slowPulse;
         Vec3 axisA = safeDirection(right);
         Vec3 axisB = safeDirection(up.scale(0.81).add(forward.scale(0.59)));
         Vec3 planeNormal = safeDirection(axisA.cross(axisB));
         Vec3 galaxyCenter = center.add(forward.scale(-0.14)).add(up.scale(0.07));
         float rotation = -age * 0.026F + 0.42F;
         float turns = -1.78F;

         for (int arm = 0; arm < 5; arm++) {
            float armOffset = (float)arm * 6.2831855F / 5.0F;
            boolean violet = arm == 1 || arm == 4;
            boolean cyan = arm == 2;
            float red = violet ? 0.92F : (cyan ? 0.22F : 0.38F);
            float green = violet ? 0.34F : (cyan ? 0.86F : 1.0F);
            float blue = violet ? 1.0F : (cyan ? 1.0F : 0.84F);
            int seed = 1779033703 + arm * 521288629;
            renderGalaxySpiralArm(
               pose,
               consumer,
               galaxyCenter,
               axisA,
               axisB,
               planeNormal,
               innerRadius,
               outerRadius,
               rotation,
               armOffset,
               turns,
               0.205F,
               red,
               green,
               blue,
               0.105F * alpha,
               seed,
               false
            );
            renderGalaxySpiralArm(
               pose,
               consumer,
               galaxyCenter,
               axisA,
               axisB,
               planeNormal,
               innerRadius * 0.92F,
               outerRadius * 0.985F,
               rotation + 0.018F,
               armOffset,
               turns,
               0.05F,
               1.0F,
               0.94F,
               1.0F,
               0.54F * alpha,
               seed + 37,
               false
            );
            renderGalaxySpiralArm(
               pose,
               consumer,
               galaxyCenter.add(planeNormal.scale((double)(arm - 2) * 0.012)),
               axisA,
               axisB,
               planeNormal,
               innerRadius * 1.1F,
               outerRadius * 1.035F,
               rotation - 0.044F,
               armOffset + 0.085F,
               turns * 1.015F,
               0.022F,
               violet ? 0.38F : 0.76F,
               violet ? 1.0F : 0.46F,
               1.0F,
               0.42F * alpha,
               seed + 83,
               true
            );
         }

         float coreOuter = Math.min(1.46F, outerRadius * 0.34F);

         for (int arm = 0; arm < 3; arm++) {
            float offset = (float)arm * 6.2831855F / 3.0F;
            renderGalaxySpiralArm(
               pose,
               consumer,
               galaxyCenter,
               axisA,
               axisB,
               planeNormal,
               0.05F,
               coreOuter,
               age * 0.046F - 0.2F,
               offset,
               1.34F,
               0.115F,
               arm == 1 ? 0.76F : 0.38F,
               arm == 1 ? 0.5F : 1.0F,
               1.0F,
               0.22F * alpha,
               1013904242 + arm * 7919,
               false
            );
            renderGalaxySpiralArm(
               pose,
               consumer,
               galaxyCenter,
               axisA,
               axisB,
               planeNormal,
               0.04F,
               coreOuter * 0.92F,
               age * 0.046F - 0.2F,
               offset,
               1.34F,
               0.026F,
               1.0F,
               1.0F,
               1.0F,
               0.72F * alpha,
               -1521486534 + arm * 3571,
               false
            );
         }

         renderGalaxyDustKnots(
            pose, consumer, galaxyCenter, axisA, axisB, planeNormal, cameraRight, cameraUp, innerRadius, outerRadius, rotation, turns, age, alpha
         );
      }
   }

   private static void renderGalaxySpiralArm(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      Vec3 planeNormal,
      float innerRadius,
      float outerRadius,
      float rotation,
      float armOffset,
      float turns,
      float width,
      float red,
      float green,
      float blue,
      float alpha,
      int seed,
      boolean fragmented
   ) {
      Vec3 previous = galaxySpiralPoint(center, axisA, axisB, planeNormal, innerRadius, outerRadius, rotation, armOffset, turns, 0.0F, seed);

      for (int segment = 0; segment < 68; segment++) {
         float t0 = (float)segment / 68.0F;
         float t1 = (float)(segment + 1) / 68.0F;
         Vec3 next = galaxySpiralPoint(center, axisA, axisB, planeNormal, innerRadius, outerRadius, rotation, armOffset, turns, t1, seed);
         float patch = 0.72F + 0.28F * noise01(seed + segment * 97);
         float shimmer = 0.82F + 0.18F * Mth.sin((float)segment * 0.73F + (float)seed * 1.3E-4F);
         boolean gap = fragmented && ((segment + Math.abs(seed % 11)) % 9 == 0 || noise01(seed + segment * 131) < 0.075F);
         if (!gap) {
            Vec3 tangent = safeDirection(next.subtract(previous));
            Vec3 widthAxis = planeNormal.cross(tangent);
            if (widthAxis.lengthSqr() < 1.0E-8) {
               widthAxis = axisB;
            }

            widthAxis = safeDirection(widthAxis);
            float profile = smoothStep(Mth.clamp(t0 / 0.065F, 0.0F, 1.0F)) * smoothStep(Mth.clamp((1.0F - t0) / 0.085F, 0.0F, 1.0F));
            float localWidth = width * (0.54F + 0.92F * t0) * (0.88F + 0.12F * Mth.sin(t0 * 6.2831855F * 4.0F + (float)seed));
            float localAlpha = alpha * profile * patch * shimmer;
            Vec3 w0 = widthAxis.scale((double)localWidth);
            Vec3 nextTangent;
            if (segment + 1 < 68) {
               Vec3 after = galaxySpiralPoint(
                  center, axisA, axisB, planeNormal, innerRadius, outerRadius, rotation, armOffset, turns, (float)(segment + 2) / 68.0F, seed
               );
               nextTangent = safeDirection(after.subtract(next));
            } else {
               nextTangent = tangent;
            }

            Vec3 nextWidthAxis = planeNormal.cross(nextTangent);
            if (nextWidthAxis.lengthSqr() < 1.0E-8) {
               nextWidthAxis = widthAxis;
            }

            Vec3 w1 = safeDirection(nextWidthAxis).scale((double)(localWidth * 1.015F));
            quadDoubleSided(pose, consumer, previous.subtract(w0), previous.add(w0), next.add(w1), next.subtract(w1), red, green, blue, localAlpha);
         }

         previous = next;
      }
   }

   private static Vec3 galaxySpiralPoint(
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      Vec3 planeNormal,
      float innerRadius,
      float outerRadius,
      float rotation,
      float armOffset,
      float turns,
      float t,
      int seed
   ) {
      float radialProgress = (float)Math.pow((double)Mth.clamp(t, 0.0F, 1.0F), 0.76);
      float radius = Mth.lerp(radialProgress, innerRadius, outerRadius);
      radius *= 1.0F + 0.03F * Mth.sin(t * 6.2831855F * 3.0F + (float)seed * 3.1E-4F);
      float angle = rotation + armOffset + turns * 6.2831855F * t + 0.055F * Mth.sin(t * 6.2831855F * 2.0F + (float)seed * 1.7E-4F);
      float depth = Mth.sin(t * 6.2831855F * 2.0F + (float)seed * 2.3E-4F) * (0.018F + 0.038F * t);
      return center.add(axisA.scale((double)(Mth.cos(angle) * radius)))
         .add(axisB.scale((double)(Mth.sin(angle) * radius)))
         .add(planeNormal.scale((double)depth));
   }

   private static void renderGalaxyDustKnots(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      Vec3 planeNormal,
      Vec3 cameraRight,
      Vec3 cameraUp,
      float innerRadius,
      float outerRadius,
      float rotation,
      float turns,
      float age,
      float strength
   ) {
      for (int knot = 0; knot < 38; knot++) {
         int seed = 1359893119 + knot * 104729;
         int arm = Mth.floor(noise01(seed) * 5.0F) % 5;
         float t = 0.1F + noise01(seed + 13) * 0.88F;
         float armOffset = (float)arm * 6.2831855F / 5.0F;
         Vec3 point = galaxySpiralPoint(center, axisA, axisB, planeNormal, innerRadius, outerRadius, rotation, armOffset, turns, t, seed);
         float sideJitter = (noise01(seed + 29) - 0.5F) * (0.12F + 0.36F * t);
         float normalJitter = (noise01(seed + 41) - 0.5F) * (0.05F + 0.1F * t);
         float angle = rotation + armOffset + turns * 6.2831855F * t;
         Vec3 radial = safeDirection(axisA.scale((double)Mth.cos(angle)).add(axisB.scale((double)Mth.sin(angle))));
         Vec3 tangent = safeDirection(planeNormal.cross(radial));
         point = point.add(tangent.scale((double)sideJitter)).add(planeNormal.scale((double)normalJitter));
         float twinkle = 0.42F + 0.58F * Mth.sin(age * (0.16F + noise01(seed + 53) * 0.1F) + noise01(seed + 67) * 6.2831855F);
         twinkle = Mth.clamp(twinkle, 0.0F, 1.0F);
         float edgeFade = smoothStep(Mth.clamp(t / 0.1F, 0.0F, 1.0F)) * smoothStep(Mth.clamp((1.0F - t) / 0.1F, 0.0F, 1.0F));
         float size = 0.022F + noise01(seed + 79) * 0.085F;
         float spin = age * (noise01(seed + 97) < 0.5F ? -0.05F : 0.061F) + noise01(seed + 101) * 6.2831855F;
         StandArrowAwakeningClientEffects.Axes axes = rotateAxes(cameraRight, cameraUp, spin);
         boolean pink = knot % 6 == 0 || knot % 11 == 0;
         renderFourPointStar(
            pose,
            consumer,
            point,
            axes.a,
            axes.b,
            size * 1.8F,
            size * 0.24F,
            pink ? 1.0F : 0.38F,
            pink ? 0.38F : 1.0F,
            1.0F,
            0.28F * strength * edgeFade * twinkle
         );
         renderFourPointStar(pose, consumer, point, axes.a, axes.b, size, size * 0.075F, 1.0F, 1.0F, 1.0F, 0.9F * strength * edgeFade * twinkle);
      }
   }

   private static void renderExpandingAuraWaves(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, Vec3 forward, float age, float strength
   ) {
      float cycle = 34.0F;
      float spacing = 7.0F;

      for (int wave = 0; wave < 6; wave++) {
         float phase = positiveModulo(age - (float)wave * 7.0F, 34.0F) / 34.0F;
         float fade = 1.0F - phase;
         fade *= fade;
         float appear = smoothStep(Mth.clamp(phase / 0.1F, 0.0F, 1.0F));
         float alpha = fade * appear * strength;
         if (!(alpha <= 0.006F)) {
            float radius = 0.34F + easeOutCubic(phase) * 3.0F;
            float width = Mth.lerp(phase, 0.1F, 0.025F);
            float rotation = age * (wave % 2 == 0 ? 0.017F : -0.014F) + (float)wave * 0.83F;
            Vec3 axisA;
            Vec3 axisB;
            if (wave % 3 == 0) {
               axisA = right;
               axisB = safeDirection(up.scale(0.86).add(forward.scale(0.5)));
            } else if (wave % 3 == 1) {
               axisA = forward;
               axisB = safeDirection(up.scale(0.78).add(right.scale(-0.63)));
            } else {
               axisA = right;
               axisB = forward;
            }

            float red = wave % 3 == 1 ? 0.76F : 0.38F;
            float green = wave % 3 == 1 ? 0.45F : 1.0F;
            float blue = wave % 3 == 1 ? 1.0F : 0.84F;
            renderBrokenEllipse(
               pose,
               consumer,
               center,
               axisA,
               axisB,
               radius,
               radius * (wave % 3 == 2 ? 0.56F : 0.82F),
               width * 2.7F,
               rotation,
               red,
               green,
               blue,
               0.15F * alpha,
               3 + wave % 3,
               0.64F
            );
            renderBrokenEllipse(
               pose,
               consumer,
               center,
               axisA,
               axisB,
               radius,
               radius * (wave % 3 == 2 ? 0.56F : 0.82F),
               width,
               rotation,
               1.0F,
               1.0F,
               1.0F,
               0.58F * alpha,
               3 + wave % 3,
               0.64F
            );
         }
      }
   }

   private static void renderSuctionRibbons(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 right,
      Vec3 up,
      Vec3 forward,
      Vec3 cameraNormal,
      Vec3 fallbackWidthAxis,
      float age,
      float strength
   ) {
      float cycleLength = 28.0F;
      float laneOffset = 4.65F;

      for (int lane = 0; lane < 20; lane++) {
         float raw = age + (float)lane * 4.65F;
         int cycleIndex = Mth.floor(raw / 28.0F);
         float phase = positiveModulo(raw, 28.0F) / 28.0F;
         float visible = smoothStep(Mth.clamp(phase / 0.1F, 0.0F, 1.0F)) * smoothStep(Mth.clamp((1.0F - phase) / 0.12F, 0.0F, 1.0F));
         if (!(visible <= 0.002F)) {
            int seed = lane * 92821 + cycleIndex * 68917 + 1597463007;
            float angle = noise01(seed) * 6.2831855F;
            float radius = 2.45F + noise01(seed + 17) * 1.55F;
            float vertical = -0.85F + noise01(seed + 31) * 2.2F;
            float tangentSign = noise01(seed + 47) < 0.5F ? -1.0F : 1.0F;
            Vec3 radial = safeDirection(right.scale((double)Mth.cos(angle)).add(forward.scale((double)Mth.sin(angle))));
            Vec3 tangent = safeDirection(forward.scale((double)Mth.cos(angle)).subtract(right.scale((double)Mth.sin(angle))));
            Vec3 start = center.add(radial.scale((double)radius)).add(up.scale((double)vertical));
            Vec3 end = center.add(right.scale((double)((noise01(seed + 63) - 0.5F) * 0.42F)))
               .add(forward.scale((double)((noise01(seed + 79) - 0.5F) * 0.34F)))
               .add(up.scale((double)((noise01(seed + 91) - 0.5F) * 0.76F)));
            Vec3 controlA = start.add(tangent.scale((double)tangentSign * (0.52 + (double)noise01(seed + 103) * 1.18)))
               .add(up.scale((double)((noise01(seed + 119) - 0.5F) * 0.72F)));
            Vec3 controlB = end.add(radial.scale(0.7 + (double)noise01(seed + 137) * 0.9))
               .add(tangent.scale((double)(-tangentSign) * (0.3 + (double)noise01(seed + 151) * 0.64)))
               .add(up.scale((double)((noise01(seed + 167) - 0.5F) * 0.4F)));
            float head = phase * phase * (2.1F - 1.1F * phase);
            head = Mth.clamp(head, 0.0F, 1.0F);
            float tailLength = 0.16F + 0.12F * (1.0F - head);
            float tail = Math.max(0.0F, head - tailLength);
            float laneAlpha = visible * strength * (0.7F + 0.3F * noise01(seed + 181));
            float width = 0.028F + noise01(seed + 197) * 0.026F;
            boolean purple = lane % 4 == 0 || lane % 7 == 0;
            float red = purple ? 0.76F : 0.38F;
            float green = purple ? 0.38F : 1.0F;
            float blue = purple ? 1.0F : 0.84F;
            renderBezierRibbon(
               pose,
               consumer,
               start,
               controlA,
               controlB,
               end,
               tail,
               head,
               12,
               cameraNormal,
               fallbackWidthAxis,
               width * 3.4F,
               red,
               green,
               blue,
               0.19F * laneAlpha
            );
            renderBezierRibbon(
               pose,
               consumer,
               start,
               controlA,
               controlB,
               end,
               tail,
               head,
               12,
               cameraNormal,
               fallbackWidthAxis,
               width,
               1.0F,
               purple ? 0.74F : 1.0F,
               1.0F,
               0.92F * laneAlpha
            );
            Vec3 headPoint = cubicBezier(start, controlA, controlB, end, head);
            Vec3 tangentAtHead = cubicBezierTangent(start, controlA, controlB, end, head);
            Vec3 sparkleSide = safePerpendicular(tangentAtHead, cameraNormal, fallbackWidthAxis);
            Vec3 sparkleUp = safeDirection(tangentAtHead.cross(sparkleSide));
            renderFourPointStar(pose, consumer, headPoint, sparkleSide, sparkleUp, 0.13F + 0.1F * (1.0F - head), 0.023F, 1.0F, 1.0F, 1.0F, 0.82F * laneAlpha);
         }
      }
   }

   private static void renderElectricArcs(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 right,
      Vec3 up,
      Vec3 forward,
      Vec3 cameraNormal,
      Vec3 fallbackWidthAxis,
      float age,
      float strength
   ) {
      float cycle = 18.0F;

      for (int arc = 0; arc < 7; arc++) {
         float raw = age * 1.13F + (float)arc * 5.27F;
         int cycleIndex = Mth.floor(raw / 18.0F);
         float phase = positiveModulo(raw, 18.0F) / 18.0F;
         float flash = Mth.sin(3.1415927F * Mth.clamp(phase / 0.62F, 0.0F, 1.0F));
         flash *= smoothStep(Mth.clamp((0.8F - phase) / 0.18F, 0.0F, 1.0F));
         if (!(flash <= 0.02F)) {
            int seed = arc * 31771 + cycleIndex * 91139 + 1267611;
            Vec3 start = randomShellPoint(center, right, up, forward, seed, 0.58F, 1.28F);
            Vec3 end = randomShellPoint(center, right, up, forward, seed + 43, 0.72F, 1.62F);
            Vec3[] points = new Vec3[7];

            for (int i = 0; i < points.length; i++) {
               float t = (float)i / (float)(points.length - 1);
               Vec3 base = lerp(start, end, t);
               float jitter = Mth.sin(3.1415927F * t) * (0.08F + noise01(seed + i * 19) * 0.17F);
               Vec3 jitterAxis = right.scale((double)noiseSigned(seed + i * 29))
                  .add(up.scale((double)noiseSigned(seed + i * 31)))
                  .add(forward.scale((double)noiseSigned(seed + i * 37)));
               points[i] = base.add(safeDirection(jitterAxis).scale((double)jitter));
            }

            boolean purple = arc % 2 == 0;
            renderPolylineRibbon(
               pose, consumer, points, cameraNormal, fallbackWidthAxis, 0.05F, purple ? 0.76F : 0.22F, purple ? 0.32F : 0.86F, 1.0F, 0.22F * flash * strength
            );
            renderPolylineRibbon(pose, consumer, points, cameraNormal, fallbackWidthAxis, 0.013F, 1.0F, 1.0F, 1.0F, 0.86F * flash * strength);
         }
      }
   }

   private static void renderSparkField(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, Vec3 forward, Vec3 cameraRight, Vec3 cameraUp, float age, float strength
   ) {
      float cycle = 31.0F;

      for (int spark = 0; spark < 22; spark++) {
         float raw = age * (0.82F + (float)(spark % 3) * 0.08F) + (float)spark * 3.91F;
         int cycleIndex = Mth.floor(raw / 31.0F);
         float phase = positiveModulo(raw, 31.0F) / 31.0F;
         float pulse = Mth.sin(3.1415927F * phase);
         pulse *= pulse;
         if (!(pulse <= 0.015F)) {
            int seed = spark * 76543 + cycleIndex * 43889 + 2386092;
            float radius = 0.62F + noise01(seed + 13) * 2.72F;
            float angle = noise01(seed + 29) * 6.2831855F;
            float vertical = -0.92F + noise01(seed + 41) * 2.45F;
            Vec3 point = center.add(right.scale((double)(Mth.cos(angle) * radius)))
               .add(forward.scale((double)(Mth.sin(angle) * radius)))
               .add(up.scale((double)vertical));
            float spin = age * (spark % 2 == 0 ? 0.072F : -0.058F) + noise01(seed + 59) * 6.2831855F;
            StandArrowAwakeningClientEffects.Axes axes = rotateAxes(cameraRight, cameraUp, spin);
            float size = 0.07F + noise01(seed + 73) * 0.19F;
            boolean purple = spark % 5 == 0;
            renderFourPointStar(
               pose, consumer, point, axes.a, axes.b, size * 1.85F, size * 0.28F, purple ? 0.76F : 0.38F, purple ? 0.43F : 1.0F, 1.0F, 0.24F * pulse * strength
            );
            renderFourPointStar(pose, consumer, point, axes.a, axes.b, size, size * 0.095F, 1.0F, 1.0F, 1.0F, 0.92F * pulse * strength);
         }
      }
   }

   private static Vec3 randomShellPoint(Vec3 center, Vec3 right, Vec3 up, Vec3 forward, int seed, float minRadius, float maxRadius) {
      float angle = noise01(seed) * 6.2831855F;
      float radius = Mth.lerp(noise01(seed + 11), minRadius, maxRadius);
      float height = -0.66F + noise01(seed + 23) * 1.58F;
      return center.add(right.scale((double)(Mth.cos(angle) * radius)))
         .add(forward.scale((double)(Mth.sin(angle) * radius)))
         .add(up.scale((double)height));
   }

   private static void renderBrokenEllipse(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float radiusA,
      float radiusB,
      float thickness,
      float phase,
      float red,
      float green,
      float blue,
      float alpha,
      int arcCount,
      float duty
   ) {
      Vec3 a = safeDirection(axisA);
      Vec3 orthogonalB = axisB.subtract(a.scale(axisB.dot(a)));
      if (!(orthogonalB.lengthSqr() < 1.0E-8)) {
         Vec3 b = orthogonalB.normalize();
         float innerA = Math.max(0.001F, radiusA - thickness);
         float outerA = radiusA + thickness;
         float innerB = Math.max(0.001F, radiusB - thickness);
         float outerB = radiusB + thickness;

         for (int segment = 0; segment < 72; segment++) {
            float normalized = (float)segment / 72.0F;
            float arcPhase = positiveModulo(normalized * (float)arcCount + phase / 6.2831855F, 1.0F);
            float edge = Math.min(arcPhase / Math.max(0.001F, duty), (duty - arcPhase) / Math.max(0.001F, duty));
            if (!(arcPhase > duty) && !(edge <= 0.0F)) {
               float localAlpha = alpha * smoothStep(Mth.clamp(edge * 7.0F, 0.0F, 1.0F));
               float angle0 = phase + 6.2831855F * (float)segment / 72.0F;
               float angle1 = phase + 6.2831855F * (float)(segment + 1) / 72.0F;
               Vec3 outer0 = ellipsePoint(center, a, b, angle0, outerA, outerB);
               Vec3 outer1 = ellipsePoint(center, a, b, angle1, outerA, outerB);
               Vec3 inner1 = ellipsePoint(center, a, b, angle1, innerA, innerB);
               Vec3 inner0 = ellipsePoint(center, a, b, angle0, innerA, innerB);
               quadDoubleSided(pose, consumer, outer0, outer1, inner1, inner0, red, green, blue, localAlpha);
            }
         }
      }
   }

   private static Vec3 ellipsePoint(Vec3 center, Vec3 axisA, Vec3 axisB, float angle, float radiusA, float radiusB) {
      return center.add(axisA.scale((double)(Mth.cos(angle) * radiusA))).add(axisB.scale((double)(Mth.sin(angle) * radiusB)));
   }

   private static void renderBezierRibbon(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 p0,
      Vec3 p1,
      Vec3 p2,
      Vec3 p3,
      float start,
      float end,
      int segments,
      Vec3 cameraNormal,
      Vec3 fallbackWidthAxis,
      float width,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(end <= start + 1.0E-4F)) {
         for (int i = 0; i < segments; i++) {
            float t0 = Mth.lerp((float)i / (float)segments, start, end);
            float t1 = Mth.lerp((float)(i + 1) / (float)segments, start, end);
            Vec3 current = cubicBezier(p0, p1, p2, p3, t0);
            Vec3 next = cubicBezier(p0, p1, p2, p3, t1);
            Vec3 tangent = safeDirection(next.subtract(current));
            Vec3 widthAxis = safePerpendicular(tangent, cameraNormal, fallbackWidthAxis);
            float along = (float)i / (float)Math.max(1, segments - 1);
            float localWidth = width * (0.34F + 0.66F * Mth.sin(3.1415927F * along));
            float localAlpha = alpha * (0.28F + 0.72F * smoothStep(along));
            Vec3 w = widthAxis.scale((double)localWidth);
            quadDoubleSided(pose, consumer, current.subtract(w), current.add(w), next.add(w), next.subtract(w), red, green, blue, localAlpha);
         }
      }
   }

   private static void renderPolylineRibbon(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3[] points,
      Vec3 cameraNormal,
      Vec3 fallbackWidthAxis,
      float width,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      for (int i = 0; i < points.length - 1; i++) {
         Vec3 a = points[i];
         Vec3 b = points[i + 1];
         Vec3 tangent = safeDirection(b.subtract(a));
         Vec3 side = safePerpendicular(tangent, cameraNormal, fallbackWidthAxis).scale((double)width);
         float segmentFade = Mth.sin(3.1415927F * ((float)i + 0.5F) / (float)(points.length - 1));
         quadDoubleSided(pose, consumer, a.subtract(side), a.add(side), b.add(side), b.subtract(side), red, green, blue, alpha * segmentFade);
      }
   }

   private static Vec3 cubicBezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
      double u = 1.0 - (double)t;
      double uu = u * u;
      double tt = (double)(t * t);
      return p0.scale(uu * u).add(p1.scale(3.0 * uu * (double)t)).add(p2.scale(3.0 * u * tt)).add(p3.scale(tt * (double)t));
   }

   private static Vec3 cubicBezierTangent(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
      double u = 1.0 - (double)t;
      return p1.subtract(p0)
         .scale(3.0 * u * u)
         .add(p2.subtract(p1).scale(6.0 * u * (double)t))
         .add(p3.subtract(p2).scale(3.0 * (double)t * (double)t));
   }

   private static void renderFourPointStar(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float length,
      float halfWidth,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      Vec3 a = safeDirection(axisA);
      Vec3 b = safeDirection(axisB);
      renderDiamond(pose, consumer, center, a, b, length, halfWidth, red, green, blue, alpha);
      renderDiamond(pose, consumer, center, b, a, length, halfWidth, red, green, blue, alpha);
      StandArrowAwakeningClientEffects.Axes diagonal = rotateAxes(a, b, 0.7853982F);
      renderDiamond(pose, consumer, center, diagonal.a, diagonal.b, length * 0.56F, halfWidth * 0.63F, red, green, blue, alpha * 0.72F);
      renderDiamond(pose, consumer, center, diagonal.b, diagonal.a, length * 0.56F, halfWidth * 0.63F, red, green, blue, alpha * 0.72F);
   }

   private static void renderDiamond(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 longAxis,
      Vec3 shortAxis,
      float halfLength,
      float halfWidth,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      Vec3 longVector = safeDirection(longAxis).scale((double)halfLength);
      Vec3 shortVector = safeDirection(shortAxis).scale((double)halfWidth);
      quadDoubleSided(
         pose,
         consumer,
         center.add(longVector),
         center.add(shortVector),
         center.subtract(longVector),
         center.subtract(shortVector),
         red,
         green,
         blue,
         alpha
      );
   }

   private static StandArrowAwakeningClientEffects.Axes rotateAxes(Vec3 axisA, Vec3 axisB, float angle) {
      float cos = Mth.cos(angle);
      float sin = Mth.sin(angle);
      Vec3 a = axisA.scale((double)cos).add(axisB.scale((double)sin));
      Vec3 b = axisA.scale((double)(-sin)).add(axisB.scale((double)cos));
      return new StandArrowAwakeningClientEffects.Axes(safeDirection(a), safeDirection(b));
   }

   private static Vec3 safePerpendicular(Vec3 tangent, Vec3 cameraNormal, Vec3 fallback) {
      Vec3 axis = tangent.cross(cameraNormal);
      if (axis.lengthSqr() < 1.0E-8) {
         axis = tangent.cross(fallback);
      }

      if (axis.lengthSqr() < 1.0E-8) {
         axis = fallback;
      }

      return safeDirection(axis);
   }

   private static Vec3 rotatedCameraAxis(Camera camera, float x, float y, float z) {
      Vector3f vector = new Vector3f(x, y, z);
      vector.rotate(camera.rotation());
      return safeDirection(new Vec3((double)vector.x, (double)vector.y, (double)vector.z));
   }

   private static float burstEnvelope(float age, float start, float end) {
      if (!(age < start) && !(age > end)) {
         float duration = Math.max(0.001F, end - start);
         float p = (age - start) / duration;
         float appear = smoothStep(Mth.clamp(p / 0.13F, 0.0F, 1.0F));
         float disappear = smoothStep(Mth.clamp((1.0F - p) / 0.32F, 0.0F, 1.0F));
         return appear * disappear;
      } else {
         return 0.0F;
      }
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float easeOutCubic(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }

   private static float positiveModulo(float value, float modulo) {
      float result = value % modulo;
      return result < 0.0F ? result + modulo : result;
   }

   private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
      return a.scale(1.0 - (double)t).add(b.scale((double)t));
   }

   private static Vec3 safeDirection(Vec3 value) {
      return value.lengthSqr() < 1.0E-10 ? new Vec3(0.0, 1.0, 0.0) : value.normalize();
   }

   private static float noiseSigned(int seed) {
      return noise01(seed) * 2.0F - 1.0F;
   }

   private static float noise01(int seed) {
      int x = seed ^ seed >>> 16;
      x *= 2146121005;
      x ^= x >>> 15;
      x *= -2073254261;
      x ^= x >>> 16;
      return (float)(x & 2147483647) / 2.1474836E9F;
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
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(Mth.clamp(red, 0.0F, 1.0F), Mth.clamp(green, 0.0F, 1.0F), Mth.clamp(blue, 0.0F, 1.0F), Mth.clamp(alpha, 0.0F, 1.0F))
         .endVertex();
   }

   private static final class ActiveEffect {
      private final Vec3 feetPosition;
      private final float lockedYaw;
      private final int durationTicks;
      private int age;

      private ActiveEffect(Vec3 feetPosition, float lockedYaw, int durationTicks, int initialAge) {
         this.feetPosition = feetPosition;
         this.lockedYaw = lockedYaw;
         this.durationTicks = Math.max(1, durationTicks);
         this.age = Mth.clamp(initialAge, 0, this.durationTicks - 1);
      }
   }

   private static record Axes(Vec3 a, Vec3 b) {
   }
}

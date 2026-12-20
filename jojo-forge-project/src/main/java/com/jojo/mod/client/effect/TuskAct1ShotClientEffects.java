package com.jojo.mod.client.effect;

import com.jojo.mod.client.animation.TuskAct1PalmAnchor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct1ShotClientEffects {
   private static final double STRETCH_TICKS = 3.0;
   private static final double FADE_TICKS = 5.0;
   private static final double TOTAL_BURST_TICKS = STRETCH_TICKS + FADE_TICKS;
   private static final float R_BULB = 0.145F;
   private static final float HAND_PROJECTION_M11 = 1.428148F;
   private static final float BASE_FIRST_PERSON_DEPTH = 0.60F;
   public static final RenderType SHOT_COLOR_ADDITIVE_TYPE = VfxRenderTypes.createColorAdditive("jojo_tusk_shot_spiral_additive");
   public static final RenderType SHOT_CEL_OUTLINE_TYPE = VfxRenderTypes.createColorTranslucent("jojo_tusk_shot_cel_outline");
   public static final RenderType SHOT_CEL_CORE_TYPE = VfxRenderTypes.createColorTranslucent("jojo_tusk_shot_cel_core");
   private static final BufferSource OUTLINE_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(65536));
   private static final BufferSource CORE_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(65536));
   private static final List<Shot> SHOTS = new ArrayList<>();
   private static volatile boolean hasCapturedFpArmNdc;
   private static volatile float capturedFpArmNdcX = 0.52F;
   private static volatile float capturedFpArmNdcY = -0.58F;
   private static volatile long capturedFpArmNanos;
   private static final Matrix4f CACHED_WORLD_VIEW = new Matrix4f();
   private static final Matrix4f CACHED_WORLD_PROJ = new Matrix4f();
   private static boolean hasCachedWorldMatrices;
   private static long cachedWorldMatricesNanos;

   private TuskAct1ShotClientEffects() {
   }

   public static void recordFirstPersonArmTipNdc(float ndcX, float ndcY) {
      if (Float.isFinite(ndcX) && Float.isFinite(ndcY)) {
         capturedFpArmNdcX = ndcX;
         capturedFpArmNdcY = ndcY;
         capturedFpArmNanos = System.nanoTime();
         hasCapturedFpArmNdc = true;
      }
   }

   public static void spawn(Vec3 origin, Vec3 target, boolean bluePalette, float originSphereScale) {
      spawn(origin, target, bluePalette, originSphereScale, -1, true);
   }

   public static void spawn(
      Vec3 origin, Vec3 target, boolean bluePalette, float originSphereScale, int shooterId, boolean firingRight
   ) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc != null ? mc.level : null;
      AbstractClientPlayer shooter = resolveShooter(level, origin, shooterId);
      HumanoidArm firingArm = firingRight ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
      boolean isLocalPlayerShot = shooter != null && mc != null && shooter == mc.player;
      boolean firstPersonLocal = isLocalPlayerShot
         && mc.options != null
         && mc.options.getCameraType() == CameraType.FIRST_PERSON;

      if (shooter != null) {
         TuskNativeArmState.triggerNailFireFlash(shooter, firingArm, bluePalette);
      } else if (mc != null && mc.player != null && origin != null && origin.distanceToSqr(mc.player.getEyePosition()) < 6.25) {
         TuskNativeArmState.triggerNailFireFlash(mc.player, firingArm, bluePalette);
      }

      if (mc == null || level == null) {
         return;
      }
      if (isFinite(origin) && isFinite(target)) {
         Vec3 delta = target.subtract(origin);
         if (!(delta.lengthSqr() < 1.0E-8)) {
            Vec3 handOrigin = firstPersonLocal
               ? resolveFirstPersonHandOrigin(origin)
               : resolveThirdPersonHandOrigin(origin, shooter, firingArm);
            Vec3 visualOffset = Vec3.ZERO;
            if (handOrigin != null) {
               Vec3 rawOffset = handOrigin.subtract(origin);
               if (rawOffset.lengthSqr() <= 6.25) {
                  visualOffset = rawOffset;
               }
            }
            Vec3 fxOrigin = origin.add(visualOffset);
            TuskNailPhotonBridge.trySpawnMuzzleFx(level, fxOrigin, delta.normalize(), bluePalette);

            Vec3 straightDelta = target.subtract(fxOrigin);
            Vec3 straightDir = straightDelta.lengthSqr() > 1.0E-8 ? straightDelta.normalize() : delta.normalize();
            double straightDist = Math.max(1.0, straightDelta.length());
            double startTime = (double)((float)level.getGameTime() + Mth.clamp(mc.getFrameTime(), 0.0F, 1.0F));
            int resolvedShooterId = shooter != null ? shooter.getId() : shooterId;
            while (SHOTS.size() >= 48) {
               SHOTS.remove(0);
            }
            SHOTS.add(new Shot(resolvedShooterId, firingRight, firstPersonLocal, target, fxOrigin, straightDir, straightDist, startTime, bluePalette));
            TuskLoveTrainPhotonVfx.onShotSpawn(origin, target, bluePalette, originSphereScale, visualOffset, firstPersonLocal, resolvedShooterId, firingRight);
         }
      }
   }

   public static Vec3 sampleConvergedPos(Vec3 trueOrigin, Vec3 dir, Vec3 visualOffset, double distOnAxis, double convergeDist) {
      Vec3 axisPos = trueOrigin.add(dir.scale(distOnAxis));
      if (visualOffset == null || visualOffset.lengthSqr() < 1.0E-8 || convergeDist <= 1.0E-4) {
         return axisPos;
      }
      double u = Mth.clamp(distOnAxis / convergeDist, 0.0, 1.0);
      double rem = 1.0 - u;
      double weight = rem * rem * (3.0 - 2.0 * rem);
      return axisPos.add(visualOffset.scale(weight));
   }

   public static double computeConvergeDistance(double totalDistance) {
      return Math.max(0.25, Math.min(totalDistance * 0.72, 11.0));
   }

   public static void clear() {
      SHOTS.clear();
      hasCapturedFpArmNdc = false;
      hasCachedWorldMatrices = false;
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      SHOTS.clear();
      hasCapturedFpArmNdc = false;
      hasCachedWorldMatrices = false;
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_SKY) {
         CACHED_WORLD_VIEW.set(event.getPoseStack().last().pose());
         CACHED_WORLD_PROJ.set(event.getProjectionMatrix());
         hasCachedWorldMatrices = true;
         cachedWorldMatricesNanos = System.nanoTime();
         return;
      }
      if (event.getStage() != Stage.AFTER_PARTICLES) {
         return;
      }
      TuskAct4VHitClientState.CinematicView vHitView = TuskAct4VHitClientState.getLocalCinematicView(event.getPartialTick());
      if (vHitView != null && vHitView.age() < (float)TuskAct4VHitClientState.PLAYER_INTRO_START_TICK) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level == null || mc.player == null) {
         SHOTS.clear();
         return;
      }

      CACHED_WORLD_VIEW.set(event.getPoseStack().last().pose());
      CACHED_WORLD_PROJ.set(event.getProjectionMatrix());
      hasCachedWorldMatrices = true;
      cachedWorldMatricesNanos = System.nanoTime();

      float partialTick = event.getPartialTick();
      double timeTicks = (double)((float)level.getGameTime() + partialTick);
      Camera camera = mc.gameRenderer.getMainCamera();
      Vec3 cameraPos = camera.getPosition();
      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

      try {
         renderShots(poseStack, mc, level, camera, timeTicks, partialTick);
         OUTLINE_BUFFERS.endBatch(SHOT_CEL_OUTLINE_TYPE);
         CORE_BUFFERS.endBatch(SHOT_CEL_CORE_TYPE);
         TuskLoveTrainPhotonVfx.onRenderGoldenShots(poseStack, timeTicks, partialTick);
      } finally {
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         RenderSystem.enableCull();
         RenderSystem.depthMask(true);
         RenderSystem.defaultBlendFunc();
         RenderSystem.disableBlend();
         poseStack.popPose();
      }
   }

   private static void renderShots(
      PoseStack poseStack, Minecraft mc, ClientLevel level, Camera camera, double timeTicks, float partialTick
   ) {
      if (SHOTS.isEmpty()) {
         return;
      }
      VertexConsumer outlineBuf = OUTLINE_BUFFERS.getBuffer(SHOT_CEL_OUTLINE_TYPE);
      VertexConsumer coreBuf = CORE_BUFFERS.getBuffer(SHOT_CEL_CORE_TYPE);
      Matrix4f worldPose = poseStack.last().pose();
      Vec3 camPos = camera.getPosition();
      boolean isFirstPersonNow = mc.options != null && mc.options.getCameraType() == CameraType.FIRST_PERSON;
      Iterator<Shot> it = SHOTS.iterator();

      while (it.hasNext()) {
         Shot shot = it.next();
         double age = timeTicks - shot.startTime;
         if (age < -20.0 || age >= TOTAL_BURST_TICKS) {
            it.remove();
            continue;
         }
         if (age < -0.5) {
            continue;
         }

         double clampedAge = Math.max(0.0, age);
         boolean isFirstPersonShot = shot.firstPersonLocal && isFirstPersonNow;
         float[] depthScaleBuf = new float[]{1.0F};
         Vec3 liveStart = null;
         if (isFirstPersonShot) {
            liveStart = resolveLiveFirstPersonHandOrigin(mc, camera, partialTick, shot.targetPos, depthScaleBuf);
         } else if (shot.shooterId >= 0) {
            liveStart = resolveLiveThirdPersonHandOrigin(level, shot.shooterId, shot.firingRight, partialTick);
         }
         if (liveStart == null) {
            liveStart = shot.fallbackStartPos;
         }

         Vec3 dir = shot.fallbackDir;
         double baseDist = shot.fallbackDistance;
         if (shot.targetPos != null) {
            Vec3 toTarget = shot.targetPos.subtract(liveStart);
            if (toTarget.lengthSqr() > 0.25) {
               Vec3 candDir = toTarget.normalize();
               if (candDir.dot(shot.fallbackDir) > 0.25) {
                  dir = candDir;
                  baseDist = toTarget.length();
               }
            }
         }

         double maxReach = Math.min(baseDist, 11.5);
         double minStartReach = Math.min(maxReach, 1.35);
         double streakLen;
         float radScale;
         float alpha;

         if (clampedAge <= STRETCH_TICKS) {
            float s = (float)(clampedAge / STRETCH_TICKS);
            float inv = 1.0F - s;
            float easeOut = 1.0F - inv * inv * inv;
            streakLen = Mth.lerp(easeOut, minStartReach, maxReach);
            radScale = 1.0F + 0.08F * Mth.sin(s * Mth.PI);
            alpha = 1.0F;
         } else {
            float f = Mth.clamp((float)((clampedAge - STRETCH_TICKS) / FADE_TICKS), 0.0F, 1.0F);
            streakLen = maxReach;
            radScale = (1.0F - f) * (1.0F - 0.35F * f);
            alpha = (1.0F - f) * (1.0F - f);
         }

         if (alpha <= 0.01F || radScale <= 0.01F || streakLen <= 0.08) {
            continue;
         }

         Vec3 ref = Math.abs(dir.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
         Vec3 right = dir.cross(ref).normalize();
         Vec3 up = right.cross(dir).normalize();
         float fpScale = isFirstPersonShot ? 0.56F * depthScaleBuf[0] : 1.0F;

         renderMangaBulbNeedle(worldPose, outlineBuf, coreBuf, camPos, liveStart, dir, right, up, streakLen, radScale, alpha, shot.bluePalette, isFirstPersonShot, fpScale);
         renderBulbDroplets(worldPose, outlineBuf, coreBuf, camPos, liveStart, dir, right, up, (float)(clampedAge / TOTAL_BURST_TICKS), alpha, shot.bluePalette, isFirstPersonShot, fpScale);
      }
   }

   public static float bulbNeedleProfile(float t) {
      if (t <= 0.0F || t >= 1.0F) {
         return 0.0F;
      }
      if (t <= 0.18F) {
         float u = t / 0.18F;
         if (u <= 0.45F) {
            return Mth.sin((u / 0.45F) * (Mth.PI * 0.5F));
         }
         float v = (u - 0.45F) / 0.55F;
         float smoothPinch = 0.5F + 0.5F * Mth.cos(v * Mth.PI);
         return 0.22F + 0.78F * (float)Math.pow(smoothPinch, 0.85);
      }
      float w = (t - 0.18F) / 0.82F;
      return 0.22F * (1.0F - w);
   }

   private static void renderMangaBulbNeedle(
      Matrix4f worldPose,
      VertexConsumer outlineBuf,
      VertexConsumer coreBuf,
      Vec3 camPos,
      Vec3 startPos,
      Vec3 dir,
      Vec3 right,
      Vec3 up,
      double streakLen,
      float radScale,
      float alpha,
      boolean bluePalette,
      boolean isFirstPersonShot,
      float fpScale
   ) {
      int bulbSteps = 14;
      int needleSteps = 10;
      int totalSteps = bulbSteps + needleSteps;
      int radialSlices = 20;

      double maxBulbLen = isFirstPersonShot ? 0.30 * (double)fpScale : 0.46;
      double bulbLen = Math.min(streakLen * 0.32, maxBulbLen);
      double dRear = isFirstPersonShot ? -0.015 * (double)fpScale : -bulbLen * 0.22;
      double dNeck = bulbLen * (isFirstPersonShot ? 0.95 : 0.78);

      Vec3[] centers = new Vec3[totalSteps + 1];
      float[] tVals = new float[totalSteps + 1];
      float[] profiles = new float[totalSteps + 1];

      for (int s = 0; s <= totalSteps; s++) {
         float t;
         double d;
         if (s <= bulbSteps) {
            float u = (float)s / (float)bulbSteps;
            t = 0.18F * u;
            d = Mth.lerp((double)u, dRear, dNeck);
         } else {
            float w = (float)(s - bulbSteps) / (float)needleSteps;
            t = 0.18F + 0.82F * w;
            d = Mth.lerp((double)w, dNeck, streakLen);
         }
         tVals[s] = t;
         centers[s] = startPos.add(dir.scale(d));
         profiles[s] = bulbNeedleProfile(t) * R_BULB * radScale * fpScale;
      }

      double[] cosA = new double[radialSlices + 1];
      double[] sinA = new double[radialSlices + 1];
      float angStep = Mth.TWO_PI / (float)radialSlices;
      for (int i = 0; i <= radialSlices; i++) {
         double ang = (double)i * (double)angStep;
         cosA[i] = Math.cos(ang);
         sinA[i] = Math.sin(ang);
      }

      emitCelBulbNeedlePass(worldPose, outlineBuf, camPos, centers, tVals, profiles, right, up, cosA, sinA, totalSteps, radialSlices, 1.08F, alpha * 0.94F, bluePalette, false);
      emitCelBulbNeedlePass(worldPose, coreBuf, camPos, centers, tVals, profiles, right, up, cosA, sinA, totalSteps, radialSlices, 0.90F, alpha * 0.98F, bluePalette, true);
   }

   public static void emitCelBulbNeedlePass(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 camPos,
      Vec3[] centers,
      float[] tVals,
      float[] profiles,
      Vec3 right,
      Vec3 up,
      double[] cosA,
      double[] sinA,
      int totalSteps,
      int radialSlices,
      float layerScale,
      float alpha,
      boolean bluePalette,
      boolean isCore
   ) {
      for (int s = 0; s < totalSteps; s++) {
         float r0 = profiles[s] * layerScale;
         float r1 = profiles[s + 1] * layerScale;
         if (r0 <= 1.0E-5F && r1 <= 1.0E-5F) {
            continue;
         }
         Vec3 c0 = centers[s];
         Vec3 c1 = centers[s + 1];
         Vec3 mid = c0.add(c1).scale(0.5);
         Vec3 toCam = camPos.subtract(mid);
         double lenSq = toCam.lengthSqr();
         Vec3 viewDir = lenSq > 1.0E-8 ? toCam.scale(1.0 / Math.sqrt(lenSq)) : new Vec3(0.0, 1.0, 0.0);

         float tipFade0 = tVals[s] > 0.78F ? 1.0F - (tVals[s] - 0.78F) / 0.22F * 0.22F : 1.0F;
         float tipFade1 = tVals[s + 1] > 0.78F ? 1.0F - (tVals[s + 1] - 0.78F) / 0.22F * 0.22F : 1.0F;
         float a0 = alpha * tipFade0;
         float a1 = alpha * tipFade1;

         for (int i = 0; i < radialSlices; i++) {
            double ox0 = right.x * cosA[i] + up.x * sinA[i];
            double oy0 = right.y * cosA[i] + up.y * sinA[i];
            double oz0 = right.z * cosA[i] + up.z * sinA[i];
            double ox1 = right.x * cosA[i + 1] + up.x * sinA[i + 1];
            double oy1 = right.y * cosA[i + 1] + up.y * sinA[i + 1];
            double oz1 = right.z * cosA[i + 1] + up.z * sinA[i + 1];

            float ndv0 = Mth.clamp((float)Math.abs(ox0 * viewDir.x + oy0 * viewDir.y + oz0 * viewDir.z), 0.0F, 1.0F);
            float ndv1 = Mth.clamp((float)Math.abs(ox1 * viewDir.x + oy1 * viewDir.y + oz1 * viewDir.z), 0.0F, 1.0F);

            float cr0, cg0, cb0;
            float cr1, cg1, cb1;
            if (isCore) {
               float fres0 = (float)Math.pow(ndv0, 0.65);
               float fres1 = (float)Math.pow(ndv1, 0.65);
               if (bluePalette) {
                  cr0 = Mth.lerp(fres0, 0.40F, 1.0F);
                  cg0 = Mth.lerp(fres0, 0.90F, 1.0F);
                  cb0 = 1.0F;
                  cr1 = Mth.lerp(fres1, 0.40F, 1.0F);
                  cg1 = Mth.lerp(fres1, 0.90F, 1.0F);
                  cb1 = 1.0F;
               } else {
                  cr0 = 1.0F;
                  cg0 = Mth.lerp(fres0, 0.92F, 1.0F);
                  cb0 = Mth.lerp(fres0, 0.33F, 1.0F);
                  cr1 = 1.0F;
                  cg1 = Mth.lerp(fres1, 0.92F, 1.0F);
                  cb1 = Mth.lerp(fres1, 0.33F, 1.0F);
               }
            } else {
               float ink0 = Mth.clamp(ndv0 * 1.15F, 0.0F, 1.0F);
               float ink1 = Mth.clamp(ndv1 * 1.15F, 0.0F, 1.0F);
               if (bluePalette) {
                  cr0 = 0.0F;
                  cg0 = Mth.lerp(ink0, 0.133F, 0.40F);
                  cb0 = Mth.lerp(ink0, 0.40F, 1.0F);
                  cr1 = 0.0F;
                  cg1 = Mth.lerp(ink1, 0.133F, 0.40F);
                  cb1 = Mth.lerp(ink1, 0.40F, 1.0F);
               } else {
                  cr0 = Mth.lerp(ink0, 0.55F, 1.0F);
                  cg0 = Mth.lerp(ink0, 0.23F, 0.58F);
                  cb0 = 0.0F;
                  cr1 = Mth.lerp(ink1, 0.55F, 1.0F);
                  cg1 = Mth.lerp(ink1, 0.23F, 0.58F);
                  cb1 = 0.0F;
               }
            }

            buf.vertex(pose, (float)(c0.x + ox0 * r0), (float)(c0.y + oy0 * r0), (float)(c0.z + oz0 * r0))
               .color(cr0, cg0, cb0, a0)
               .endVertex();
            buf.vertex(pose, (float)(c1.x + ox0 * r1), (float)(c1.y + oy0 * r1), (float)(c1.z + oz0 * r1))
               .color(cr0, cg0, cb0, a1)
               .endVertex();
            buf.vertex(pose, (float)(c1.x + ox1 * r1), (float)(c1.y + oy1 * r1), (float)(c1.z + oz1 * r1))
               .color(cr1, cg1, cb1, a1)
               .endVertex();
            buf.vertex(pose, (float)(c0.x + ox1 * r0), (float)(c0.y + oy1 * r0), (float)(c0.z + oz1 * r0))
               .color(cr1, cg1, cb1, a0)
               .endVertex();
         }
      }
   }

   private static void renderBulbDroplets(
      Matrix4f worldPose,
      VertexConsumer outlineBuf,
      VertexConsumer coreBuf,
      Vec3 camPos,
      Vec3 startPos,
      Vec3 dir,
      Vec3 right,
      Vec3 up,
      float tNorm,
      float alpha,
      boolean bluePalette,
      boolean isFirstPersonShot,
      float fpScale
   ) {
      float t = Mth.clamp(tNorm, 0.0F, 1.0F);
      float dropFade = alpha * (1.0F - t * 0.45F);
      if (dropFade <= 0.02F) {
         return;
      }
      float expand = Mth.sqrt(t);
      Vec3 toCam = camPos.subtract(startPos);
      Vec3 viewDir = toCam.lengthSqr() > 1.0E-8 ? toCam.normalize() : dir;

      for (int i = 0; i < 12; i++) {
         float ang = (float)(Math.PI * 2.0 * i / 12.0) + 0.37F * (float)(i % 3);
         Vec3 radial = right.scale(Math.cos(ang)).add(up.scale(Math.sin(ang)));
         Vec3 dropDir = isFirstPersonShot
            ? radial.scale(0.74).add(dir.scale(0.58 + 0.16 * (double)(i % 3))).normalize()
            : radial.scale(0.86).add(dir.scale(0.32 + 0.18 * (double)(i % 3))).normalize();
         double dist = (0.06 + (double)expand * (0.34 + 0.14 * (double)(i % 3))) * (double)fpScale;
         double len = (0.095 + 0.045 * (double)(i % 2)) * (1.0 - 0.55 * (double)t) * (double)fpScale;
         float halfW = (0.020F + 0.006F * (float)(i % 2)) * (1.0F - 0.45F * t) * fpScale;

         Vec3 base = startPos.add(dropDir.scale(dist));
         Vec3 tip = base.add(dropDir.scale(len));
         Vec3 side = dropDir.cross(viewDir);
         if (side.lengthSqr() < 1.0E-6) {
            side = radial.cross(dropDir);
         }
         side = side.lengthSqr() > 1.0E-6 ? side.normalize() : right;

         boolean inkDrop = (i % 3 == 0);
         float or = bluePalette ? 0.0F : 0.72F;
         float og = bluePalette ? (inkDrop ? 0.15F : 0.38F) : 0.32F;
         float ob = bluePalette ? (inkDrop ? 0.45F : 1.0F) : 0.0F;
         Vec3 sOut = side.scale(halfW * 1.25F);
         outlineBuf.vertex(worldPose, (float)(base.x - sOut.x), (float)(base.y - sOut.y), (float)(base.z - sOut.z)).color(or, og, ob, dropFade * 0.94F).endVertex();
         outlineBuf.vertex(worldPose, (float)tip.x, (float)tip.y, (float)tip.z).color(or, og, ob, dropFade * 0.75F).endVertex();
         outlineBuf.vertex(worldPose, (float)tip.x, (float)tip.y, (float)tip.z).color(or, og, ob, dropFade * 0.75F).endVertex();
         outlineBuf.vertex(worldPose, (float)(base.x + sOut.x), (float)(base.y + sOut.y), (float)(base.z + sOut.z)).color(or, og, ob, dropFade * 0.94F).endVertex();

         if (!inkDrop) {
            float cr = bluePalette ? 0.55F : 1.0F;
            float cg = bluePalette ? 0.94F : 0.95F;
            float cb = bluePalette ? 1.0F : 0.55F;
            Vec3 sCore = side.scale(halfW * 0.65F);
            coreBuf.vertex(worldPose, (float)(base.x - sCore.x), (float)(base.y - sCore.y), (float)(base.z - sCore.z)).color(cr, cg, cb, dropFade * 0.96F).endVertex();
            coreBuf.vertex(worldPose, (float)tip.x, (float)tip.y, (float)tip.z).color(1.0F, 1.0F, 1.0F, dropFade * 0.85F).endVertex();
            coreBuf.vertex(worldPose, (float)tip.x, (float)tip.y, (float)tip.z).color(1.0F, 1.0F, 1.0F, dropFade * 0.85F).endVertex();
            coreBuf.vertex(worldPose, (float)(base.x + sCore.x), (float)(base.y + sCore.y), (float)(base.z + sCore.z)).color(cr, cg, cb, dropFade * 0.96F).endVertex();
         }
      }
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static Vec3 computeRightFromForward(Vec3 forward, float fallbackYaw) {
      Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
      if (!(right.lengthSqr() >= 1.0E-6)) {
         float rad = fallbackYaw * 0.017453292F;
         return new Vec3((double)(-Mth.cos(rad)), 0.0, (double)(-Mth.sin(rad)));
      } else {
         return right.normalize();
      }
   }

   private static AbstractClientPlayer resolveShooter(ClientLevel level, Vec3 worldOrigin, int shooterId) {
      if (level == null) {
         return null;
      }
      if (shooterId >= 0 && level.getEntity(shooterId) instanceof AbstractClientPlayer byId) {
         return byId;
      }
      if (worldOrigin == null) {
         return null;
      }
      AbstractClientPlayer bestPlayer = null;
      double bestDistSq = 16.0;
      for (AbstractClientPlayer candidate : level.players()) {
         if (candidate == null || candidate.isSpectator()) {
            continue;
         }
         double distSq = candidate.getEyePosition().distanceToSqr(worldOrigin);
         if (distSq < bestDistSq) {
            bestDistSq = distSq;
            bestPlayer = candidate;
         }
      }
      return bestPlayer;
   }

   public static Vec3 resolveLiveFirstPersonHandOrigin(Minecraft mc, Camera camera, float partialTick) {
      return resolveLiveFirstPersonHandOrigin(mc, camera, partialTick, null, null);
   }

   public static Vec3 resolveLiveFirstPersonHandOrigin(
      Minecraft mc, Camera camera, float partialTick, Vec3 targetPos, float[] outDepthScale
   ) {
      if (mc == null || mc.player == null || camera == null) {
         return null;
      }

      long nowNanos = System.nanoTime();
      float ndcX;
      float ndcY;
      if (hasCapturedFpArmNdc && (nowNanos - capturedFpArmNanos) <= 150_000_000L) {
         ndcX = capturedFpArmNdcX;
         ndcY = capturedFpArmNdcY;
      } else {
         float aim = TuskNativeArmState.getAimProgress(partialTick);
         float recoil = TuskNativeArmState.getRecoilProgress(partialTick);
         float sideSign = mc.player.getMainArm() == HumanoidArm.LEFT ? -1.0F : 1.0F;
         ndcX = sideSign * Mth.lerp(aim, 0.52F, 0.47F);
         ndcY = Mth.lerp(aim, -0.58F, -0.51F) + 0.02F * recoil;
      }

      boolean freshWorldMats = hasCachedWorldMatrices && (nowNanos - cachedWorldMatricesNanos) <= 150_000_000L;
      Matrix4f proj = freshWorldMats ? CACHED_WORLD_PROJ : RenderSystem.getProjectionMatrix();
      float m00 = proj.m00();
      float m11 = proj.m11();
      if (!Float.isFinite(m00) || !Float.isFinite(m11) || Math.abs(m00) <= 1.0E-4F || Math.abs(m11) <= 1.0E-4F) {
         m11 = HAND_PROJECTION_M11;
         float aspect = 16.0F / 9.0F;
         if (mc.getWindow() != null && mc.getWindow().getHeight() > 0) {
            aspect = (float)mc.getWindow().getWidth() / (float)mc.getWindow().getHeight();
         }
         m00 = m11 / Math.max(0.25F, aspect);
      }

      Vec3 eyePos = camera.getPosition();
      Vector3f look = camera.getLookVector();
      Vec3 lookVec = new Vec3((double)look.x(), (double)look.y(), (double)look.z()).normalize();

      float fovScale = Mth.clamp(m11 / HAND_PROJECTION_M11, 0.42F, 2.5F);
      float baseDepth = Mth.clamp(BASE_FIRST_PERSON_DEPTH * fovScale, 0.28F, 1.00F);
      float depth = baseDepth;
      if (targetPos != null) {
         double targetDepth = targetPos.subtract(eyePos).dot(lookVec);
         if (targetDepth > 0.16 && depth > targetDepth - 0.10) {
            depth = Mth.clamp((float)(targetDepth * 0.55), 0.16F, baseDepth);
         }
      }
      if (outDepthScale != null && outDepthScale.length > 0) {
         outDepthScale[0] = depth / baseDepth;
      }

      float vx = (ndcX * depth) / m00;
      float vy = (ndcY * depth) / m11;
      float vz = -depth;

      if (freshWorldMats) {
         Matrix4f invView = new Matrix4f(CACHED_WORLD_VIEW);
         if (Math.abs(invView.determinant()) > 1.0E-6F) {
            invView.invert();
            Vector3f rel = new Vector3f(vx, vy, vz);
            invView.transformPosition(rel);
            if (Float.isFinite(rel.x) && Float.isFinite(rel.y) && Float.isFinite(rel.z)) {
               return eyePos.add((double)rel.x, (double)rel.y, (double)rel.z);
            }
         }
      }

      Vec3 rightVec = computeRightFromForward(lookVec, mc.player.getViewYRot(partialTick));
      Vec3 upVec = rightVec.cross(lookVec).normalize();
      return eyePos
         .add(rightVec.scale((double)vx))
         .add(upVec.scale((double)vy))
         .add(lookVec.scale((double)depth));
   }

   public static Vec3 resolveLiveThirdPersonHandOrigin(ClientLevel level, int shooterId, boolean firingRight, float partialTick) {
      if (level == null || shooterId < 0) {
         return null;
      }
      if (!(level.getEntity(shooterId) instanceof AbstractClientPlayer shooter) || !shooter.isAlive()) {
         return null;
      }
      TuskAct1PalmAnchor.Palms palms = TuskAct1PalmAnchor.getFresh(shooter);
      if (palms != null) {
         Vec3 palm = firingRight ? palms.right() : palms.left();
         if (palm != null) {
            return palm;
         }
      }
      float bodyYaw = Mth.lerp(partialTick, shooter.yBodyRotO, shooter.yBodyRot);
      float rad = bodyYaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(rad)), 0.0, (double)Mth.cos(rad));
      Vec3 right = new Vec3((double)(-Mth.cos(rad)), 0.0, (double)(-Mth.sin(rad)));
      double side = firingRight ? 1.0 : -1.0;
      return shooter.getEyePosition(partialTick).add(right.scale(0.36 * side)).add(0.0, -0.30, 0.0).add(forward.scale(0.45));
   }

   public static Vec3 resolveFirstPersonHandOrigin(Vec3 worldOrigin) {
      if (worldOrigin != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc != null) {
            LocalPlayer player = mc.player;
            if (player != null
               && mc.options != null
               && mc.options.getCameraType() == CameraType.FIRST_PERSON
               && mc.gameRenderer != null
               && worldOrigin.distanceToSqr(player.getEyePosition()) < 16.0) {
               Camera camera = mc.gameRenderer.getMainCamera();
               if (camera != null) {
                  return resolveLiveFirstPersonHandOrigin(mc, camera, mc.getFrameTime());
               }
            }
         }
      }

      return null;
   }

   public static Vec3 resolveThirdPersonHandOrigin(Vec3 worldOrigin) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc != null ? mc.level : null;
      AbstractClientPlayer shooter = resolveShooter(level, worldOrigin, -1);
      if (shooter == null) {
         return null;
      }
      return resolveThirdPersonHandOrigin(worldOrigin, shooter, shooter.getMainArm());
   }

   public static Vec3 resolveThirdPersonHandOrigin(Vec3 worldOrigin, AbstractClientPlayer shooter, HumanoidArm firingArm) {
      if (worldOrigin == null || shooter == null) {
         return null;
      }
      TuskAct1PalmAnchor.Palms palms = TuskAct1PalmAnchor.getFresh(shooter);
      if (palms == null) {
         return null;
      }
      Vec3 palm = firingArm == HumanoidArm.LEFT ? palms.left() : palms.right();
      if (palm != null && palm.distanceToSqr(worldOrigin) < 16.0) {
         return palm;
      }
      return null;
   }

   private static final class VfxRenderTypes extends RenderType {
      private VfxRenderTypes(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
      }

      private static RenderType createTexturedAdditive(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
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
         return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, Mode.QUADS, 16384, false, false, state);
      }

      private static RenderType createColorTranslucent(String name) {
         CompositeState state = CompositeState.builder()
            .setShaderState(POSITION_COLOR_SHADER)
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, Mode.QUADS, 32768, false, false, state);
      }
   }

   private static record Shot(
      int shooterId,
      boolean firingRight,
      boolean firstPersonLocal,
      Vec3 targetPos,
      Vec3 fallbackStartPos,
      Vec3 fallbackDir,
      double fallbackDistance,
      double startTime,
      boolean bluePalette
   ) {
   }
}

package com.jojo.mod.client.finale;

import com.jojo.mod.cinematic.RaceFinaleSpline;
import com.jojo.mod.cinematic.RaceFinaleTimeline;
import com.jojo.mod.client.effect.JojoAnimePaletteVfx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renderizador 3D para la cinematica del tramo final (0:00 -> 1:50):
 * - Arco 3D de la Meta en finishPos.
 * - Lineas blancas aerodinamicas de viento 3D alrededor de los corredores.
 * - Estela organica multi-capa tipo cinta (ribbon trail) con historial de trayectoria,
 *   turbulencia sinusoidal y particulas de viento + aura que heredan la velocidad del #1.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class RaceFinaleWinnerTrailRenderer {
   private static final int MAX_SAMPLES = 36;
   private static final float SAMPLE_INTERVAL_SEC = 0.022F;
   private static final float MAX_SAMPLE_AGE_SEC = 1.15F;

   private record TrailSample(float audioSec, Vec3 pos, Vec3 vel) {
   }

   private static final Deque<TrailSample> TRAIL_SAMPLES = new ArrayDeque<>(MAX_SAMPLES + 2);
   private static float lastSampleSec = -10.0F;
   private static float particleAccum = 0.0F;

   private static final double[][] STRAND_ORIGINS = {
      {-0.52, 1.05,  0.88},
      { 0.52, 1.05,  0.88},
      {-0.42, 0.24,  0.58},
      { 0.42, 0.24,  0.58},
      {-0.36, 1.88,  0.14},
      { 0.36, 1.88,  0.14}
   };

   private RaceFinaleWinnerTrailRenderer() {
   }

   public static void reset() {
      TRAIL_SAMPLES.clear();
      lastSampleSec = -10.0F;
      particleAccum = 0.0F;
   }

   public static void sampleFrame(Minecraft mc, float audioSec, float deltaSec) {
      if (!RaceFinaleClientDirector.isActive() || mc == null || mc.level == null) {
         return;
      }
      if (audioSec < lastSampleSec) {
         reset();
      }
      if (audioSec < 199.5F || audioSec >= 228.6F) {
         return;
      }

      RaceFinaleActorPool pool = RaceFinaleClientDirector.getActorPool();
      int winnerSlot = RaceFinaleClientDirector.getWinnerSlot();
      Vec3 winnerPos = pool.getInterpolatedPos(winnerSlot, 1.0F);
      Vec3 winnerVel = pool.getVelocity(winnerSlot);

      if (audioSec - lastSampleSec >= SAMPLE_INTERVAL_SEC || TRAIL_SAMPLES.isEmpty()) {
         TRAIL_SAMPLES.addFirst(new TrailSample(audioSec, winnerPos, winnerVel));
         lastSampleSec = audioSec;
         while (TRAIL_SAMPLES.size() > MAX_SAMPLES) {
            TRAIL_SAMPLES.removeLast();
         }
      }
      while (!TRAIL_SAMPLES.isEmpty() && (audioSec - TRAIL_SAMPLES.peekLast().audioSec()) > MAX_SAMPLE_AGE_SEC) {
         TRAIL_SAMPLES.removeLast();
      }

      // Particulas organicas que heredan la velocidad del caballo con turbulencia sinusoidal
      if (audioSec >= 200.0F && audioSec < 227.0F && deltaSec > 1.0E-4F) {
         spawnVelocityParticles(mc.level, pool, winnerSlot, winnerPos, winnerVel, audioSec, deltaSec);
      }
   }

   private static void spawnVelocityParticles(
      ClientLevel level,
      RaceFinaleActorPool pool,
      int winnerSlot,
      Vec3 winnerPos,
      Vec3 winnerVel,
      float t,
      float deltaSec
   ) {
      float timeScale = Math.max(0.25F, RaceFinaleTimeline.getVisualTimeScale(t));
      particleAccum += deltaSec * 75.0F * timeScale;

      Vec3 dir = pool.getForwardDir(winnerSlot);
      Vec3 right = pool.getRightDir(winnerSlot);
      float[] auraRgb = JojoAnimePaletteVfx.getWinnerAuraRgb(winnerSlot);
      DustParticleOptions auraDust = new DustParticleOptions(new Vector3f(auraRgb[0], auraRgb[1], auraRgb[2]), 1.35F);

      Vec3 baseInherited = winnerVel.scale(0.026).subtract(dir.scale(0.18 * timeScale));
      int spawned = 0;
      while (particleAccum >= 1.0F && spawned < 4) {
         particleAccum -= 1.0F;
         int idx = Math.floorMod((int)(t * 120.0F) + spawned * 7, STRAND_ORIGINS.length);
         double[] o = STRAND_ORIGINS[idx];
         double turbSide = Math.sin((double)(t * 14.0F + idx * 1.7F)) * 0.22;
         double turbUp = Math.cos((double)(t * 11.0F + idx * 2.1F)) * 0.16;

         Vec3 pPos = winnerPos
            .add(right.scale(o[0] + turbSide))
            .add(dir.scale(o[2] - Math.random() * 0.65))
            .add(0.0, o[1] + turbUp, 0.0);

         Vec3 turbVel = right.scale(Math.sin((double)(t * 16.0F + spawned)) * 0.045)
            .add(0.0, Math.cos((double)(t * 12.0F + spawned)) * 0.032 + 0.02, 0.0);
         Vec3 pVel = baseInherited.add(turbVel);

         level.addParticle(ParticleTypes.CLOUD, pPos.x, pPos.y, pPos.z, pVel.x, pVel.y, pVel.z);
         level.addParticle(
            auraDust,
            pPos.x + (Math.random() - 0.5) * 0.25,
            pPos.y + (Math.random() - 0.5) * 0.20,
            pPos.z + (Math.random() - 0.5) * 0.25,
            pVel.x * 0.85,
            pVel.y * 0.85,
            pVel.z * 0.85
         );
         if ((spawned & 1) == 0 && Math.random() < 0.45) {
            level.addParticle(ParticleTypes.END_ROD, pPos.x, pPos.y + 0.12, pPos.z, pVel.x * 0.7, pVel.y + 0.02, pVel.z * 0.7);
         }
         spawned++;
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() != Stage.AFTER_PARTICLES || !RaceFinaleClientDirector.isActive()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.level == null) {
         return;
      }

      float t = RaceFinaleClientDirector.getAudioElapsedSeconds();
      RaceFinaleActorPool pool = RaceFinaleClientDirector.getActorPool();
      int winnerSlot = RaceFinaleClientDirector.getWinnerSlot();
      Vec3 dir = pool.getForwardDir(winnerSlot);
      Vec3 right = pool.getRightDir(winnerSlot);
      Vec3 packDir = pool.getPackForwardDir();
      Vec3 packRight = pool.getPackRightDir();
      Vec3 winnerPos = pool.getInterpolatedPos(winnerSlot, event.getPartialTick());
      Vec3 packCenter = pool.getPackCenter(event.getPartialTick(), -1);
      RaceFinaleSpline spline = RaceFinaleClientDirector.getSpline();
      Vec3 finishPos = spline != null ? spline.getFinishPos() : RaceFinaleClientDirector.getFinishPos();
      Vec3 finishRight = spline != null ? spline.getFinishRightDir() : right;
      Camera camera = event.getCamera();
      Vec3 camPos = camera.getPosition();

      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

      BufferSource buffers = mc.renderBuffers().bufferSource();
      RenderType lightType = RenderType.lightning();
      VertexConsumer buf = buffers.getBuffer(lightType);
      try {
         Matrix4f pose = poseStack.last().pose();

         // 0. Malla 3D de debug si se activo en /test_race_finale debug
         if (RaceFinaleClientDirector.isDebugMode() && spline != null) {
            renderDebugSpline(pose, buf, camPos, spline);
         }

         // 1. Arco 3D de la Meta
         renderFinishLineArch(pose, buf, camPos, finishPos, finishRight, t);

         // 2. Lineas blancas aerodinamicas de viento 3D alrededor de los corredores
         if (t < 227.4F) {
            float windAlpha = smoothStep(t / 1.2F) * (t > 226.4F ? (1.0F - smoothStep((t - 226.4F) / 1.0F)) : 1.0F);
            if (windAlpha > 0.02F) {
               Vec3 windAnchor = computeWindAnchor(pool, t, winnerSlot, winnerPos, packCenter, event.getPartialTick());
               int count = t >= 200.0F ? 44 : (t >= 170.0F ? 36 : 26);
               float speedScale = t >= 200.0F ? 1.55F : (t >= 170.0F ? 1.25F : 1.0F);
               renderWhiteWindStreaks3D(pose, buf, camPos, windAnchor, t >= 200.0F ? dir : packDir, t >= 200.0F ? right : packRight, t, count, speedScale, windAlpha * 0.78F);
            }
         }

         // 3. Estela organica multi-capa tipo cinta del 1er lugar (3:20 -> 3:48.2)
         if (t >= 200.0F && t < 228.2F) {
            float trailFade = smoothStep((t - 200.0F) / 0.85F)
               * (t > 226.8F ? (1.0F - smoothStep((t - 226.8F) / 1.4F)) : 1.0F);
            if (trailFade > 0.02F) {
               float[] auraRgb = JojoAnimePaletteVfx.getWinnerAuraRgb(winnerSlot);
               renderOrganicWinnerRibbons(pose, buf, camPos, winnerPos, dir, right, t, trailFade, auraRgb);
            }
         }
      } finally {
         buffers.endBatch(lightType);
         poseStack.popPose();
      }
   }

   private static Vec3 computeWindAnchor(
      RaceFinaleActorPool pool, float t, int winnerSlot, Vec3 winnerPos, Vec3 packCenter, float partialTick
   ) {
      if (t >= 130.0F && t < 135.0F) {
         return winnerPos;
      }
      if (t >= 135.0F && t < 148.0F) {
         int idx = Mth.clamp((int)((t - 135.0F) / (13.0F / 6.0F)), 0, RaceFinaleActorPool.SLOT_COUNT - 1);
         return pool.getInterpolatedPos(idx, partialTick);
      }
      if (t >= 192.0F && t < 200.0F) {
         int cut = Mth.clamp((int)((t - 192.0F) / 1.5F), 0, 5);
         int slot = switch (cut) {
            case 0, 3, 5 -> winnerSlot;
            case 1, 4 -> (winnerSlot + 1) % RaceFinaleActorPool.SLOT_COUNT;
            default -> (winnerSlot + 2) % RaceFinaleActorPool.SLOT_COUNT;
         };
         return pool.getInterpolatedPos(slot, partialTick);
      }
      return t >= 200.0F ? winnerPos : packCenter;
   }

   private static void renderDebugSpline(
      Matrix4f pose, VertexConsumer buf, Vec3 camPos, RaceFinaleSpline spline
   ) {
      List<Vec3> dense = spline.getDensePoints();
      for (int i = 0; i + 1 < dense.size(); i++) {
         Vec3 a = dense.get(i).add(0.0, 0.35, 0.0);
         Vec3 b = dense.get(i + 1).add(0.0, 0.35, 0.0);
         if (a.distanceToSqr(camPos) < 1.2 || b.distanceToSqr(camPos) < 1.2) {
            continue;
         }
         Vec3 n = safeVecNorm(camPos.subtract(a), new Vec3(0.0, 1.0, 0.0));
         drawTaperedWindSegment(pose, buf, a, b, n, 0.055F, 0.055F, 0.15F, 1.00F, 0.38F, 0.90F, 0.90F);
      }
      List<Vec3> wps = spline.getControlPoints();
      for (Vec3 wp : wps) {
         Vec3 lo = wp.add(0.0, 0.15, 0.0);
         Vec3 hi = wp.add(0.0, 2.65, 0.0);
         if (lo.distanceToSqr(camPos) < 1.5) {
            continue;
         }
         Vec3 n = safeVecNorm(camPos.subtract(lo), new Vec3(1.0, 0.0, 0.0));
         drawTaperedWindSegment(pose, buf, lo, hi, n, 0.045F, 0.025F, 1.00F, 0.85F, 0.15F, 0.92F, 0.55F);
      }
   }

   private static void renderFinishLineArch(
      Matrix4f pose, VertexConsumer buf, Vec3 camPos, Vec3 finishPos, Vec3 right, float t
   ) {
      if (finishPos == null) {
         return;
      }
      double halfSpan = 5.8;
      double height = 5.4;
      Vec3 leftBase = finishPos.subtract(right.scale(halfSpan));
      Vec3 leftTop = leftBase.add(0.0, height, 0.0);
      Vec3 rightBase = finishPos.add(right.scale(halfSpan));
      Vec3 rightTop = rightBase.add(0.0, height, 0.0);
      Vec3 midBase = finishPos;

      float pulse = 0.85F + 0.15F * Mth.sin(t * 5.0F);
      Vec3 nLeft = safeVecNorm(camPos.subtract(leftBase.add(0.0, height * 0.5, 0.0)), new Vec3(1.0, 0.0, 0.0));
      Vec3 nRight = safeVecNorm(camPos.subtract(rightBase.add(0.0, height * 0.5, 0.0)), new Vec3(1.0, 0.0, 0.0));
      Vec3 nTop = safeVecNorm(camPos.subtract(midBase.add(0.0, height, 0.0)), new Vec3(0.0, 1.0, 0.0));

      drawTaperedWindSegment(pose, buf, leftBase, leftTop, nLeft, 0.22F, 0.22F, 0.96F, 0.18F, 0.18F, 0.92F * pulse, 0.95F * pulse);
      drawTaperedWindSegment(pose, buf, rightBase, rightTop, nRight, 0.22F, 0.22F, 0.96F, 0.18F, 0.18F, 0.92F * pulse, 0.95F * pulse);

      int bannerSegs = 10;
      for (int i = 0; i < bannerSegs; i++) {
         double u0 = (double)i / (double)bannerSegs;
         double u1 = (double)(i + 1) / (double)bannerSegs;
         Vec3 p0 = leftTop.lerp(rightTop, u0);
         Vec3 p1 = leftTop.lerp(rightTop, u1);
         boolean gold = (i % 2 == 0);
         float r = 1.0F;
         float g = gold ? 0.84F : 0.98F;
         float b = gold ? 0.22F : 1.0F;
         drawTaperedWindSegment(pose, buf, p0, p1, nTop, 0.34F, 0.34F, r, g, b, 0.94F * pulse, 0.94F * pulse);
      }

      // Franja blanca-dorada en el suelo marcando la linea exacta de Meta
      Vec3 floorCamN = new Vec3(0.0, 1.0, 0.0);
      drawTaperedWindSegment(
         pose, buf,
         leftBase.add(0.0, 0.06, 0.0),
         rightBase.add(0.0, 0.06, 0.0),
         floorCamN, 0.18F, 0.18F, 1.0F, 0.92F, 0.45F, 0.82F, 0.82F
      );
   }

   private static void renderWhiteWindStreaks3D(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 camPos,
      Vec3 anchor,
      Vec3 dir,
      Vec3 right,
      float t,
      int count,
      float speedScale,
      float alpha
   ) {
      float ageTicks = t * 20.0F;
      for (int i = 0; i < count; i++) {
         double seed1 = Math.sin((double)(i * 12.9898 + 1.3));
         double seed2 = Math.cos((double)(i * 78.233 + 4.7));
         double sideOff = seed1 * 4.8;
         double heightOff = 0.35 + (seed2 * 0.5 + 0.5) * 2.55;
         float cycle = (ageTicks * (0.095F * speedScale) + (float)i * 0.173F) % 1.0F;
         double alongStart = 5.5 - (double)cycle * 15.0;
         double streakLen = (2.6 + (double)(i % 4) * 0.95) * (double)speedScale;

         Vec3 head = anchor.add(right.scale(sideOff)).add(dir.scale(alongStart)).add(0.0, heightOff, 0.0);
         Vec3 mid = head.subtract(dir.scale(streakLen * 0.5))
            .add(right.scale(0.07 * Math.sin((double)(t * 5.0F + i))))
            .add(0.0, 0.05 * Math.cos((double)(t * 4.4F + i)), 0.0);
         Vec3 tail = head.subtract(dir.scale(streakLen));

         if (head.distanceToSqr(camPos) < 3.24 || mid.distanceToSqr(camPos) < 3.24) {
            continue;
         }

         float lifeFade = (float)Math.sin((double)cycle * Math.PI);
         float a = alpha * Mth.clamp(lifeFade * 1.35F, 0.0F, 1.0F);
         if (a <= 0.02F) {
            continue;
         }
         Vec3 camDir = safeVecNorm(camPos.subtract(mid), new Vec3(0.0, 1.0, 0.0));
         drawTaperedWindSegment(pose, buf, head, mid, camDir, 0.004F, 0.022F, 1.0F, 1.0F, 1.0F, a * 0.45F, a);
         drawTaperedWindSegment(pose, buf, mid, tail, camDir, 0.022F, 0.002F, 0.96F, 0.98F, 1.0F, a, 0.0F);
      }
   }

   private static void renderOrganicWinnerRibbons(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 camPos,
      Vec3 winnerPos,
      Vec3 dir,
      Vec3 right,
      float t,
      float alpha,
      float[] auraRgb
   ) {
      List<TrailSample> samples = new ArrayList<>(TRAIL_SAMPLES);
      int n = samples.size();

      // 1) 6 cintas organicas multi-capa siguiendo el historial muestreado del caballo #1 + turbulencia sinusoidal
      for (int sIdx = 0; sIdx < STRAND_ORIGINS.length; sIdx++) {
         double[] originOff = STRAND_ORIGINS[sIdx];
         double sideSign = originOff[0] < 0.0 ? -1.0 : 1.0;
         boolean whiteStart = (sIdx % 2 == 0);

         int steps = n >= 4 ? n : 14;
         Vec3 prevPt = null;
         float prevW = 0.075F;
         float prevA = alpha * 0.92F;
         float prevR = whiteStart ? 1.0F : auraRgb[0];
         float prevG = whiteStart ? 1.0F : auraRgb[1];
         float prevB = whiteStart ? 1.0F : auraRgb[2];

         for (int k = 0; k < steps; k++) {
            float u = (float)k / (float)Math.max(1, steps - 1);
            Vec3 basePos;
            if (n >= 4) {
               TrailSample sample = samples.get(k);
               basePos = sample.pos();
            } else {
               basePos = winnerPos.subtract(dir.scale((double)u * 10.5));
            }

            double waveSide = sideSign * (double)u * 0.92
               + Math.sin((double)(u * 7.2F - t * 14.0F + sIdx * 1.4F)) * (0.28 * (double)u + 0.04)
               + Math.sin((double)(u * 11.4F - t * 9.5F + sIdx * 2.1F)) * (0.10 * (double)u);
            double waveUp = Math.cos((double)(u * 5.8F - t * 11.0F + sIdx * 0.9F)) * (0.22 * (double)u)
               + (double)(u * u) * 0.36;

            Vec3 pt = basePos
               .add(right.scale(originOff[0] + waveSide))
               .add(dir.scale(originOff[2]))
               .add(0.0, originOff[1] + waveUp, 0.0);

            float width = Mth.lerp(u, 0.075F, 0.005F);
            float env = smoothStep(u / 0.14F) * (1.0F - u);
            float segAlpha = alpha * Mth.clamp(env * 1.25F, 0.0F, 0.95F);
            float r = whiteStart ? Mth.lerp(u, 1.0F, auraRgb[0]) : Mth.lerp(u, auraRgb[0], 0.95F);
            float g = whiteStart ? Mth.lerp(u, 1.0F, auraRgb[1]) : Mth.lerp(u, auraRgb[1], 0.98F);
            float b = whiteStart ? Mth.lerp(u, 1.0F, auraRgb[2]) : Mth.lerp(u, auraRgb[2], 1.0F);

            if (prevPt != null && pt.distanceToSqr(camPos) > 1.69 && prevPt.distanceToSqr(camPos) > 1.69) {
               Vec3 camN = safeVecNorm(camPos.subtract(pt), new Vec3(0.0, 1.0, 0.0));
               drawTaperedWindSegment(pose, buf, prevPt, pt, camN, prevW, width, prevR, prevG, prevB, prevA, segAlpha);
            }
            prevPt = pt;
            prevW = width;
            prevA = segAlpha;
            prevR = r;
            prevG = g;
            prevB = b;
         }
      }

      // 2) 3 arcos parabolicos de ruptura aerodinamica abriendo el aire frente al pecho del #1
      for (int arc = 0; arc < 3; arc++) {
         double forwardLead = 1.28 - (double)arc * 0.42;
         double arcHeight = 0.84 + (double)arc * 0.42;
         double arcSpread = 1.38 + (double)arc * 0.34;
         float pulse = 0.78F + 0.22F * Mth.sin(t * 8.4F - arc * 1.1F);
         int arcSegs = 12;
         Vec3 prevPt = null;
         for (int k = 0; k <= arcSegs; k++) {
            float s = -1.0F + 2.0F * ((float)k / (float)arcSegs);
            float edgeFade = 1.0F - s * s;
            Vec3 pt = winnerPos
               .add(dir.scale(forwardLead - (double)(s * s) * 2.15))
               .add(right.scale((double)s * arcSpread))
               .add(0.0, arcHeight - (double)(s * s) * 0.25 + 0.06 * Math.sin((double)(t * 8.0F + k)), 0.0);
            if (prevPt != null && pt.distanceToSqr(camPos) > 1.8 && prevPt.distanceToSqr(camPos) > 1.8) {
               Vec3 camN = safeVecNorm(camPos.subtract(pt), new Vec3(0.0, 1.0, 0.0));
               float a = alpha * pulse * Mth.clamp(edgeFade * 1.25F, 0.0F, 0.86F);
               float r = Mth.lerp(0.5F, 1.0F, auraRgb[0]);
               float g = Mth.lerp(0.5F, 1.0F, auraRgb[1]);
               float b = Mth.lerp(0.5F, 1.0F, auraRgb[2]);
               drawTaperedWindSegment(pose, buf, prevPt, pt, camN, 0.030F, 0.030F, r, g, b, a, a);
            }
            prevPt = pt;
         }
      }
   }

   private static void drawTaperedWindSegment(
      Matrix4f pose,
      VertexConsumer buf,
      Vec3 start,
      Vec3 end,
      Vec3 planeNormal,
      float startHalfW,
      float endHalfW,
      float r,
      float g,
      float b,
      float aStart,
      float aEnd
   ) {
      Vec3 tangent = end.subtract(start);
      if (tangent.lengthSqr() < 1.0E-8) {
         return;
      }
      tangent = tangent.normalize();
      Vec3 side = planeNormal.cross(tangent);
      if (side.lengthSqr() < 1.0E-8) {
         return;
      }
      side = side.normalize();
      Vec3 s0 = side.scale(startHalfW);
      Vec3 s1 = side.scale(endHalfW);

      Vec3 p0 = start.add(s0);
      Vec3 p1 = end.add(s1);
      Vec3 p2 = end.subtract(s1);
      Vec3 p3 = start.subtract(s0);

      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, aStart).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, aStart).endVertex();

      buf.vertex(pose, (float)p3.x, (float)p3.y, (float)p3.z).color(r, g, b, aStart).endVertex();
      buf.vertex(pose, (float)p2.x, (float)p2.y, (float)p2.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p1.x, (float)p1.y, (float)p1.z).color(r, g, b, aEnd).endVertex();
      buf.vertex(pose, (float)p0.x, (float)p0.y, (float)p0.z).color(r, g, b, aStart).endVertex();
   }

   private static Vec3 safeVecNorm(Vec3 v, Vec3 fallback) {
      return v != null && v.lengthSqr() > 1.0E-6 ? v.normalize() : fallback;
   }

   private static float smoothStep(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }
}

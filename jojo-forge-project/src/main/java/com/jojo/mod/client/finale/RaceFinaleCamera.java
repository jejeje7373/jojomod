package com.jojo.mod.client.finale;

import com.jojo.mod.cinematic.RaceFinaleSpline;
import com.jojo.mod.mixin.client.CameraPositionInvoker;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;

/**
 * Camara cinematografica multi-corte sincronizada al milisegundo con audioElapsedSeconds
 * para el tramo final de la Steel Ball Run (0:00 -> 3:49).
 * En primeros planos enfoca estrictamente los ojos del jinete desde angulo 3/4 lateral-frontal
 * para que la cabeza del caballo nunca tape al corredor.
 */
public final class RaceFinaleCamera {
   private static CameraType savedCameraType = null;
   private static boolean wasActive = false;

   private RaceFinaleCamera() {
   }

   public static boolean handleCameraAngles(ComputeCameraAngles event, Minecraft mc, float partialTick) {
      if (!RaceFinaleClientDirector.isActive() || mc.level == null || mc.player == null) {
         if (wasActive) {
            restoreCameraType(mc);
         }
         return false;
      }

      if (!wasActive) {
         wasActive = true;
         savedCameraType = mc.options.getCameraType();
         if (savedCameraType != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      } else if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      }

      float t = RaceFinaleClientDirector.getAudioElapsedSeconds();
      RaceFinaleActorPool pool = RaceFinaleClientDirector.getActorPool();
      int winnerSlot = RaceFinaleClientDirector.getWinnerSlot();
      int rival1 = (winnerSlot + 1) % RaceFinaleActorPool.SLOT_COUNT;
      int rival2 = (winnerSlot + 2) % RaceFinaleActorPool.SLOT_COUNT;

      Vec3 dir = pool.getPackForwardDir();
      Vec3 right = pool.getPackRightDir();
      Vec3 wDir = pool.getForwardDir(winnerSlot);
      Vec3 wRight = pool.getRightDir(winnerSlot);
      Vec3 winnerPos = pool.getInterpolatedPos(winnerSlot, partialTick);
      Vec3 winnerEye = pool.getRiderEyePos(winnerSlot, partialTick);
      Vec3 packPos = pool.getPackCenter(partialTick, -1);
      RaceFinaleSpline spline = RaceFinaleClientDirector.getSpline();
      Vec3 finishPos = spline != null ? spline.getFinishPos() : RaceFinaleClientDirector.getFinishPos();
      Vec3 finishDir = spline != null ? spline.sampleByProgress(1.0).forwardDir() : wDir;
      Vec3 finishRight = spline != null ? spline.getFinishRightDir() : wRight;

      ShotResult shot;
      if (t < 46.0F) {
         // 1) 0:00 - 0:46: Arranque del tramo final (planos generales laterales y ras de cascos)
         shot = buildOpeningPackTrackingShot(packPos, dir, right, t);
      } else if (t < 78.0F) {
         // 2) 0:46 - 1:18: Ritmo y adelantamientos intercalando primeros planos 3/4 de rostros
         float sub = t - 46.0F;
         int cut = Mth.clamp((int)(sub / 4.0F), 0, 7);
         float localU = smoothStep((sub - cut * 4.0F) / 4.0F);
         if (cut == 0 || cut == 4) {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 4.6, -2.4))).add(right.scale(cut == 0 ? 7.2 : -7.0)).add(0.0, 1.85, 0.0);
            shot = new ShotResult(cam, packPos.add(dir.scale(1.4)).add(0.0, 2.0, 0.0), 0.0F);
         } else if (cut == 2 || cut == 6) {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 5.8, 3.8))).add(right.scale(cut == 2 ? -3.8 : 3.8)).add(0.0, 0.45, 0.0);
            shot = new ShotResult(cam, packPos.add(0.0, 1.35, 0.0), cut == 2 ? -3.5F : 3.5F);
         } else {
            int[] faceOrder = {0, 3, 4, 5, 1, 2};
            int faceIdx = (cut == 1) ? 0 : (cut == 3 ? 1 : (cut == 5 ? 2 : 3));
            float sign = (cut % 2 == 0) ? 1.0F : -1.0F;
            double fwd = Mth.lerp(localU, 1.56, 1.46);
            shot = faceCloseUpShot(pool, faceOrder[faceIdx], sign, fwd, 1.12, 0.0F, t, false, partialTick);
         }
      } else if (t < 130.0F) {
         // 3) 1:18 - 2:09: Riff pesado y maxima tension — cortes rapidos 2.6s, micro-temblor y roll 5-8 deg
         float sub = t - 78.0F;
         int cut = Mth.clamp((int)(sub / 2.6F), 0, 19);
         float localU = smoothStep((sub - cut * 2.6F) / 2.6F);
         float roll = (cut % 2 == 0) ? 6.2F : -6.6F;
         int slot = cut % RaceFinaleActorPool.SLOT_COUNT;
         float sign = (cut % 2 == 0) ? 1.0F : -1.0F;
         if (cut % 3 == 0) {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 5.2, 3.6))).add(right.scale(sign * 3.6)).add(0.0, 0.46, 0.0);
            shot = addMicroTremor(new ShotResult(cam, packPos.add(0.0, 1.45, 0.0), roll), t, 0.042);
         } else if (cut % 3 == 1) {
            double fwd = Mth.lerp(localU, 1.55, 1.45);
            shot = addMicroTremor(faceCloseUpShot(pool, slot, sign, fwd, 1.08, roll, t, true, partialTick), t, 0.032);
         } else {
            Vec3 cam = packPos.subtract(dir.scale(4.6)).add(right.scale(sign * 2.8)).add(0.0, 1.75, 0.0);
            shot = addMicroTremor(new ShotResult(cam, packPos.add(dir.scale(2.5)).add(0.0, 1.9, 0.0), roll * 0.85F), t, 0.038);
         }
      } else if (t < 135.0F) {
         // 4) 2:10 - 2:15: Frenado / caida del audio — slow-motion con zoom-in 3/4 a la cara del 1er lugar
         float u = smoothStep((t - 130.0F) / 5.0F);
         double fwd = Mth.lerp(u, 1.62, 1.46);
         double side = Mth.lerp(u, 1.18, 1.04);
         shot = faceCloseUpShot(pool, winnerSlot, 1.0F, fwd, side, 0.0F, t, false, partialTick);
      } else if (t < 148.0F) {
         // 5) 2:15 - 2:28: Piano suave — cortes lentos 3/4 en camara lenta a los ojos/rostros (6 corredores)
         int[] pianoOrder = {0, 3, 4, 5, 1, 2};
         float perCut = 13.0F / 6.0F;
         int seg = Mth.clamp((int)((t - 135.0F) / perCut), 0, pianoOrder.length - 1);
         float localU = smoothStep(((t - 135.0F) - seg * perCut) / perCut);
         float sign = (seg % 2 == 0) ? -1.0F : 1.0F;
         double fwd = Mth.lerp(localU, 1.54, 1.46);
         shot = faceCloseUpShot(pool, pianoOrder[seg], sign, fwd, 1.12, 0.0F, t, false, partialTick);
      } else if (t < 170.0F) {
         // 6) 2:28 - 2:49: Crescendo orquestal — velocidad normal, planos epicos siguiendo al peloton hacia la meta
         float sub = t - 148.0F;
         int seg = Mth.clamp((int)(sub / 5.5F), 0, 3);
         float localU = smoothStep((sub - seg * 5.5F) / 5.5F);
         if (seg == 0) {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 6.4, -2.0))).add(right.scale(7.4)).add(0.0, 1.95, 0.0);
            shot = new ShotResult(cam, packPos.add(dir.scale(1.5)).add(0.0, 2.05, 0.0), 0.0F);
         } else if (seg == 1) {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 5.8, 3.8))).subtract(right.scale(3.6)).add(0.0, 0.48, 0.0);
            shot = new ShotResult(cam, packPos.add(0.0, 1.35, 0.0), -3.2F);
         } else if (seg == 2) {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 8.2, 5.2))).add(right.scale(Mth.lerp(localU, -2.6, 3.8))).add(0.0, 1.85, 0.0);
            shot = new ShotResult(cam, packPos.add(0.0, 2.0, 0.0), 0.0F);
         } else {
            Vec3 cam = packPos.subtract(dir.scale(Mth.lerp(localU, 6.8, 4.4))).add(right.scale(Mth.lerp(localU, 3.0, -2.6))).add(0.0, 0.72, 0.0);
            shot = new ShotResult(cam, packPos.add(dir.scale(3.2)).add(0.0, 1.55, 0.0), 3.0F);
         }
      } else if (t < 192.0F) {
         // 7) 2:50 - 3:12: Hit-stop en 2:50 exacto + cortes dinamicos de esfuerzo maximo JoJo
         if (t < 170.45F) {
            shot = addMicroTremor(faceCloseUpShot(pool, winnerSlot, 1.0F, 1.54, 1.12, 7.5F, t, true, partialTick), t, 0.055);
         } else {
            float sub = t - 170.45F;
            int cut = Mth.clamp((int)(sub / 2.70F), 0, 7);
            float localU = smoothStep((sub - cut * 2.70F) / 2.70F);
            float roll = (cut % 2 == 0) ? -6.2F : 6.0F;
            float sign = (cut % 2 == 0) ? 1.0F : -1.0F;
            if (cut % 3 == 0) {
               Vec3 cam = packPos.add(dir.scale(5.4)).add(right.scale(Mth.lerp(localU, -3.4, 3.4))).add(0.0, 1.85, 0.0);
               shot = addMicroTremor(new ShotResult(cam, packPos.add(0.0, 2.05, 0.0), roll), t, 0.04);
            } else if (cut % 3 == 1) {
               Vec3 cam = packPos.add(dir.scale(Mth.lerp(localU, 4.8, 3.4))).add(right.scale(sign * 3.6)).add(0.0, 0.45, 0.0);
               shot = addMicroTremor(new ShotResult(cam, packPos.add(0.0, 1.35, 0.0), roll), t, 0.04);
            } else {
               int[] heroSlots = {0, 1, 2, 3, 4, 5};
               int targetSlot = heroSlots[(winnerSlot + cut) % heroSlots.length];
               double fwd = Mth.lerp(localU, 1.54, 1.45);
               shot = addMicroTremor(faceCloseUpShot(pool, targetSlot, sign, fwd, 1.06, roll, t, true, partialTick), t, 0.036);
            }
         }
      } else if (t < 200.0F) {
         // 8) 3:12 - 3:19: Cortes rapidos (~1.5s) a las caras esforzandose de los 3 primeros lugares cabeza a cabeza
         float sub = t - 192.0F;
         int cut = Mth.clamp((int)(sub / 1.50F), 0, 5);
         float localU = smoothStep((sub - cut * 1.50F) / 1.50F);
         int[] top3 = {winnerSlot, rival1, rival2, winnerSlot, rival1, winnerSlot};
         int slot = top3[cut];
         float sign = (cut % 2 == 0) ? 1.0F : -1.0F;
         float roll = (cut % 2 == 0) ? 6.4F : -6.6F;
         double fwd = Mth.lerp(localU, 1.54, 1.45);
         shot = addMicroTremor(faceCloseUpShot(pool, slot, sign, fwd, 1.04, roll, t, true, partialTick), t, 0.042);
      } else if (t < 208.0F) {
         // 9a) 3:20 - 3:28: Estallido del coro — acelera winnerId con estela organica
         float u = smoothStep((t - 200.0F) / 8.0F);
         Vec3 cam = winnerPos.add(wDir.scale(Mth.lerp(u, 2.8, 4.4))).add(wRight.scale(Mth.lerp(u, 3.0, -2.8))).add(0.0, Mth.lerp(u, 1.75, 1.35), 0.0);
         shot = addMicroTremor(new ShotResult(cam, winnerEye, Mth.lerp(u, -5.5F, 2.5F)), t, 0.036);
      } else if (t < 221.0F) {
         // 9b) 3:28 - 3:41: Rebase a gran velocidad con camara baja persiguiendo a winnerId
         float sub = t - 208.0F;
         if (sub < 6.5F) {
            float u = smoothStep(sub / 6.5F);
            Vec3 cam = winnerPos.subtract(wDir.scale(Mth.lerp(u, 4.2, 5.4))).add(wRight.scale(Mth.lerp(u, -2.2, 2.4))).add(0.0, Mth.lerp(u, 0.72, 1.05), 0.0);
            shot = addMicroTremor(new ShotResult(cam, winnerEye.add(wDir.scale(1.6)), -4.8F), t, 0.038);
         } else {
            float u = smoothStep((sub - 6.5F) / 6.5F);
            Vec3 cam = winnerPos.add(wDir.scale(Mth.lerp(u, 4.0, 3.4))).add(wRight.scale(Mth.lerp(u, 3.0, -2.4))).add(0.0, 0.98, 0.0);
            shot = addMicroTremor(new ShotResult(cam, winnerEye, 4.2F), t, 0.035);
         }
      } else if (t < 224.0F) {
         // 9c) 3:41 - 3:44: Angulo bajo junto al arco de la Meta recibiendo al ganador
         float u = smoothStep((t - 221.0F) / 3.0F);
         Vec3 cam = finishPos.subtract(finishDir.scale(Mth.lerp(u, 6.2, 1.0))).add(finishRight.scale(Mth.lerp(u, 3.8, 2.8))).add(0.0, 1.02, 0.0);
         shot = new ShotResult(cam, winnerEye, -2.5F);
      } else if (t < 227.0F) {
         // 9d) 3:44 - 3:47: Slow-motion visual cruzando la linea de meta en 1er lugar
         float u = smoothStep((t - 224.0F) / 3.0F);
         Vec3 cam = finishPos.add(finishDir.scale(Mth.lerp(u, 2.2, 5.0))).add(finishRight.scale(Mth.lerp(u, 4.2, 3.4))).add(0.0, Mth.lerp(u, 1.65, 2.35), 0.0);
         shot = new ShotResult(cam, winnerEye, 0.0F);
      } else {
         // 10) 3:47 - 3:49: Cierre heroico antes de restaurar control
         float u = smoothStep((t - 227.0F) / 2.0F);
         Vec3 cam = winnerPos.add(wDir.scale(5.4)).add(wRight.scale(Mth.lerp(u, 3.4, 5.2))).add(0.0, Mth.lerp(u, 2.35, 2.95), 0.0);
         shot = new ShotResult(cam, winnerEye, 0.0F);
      }

      Vec3 safePos = ensureAboveGround(mc.level, shot.pos, 0.95);
      double dx = shot.look.x - safePos.x;
      double dy = shot.look.y - safePos.y;
      double dz = shot.look.z - safePos.z;
      double horiz = Math.sqrt(dx * dx + dz * dz);
      float yaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
      float pitch = (float)(-(Mth.atan2(dy, Math.max(1.0E-4, horiz)) * (180.0 / Math.PI)));

      ((CameraPositionInvoker)event.getCamera()).jojo$setPosition(safePos);
      event.setYaw(yaw);
      event.setPitch(pitch);
      event.setRoll(shot.roll);
      return true;
   }

   public static boolean handleComputeFov(ComputeFov event, Minecraft mc) {
      if (!event.usedConfiguredFov() || !RaceFinaleClientDirector.isActive() || mc.level == null) {
         return false;
      }
      float t = RaceFinaleClientDirector.getAudioElapsedSeconds();
      double targetFov;
      if (t < 46.0F) {
         targetFov = 46.0;
      } else if (t < 78.0F) {
         int cut = Mth.clamp((int)((t - 46.0F) / 4.0F), 0, 7);
         targetFov = (cut % 2 == 0) ? 45.0 : 38.0;
      } else if (t < 130.0F) {
         int cut = Mth.clamp((int)((t - 78.0F) / 2.6F), 0, 19);
         targetFov = (cut % 3 == 1) ? 37.0 : 44.0;
      } else if (t < 135.0F) {
         // 2:10 - 2:15: Zoom-in dramatico hacia los ojos del 1er lugar
         targetFov = Mth.lerp(smoothStep((t - 130.0F) / 4.5F), 41.0, 35.0);
      } else if (t < 148.0F) {
         // 2:15 - 2:28: Piano suave — primer plano 3/4 con FOV 35-38
         targetFov = 36.0;
      } else if (t < 170.0F) {
         targetFov = (t >= 153.5F && t < 159.0F) ? 46.0 : 42.0;
      } else if (t < 170.45F) {
         // Golpe de FOV al 2:50 exacto
         targetFov = Mth.lerp(smoothStep((t - 170.0F) / 0.45F), 27.0, 40.0);
      } else if (t < 192.0F) {
         int cut = Mth.clamp((int)((t - 170.45F) / 2.70F), 0, 7);
         targetFov = (cut % 3 == 2) ? 37.0 : 40.0;
      } else if (t < 200.0F) {
         // 3:12 - 3:19: Primeros planos rapidos 3/4 (FOV 35-38)
         targetFov = 36.0;
      } else if (t < 208.0F) {
         targetFov = Mth.lerp(smoothStep((t - 200.0F) / 8.0F), 42.0, 36.0);
      } else if (t < 224.0F) {
         targetFov = 42.0;
      } else if (t < 227.0F) {
         targetFov = Mth.lerp(smoothStep((t - 224.0F) / 3.0F), 35.0, 38.0);
      } else {
         targetFov = Mth.lerp(smoothStep((t - 227.0F) / 2.0F), 38.0, event.getFOV());
      }
      event.setFOV(Math.max(15.0, targetFov));
      return true;
   }

   public static void forceRestore(Minecraft mc) {
      if (wasActive && mc != null) {
         restoreCameraType(mc);
      }
   }

   public static void restoreCameraType(Minecraft mc) {
      if (wasActive && savedCameraType != null && mc != null && mc.options != null) {
         mc.options.setCameraType(savedCameraType);
      }
      wasActive = false;
      savedCameraType = null;
   }

   private static ShotResult buildOpeningPackTrackingShot(Vec3 packPos, Vec3 dir, Vec3 right, float t) {
      int seg = Mth.clamp((int)(t / (46.0F / 6.0F)), 0, 5);
      float segLen = 46.0F / 6.0F;
      float u = smoothStep((t - seg * segLen) / segLen);
      return switch (seg) {
         case 0 -> {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(u, 11.5, 6.2))).add(right.scale(Mth.lerp(u, -3.5, 3.8))).add(0.0, Mth.lerp(u, 4.2, 1.9), 0.0);
            yield new ShotResult(cam, packPos.add(0.0, 1.95, 0.0), -3.5F);
         }
         case 1 -> {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(u, 4.2, -2.6))).add(right.scale(6.8)).add(0.0, 1.75, 0.0);
            yield new ShotResult(cam, packPos.add(dir.scale(1.5)).add(0.0, 1.95, 0.0), 0.0F);
         }
         case 2 -> {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(u, 5.6, 3.8))).subtract(right.scale(3.6)).add(0.0, 0.45, 0.0);
            yield new ShotResult(cam, packPos.add(0.0, 1.35, 0.0), -4.0F);
         }
         case 3 -> {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(u, -2.5, 4.4))).subtract(right.scale(6.8)).add(0.0, 1.85, 0.0);
            yield new ShotResult(cam, packPos.add(dir.scale(1.4)).add(0.0, 1.95, 0.0), 0.0F);
         }
         case 4 -> {
            Vec3 cam = packPos.add(dir.scale(Mth.lerp(u, 6.2, 4.0))).add(right.scale(3.8)).add(0.0, 0.48, 0.0);
            yield new ShotResult(cam, packPos.add(0.0, 1.30, 0.0), 4.0F);
         }
         default -> {
            Vec3 cam = packPos.subtract(dir.scale(Mth.lerp(u, 6.8, 4.6))).add(right.scale(Mth.lerp(u, -2.8, 3.0))).add(0.0, 1.85, 0.0);
            yield new ShotResult(cam, packPos.add(dir.scale(3.0)).add(0.0, 1.85, 0.0), 0.0F);
         }
      };
   }

   /**
    * Primer plano 3/4 lateral-frontal estricto mirando directo a los ojos del jinete (riderEye).
    * La camara se ubica a altura target.y + 0.05, adelantada forwardDist (~1.5) y desplazada
    * lateralmente sideDist (~1.05..1.20) para que la cabeza del caballo nunca cruce en medio.
    */
   private static ShotResult faceCloseUpShot(
      RaceFinaleActorPool pool,
      int slot,
      float sideSign,
      double forwardDist,
      double sideDist,
      float roll,
      float t,
      boolean tremor,
      float partialTick
   ) {
      Vec3 riderEye = pool.getRiderEyePos(slot, partialTick);
      Vec3 dir = pool.getForwardDir(slot);
      Vec3 right = pool.getRightDir(slot);
      Vec3 cam = riderEye
         .add(dir.scale(forwardDist))
         .add(right.scale((double)sideSign * sideDist))
         .add(0.0, 0.05, 0.0);
      ShotResult base = new ShotResult(cam, riderEye, roll);
      return tremor ? addMicroTremor(base, t, 0.024) : base;
   }

   private static ShotResult addMicroTremor(ShotResult in, float t, double amp) {
      double sx = Math.sin((double)(t * 37.0F)) * amp;
      double sy = Math.cos((double)(t * 43.0F)) * amp * 0.7;
      return new ShotResult(in.pos.add(sx, sy, 0.0), in.look, in.roll);
   }

   private static Vec3 ensureAboveGround(Level level, Vec3 pos, double clearance) {
      int topY = level.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(pos)).getY();
      double minY = (double)topY + clearance;
      return pos.y < minY ? new Vec3(pos.x, minY, pos.z) : pos;
   }

   private static float smoothStep(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private record ShotResult(Vec3 pos, Vec3 look, float roll) {
   }
}

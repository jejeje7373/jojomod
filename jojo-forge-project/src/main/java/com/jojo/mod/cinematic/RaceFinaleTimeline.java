package com.jojo.mod.cinematic;

import net.minecraft.util.Mth;

/**
 * Linea de tiempo exacta (0:00 -> 3:49 = 229.0s) sincronizada en milisegundos con
 * audioElapsedSeconds para el tramo final de la Steel Ball Run.
 */
public final class RaceFinaleTimeline {
   public static final float TOTAL_DURATION_SEC = 229.0F;
   public static final float DROP_SEC = 170.0F;
   public static final float CHORUS_SURGE_SEC = 200.0F;
   public static final float META_CROSS_SEC = 225.2F;
   public static final float CLOSE_START_SEC = 227.0F;
   public static final double TRACK_LENGTH = 1040.0;

   private static final double[] BASE_LANES = {-3.60, -2.16, -0.72, 0.72, 2.16, 3.60};

   private RaceFinaleTimeline() {
   }

   /** Factor de velocidad visual (slow-motion en 2:10-2:15, 2:15-2:28, hit-stop 2:50 y 3:44-3:47). */
   public static float getVisualTimeScale(float t) {
      if (t >= 130.0F && t < 135.0F) {
         return 0.25F;
      }
      if (t >= 135.0F && t < 148.0F) {
         return 0.48F;
      }
      if (t >= 170.0F && t < 170.35F) {
         return 0.08F;
      }
      if (t >= 224.0F && t < 227.0F) {
         return 0.22F;
      }
      return 1.0F;
   }

   public static boolean isEffortMode(float t) {
      return t >= DROP_SEC && t < 227.2F;
   }

   public static boolean isWinnerSurging(float t) {
      return t >= CHORUS_SURGE_SEC && t < 227.0F;
   }

   public static double computeTrackDistance(int slot, int winnerSlot, float tSec) {
      return computeSplineDistance(slot, winnerSlot, tSec, TRACK_LENGTH);
   }

   /**
    * Mapea el tiempo sincronizado del audio [0.0..229.0s] al progreso [0.0..1.0]
    * multiplicado por la longitud real de la spline Catmull-Rom calculada por A*.
    */
   public static double computeSplineDistance(int slot, int winnerSlot, float tSec, double splineLength) {
      double len = Math.max(24.0, splineLength);
      double t = Mth.clamp(tSec, 0.0F, TOTAL_DURATION_SEC);
      double baseProgress;

      if (t < 46.0) {
         // 0:00 - 0:46: arranque del tramo final
         baseProgress = (t / 46.0) * 0.18;
      } else if (t < 78.0) {
         // 0:46 - 1:18: ritmo y adelantamientos
         baseProgress = 0.18 + ((t - 46.0) / 32.0) * 0.13;
      } else if (t < 130.0) {
         // 1:18 - 2:09: riff pesado y maxima tension
         baseProgress = 0.31 + ((t - 78.0) / 52.0) * 0.23;
      } else if (t < 135.0) {
         // 2:10 - 2:15: frenado slow-motion
         baseProgress = 0.54 + ((t - 130.0) / 5.0) * 0.01;
      } else if (t < 148.0) {
         // 2:15 - 2:28: piano suave
         baseProgress = 0.55 + ((t - 135.0) / 13.0) * 0.035;
      } else if (t < 170.0) {
         // 2:28 - 2:49: crescendo orquestal
         baseProgress = 0.585 + ((t - 148.0) / 22.0) * 0.095;
      } else if (t < 200.0) {
         // 2:50 - 3:19: inicio del climax JoJo
         baseProgress = 0.68 + ((t - 170.0) / 30.0) * 0.15;
      } else if (t < 225.2) {
         // 3:20 - 3:45.2: estallido del coro hasta cruzar la Meta (progress = 1.0)
         double u = (t - 200.0) / 25.2;
         if (slot == winnerSlot) {
            double expo = u <= 0.0001 ? 0.0 : Math.pow(2.0, 7.2 * (u - 1.0));
            double blend = 0.62 * expo + 0.38 * (u * u);
            return (0.83 + blend * 0.17) * len;
         }
         double rivalProgress = 0.83 + u * 0.06;
         double swapBlocks = Math.sin(t * 1.15 + slot * 1.9) * 1.5 * (1.0 - 0.5 * u) * Math.min(1.0, len / 120.0);
         return Math.max(0.0, rivalProgress * len + swapBlocks);
      } else {
         // 3:45.2 - 3:49: desaceleracion triunfal tras cruzar la meta
         double v = (t - 225.2) / 3.8;
         double glide = 1.0 - Math.pow(1.0 - Math.min(1.0, v), 2.0);
         double glideDist = Math.min(14.0, len * 0.07);
         if (slot == winnerSlot) {
            return len + glide * glideDist;
         }
         return 0.89 * len + (slot % 3) * -1.1 + glide * (glideDist * 0.9);
      }

      double scale = Math.min(1.0, len / 120.0);
      double rivalryAmp = (t < 46.0 ? 2.4 : (t < 78.0 ? 3.1 : (t < 170.0 ? 3.8 : 2.0))) * scale;
      double offset = Math.sin(t * 0.42 + slot * 1.28) * rivalryAmp + Math.cos(t * 0.85 + slot * 2.15) * (rivalryAmp * 0.45);
      double winnerLeadBias = ((slot == winnerSlot) ? (t >= 130.0 && t < 135.0 ? 1.8 : 0.9) : -((slot % 3) * 0.38)) * scale;
      if (t >= 197.0) {
         double taper = 1.0 - Mth.clamp((float)((t - 197.0) / 3.0), 0.0F, 1.0F);
         offset *= taper;
         winnerLeadBias *= taper;
      }
      return Math.max(0.0, baseProgress * len + offset + winnerLeadBias);
   }

   public static double computeLaneOffset(int slot, int winnerSlot, float tSec) {
      int idx = Mth.clamp(slot, 0, BASE_LANES.length - 1);
      double base = BASE_LANES[idx];
      double t = Mth.clamp(tSec, 0.0F, TOTAL_DURATION_SEC);
      double weave = 0.0;
      if (t >= 46.0 && t < 200.0) {
         weave = Math.sin(t * 0.72 + idx * 1.7) * 0.52;
      }
      if (idx == winnerSlot && t >= 200.0) {
         double u = Mth.clamp((float)((t - 200.0) / 16.0), 0.0F, 1.0F);
         double ease = u * u * (3.0 - 2.0 * u);
         return Mth.lerp(ease, base + weave, 0.0);
      }
      return base + weave;
   }

   /** Velocidad lateral (bloques/seg) para calcular inclinacion/banking del caballo al cambiar carril. */
   public static float computeLaneBankDegrees(int slot, int winnerSlot, float tSec) {
      float dt = 0.05F;
      double l0 = computeLaneOffset(slot, winnerSlot, Math.max(0.0F, tSec - dt));
      double l1 = computeLaneOffset(slot, winnerSlot, Math.min(TOTAL_DURATION_SEC, tSec + dt));
      double lateralVel = (l1 - l0) / (dt * 2.0);
      return Mth.clamp((float)(lateralVel * 6.5), -11.0F, 11.0F);
   }
}

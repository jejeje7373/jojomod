package com.blockclover.client.light;

public final class AdaptiveSightRules {
   public static final int MIN_PERCENT = 0;
   public static final int MAX_PERCENT = 100;
   public static final int STEP_PERCENT = 5;
   public static final int DEFAULT_PERCENT = 70;
   public static final double MAX_STRENGTH = 1.35;
   public static final double POST_MAX_STRENGTH = 1.6;
   public static final double ILLUM_DARK = 0.08;
   public static final double ILLUM_BRIGHT = 0.62;
   public static final double BLOCK_LIGHT_WEIGHT = 0.4;
   public static final double BOSS_DARKENING_WEIGHT = 0.45;
   public static final double TAU_DARKEN_SEC = 1.4;
   public static final double TAU_BRIGHTEN_SEC = 0.75;
   public static final double SNAP_ZERO_THRESHOLD = 5.0E-4;
   public static final AdaptiveSightRules.FogCurve PACK_FOG = new AdaptiveSightRules.FogCurve(0.8, 0.15, 0.8, 0.145);
   public static final AdaptiveSightRules.CurveParams POST = new AdaptiveSightRules.CurveParams(0.74, 0.3, 0.55, 0.54, 0.86, 0.0, 60.0);
   public static final AdaptiveSightRules.CurveParams LIGHTMAP = new AdaptiveSightRules.CurveParams(0.64, 0.035, 0.9, 0.76, 0.96, 0.08, 110.0);

   public static float farRange(int chunks) {
      return Math.min(96, Math.max(1, chunks) * 12);
   }

   private AdaptiveSightRules() {
   }

   public static double clamp(double x, double lo, double hi) {
      return x < lo ? lo : (x > hi ? hi : x);
   }

   public static double smoothstep(double edge0, double edge1, double x) {
      double t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   public static double strengthFromPercent(int percent) {
      return strengthFromPercent(percent, 1.35);
   }

   public static double postStrengthFromPercent(int percent) {
      return strengthFromPercent(percent, 1.6);
   }

   private static double strengthFromPercent(int percent, double maxStrength) {
      double p = clamp(percent, 0.0, 100.0) / 100.0;
      if (p <= 0.0) {
         return 0.0;
      } else {
         double def = 0.7;
         return p <= def ? p / def : 1.0 + (p - def) / (1.0 - def) * (maxStrength - 1.0);
      }
   }

   public static double computeDarknessTarget(AdaptiveSightRules.SensorInput input) {
      double skyIllum = clamp(input.localSkyLight() / 15.0, 0.0, 1.0) * clamp(input.skyFactor(), 0.0, 1.0);
      double blockIllum = clamp(input.localBlockLight() / 15.0, 0.0, 1.0) * 0.4;
      double boss = clamp(input.bossDarkening(), 0.0, 1.0);
      double ambientIllum = Math.max(skyIllum, blockIllum) * (1.0 - 0.45 * boss);
      double target = smoothstep(0.62, 0.08, ambientIllum);
      double effectGuard = (1.0 - clamp(input.vanillaNightVision(), 0.0, 1.0)) * (1.0 - clamp(input.vanillaDarkness(), 0.0, 1.0));
      return clamp(target * effectGuard, 0.0, 1.0);
   }

   public static double stepAdaptation(double current, double target, double dtSeconds) {
      double cur = clamp(current, 0.0, 1.0);
      double tgt = clamp(target, 0.0, 1.0);
      double dt = Math.max(0.0, dtSeconds);
      if (dt == 0.0) {
         return cur;
      } else {
         double tau = tgt > cur ? 1.4 : 0.75;
         double alpha = 1.0 - Math.exp(-dt / tau);
         double next = cur + (tgt - cur) * alpha;
         return tgt == 0.0 && next < 5.0E-4 ? 0.0 : clamp(next, 0.0, 1.0);
      }
   }

   public static double[] applyDarkEndCurve(double r, double g, double b, double weight, AdaptiveSightRules.CurveParams params) {
      return applyDarkEndCurve(r, g, b, weight, params, 0.0);
   }

   private static double[] applyDarkEndCurve(double r, double g, double b, double weight, AdaptiveSightRules.CurveParams params, double distanceFraction) {
      double rr = clamp(r, 0.0, 1.0);
      double gg = clamp(g, 0.0, 1.0);
      double bb = clamp(b, 0.0, 1.0);
      if (weight <= 1.0E-5) {
         return new double[]{rr, gg, bb};
      } else {
         double lr = Math.pow(rr, 2.2);
         double lg = Math.pow(gg, 2.2);
         double lb = Math.pow(bb, 2.2);
         double y = 0.2126 * lr + 0.7152 * lg + 0.0722 * lb;
         if (y <= 1.0E-7) {
            return new double[]{rr, gg, bb};
         } else {
            double s = Math.pow(y, 0.45454545454545453);
            double u = clamp(s / params.knee(), 0.0, 1.0);
            if (u >= 1.0) {
               return new double[]{rr, gg, bb};
            } else {
               double maxSrgb = Math.max(rr, Math.max(gg, bb));
               double satGuard = 1.0 - smoothstep(params.satGuardLo(), params.satGuardHi(), maxSrgb);
               if (satGuard <= 1.0E-5) {
                  return new double[]{rr, gg, bb};
               } else {
                  if (params.equals(POST)) {
                     weight *= PACK_FOG.amount(s, distanceFraction);
                  }

                  double amp = weight * params.amp() * satGuard;
                  double oneMinusU = 1.0 - u;
                  double f = u + amp * u * oneMinusU * oneMinusU / (u + params.toe());
                  double sOut = f * params.knee();
                  if (sOut <= s + 1.0E-6) {
                     return new double[]{rr, gg, bb};
                  } else {
                     double yOut = Math.pow(sOut, 2.2);
                     double gain = Math.min(yOut / y, 1.0 + weight * params.maxGainPerUnit());
                     double or = lr * gain;
                     double og = lg * gain;
                     double ob = lb * gain;
                     double yScaled = y * gain;
                     double liftFrac = clamp((sOut - s) / Math.max(sOut, 1.0E-4), 0.0, 1.0);
                     double boost = 1.0 + params.satBoost() * liftFrac;
                     or = Math.max(0.0, yScaled + (or - yScaled) * boost);
                     og = Math.max(0.0, yScaled + (og - yScaled) * boost);
                     ob = Math.max(0.0, yScaled + (ob - yScaled) * boost);
                     double invGamma = 0.45454545454545453;
                     return new double[]{
                        clamp(Math.pow(or, invGamma), 0.0, 1.0), clamp(Math.pow(og, invGamma), 0.0, 1.0), clamp(Math.pow(ob, invGamma), 0.0, 1.0)
                     };
                  }
               }
            }
         }
      }
   }

   public static double[] applyAdaptivePost(double r, double g, double b, double weight) {
      return applyDarkEndCurve(r, g, b, weight, POST);
   }

   public static double[] applyAdaptivePost(double r, double g, double b, double weight, double distanceFraction) {
      return applyDarkEndCurve(r, g, b, weight, POST, distanceFraction);
   }

   public static double[] applyAdaptiveLightmap(double r, double g, double b, double weight) {
      return applyDarkEndCurve(r, g, b, weight, LIGHTMAP);
   }

   public static double[] evalVanillaLightmap(int blockLevelInt, int skyLevelInt, AdaptiveSightRules.LightmapInfo info) {
      double bl = clamp(blockLevelInt, 0.0, 15.0) / 15.0;
      double sl = clamp(skyLevelInt, 0.0, 15.0) / 15.0;
      double blockBrightness = bl / (4.0 - 3.0 * bl) * info.blockFactor();
      double skyBrightness = sl / (4.0 - 3.0 * sl) * info.skyFactor();
      double[] amb = info.ambientColor();
      double[] nvCol = info.nightVisionColor();
      double nvF = info.nightVisionFactor();
      double r = Math.max(amb[0], nvCol[0] * nvF);
      double g = Math.max(amb[1], nvCol[1] * nvF);
      double b = Math.max(amb[2], nvCol[2] * nvF);
      double[] skyC = info.skyLightColor();
      r += skyC[0] * skyBrightness;
      g += skyC[1] * skyBrightness;
      b += skyC[2] * skyBrightness;
      double d = 2.0 * bl - 1.0;
      double pm = 0.9 * (d * d);
      double[] tint = info.blockLightTint();
      r += (tint[0] * (1.0 - pm) + pm) * blockBrightness;
      g += (tint[1] * (1.0 - pm) + pm) * blockBrightness;
      b += (tint[2] * (1.0 - pm) + pm) * blockBrightness;
      double boss = info.bossDarkening();
      if (boss > 0.0) {
         r = r * (1.0 - boss) + r * 0.7 * boss;
         g = g * (1.0 - boss) + g * 0.6 * boss;
         b = b * (1.0 - boss) + b * 0.6 * boss;
      }

      double dark = info.darknessScale();
      r = clamp(r - dark, 0.0, 1.0);
      g = clamp(g - dark, 0.0, 1.0);
      b = clamp(b - dark, 0.0, 1.0);
      double maxComp = Math.max(r, Math.max(g, b));
      double bright = info.brightnessFactor();
      if (maxComp > 1.0E-6) {
         double inv = 1.0 - maxComp;
         double maxScaled = 1.0 - inv * inv * inv * inv;
         double scale = maxScaled / maxComp;
         r = r * (1.0 - bright) + r * scale * bright;
         g = g * (1.0 - bright) + g * scale * bright;
         b = b * (1.0 - bright) + b * scale * bright;
      }

      return new double[]{clamp(r, 0.0, 1.0), clamp(g, 0.0, 1.0), clamp(b, 0.0, 1.0)};
   }

   public static double[] evalAdaptiveLightmap(int blockLevelInt, int skyLevelInt, AdaptiveSightRules.LightmapInfo info, double weight) {
      double[] base = evalVanillaLightmap(blockLevelInt, skyLevelInt, info);
      return applyAdaptiveLightmap(base[0], base[1], base[2], weight);
   }

   public record CurveParams(double amp, double toe, double knee, double satGuardLo, double satGuardHi, double satBoost, double maxGainPerUnit) {
   }

   public record FogCurve(double nearFloor, double farFloor, double farPeak, double pivot) {
      double amount(double luminance, double distanceFraction) {
         double detail = AdaptiveSightRules.smoothstep(0.0, this.pivot, luminance);
         double near = this.nearFloor + (1.0 - this.nearFloor) * detail;
         double far = this.farFloor + (this.farPeak - this.farFloor) * detail;
         return near + (far - near) * AdaptiveSightRules.smoothstep(0.3333333333333333, 1.0, distanceFraction);
      }
   }

   public record LightmapInfo(
      double skyFactor,
      double blockFactor,
      double nightVisionFactor,
      double darknessScale,
      double bossDarkening,
      double brightnessFactor,
      double[] blockLightTint,
      double[] skyLightColor,
      double[] ambientColor,
      double[] nightVisionColor
   ) {
   }

   public record SensorInput(
      double skyFactor, double localSkyLight, double localBlockLight, double bossDarkening, double vanillaNightVision, double vanillaDarkness
   ) {
   }
}

package com.blockclover.combat;

import org.joml.Vector3f;

public final class EatingPoseRules {
   public static final double RAISE_START_SECONDS = 1.0;
   public static final double FAST_RAISE_START_SECONDS = 1.15;
   public static final double EAT_HOLD_SECONDS = 1.6;
   public static final double DRINK_HOLD_END_SECONDS = 2.73;
   public static final double LOWER_START_SECONDS = 5.43;

   private EatingPoseRules() {
   }

   public static EatingPoseRules.Sample sample(double elapsedSeconds, double durationSeconds, boolean drink) {
      if (!(durationSeconds <= 0.0) && !(elapsedSeconds < 0.0) && !(elapsedSeconds >= durationSeconds)) {
         double fadeIn = Math.min(0.22, durationSeconds * 0.22);
         double fadeOut = Math.min(0.28, durationSeconds * 0.24);
         double remaining = durationSeconds - elapsedSeconds;
         float weight = smoothstep(elapsedSeconds / fadeIn) * smoothstep(remaining / fadeOut);
         if (weight <= 0.001F) {
            return EatingPoseRules.Sample.NONE;
         } else {
            double start = durationSeconds < 1.0 ? 1.15 : 1.0;
            double mouthRampStart = Math.min(0.14, durationSeconds * 0.14);
            double mouthRampEnd = Math.min(0.46, durationSeconds * 0.42);
            float mouthIn = smoothstep((elapsedSeconds - mouthRampStart) / Math.max(0.05, mouthRampEnd - mouthRampStart));
            float mouthOut = smoothstep(remaining / Math.max(0.08, fadeOut + 0.06));
            float mouthWeight = mouthIn * mouthOut;
            float bitePulse = 0.0F;
            double clipSeconds;
            float headPitch;
            float forearmRoll;
            if (drink) {
               if (remaining < fadeOut) {
                  clipSeconds = 5.43 + (fadeOut - remaining);
               } else {
                  clipSeconds = Math.min(2.73, start + elapsedSeconds);
               }

               headPitch = (float)Math.toRadians(16.0) * mouthWeight * weight;
               forearmRoll = (float)Math.toRadians(16.0) * mouthWeight * weight;
            } else {
               if (remaining < fadeOut) {
                  clipSeconds = 5.43 + (fadeOut - remaining);
               } else {
                  clipSeconds = Math.min(1.6, start + elapsedSeconds);
               }

               double holdStart = mouthRampEnd * 0.85;
               double holdEnd = Math.max(holdStart + 0.2, durationSeconds - fadeOut);
               if (elapsedSeconds > holdStart && elapsedSeconds < holdEnd) {
                  double span = holdEnd - holdStart;
                  int bites = Math.max(2, (int)Math.round(span / 0.3));
                  double phase = (elapsedSeconds - holdStart) / span * bites;
                  double wave = Math.sin(Math.PI * (phase - Math.floor(phase)));
                  bitePulse = (float)(wave * wave) * mouthWeight;
               }

               headPitch = (float)Math.toRadians(-5.5) * bitePulse * weight;
               forearmRoll = (float)Math.toRadians(10.0) * bitePulse * weight;
            }

            return new EatingPoseRules.Sample(clipSeconds, weight, mouthWeight, bitePulse, headPitch, forearmRoll);
         }
      } else {
         return EatingPoseRules.Sample.NONE;
      }
   }

   public static Vector3f mouthTarget(boolean leftHand, boolean drink, float bitePulse, Vector3f out) {
      float side = leftHand ? -1.0F : 1.0F;
      if (drink) {
         return out.set(side * 2.0F, 24.4F, -5.8F);
      } else {
         float b = Math.clamp(bitePulse, 0.0F, 1.0F);
         return out.set(side * (2.3F + -0.5999999F * b), 23.8F + 0.5F * b, -6.2F + 0.5999999F * b);
      }
   }

   private static float smoothstep(double x) {
      float t = (float)Math.clamp(x, 0.0, 1.0);
      return t * t * (3.0F - 2.0F * t);
   }

   public record Sample(double clipSeconds, float weight, float mouthWeight, float bitePulse, float headPitchRadians, float forearmRollRadians) {
      public static final EatingPoseRules.Sample NONE = new EatingPoseRules.Sample(1.0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
   }
}

package com.blockclover.magic;

import org.jspecify.annotations.Nullable;

public final class RevchiReleasePoseMath {
   public static final double SOURCE_IMPACT = 25.0;
   public static final double SOURCE_DISSIPATE = 62.0;
   private static final double[] FP_PALM = new double[]{1.0, -10.0, 0.0};

   private RevchiReleasePoseMath() {
   }

   public static double releaseWeight(double age, double end) {
      double x = Math.max(0.0, Math.min(Math.min(age / 3.0, (end - age) / 6.0), 1.0));
      return x * x * (3.0 - 2.0 * x);
   }

   public static double pointSeconds(double age) {
      return (age + 2.0) / 20.0;
   }

   public static CloverClipCore.ArmPose releaseSleeve(double[] wrist) {
      double extension = Math.max(0.0, Math.min(1.0, (-wrist[2] - 2.0) / 13.0));
      double[] desired = new double[]{0.43 + wrist[0] * 0.012, -0.325 + (wrist[1] - 20.0) * 0.01, -0.85 - extension * 0.17};
      double[] rot = new double[]{-23.0 - 12.0 * extension, -36.0 + wrist[0] * 0.3, -12.0 + wrist[0] * 0.4};
      double[] m = CloverCastRigCore.fpArmMatrix(new CloverClipCore.ArmPose(rot, new double[]{0.0, 0.0, 0.0}));
      double[] origin = apply(m, FP_PALM);
      double[] pos = new double[]{desired[0] - origin[0], desired[1] - origin[1], desired[2] - origin[2]};
      return new CloverClipCore.ArmPose(rot, pos);
   }

   public static double[] apply(double[] m, double[] p) {
      return new double[]{
         m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12], m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13], m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14]
      };
   }

   public static RevchiReleasePoseMath.PrimaryClock primaryClock(double tick, double castTick, @Nullable Double endTick) {
      Double age = endTick != null ? Math.max(0.0, tick - endTick) : null;
      double at = Math.min(61.999, (endTick != null ? endTick : tick) - castTick);
      double stock = age != null && !(age <= 0.0) ? 62.0 + age : at;
      String phase = age == null ? "bound" : (age < 7.0 ? "fall" : "rust");
      return new RevchiReleasePoseMath.PrimaryClock(at, stock, age, phase);
   }

   public static double releasedBoneY(double initialY, double heldY, double fallingY, double age) {
      double drop = Math.max(0.0, heldY - fallingY);
      double y = Math.min(initialY, Math.max(0.8, initialY - drop));
      double settled = Math.max(0.0, Math.min(1.0, (age - 5.0) / 7.0));
      return y + (Math.min(0.8, y) - y) * settled;
   }

   public static double angleDelta(double fromRad, double toRad) {
      return StrictMath.atan2(StrictMath.sin(toRad - fromRad), StrictMath.cos(toRad - fromRad));
   }

   public static double frozenLashY(double frozenY, double feetY, double age) {
      return Math.min(frozenY, Math.max(feetY + 0.05, frozenY - 0.045 * age * age));
   }

   public static double frozenLashDissolve(double age) {
      return Math.max(0.0, Math.min(1.0, (age - 6.0) / 8.0));
   }

   public static RevchiReleasePoseMath.AudioMix skillAudioMix(
      @Nullable double[] cuePos, double cueGain, double cueHeight, @Nullable double[] camPos, @Nullable double[] camRight
   ) {
      if (cuePos != null && camPos != null && camRight != null) {
         double dx = cuePos[0] - camPos[0];
         double dy = cuePos[1] + cueHeight - camPos[1];
         double dz = cuePos[2] - camPos[2];
         double distance = Math.hypot(Math.hypot(dx, dy), dz);
         double pan = (dx * camRight[0] + dy * camRight[1] + dz * camRight[2]) / Math.max(1.0, distance);
         double gain = cueGain / (1.0 + Math.max(distance - 3.0, 0.0) * 0.07);
         return new RevchiReleasePoseMath.AudioMix(Math.max(-1.0, Math.min(1.0, pan)), gain);
      } else {
         return new RevchiReleasePoseMath.AudioMix(0.0, cueGain);
      }
   }

   public record AudioMix(double pan, double gain) {
   }

   public record PrimaryClock(double sourceTick, double stockTick, @Nullable Double releaseAge, String phase) {
   }
}

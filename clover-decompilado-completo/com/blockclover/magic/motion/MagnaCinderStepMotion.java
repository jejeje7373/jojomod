package com.blockclover.magic.motion;

import com.blockclover.magic.MagnaSkillRules;

public final class MagnaCinderStepMotion {
   public static final int START = 4;
   public static final int STOP = 12;
   public static final int BLAST = 13;
   public static final int ACTION = 19;
   public static final int LOCK = 8;
   public static final double TRAVEL = 5.0;
   private static final double RAD = Math.PI / 180.0;

   private MagnaCinderStepMotion() {
   }

   public static double fraction(double tick) {
      return MagnaSkillRules.dashFraction(tick, 4, 12);
   }

   private static double turned() {
      return fraction(9.0);
   }

   public static MagnaCinderStepMotion.StepPose stepAt(double tick, double travelAddBlocks, double turnDeg) {
      double length = 5.0 + Math.max(0.0, travelAddBlocks);
      double done = fraction(tick);
      if (Math.abs(turnDeg) < 1.0E-9) {
         return new MagnaCinderStepMotion.StepPose(new double[]{0.0, 0.0, -length * done}, 0.0, done, length);
      } else {
         double r = turned();
         double share = Math.min(done, r) / r;
         double bend = turnDeg * (Math.PI / 180.0) * share;
         double radius = length * r / (turnDeg * (Math.PI / 180.0));
         double rest = length * Math.max(0.0, done - r);
         return new MagnaCinderStepMotion.StepPose(
            new double[]{
               radius * (1.0 - StrictMath.cos(bend)) + rest * StrictMath.sin(bend), 0.0, -radius * StrictMath.sin(bend) - rest * StrictMath.cos(bend)
            },
            turnDeg * share,
            done,
            length
         );
      }
   }

   public static double bank(double tick, double travelAddBlocks, double turnDeg) {
      double length = 5.0 + Math.max(0.0, travelAddBlocks);
      double speed = length * (fraction(tick + 0.05) - fraction(tick - 0.05)) / 0.1;
      double r = turned();
      double ease = Math.max(0.0, Math.min(1.0, (r - fraction(tick)) / 0.1));
      return 0.45 * StrictMath.atan(speed * speed * turnDeg * (Math.PI / 180.0) / (length * r) / 0.08) / (Math.PI / 180.0) * ease * ease * (3.0 - 2.0 * ease);
   }

   public static double[] tickStep(int tick, double travelAddBlocks, double turnDeg) {
      if (tick >= 4 && tick <= 12) {
         double[] a = stepAt(tick, travelAddBlocks, turnDeg).pos();
         double[] b = stepAt(tick + 1, travelAddBlocks, turnDeg).pos();
         return new double[]{b[0] - a[0], 0.0, b[2] - a[2]};
      } else {
         return new double[]{0.0, 0.0, 0.0};
      }
   }

   public record StepPose(double[] pos, double yawDeg, double done, double length) {
   }
}

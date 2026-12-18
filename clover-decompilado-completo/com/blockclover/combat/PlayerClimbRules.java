package com.blockclover.combat;

public final class PlayerClimbRules {
   private PlayerClimbRules() {
   }

   public static double phaseSeconds(double yBlocks, double cyclePx, double duration) {
      double cycles = yBlocks * 16.0 / cyclePx;
      return (cycles - Math.floor(cycles)) * duration;
   }

   public static double faceShift(double distancePx, double facePx, double maxShiftPx) {
      return Math.max(-maxShiftPx, Math.min(maxShiftPx, distancePx - facePx));
   }

   public static float step(float weight, boolean on, double blendSeconds) {
      float delta = (float)(1.0 / (blendSeconds * 20.0));
      return Math.max(0.0F, Math.min(1.0F, weight + (on ? delta : -delta)));
   }

   public static float smooth(float weight) {
      return weight * weight * (3.0F - 2.0F * weight);
   }

   public static boolean climbing(boolean onClimbable, boolean onGround, double dyPerTick) {
      return onClimbable && (!onGround || dyPerTick > 0.001);
   }
}

package com.blockclover.combat;

public final class PhaseArenaRules {
   static final double STEP_UP = 2.01;
   static final double STEP_DOWN = 3.0;
   public static final int DIM_TICKS = 20;
   public static final double DIM_EDGE = 6.0;

   private PhaseArenaRules() {
   }

   public static double[] post(int k, int swords, double radius) {
      double a = (k + 0.5) * 2.0 * Math.PI / swords;
      return new double[]{radius * Math.sin(a), 0.0, -radius * Math.cos(a)};
   }

   public static boolean stands(double floor, double y) {
      return floor - y <= 2.01 && y - floor <= 3.0;
   }

   public static double dim(double dim, double age, double gone) {
      double in = Math.clamp(age / 20.0, 0.0, 1.0);
      double out = Double.isNaN(gone) ? 1.0 : 1.0 - Math.clamp(gone / 20.0, 0.0, 1.0);
      return dim * in * out;
   }
}

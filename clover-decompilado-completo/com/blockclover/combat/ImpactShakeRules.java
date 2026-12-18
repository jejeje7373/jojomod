package com.blockclover.combat;

public final class ImpactShakeRules {
   public static final int AREA_VICTIMS = 3;
   static final double LIGHT = 0.35;
   static final double FULL_DAMAGE = 16.0;
   static final double AREA = 1.3;
   static final double BOSS = 1.6;
   static final double MAX = 2.0;

   private ImpactShakeRules() {
   }

   public static double atDistance(double strength, double near, double far, double distance) {
      double k = Math.clamp((distance - near) / Math.max(1.0E-6, far - near), 0.0, 1.0);
      return strength * (1.0 - k * k * (3.0 - 2.0 * k));
   }

   public static float strength(double damage, int victims, boolean boss) {
      double s = Math.clamp(0.35 + 0.65 * Math.max(0.0, damage) / 16.0, 0.35, 1.0);
      if (victims >= 3) {
         s *= 1.3;
      }

      if (boss) {
         s *= 1.6;
      }

      return (float)Math.min(s, 2.0);
   }
}

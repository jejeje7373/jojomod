package com.blockclover.appearance;

public final class CharacterLodRules {
   public static final double REFERENCE_HEIGHT = 1080.0;
   public static final double REFERENCE_FOV = 70.0;
   private static final double REFERENCE_TAN = Math.tan(Math.toRadians(35.0));

   private CharacterLodRules() {
   }

   public static double scale(double windowHeight, double fovDegrees) {
      double fov = Math.max(1.0, Math.min(179.0, fovDegrees));
      double height = Math.max(1.0, windowHeight);
      return height / 1080.0 * (REFERENCE_TAN / Math.tan(Math.toRadians(fov / 2.0)));
   }

   public static int select(int previous, double distance, double[] switches, double hysteresis) {
      if (previous >= 0 && previous <= switches.length) {
         int tier = previous;

         while (tier < switches.length && distance > switches[tier] + hysteresis) {
            tier++;
         }

         while (tier > 0 && distance < switches[tier - 1] - hysteresis) {
            tier--;
         }

         return tier;
      } else {
         int tier = 0;

         while (tier < switches.length && distance >= switches[tier]) {
            tier++;
         }

         return tier;
      }
   }
}

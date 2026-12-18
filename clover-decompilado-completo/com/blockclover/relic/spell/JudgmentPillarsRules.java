package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class JudgmentPillarsRules {
   public static final String MOVE = "scroll_judgment_pillars";
   public static final int COUNT = 5;
   public static final int GAP = 6;
   public static final int TELL = 14;
   public static final double FIRST = 4.0;
   public static final double STEP = 2.0;
   public static final double RADIUS = 2.0;
   public static final float DAMAGE = 9.0F;
   public static final int FIRST_STRIKE = 14;
   public static final double DOWN = 0.5;
   public static final double UP = 6.0;
   public static final double REACH_Y = 3.0;
   public static final int LAST_STRIKE = 38;

   private JudgmentPillarsRules() {
   }

   public static int strikeTick(int k) {
      return 14 + k * 6;
   }

   public static int tellTick(int k) {
      return strikeTick(k) - 14;
   }

   public static double distance(int k) {
      return 4.0 + 2.0 * k;
   }

   public static double[] heading(Vec3 feet, Vec3 aim) {
      double dx = aim.x - feet.x;
      double dz = aim.z - feet.z;
      double d = Math.hypot(dx, dz);
      return d > 1.0E-6 ? new double[]{dx / d, dz / d} : new double[]{0.0, -1.0};
   }

   public static List<Integer> pillarsHitting(double[] p, double[] origin, double[] dir) {
      List<Integer> out = new ArrayList<>();

      for (int k = 0; k < 5; k++) {
         double d = distance(k);
         double x = origin[0] + dir[0] * d;
         double z = origin[1] + dir[1] * d;
         if ((p[0] - x) * (p[0] - x) + (p[1] - z) * (p[1] - z) <= 4.000000001) {
            out.add(k);
         }
      }

      return out;
   }

   public static boolean inPillar(Vec3 foot, ScrollAreaRules.Body b) {
      return ScrollAreaRules.inCylinder(foot, 2.0, 0.5, 6.0, b);
   }
}

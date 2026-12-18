package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class EmberAshStormRules {
   public static final String MOVE = "scroll_ember_ash_storm";
   public static final double LENGTH = 14.0;
   public static final double HALF_WIDTH = 1.25;
   public static final int LANE_LEAD = 10;
   public static final int TRAVEL = 40;
   public static final double SPEED = 0.35;
   public static final int EVERY = 8;
   public static final float DAMAGE = 3.0F;
   public static final int BURN = 1;
   public static final double STEP_UP = 1.0;
   public static final double MAX_DROP = 3.0;
   public static final double SAMPLE = 0.25;
   public static final double DOWN = 1.0;
   public static final double UP = 2.5;

   private EmberAshStormRules() {
   }

   public static List<Vec3> path(Vec3 start, Vec3 dir, EmberAshStormRules.Ground ground) {
      List<Vec3> pts = new ArrayList<>();
      pts.add(start);
      int n = (int)Math.round(56.0);
      double y = start.y;

      for (int i = 1; i <= n; i++) {
         double x = start.x + dir.x * 0.25 * i;
         double z = start.z + dir.z * 0.25 * i;
         double top = ground.top(x, z, y + 1.0 + 0.05);
         if (Double.isNaN(top) || top > y + 1.0 + 1.0E-6 || top < y - 3.0 - 1.0E-6) {
            break;
         }

         y = top;
         pts.add(new Vec3(x, top, z));
      }

      return pts;
   }

   public static double length(List<Vec3> path) {
      return (path.size() - 1) * 0.25;
   }

   public static double travelled(int t, List<Vec3> path) {
      return Math.max(0.0, Math.min(length(path), (t - 10) * 0.35));
   }

   public static boolean moving(int t, List<Vec3> path) {
      return t > 10 && (t - 1 - 10) * 0.35 < length(path) - 1.0E-9;
   }

   public static int end(List<Vec3> path) {
      return 10 + (int)Math.ceil(length(path) / 0.35 - 1.0E-9);
   }

   public static int burnStacks(boolean inWater) {
      return inWater ? 0 : 1;
   }

   public static boolean swept(List<Vec3> path, double from, double to, ScrollAreaRules.Body b) {
      if (!b.ally() && path.size() >= 2 && !(to < from)) {
         int first = Math.max(0, (int)Math.floor(from / 0.25));
         int last = Math.min(path.size() - 2, (int)Math.ceil(to / 0.25) - 1);

         for (int i = first; i <= last; i++) {
            Vec3 a = path.get(i);
            Vec3 c = path.get(i + 1);
            double s0 = Math.max(0.0, from / 0.25 - i);
            double s1 = Math.min(1.0, to / 0.25 - i);
            if (!(s1 < s0)) {
               double ex = c.x - a.x;
               double ez = c.z - a.z;
               double len2 = ex * ex + ez * ez;
               double u = len2 < 1.0E-12 ? s0 : ((b.x() - a.x) * ex + (b.z() - a.z) * ez) / len2;
               u = Math.max(s0, Math.min(s1, u));
               double px = a.x + ex * u;
               double pz = a.z + ez * u;
               double py = a.y + (c.y - a.y) * u;
               double dx = b.x() - px;
               double dz = b.z() - pz;
               if (dx * dx + dz * dz <= 1.562500001 && ScrollAreaRules.inBand(py, 1.0, 2.5, b)) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   @FunctionalInterface
   public interface Ground {
      double top(double var1, double var3, double var5);
   }
}

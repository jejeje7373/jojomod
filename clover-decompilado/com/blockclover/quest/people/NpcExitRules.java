package com.blockclover.quest.people;

import java.util.List;

public final class NpcExitRules {
   private NpcExitRules() {
   }

   public static boolean unseenBy(double viewFarRadius, double viewConeCos, double x, double z, List<NpcExitRules.Viewer> players, double near) {
      for (NpcExitRules.Viewer p : players) {
         double d = dist2d(x, z, p.x(), p.z());
         if (!(d > viewFarRadius)) {
            if (d <= near) {
               return false;
            }

            double rad = Math.toRadians(p.yaw());
            double cos = ((x - p.x()) * -Math.sin(rad) + (z - p.z()) * Math.cos(rad)) / d;
            if (cos >= viewConeCos) {
               return false;
            }
         }
      }

      return true;
   }

   public static boolean unseenBy(NpcExitRules.Config cfg, double x, double z, List<NpcExitRules.Viewer> players, double near) {
      return unseenBy(cfg.viewFarRadius(), cfg.viewConeCos(), x, z, players, near);
   }

   public static String decide(NpcExitRules.Config cfg, double x, double z, List<NpcExitRules.Viewer> players, long ageTicks, boolean home) {
      if (unseenBy(cfg, x, z, players, cfg.vanishRadius())) {
         return "remove";
      } else if ((home || ageTicks >= cfg.timeoutTicks()) && unseenBy(cfg, x, z, players, cfg.nearRadius())) {
         return "remove";
      } else {
         return ageTicks >= cfg.fadeAfterTicks() ? "fade" : "walk";
      }
   }

   public static double[] awayPoint(NpcExitRules.Config cfg, double x, double z, List<NpcExitRules.Viewer> players, double yaw) {
      NpcExitRules.Viewer best = null;
      double bestD = Double.POSITIVE_INFINITY;

      for (NpcExitRules.Viewer p : players) {
         double d = dist2d(x, z, p.x(), p.z());
         if (d <= cfg.viewFarRadius() && d < bestD) {
            best = p;
            bestD = d;
         }
      }

      double dx;
      double dz;
      if (best != null && bestD > 0.001) {
         dx = (x - best.x()) / bestD;
         dz = (z - best.z()) / bestD;
      } else {
         double rad = Math.toRadians(yaw);
         dx = -Math.sin(rad);
         dz = Math.cos(rad);
      }

      return new double[]{x + dx * cfg.awayDistance(), z + dz * cfg.awayDistance()};
   }

   public static int leg(double arriveRadius, List<double[]> route, int at, double x, double z) {
      int i = at;

      while (i < route.size() && dist2d(x, z, route.get(i)[0], route.get(i)[2]) <= arriveRadius) {
         i++;
      }

      return i;
   }

   private static double dist2d(double ax, double az, double bx, double bz) {
      double dx = ax - bx;
      double dz = az - bz;
      return Math.sqrt(dx * dx + dz * dz);
   }

   public record Config(
      double viewFarRadius,
      double viewConeCos,
      double nearRadius,
      double vanishRadius,
      int timeoutTicks,
      int fadeAfterTicks,
      int fadeTicks,
      int lingerTicks,
      double awayDistance,
      double arriveRadius
   ) {
      public static final NpcExitRules.Config DEFAULT = new NpcExitRules.Config(96.0, -0.1, 16.0, 48.0, 1200, 600, 20, 20, 24.0, 4.0);
   }

   public record Viewer(double x, double z, double yaw) {
   }
}

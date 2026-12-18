package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollEmberAshStormMotion implements CloverMoveMotion {
   private static final double LENGTH = 14.0;
   private static final double LANE_LEAD = 10.0;
   private static final double TRAVEL = 40.0;
   private static final double SPEED = 0.35;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;
      double release = c.beat("release");

      return switch (fn) {
         case "heading" -> dirAt(k, c);
         case "laneTell" -> !(k < release) && !(k >= c.beat("dissipate")) ? placeLane(new double[]{0.0, 0.026, -7.0}, k, c) : null;
         case "ashWake" -> k < release + 10.0 ? null : placeLane(new double[]{0.0, 0.014, -7.0}, k, c);
         case "column" -> placeLane(new double[]{0.0, 0.0, -travelledAt(k, release)}, k, c);
         case "headLight" -> placeLane(new double[]{0.0, 0.008, -travelledAt(k, release)}, k, c);
         case "wake" -> {
            double dist = travelledAt(k, release) - c.params().num("lag", 2.5);
            yield !(dist < 0.4) && !(dist > 14.0) ? placeLane(new double[]{0.0, c.params().num("y", 3.6), -dist}, k, c) : null;
         }
         case "laneFront" -> {
            double age = k - release;
            if (!(age < 0.0) && !(age > 10.0)) {
               double dist = 14.0 * Math.min(1.0, age / 10.0);
               yield placeLane(new double[]{0.0, 0.15, -dist}, k, c);
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] dirAt(double tick, CloverMoveMotion.Context c) {
      double k = Math.min(tick, c.beat("release"));
      double[] p = c.anchor("target", k);
      double d = Math.hypot(p[0], p[2]);
      return d > 1.0E-6 ? new double[]{p[0] / d, 0.0, p[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] originAt(double tick, CloverMoveMotion.Context c) {
      double k = Math.min(tick, c.beat("release"));
      double[] g = c.anchor("target_feet", k);
      return new double[]{0.0, g[1], 0.0};
   }

   private static double[] placeLane(double[] l, double tick, CloverMoveMotion.Context c) {
      double[] o = originAt(tick, c);
      double[] h = dirAt(tick, c);
      return new double[]{o[0] - h[2] * l[0] - h[0] * l[2], o[1] + l[1], o[2] + h[0] * l[0] - h[2] * l[2]};
   }

   private static double travelledAt(double k, double release) {
      double t = k - release;
      return Math.max(0.0, Math.min(14.0, (t - 10.0) * 0.35));
   }
}

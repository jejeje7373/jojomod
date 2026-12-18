package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollRequiemOfEchoesMotion implements CloverMoveMotion {
   private static final double WINDUP = 26.0;
   private static final double[] RADII = new double[]{3.0, 5.0, 7.0};
   private static final double EVERY = 6.0;
   private static final double SPEED = 1.0;
   private static final double DECAL_Y = -0.011;
   private static final double[] WAVE_MID_H = new double[]{0.75, 1.05, 1.35};
   private static final double[] BURST_AT = new double[RADII.length];
   private static final double[] END_AT = new double[RADII.length];

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;

      return switch (fn) {
         case "centre" -> new double[]{0.0, ground(c) + -0.011, 0.0};
         case "floor" -> new double[]{0.0, ground(c), 0.0};
         case "focus" -> focus(k, c);
         case "waveFoot" -> waveFoot(k, c);
         case "waveMid" -> waveMid(k, c);
         case "targetBody" -> {
            double[] p = c.anchor("target_feet", k);
            yield new double[]{p[0], p[1], p[2]};
         }
         case "targetThroat" -> {
            double[] p = c.anchor("target_feet", k);
            yield new double[]{p[0], p[1] + 1.28, p[2]};
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double ground(CloverMoveMotion.Context c) {
      return c.anchor("target_feet", c.beat("travel"))[1];
   }

   private static double[] focus(double k, CloverMoveMotion.Context c) {
      if (!(k < c.beat("emerge")) && !(k > BURST_AT[2] + 4.0)) {
         double[] h = c.anchor("head", k);
         return new double[]{h[0], h[1] - 0.42, h[2] - 0.34};
      } else {
         return null;
      }
   }

   private static double[] waveFoot(double k, CloverMoveMotion.Context c) {
      int ring = (int)c.params().num("k", -1.0);
      return ring >= 0 && ring < RADII.length && !(k < BURST_AT[ring]) && !(k > END_AT[ring] + 1.0) ? new double[]{0.0, ground(c) + 0.06, 0.0} : null;
   }

   private static double[] waveMid(double k, CloverMoveMotion.Context c) {
      int ring = (int)c.params().num("k", -1.0);
      if (ring >= 0 && ring < RADII.length && !(k < BURST_AT[ring]) && !(k > END_AT[ring])) {
         double h = ring < WAVE_MID_H.length ? WAVE_MID_H[ring] : 1.0;
         return new double[]{0.0, ground(c) + h, 0.0};
      } else {
         return null;
      }
   }

   static {
      for (int i = 0; i < RADII.length; i++) {
         BURST_AT[i] = 26.0 + i * 6.0;
         END_AT[i] = BURST_AT[i] + StrictMath.ceil(RADII[i] / 1.0);
      }
   }
}

package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollGreatTreeSanctuaryMotion implements CloverMoveMotion {
   private static final double FIELD_RADIUS = 6.0;
   private static final double ALLY_BEHIND = 2.0;
   private static final double CROWN_Y = 3.8;
   private static final double LEAF_Y = 3.0;
   private static final double LOW_Y = 1.5;
   private static final double DECAL_Y = 0.012;
   private static final double HEIGHT_BELOW = 2.0;
   private static final double HEIGHT_ABOVE = 4.0;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "base" -> spot(c);
         case "ground" -> lift(spot(c), 0.012);
         case "light" -> lift(spot(c), 0.024);
         case "crown" -> lift(spot(c), 3.8);
         case "leaves" -> lift(spot(c), 3.0);
         case "low" -> lift(spot(c), 1.5);
         case "allyFeet" -> allyFeet(t, c);
         case "casterFeet" -> casterFeet(t, c);
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] spot(CloverMoveMotion.Context c) {
      if (c.env() instanceof GreatTreeEnv live) {
         double[] planted = live.greatTreeRoot();
         return planted != null ? planted : c.anchor("target_feet", c.beat("release"));
      } else {
         double[] f = c.anchor("target_feet", c.beat("release"));
         double d = Math.hypot(f[0], f[2]);
         if (d == 0.0) {
            d = 1.0;
         }

         double k = Math.max(0.0, d - 2.0) / d;
         return new double[]{f[0] * k, f[1], f[2] * k};
      }
   }

   private static double[] lift(double[] p, double y) {
      return new double[]{p[0], p[1] + y, p[2]};
   }

   private static boolean inside(double[] p, double[] s) {
      return Math.hypot(p[0] - s[0], p[2] - s[2]) <= 6.0 && p[1] - s[1] >= -2.0 && p[1] - s[1] <= 4.0;
   }

   private static boolean alive(CloverMoveMotion.Context c, double t) {
      double tick = c.start() + t;
      return tick > c.beat("impact") && tick <= c.beat("dissipate");
   }

   private static double[] allyFeet(double t, CloverMoveMotion.Context c) {
      if (!alive(c, t)) {
         return null;
      } else {
         double[] f = c.anchor("target_feet", c.start() + t);
         return inside(f, spot(c)) ? lift(f, 0.15) : null;
      }
   }

   private static double[] casterFeet(double t, CloverMoveMotion.Context c) {
      if (!alive(c, t)) {
         return null;
      } else {
         return inside(new double[]{0.0, 0.0, 0.0}, spot(c)) ? new double[]{0.0, 0.15, 0.0} : null;
      }
   }
}

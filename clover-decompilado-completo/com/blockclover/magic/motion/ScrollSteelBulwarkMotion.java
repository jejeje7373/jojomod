package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class ScrollSteelBulwarkMotion implements CloverMoveMotion {
   static final int PLATES = 9;
   static final double RADIUS = 8.0;
   static final double DIST = 3.0;
   static final double PITCH = 1.0;
   static final double THICK = 0.375;
   static final double[] HEIGHTS = new double[]{5.5, 5.0, 5.0, 4.5, 4.5};
   static final int RISE_GAP = 2;
   static final int RISE_TICKS = 4;
   static final int HOLD_TICKS = 160;
   static final int WARN_TICKS = 14;
   static final int TOPPLE_TICKS = 8;
   static final double BAND_DEPTH = 3.0;
   private static final int HALF = 4;
   static final int[] STRIKES = new int[]{52, 84, 112};
   static final double[][] SPOTS = new double[][]{{4.0, 2.6, 0.1}, {6.0, 1.9, -0.2}, {3.0, 3.2, 0.15}};
   private static final double[] ROWS = new double[]{0.12, 0.42, 0.68, 0.93};
   private static final double[] COLS = new double[]{-0.34, 0.34};
   private static final double LEAN = 0.06981317007977318;

   static ScrollSteelBulwarkMotion.Place[] layout(double[] feet, double[] heading) {
      double dx = heading[0];
      double dz = heading[1];
      double rx = -dz;
      double rz = dx;
      double cx = feet[0] + dx * -5.0;
      double cz = feet[1] + dz * -5.0;
      ScrollSteelBulwarkMotion.Place[] out = new ScrollSteelBulwarkMotion.Place[9];

      for (int i = 0; i < 9; i++) {
         double a = (i - 4) * 1.0 / 8.0;
         double c = Math.cos(a);
         double s = Math.sin(a);
         double[] o = new double[]{dx * c + rx * s, dz * c + rz * s};
         out[i] = new ScrollSteelBulwarkMotion.Place(
            i, Math.abs(i - 4), new double[]{cx + 8.0 * o[0], cz + 8.0 * o[1]}, o, new double[]{rx * c - dx * s, rz * c - dz * s}
         );
      }

      return out;
   }

   private static double rise(double release, int i) {
      return release + Math.abs(i - 4) * 2;
   }

   private static double stands(double release, int i) {
      return rise(release, i) + 4.0;
   }

   private static double fall(double release, int i) {
      return release + 160.0 + Math.abs(i - 4) * 2;
   }

   private static double land(double release, int i) {
      return fall(release, i) + 8.0;
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "heading" -> heading(c);
         case "plate" -> on(piece(c), c, 0.0, 0.0, 0.0);
         case "face" -> {
            ScrollSteelBulwarkMotion.Place p = piece(c);
            yield new double[]{p.out[0], 0.0, p.out[1]};
         }
         case "lean" -> lean(t, c);
         case "slot" -> {
            ScrollSteelBulwarkMotion.Place p = piece(c);
            yield c.start() + t >= c.beat("travel") - 8.0 + p.step ? on(p, c, 0.012, 0.0, 0.0) : null;
         }
         case "crack" -> {
            ScrollSteelBulwarkMotion.Place p = piece(c);
            yield c.start() + t >= rise(c.beat("travel"), p.i) ? on(p, c, 0.014, 0.0, 0.0) : null;
         }
         case "strip" -> {
            ScrollSteelBulwarkMotion.Place p = piece(c);
            yield c.start() + t <= land(c.beat("travel"), p.i) + 1.0 ? on(p, c, 0.02, 0.1875, 0.0) : null;
         }
         case "stripEnd" -> {
            boolean right = c.params().num("k", 0.0) != 0.0;
            ScrollSteelBulwarkMotion.Place p = places(c)[right ? 8 : 0];
            yield c.start() + t <= land(c.beat("travel"), p.i) + 1.0 ? on(p, c, 0.021, 0.1875, (right ? 1 : -1) * 0.46875) : null;
         }
         case "scar" -> {
            ScrollSteelBulwarkMotion.Place p = piece(c);
            yield c.start() + t >= land(c.beat("travel"), p.i) ? on(p, c, 0.016, 0.1875, 0.0) : null;
         }
         case "rising" -> {
            ScrollSteelBulwarkMotion.Place p = stepping(c, t, c.beat("travel"), 2);
            yield p == null ? null : on(p, c, 0.1, 0.0, 0.0);
         }
         case "rivet" -> rivet(t, c);
         case "landing" -> {
            ScrollSteelBulwarkMotion.Place p = stepping(c, t, land(c.beat("travel"), 4), 1);
            yield p == null ? null : on(p, c, 0.15, 1.8375000000000001, 0.0);
         }
         case "landingEdge" -> {
            ScrollSteelBulwarkMotion.Place p = stepping(c, t, land(c.beat("travel"), 4), 1);
            yield p == null ? null : on(p, c, 0.2, 2.8875, 0.0);
         }
         case "gleam" -> gleam(t, c);
         case "struck" -> {
            double k = c.start() + t - c.beat("travel");
            double[] s = null;

            for (int j = 0; j < STRIKES.length; j++) {
               if (k >= STRIKES[j]) {
                  s = SPOTS[j];
               }
            }

            yield s == null ? null : on(places(c)[(int)s[0]], c, s[1], 0.2475, s[2]);
         }
         case "body" -> {
            int n = (int)Math.floor(c.start() + t);
            ScrollSteelBulwarkMotion.Place p = places(c)[(int)Math.floor(9.0 * CloverMoveCore.hash01(n, 6, 831))];
            yield on(p, c, c.params().num("up", 0.5) * HEIGHTS[p.step], c.params().num("out", 0.0), 0.0);
         }
         case "hands" -> hands(t, c);
         case "slam" -> {
            double[] h = hands(c.beat("travel") - c.start(), c);
            yield new double[]{h[0], 0.08, h[2]};
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] heading(CloverMoveMotion.Context c) {
      double[] g = c.anchor("target_feet", c.beat("travel"));
      double d = Math.hypot(g[0], g[2]);
      return d > 1.0E-6 ? new double[]{g[0] / d, 0.0, g[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static ScrollSteelBulwarkMotion.Place[] places(CloverMoveMotion.Context c) {
      if (c.env() instanceof BulwarkWallEnv w) {
         double[] feet = w.bulwarkFeet();
         double[] h = w.bulwarkHeading();
         if (feet != null && h != null) {
            return layout(feet, h);
         }
      }

      double[] h = heading(c);
      return layout(new double[]{0.0, 0.0}, new double[]{h[0], h[2]});
   }

   private static ScrollSteelBulwarkMotion.Place piece(CloverMoveMotion.Context c) {
      return places(c)[(int)c.params().num("k", 0.0)];
   }

   private static double[] on(ScrollSteelBulwarkMotion.Place p, CloverMoveMotion.Context c, double up, double out, double along) {
      double y = up;
      if (c.env() instanceof BulwarkWallEnv w && w.bulwarkFeet() != null && w.bulwarkHeading() != null) {
         double g = w.bulwarkGround(p.i);
         if (Double.isNaN(g)) {
            return null;
         }

         y = up + g;
      }

      return new double[]{p.at[0] + p.out[0] * out + p.along[0] * along, y, p.at[1] + p.out[1] * out + p.along[1] * along};
   }

   private static double ease(double x) {
      double u = Math.max(0.0, Math.min(1.0, x));
      return u * u * (3.0 - 2.0 * u);
   }

   private static double[] lean(double t, CloverMoveMotion.Context c) {
      ScrollSteelBulwarkMotion.Place p = piece(c);
      double release = c.beat("travel");
      double tick = c.start() + t;
      double warn = fall(release, 4) - 14.0;
      double fall = fall(release, p.i);
      double a = 0.06981317007977318 * (tick < fall ? ease((tick - warn) / 14.0) : 1.0 - ease((tick - fall) / 8.0));
      return new double[]{p.out[0] * Math.cos(a), -Math.sin(a), p.out[1] * Math.cos(a)};
   }

   private static ScrollSteelBulwarkMotion.Place stepping(CloverMoveMotion.Context c, double t, double from, int span) {
      double age = c.start() + t - from;
      double s = Math.floor(age / 2.0);
      double side = c.params().num("side", 0.0);
      return !(c.start() + t < from) && !(s > 4.0) && !(age % 2.0 >= span) && (s != 0.0 || !(side > 0.0)) ? places(c)[(int)(4.0 + side * s)] : null;
   }

   private static double[] rivet(double t, CloverMoveMotion.Context c) {
      ScrollSteelBulwarkMotion.Place p = stepping(c, t, c.beat("travel") + 1.0, 2);
      if (p == null) {
         return null;
      } else {
         int n = (int)Math.floor(2.0 * (c.start() + t));
         double h = HEIGHTS[p.step];
         return on(
            p,
            c,
            h * ROWS[(int)Math.floor(4.0 * CloverMoveCore.hash01(n, p.i, 811))],
            (CloverMoveCore.hash01(n, p.i, 812) < 0.7 ? 1 : -1) * 0.2675,
            COLS[n & 1]
         );
      }
   }

   private static double[] gleam(double t, CloverMoveMotion.Context c) {
      int n = (int)Math.floor((c.start() + t) / 3.0);
      int i = (int)Math.floor(9.0 * CloverMoveCore.hash01(n, 3, 821));
      ScrollSteelBulwarkMotion.Place p = places(c)[i];
      return c.start() + t < stands(c.beat("travel"), i)
         ? null
         : on(
            p,
            c,
            HEIGHTS[p.step] * ROWS[(int)Math.floor(4.0 * CloverMoveCore.hash01(n, 4, 822))],
            ((n & 1) != 0 ? 1 : -1) * 0.2675,
            COLS[(int)Math.floor(2.0 * CloverMoveCore.hash01(n, 5, 823))]
         );
   }

   private static double[] hands(double t, CloverMoveMotion.Context c) {
      CloverMoveCore.Frame a = c.frame("hand", c.start() + t);
      CloverMoveCore.Frame b = c.frame("offhand", c.start() + t);
      double[] out = new double[3];

      for (int i = 0; i < 3; i++) {
         out[i] = (a.at()[i] - 0.24 * a.up()[i] + (b.at()[i] - 0.24 * b.up()[i])) / 2.0;
      }

      return out;
   }

   record Place(int i, int step, double[] at, double[] out, double[] along) {
   }
}

package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.relic.spell.SkywardGaleRules;

public final class ScrollSkywardGaleMotion implements CloverMoveMotion {
   public static final int GUST = 20;
   public static final int APEX = 32;
   public static final int LAND = 112;
   public static final double DECAL_Y = 0.02;
   public static final double[] HOOPS = new double[]{2.6, 5.6, 8.6};
   private static final double[] HOOP_TICKS = new double[]{hoopTick(0), hoopTick(1), hoopTick(2)};

   private static double hoopTick(int i) {
      double k = 20.0;

      while (SkywardGaleRules.flightAt(k)[1] < HOOPS[i]) {
         k += 0.25;
      }

      return k;
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double k = ctx.start() + t;
      SkywardGaleEnv live = ctx.env() instanceof SkywardGaleEnv g ? g : null;

      return switch (fn) {
         case "ride" -> rideAt(k, live);
         case "drift" -> {
            double[] p = rideAt(k, live);
            yield new double[]{p[0], 0.0, p[2]};
         }
         case "feet" -> up(rideAt(k, live), 0.05);
         case "body" -> live != null && live.galeEnded() ? null : up(rideAt(k, live), 1.1);
         case "wake" -> {
            if (!(k < 32.0) && !(k > 112.0) && (live == null || !live.galeEnded())) {
               double[] w = live != null ? live.galeWakePos() : null;
               yield up(w != null ? w : SkywardGaleRules.flightAt(k - 3.0), 1.2);
            } else {
               yield null;
            }
         }
         case "ahead" -> {
            if (!(k < 32.0) && !(k > 108.0) && (live == null || !live.galeEnded())) {
               double[] a = live != null ? live.galeAheadPos() : null;
               yield a != null ? up(a, 1.3) : up(SkywardGaleRules.flightAt(k + 7.0), 1.3);
            } else {
               yield null;
            }
         }
         case "ground" -> new double[]{0.0, (live != null ? live.galeTakeoffGroundY() : 0.0) + 0.02, 0.0};
         case "groundAir" -> new double[]{0.0, (live != null ? live.galeTakeoffGroundY() : 0.0) + 0.15, 0.0};
         case "landing" -> landingAt(live, 0.02);
         case "landingAir" -> landingAt(live, 0.15);
         case "hoop0" -> hoopAt(0, k, live);
         case "hoop1" -> hoopAt(1, k, live);
         case "hoop2" -> hoopAt(2, k, live);
         case "crown" -> {
            if (!(k < 20.0) && !(k > 42.0)) {
               double[] p = rideAt(k, live);
               double topY = Math.min(11.0, p[1] + 1.6);
               yield new double[]{0.0, topY, 0.0};
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] rideAt(double k, SkywardGaleEnv live) {
      if (live != null) {
         double[] p = live.galeLivePos();
         if (p != null) {
            return p;
         }
      }

      return SkywardGaleRules.flightAt(k);
   }

   private static double[] hoopAt(int i, double k, SkywardGaleEnv live) {
      if (k < HOOP_TICKS[i] - 0.5) {
         return null;
      } else {
         return live != null && live.galePeakY() < HOOPS[i] - 0.2 ? null : new double[]{0.0, (live != null ? live.galeTakeoffGroundY() : 0.0) + HOOPS[i], 0.0};
      }
   }

   private static double[] landingAt(SkywardGaleEnv live, double yOff) {
      if (live != null) {
         double[] lp = live.galeLandingPos();
         return lp == null ? null : new double[]{lp[0], lp[1] + yOff, lp[2]};
      } else {
         double[] p = SkywardGaleRules.flightAt(112.0);
         return new double[]{p[0], yOff, p[2]};
      }
   }

   private static double[] up(double[] p, double dy) {
      return new double[]{p[0], p[1] + dy, p[2]};
   }
}

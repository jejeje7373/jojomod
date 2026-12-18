package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.relic.spell.MirrorMasqueradeRules;

public final class ScrollMirrorMasqueradeMotion implements CloverMoveMotion {
   private static final double DECAL_Y = 0.02;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double k = ctx.start() + t;
      MirrorMasqueradeEnv live = ctx.env() instanceof MirrorMasqueradeEnv m ? m : null;

      return switch (fn) {
         case "casterSpot" -> new double[]{0.0, live != null ? live.mirrorOriginGroundY() : 0.0, 0.0};
         case "floorSigil" -> new double[]{0.0, (live != null ? live.mirrorOriginGroundY() : 0.0) + 0.02, 0.0};
         case "casterMid" -> new double[]{0.0, (live != null ? live.mirrorOriginGroundY() : 0.0) + 1.05, 0.0};
         case "portal0" -> portalAt(0, 0.0, live);
         case "portal1" -> portalAt(1, 0.0, live);
         case "portal2" -> portalAt(2, 0.0, live);
         case "portal0Decal" -> portalAt(0, 0.028, live);
         case "portal1Decal" -> portalAt(1, 0.028, live);
         case "portal2Decal" -> portalAt(2, 0.028, live);
         case "copy0" -> copyAt(0, k, 0.0, live);
         case "copy1" -> copyAt(1, k, 0.0, live);
         case "copy2" -> copyAt(2, k, 0.0, live);
         case "copy0Air" -> copyAt(0, k, 1.0, live);
         case "copy1Air" -> copyAt(1, k, 1.0, live);
         case "copy2Air" -> copyAt(2, k, 1.0, live);
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] portalAt(int idx, double yOff, MirrorMasqueradeEnv live) {
      double[] p = MirrorMasqueradeRules.portalPosAt(idx);
      double gy = live != null ? live.mirrorPortalGroundY(idx) : 0.0;
      return new double[]{p[0], gy + yOff, p[2]};
   }

   private static double[] copyAt(int idx, double tick, double yOff, MirrorMasqueradeEnv live) {
      if (live != null) {
         double[] lp = live.mirrorCopyPos(idx);
         if (lp != null) {
            return new double[]{lp[0], lp[1] + yOff, lp[2]};
         }
      }

      double[] p = MirrorMasqueradeRules.copyOffsetAt(idx, tick);
      return p == null ? null : new double[]{p[0], p[1] + yOff, p[2]};
   }
}

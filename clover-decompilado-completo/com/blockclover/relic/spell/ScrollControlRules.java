package com.blockclover.relic.spell;

import org.jspecify.annotations.Nullable;

public final class ScrollControlRules {
   public static final double RESISTED_SLOW_CAP = 0.3;
   public static final int SILENCE_IMMUNE_TICKS = 40;
   private static final double EPS = 1.0E-9;

   private ScrollControlRules() {
   }

   public static double effectiveSlow(double rawSlow, boolean boss, boolean armoured) {
      if (Double.isFinite(rawSlow) && !(rawSlow <= 0.0)) {
         double clamped = Math.min(0.95, rawSlow);
         return !boss && !armoured ? clamped : Math.min(clamped, 0.3);
      } else {
         return 0.0;
      }
   }

   public static int freezeTicks(int baseTicks, boolean boss, boolean armoured, boolean alreadyBound, boolean bindImmune) {
      return baseTicks > 0 && !boss && !armoured && !alreadyBound && !bindImmune ? baseTicks : 0;
   }

   public static int silenceTicks(int baseTicks, boolean boss, boolean armoured, boolean silenceImmune) {
      return baseTicks > 0 && !boss && !armoured && !silenceImmune ? baseTicks : 0;
   }

   @Nullable
   public static ScrollControlRules.OrbitCrossing sweptOrbitCrossing(
      double cx,
      double cy,
      double cz,
      double orbitRadius,
      double heightMin,
      double heightMax,
      double fromX,
      double fromY,
      double fromZ,
      double toX,
      double toY,
      double toZ,
      double projRadius,
      double maxShare
   ) {
      if (maxShare < 0.0) {
         return null;
      } else {
         double cap = Math.min(1.0, maxShare);
         double dx = toX - fromX;
         double dy = toY - fromY;
         double dz = toZ - fromZ;
         double r = orbitRadius + Math.max(0.0, projRadius);
         double minY = cy + heightMin - Math.max(0.0, projRadius);
         double maxY = cy + heightMax + Math.max(0.0, projRadius);
         double yLo = 0.0;
         double yHi = cap;
         if (Math.abs(dy) < 1.0E-9) {
            if (fromY < minY - 1.0E-9 || fromY > maxY + 1.0E-9) {
               return null;
            }
         } else {
            double t0 = (minY - fromY) / dy;
            double t1 = (maxY - fromY) / dy;
            yLo = Math.max(yLo, Math.min(t0, t1));
            yHi = Math.min(cap, Math.max(t0, t1));
            if (yLo > yHi + 1.0E-9) {
               return null;
            }
         }

         double ox = fromX - cx;
         double oz = fromZ - cz;
         double a = dx * dx + dz * dz;
         double rLo;
         double rHi;
         if (a < 1.0E-9) {
            if (ox * ox + oz * oz > r * r + 1.0E-9) {
               return null;
            }

            rLo = 0.0;
            rHi = cap;
         } else {
            double b = 2.0 * (ox * dx + oz * dz);
            double c = ox * ox + oz * oz - r * r;
            double disc = b * b - 4.0 * a * c;
            if (disc < 0.0) {
               return null;
            }

            double root = Math.sqrt(Math.max(0.0, disc));
            rLo = (-b - root) / (2.0 * a);
            rHi = (-b + root) / (2.0 * a);
         }

         double lo = Math.max(yLo, Math.max(0.0, rLo));
         double hi = Math.min(yHi, Math.min(cap, rHi));
         if (lo > hi + 1.0E-9) {
            return null;
         } else {
            double u = Math.max(0.0, Math.min(cap, lo));
            return new ScrollControlRules.OrbitCrossing(u, fromX + dx * u, fromY + dy * u, fromZ + dz * u);
         }
      }
   }

   public record OrbitCrossing(double share, double x, double y, double z) {
   }
}

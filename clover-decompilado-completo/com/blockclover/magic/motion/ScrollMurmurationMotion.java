package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollMurmurationMotion implements CloverMoveMotion {
   private static final int BATS = 12;
   private static final double EMERGE = 12.0;
   private static final double ORBIT = 40.0;
   private static final double LAUNCH = 52.0;
   private static final double FLIGHT = 8.0;
   private static final double GATHER = 6.0;
   private static final double SWOOP = 6.0;
   private static final double PULLUP = 6.0;
   private static final double STRIDE = 18.0;
   private static final int PASSES = 3;
   private static final double PASS0 = 60.0;
   private static final double SCATTER = 114.0;
   private static final double END = 132.0;
   private static final double DECAL_Y = -0.011;
   private static final double TAU = Math.PI * 2;
   private static final double[][] FLANKS = new double[][]{{-0.76, 0.65}, {0.76, 0.65}, {-0.69, -0.72}};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;

      return switch (fn) {
         case "bat" -> bat(k, c);
         case "flockCentre" -> flockCentre(k, c);
         case "swarmHead" -> swarmHead(k, c);
         case "swarmTail" -> swarmTail(k, c);
         case "orbitFloor" -> new double[]{0.0, ground(c) + -0.011, 0.0};
         case "tellSpot" -> {
            double[] tp = c.anchor("target_feet", Math.min(k, 114.0));
            yield new double[]{tp[0], ground(c) + -0.011, tp[2]};
         }
         case "biteSpot" -> {
            double[] tp = c.anchor("target_feet", k);
            yield new double[]{tp[0], tp[1] + 1.12, tp[2]};
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double clamp(double x) {
      return Math.max(0.0, Math.min(1.0, x));
   }

   private static double sstep(double a, double b, double x) {
      double u = clamp((x - a) / (b - a));
      return u * u * (3.0 - 2.0 * u);
   }

   private static double hash(double n, double s) {
      double x = StrictMath.sin(n * 127.1 + s * 311.7) * 43758.5453;
      return x - StrictMath.floor(x);
   }

   private static double[] quad3(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz, double u) {
      double m = 1.0 - u;
      return new double[]{m * m * ax + 2.0 * m * u * bx + u * u * cx, m * m * ay + 2.0 * m * u * by + u * u * cy, m * m * az + 2.0 * m * u * bz + u * u * cz};
   }

   private static double ground(CloverMoveMotion.Context c) {
      return c.anchor("target_feet", c.beat("travel"))[1];
   }

   private static ScrollMurmurationMotion.BatSlot batSlot(int j) {
      int tier = j % 3;
      double phase0 = (Math.PI * 2) * j / 12.0 + 0.35 * (hash(j, 1.0) - 0.5);
      double r = 2.05 + 0.34 * tier + 0.16 * (hash(j, 2.0) - 0.5);
      double yBase = 0.88 + 0.62 * tier + 0.18 * (hash(j, 3.0) - 0.5);
      double speed = (tier == 1 ? -1.0 : 1.0) * (0.21 + 0.045 * hash(j, 4.0));
      double tilt = tier == 0 ? 0.3 : (tier == 1 ? -0.26 : 0.16);
      double ang = (Math.PI * 2) * (j / 12.0) * 2.3 + 0.4;
      double rad = 0.42 + 0.52 * (j % 4 / 3.0);
      double sepX = StrictMath.cos(ang) * rad;
      double sepY = (j % 3 - 1) * 0.42 + 0.12 * (hash(j, 5.0) - 0.5);
      double sepZ = StrictMath.sin(ang) * rad;
      return new ScrollMurmurationMotion.BatSlot(tier, phase0, r, yBase, speed, tilt, sepX, sepY, sepZ);
   }

   private static double[] orbitPos(int j, double k, double gY) {
      ScrollMurmurationMotion.BatSlot s = batSlot(j);
      double dt = Math.max(0.0, k - 12.0);
      double open = sstep(0.0, 7.0, dt);
      double a = s.phase0 + s.speed * dt;
      double sinA = StrictMath.sin(a);
      double front = sstep(0.12, 0.68, -sinA);
      double r = 0.35 + (s.r + 0.28 * front - 0.35) * open;
      double wobble = 0.2 * StrictMath.sin(0.32 * dt + j * 1.7);
      double x = r * StrictMath.cos(a);
      double z = r * sinA;
      double baseY = s.yBase + r * s.tilt * sinA + wobble;
      double partedY = s.tier == 2 ? Math.max(baseY, 2.48) : Math.min(baseY, 0.82);
      double finalY = baseY + (partedY - baseY) * front;
      double y = gY + 1.25 * (1.0 - open) + finalY * open;
      return new double[]{x, y, z};
   }

   private static ScrollMurmurationMotion.Centroid passCentroid(double k, double[] tp) {
      double rel = k - 60.0;
      int p = Math.min(2, (int)StrictMath.floor(rel / 18.0));
      double dt = rel - p * 18.0;
      double ox = FLANKS[p][0];
      double oz = FLANKS[p][1];
      double fx = tp[0] + ox * 3.4;
      double fy = tp[1] + 2.65;
      double fz = tp[2] + oz * 3.4;
      double tx = tp[0] - ox * 2.9;
      double ty = tp[1] + 1.25;
      double tz = tp[2] - oz * 2.9;
      if (dt < 6.0) {
         double u = dt / 6.0;
         double lean = 0.32 * u;
         return new ScrollMurmurationMotion.Centroid(fx - ox * lean, fy + 0.25 * StrictMath.sin(Math.PI * u) - 0.14 * u, fz - oz * lean, 1.15 - 0.25 * u, 0.82);
      } else if (dt < 12.0) {
         double u = (dt - 6.0) / 6.0;
         double[] pc = quad3(fx, fy, fz, tp[0], tp[1] - 0.15, tp[2], tx, ty, tz, u);
         return new ScrollMurmurationMotion.Centroid(pc[0], pc[1], pc[2], 0.95 + 0.35 * StrictMath.sin(Math.PI * u), 0.38);
      } else {
         double u = (dt - 6.0 - 6.0) / 6.0;
         double[] nextFlank = FLANKS[(p + 1) % 3];
         double nfx;
         double nfy;
         double nfz;
         if (p < 2) {
            nfx = tp[0] + nextFlank[0] * 3.4;
            nfy = tp[1] + 2.65;
            nfz = tp[2] + nextFlank[1] * 3.4;
         } else {
            nfx = tp[0];
            nfy = tp[1] + 3.2;
            nfz = tp[2];
         }

         double sideX = -oz;
         double ctrlX = (tx + nfx) * 0.5 + sideX * 2.2;
         double ctrlY = tp[1] + 3.4;
         double ctrlZ = (tz + nfz) * 0.5 + ox * 2.2;
         double[] pc = quad3(tx, ty, tz, ctrlX, ctrlY, ctrlZ, nfx, nfy, nfz, u);
         return new ScrollMurmurationMotion.Centroid(pc[0], pc[1], pc[2], 0.95 + 0.25 * StrictMath.sin(Math.PI * u), 0.85);
      }
   }

   private static double[] bat(double k, CloverMoveMotion.Context c) {
      if (!(k < 12.0) && !(k > 132.0)) {
         int j = (int)c.params().num("k", 0.0);
         double gY = ground(c);
         double[] tp = c.anchor("target_feet", Math.min(k, 114.0));
         ScrollMurmurationMotion.BatSlot s = batSlot(j);
         double departAt = 52.0 + j % 6 * 0.35;
         if (k < departAt) {
            return orbitPos(j, k, gY);
         } else if (k < 60.0) {
            double u = sstep(departAt, 60.0, k);
            double[] p0 = orbitPos(j, departAt, gY);
            double ox = FLANKS[0][0];
            double oz = FLANKS[0][1];
            double p1x = tp[0] + ox * 3.4 + s.sepX;
            double p1y = tp[1] + 2.85 + s.sepY * 0.9;
            double p1z = tp[2] + oz * 3.4 + s.sepZ;
            double mx = (p0[0] + p1x) * 0.5 + (j % 2 != 0 ? 1.1 : -1.1);
            double my = gY + 2.7 + s.sepY * 0.6;
            double mz = (p0[2] + p1z) * 0.5;
            return quad3(p0[0], p0[1], p0[2], mx, my, mz, p1x, p1y, p1z, u);
         } else if (k < 114.0) {
            ScrollMurmurationMotion.Centroid cen = passCentroid(k, tp);
            double lag = (j - 5.5) * 0.085;
            ScrollMurmurationMotion.Centroid cLag = k - lag >= 60.0 ? passCentroid(Math.max(60.0, k - lag), tp) : cen;
            double wx = 0.22 * StrictMath.sin(0.55 * k + j * 1.9);
            double wy = 0.18 * StrictMath.cos(0.62 * k + j * 2.3);
            double wz = 0.22 * StrictMath.sin(0.48 * k + j * 1.3);
            return new double[]{
               cLag.x + s.sepX * cen.spread + wx,
               Math.max(gY + 0.35, cLag.y + s.sepY * cen.spread * cen.yMul + wy * cen.yMul),
               cLag.z + s.sepZ * cen.spread + wz
            };
         } else {
            double u = clamp((k - 114.0) / 18.0);
            double a = s.phase0 + u * 2.0;
            double spreadR = 0.75 + 2.45 * StrictMath.pow(u, 0.85);
            return new double[]{tp[0] + StrictMath.cos(a) * spreadR, tp[1] + 3.2 + 3.0 * u + s.sepY * 0.7, tp[2] + StrictMath.sin(a) * spreadR};
         }
      } else {
         return null;
      }
   }

   private static double[] flockCentre(double k, CloverMoveMotion.Context c) {
      if (!(k < 52.0) && !(k > 126.0)) {
         double gY = ground(c);
         double[] tp = c.anchor("target_feet", Math.min(k, 114.0));
         if (k < 60.0) {
            double u = clamp((k - 52.0) / 8.0);
            double ox = FLANKS[0][0];
            double oz = FLANKS[0][1];
            return quad3(0.0, gY + 1.6, 0.0, 0.0, gY + 2.8, tp[2] * 0.5, tp[0] + ox * 3.4, tp[1] + 2.85, tp[2] + oz * 3.4, u);
         } else if (k < 114.0) {
            ScrollMurmurationMotion.Centroid cen = passCentroid(k, tp);
            return new double[]{cen.x, cen.y, cen.z};
         } else {
            ScrollMurmurationMotion.Centroid endC = passCentroid(113.9, tp);
            double u = clamp((k - 114.0) / 14.0);
            return new double[]{endC.x, endC.y + 2.8 * u, endC.z};
         }
      } else {
         return null;
      }
   }

   private static double[] swarmHead(double k, CloverMoveMotion.Context c) {
      if (!(k < 52.0) && !(k > 130.0)) {
         double gY = ground(c);
         double[] tp = c.anchor("target_feet", Math.min(k, 114.0));
         if (k < 60.0) {
            double u = sstep(52.0, 60.0, k);
            double ox = FLANKS[0][0];
            double oz = FLANKS[0][1];
            return quad3(0.0, gY + 1.7, -0.4, 0.5, gY + 3.0, tp[2] * 0.5, tp[0] + ox * 3.4, tp[1] + 2.95, tp[2] + oz * 3.4, u);
         } else if (k < 114.0) {
            ScrollMurmurationMotion.Centroid cen = passCentroid(k, tp);
            return new double[]{cen.x, cen.y, cen.z};
         } else {
            ScrollMurmurationMotion.Centroid endC = passCentroid(113.9, tp);
            double u = clamp((k - 114.0) / 18.0);
            return new double[]{endC.x, endC.y + 3.6 * u, endC.z};
         }
      } else {
         return null;
      }
   }

   private static double[] swarmTail(double kOrig, CloverMoveMotion.Context c) {
      double k = kOrig - 1.6;
      if (!(k < 52.0) && !(kOrig > 130.0)) {
         double gY = ground(c);
         double[] tp = c.anchor("target_feet", Math.min(k, 114.0));
         if (k < 60.0) {
            double u = sstep(52.0, 60.0, k);
            double ox = FLANKS[0][0];
            double oz = FLANKS[0][1];
            return quad3(0.0, gY + 1.6, 0.3, -0.4, gY + 2.8, tp[2] * 0.45, tp[0] + ox * 3.6, tp[1] + 3.0, tp[2] + oz * 3.6, u);
         } else if (k < 114.0) {
            ScrollMurmurationMotion.Centroid cen = passCentroid(k, tp);
            return new double[]{cen.x, cen.y, cen.z};
         } else {
            ScrollMurmurationMotion.Centroid endC = passCentroid(113.9, tp);
            double u = clamp((k - 114.0) / 18.0);
            return new double[]{endC.x + 1.2 * u, endC.y + 2.8 * u, endC.z - 1.0 * u};
         }
      } else {
         return null;
      }
   }

   private record BatSlot(int tier, double phase0, double r, double yBase, double speed, double tilt, double sepX, double sepY, double sepZ) {
   }

   private record Centroid(double x, double y, double z, double spread, double yMul) {
   }
}

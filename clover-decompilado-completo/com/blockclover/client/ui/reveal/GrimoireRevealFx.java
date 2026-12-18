package com.blockclover.client.ui.reveal;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.raceroll.RaceRollPaint;

final class GrimoireRevealFx {
   static final double TAU = Math.PI * 2;
   private static final int BLACK = 656648;
   private static final int[][] PETALS = new int[][]{{0, -2}, {2, -1}, {1, 2}, {-1, 2}, {-2, -1}};
   private static final double[][] PRISMS = new double[][]{
      {-2.0, 18.0, 150.0, 0.11}, {18.0, 14.0, 104.0, 0.2}, {34.0, 10.0, 62.0, 0.3}, {-14.0, 12.0, 190.0, 0.04}, {6.0, 9.0, 50.0, 0.24}
   };
   private static final double[] CHAIN_ANGLES = new double[]{-0.24, -0.19, 0.22, 0.17};

   private GrimoireRevealFx() {
   }

   static double clamp(double k) {
      return k < 0.0 ? 0.0 : (k > 1.0 ? 1.0 : k);
   }

   static double easeOut(double k) {
      return 1.0 - (1.0 - k) * (1.0 - k) * (1.0 - k);
   }

   static double frac(double v) {
      return v - Math.floor(v);
   }

   static double rnd(int i, int n) {
      return CloverTexelSurface.hash01(i, n, 977);
   }

   static int round(double v) {
      return (int)Math.round(v);
   }

   static double sin(double a) {
      return StrictMath.sin(a);
   }

   static double cos(double a) {
      return StrictMath.cos(a);
   }

   static void over(CloverTexelSurface s, double x, double y, int c, double a) {
      if (a > 0.01) {
         over(s, round(x), round(y), c, a);
      }
   }

   static void over(CloverTexelSurface s, int x, int y, int c, double a) {
      if (!(a <= 0.01) && s.inside(x, y)) {
         if (a > 1.0) {
            a = 1.0;
         }

         int v = s.data[y * s.w + x];
         double da = (v >>> 24) / 255.0;
         if (da >= 1.0) {
            s.data[y * s.w + x] = 0xFF000000 | CloverTexelSurface.mix(v, c, a);
         } else {
            double oa = a + da * (1.0 - a);
            RaceRollPaint.glowPx(s, x, y, da <= 0.0 ? c : CloverTexelSurface.mix(v, c, a / oa), oa);
         }
      }
   }

   static void bloom(CloverTexelSurface s, double cx, double cy, double rx, double ry, int c, double a) {
      bloom(s, cx, cy, rx, ry, c, a, 1.0);
   }

   static void bloom(CloverTexelSurface s, double cx, double cy, double rx, double ry, int c, double a, double body) {
      if (!(a <= 0.01) && !(rx < 1.0) && !(ry < 1.0)) {
         int x = round(cx);
         int y = round(cy);

         for (int j = -((int)Math.ceil(ry)); j <= ry; j++) {
            for (int i = -((int)Math.ceil(rx)); i <= rx; i++) {
               double d = i * i / (rx * rx) + j * j / (ry * ry);
               if (d < 1.0) {
                  double k = Math.min(1.0, (1.0 - Math.sqrt(d)) * body);
                  over(s, x + i, y + j, c, a * k * k);
               }
            }
         }
      }
   }

   static void rimGlow(CloverTexelSurface s, int x, int y, int w, int h, int reach, int c, double a) {
      for (int j = -reach; j < h + reach; j++) {
         for (int i = -reach; i < w + reach; i++) {
            if (i >= 0 && j >= 0 && i < w && j < h) {
               i = w - 1;
            } else {
               double d = StatSheetPaint.hypot(Math.max(Math.max(-i, i - w + 1), 0), Math.max(Math.max(-j, j - h + 1), 0));
               if (d < reach) {
                  double k = 1.0 - d / reach;
                  over(s, x + i, y + j, c, a * k * k);
               }
            }
         }
      }
   }

   static void dot(CloverTexelSurface s, double x, double y, int c, double a) {
      over(s, x, y, c, a);
      over(s, x - 1.0, y, c, a * 0.4);
      over(s, x + 1.0, y, c, a * 0.4);
      over(s, x, y - 1.0, c, a * 0.4);
      over(s, x, y + 1.0, c, a * 0.4);
   }

   static void seg(CloverTexelSurface s, double x0, double y0, double x1, double y1, int c, double a0, double a1) {
      double n = Math.max(1.0, Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));

      for (int i = 0; i <= n; i++) {
         double u = i / n;
         over(s, x0 + (x1 - x0) * u, y0 + (y1 - y0) * u, c, a0 + (a1 - a0) * u);
      }
   }

   static void star(CloverTexelSurface s, int x, int y, int r, int c, double a) {
      over(s, x, y, c, a);

      for (int k = 1; k <= r; k++) {
         double f = a * (1.0 - (double)k / (r + 1));
         over(s, x - k, y, c, f);
         over(s, x + k, y, c, f);
         over(s, x, y - k, c, f);
         over(s, x, y + k, c, f);
      }
   }

   static void paint(String element, GrimoireRevealFx.Ctx c) {
      switch (element) {
         case "fire":
            fire(c);
            break;
         case "water":
            water(c);
            break;
         case "plant":
            plant(c);
            break;
         case "ice":
            ice(c);
            break;
         case "wind":
            wind(c);
            break;
         case "bronze":
            bronze(c);
            break;
         case "smoke":
            smoke(c);
            break;
         case "mineral":
            mineral(c);
            break;
         case "lightning":
            lightning(c);
            break;
         case "chain":
            chain(c);
            break;
         case "anti_magic":
            antiMagic(c);
            break;
         default:
            throw new IllegalArgumentException("No reveal effect for element " + element);
      }
   }

   private static void fire(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         double grow = clamp(tb / 0.4);
         rimGlow(s, c.bx, c.by, c.bw, c.bh, 11, G.l(), 0.8 * grow);
         if (c.motion) {
            if (tb < 0.9) {
               double u = tb / 0.9;
               bloom(s, c.cx, c.cy - 50.0 * u, 100.0 + 50.0 * u, 150.0 + 80.0 * u, G.l(), 0.45 * (1.0 - u));

               for (int i = 0; i < 12; i++) {
                  double a = (-Math.PI / 2) + (rnd(i, 1) - 0.5) * 2.2;
                  double d = (130.0 + rnd(i, 2) * 190.0) * easeOut(u);
                  seg(s, c.cx + cos(a) * (d - 9.0), c.cy + sin(a) * (d - 9.0), c.cx + cos(a) * d, c.cy + sin(a) * d, G.hOrL(), 0.0, 0.9 * (1.0 - u));
               }
            }

            for (int i = 0; i < 9; i++) {
               double ph = frac(c.t / (1.3 + rnd(i, 3) * 0.9) + rnd(i, 4));
               int side = i % 3;
               double x0 = side == 0 ? c.bx + rnd(i, 5) * c.bw : (side == 1 ? c.bx - 2 : c.bx + c.bw + 1);
               double y0 = side == 0 ? c.by - 2 : c.by + rnd(i, 5) * c.bh * 0.8;
               double r = 2.0 + (1.0 - ph) * 4.0;
               bloom(
                  s,
                  x0 + sin(ph * 5.0 + i) * 5.0 * ph,
                  y0 - ph * (30.0 + rnd(i, 6) * 45.0),
                  r,
                  r * 1.9,
                  ph < 0.3 ? G.hOrL() : (ph < 0.65 ? G.l() : G.b()),
                  0.8 * (1.0 - ph) * Math.min(1.0, ph * 8.0) * grow
               );
            }
         }
      }
   }

   private static void water(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         double t = c.t;
         double k = easeOut(c.motion ? clamp(tb / 0.5) : 1.0);
         double rx = 118.0 * k;
         double ry = 144.0 * k;
         bloom(s, c.cx, c.cy, rx, ry, G.b(), 0.2);

         for (int i = 0; i < 1100; i++) {
            double a = i / 1100.0 * (Math.PI * 2);
            double wob = c.motion ? sin(a * 5.0 + t * 1.4) * 1.6 + sin(a * 3.0 - t) * 1.2 : 0.0;
            double lit = cos(a - (Math.PI * 5.0 / 4.0));
            double cosA = cos(a);
            double sinA = sin(a);

            for (int q = 0; q < 3.0 + 2.0 * Math.max(0.0, sinA); q++) {
               over(
                  s,
                  c.cx + cosA * (rx + wob - q),
                  c.cy + sinA * (ry + wob - q),
                  q == 0 ? (lit > 0.5 ? G.hOrL() : G.l()) : (q == 1 ? G.l() : G.b()),
                  q == 0 ? 0.55 + 0.4 * Math.max(0.0, lit) : 0.5 - q * 0.08
               );
            }
         }

         for (int i = 0; i < 90; i++) {
            double a = Math.PI * (1.08 + i / 90.0 * 0.3);

            for (int q = 0; q < 2; q++) {
               over(s, c.cx + cos(a) * (rx - 9.0 - q), c.cy + sin(a) * (ry - 9.0 - q), G.hOrL(), 0.7 * k);
            }
         }

         if (c.motion) {
            if (tb < 1.1) {
               for (int i = 0; i < 14; i++) {
                  double a = rnd(i, 1) * (Math.PI * 2);
                  double v = 60.0 + rnd(i, 2) * 70.0;
                  double x = c.cx + cos(a) * (rx + v * tb);
                  double y = c.cy + sin(a) * (ry + v * tb * 0.6) + 190.0 * tb * tb;
                  seg(s, x, y - 4.0, x, y, G.l(), 0.0, 0.85 * (1.0 - tb / 1.1));
               }
            }

            for (int i = 0; i < 6; i++) {
               double ph = frac(t / (3.0 + rnd(i, 3) * 2.0) + rnd(i, 4));
               double x = c.cx + (i % 2 != 0 ? 1 : -1) * (90.0 + rnd(i, 5) * 18.0) + sin(ph * 9.0 + i) * 3.0;
               double y = c.cy + 110 - ph * 220.0;
               double a = 0.7 * sin(Math.PI * ph) * k;
               over(s, x - 1.0, y, G.l(), a);
               over(s, x + 1.0, y, G.l(), a);
               over(s, x, y - 1.0, G.hOrL(), a);
               over(s, x, y + 1.0, G.b(), a);
            }
         }
      }
   }

   private static void plant(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         int[] A = c.A;
         double tb = c.tb;
         double grow = c.motion ? easeOut(clamp(tb / 1.1)) : 1.0;
         CloverUiThemes.Tones leaf = new CloverUiThemes.Tones(A[1], A[2], A[3], A[5]);
         double[][] vines = new double[][]{
            {c.bx + 6, c.by + 150, Math.PI, 0.028, 92.0},
            {c.bx + c.bw - 6, c.by + 150, 0.0, -0.028, 92.0},
            {c.bx + 6, c.by + 60, Math.PI * 11.0 / 10.0, 0.03, 74.0},
            {c.bx + c.bw - 6, c.by + 60, -Math.PI / 10, -0.03, 74.0},
            {c.bx + 40, c.by + 4, -1.9477874452256718, -0.02, 46.0},
            {c.bx + c.bw - 40, c.by + 4, -1.1938052083641213, 0.02, 46.0}
         };

         for (double[] vine : vines) {
            double x = vine[0];
            double y = vine[1];
            double a = vine[2];
            double curl = vine[3];
            double len = vine[4];
            int n = round(len * grow);

            for (int i = 0; i < n; i++) {
               x += cos(a);
               y += sin(a);
               a += curl * (1.0 + i / len);
               s.px(round(x), round(y), A[2]);
               s.px(round(x), round(y) + 1, A[1]);
               if (i % 11 == 6 && i < n - 4) {
                  int sd = i / 11 % 2 != 0 ? 1 : -1;
                  StatSheetPaint.leaf(s, round(x), round(y), cos(a + sd * 1.1), sin(a + sd * 1.1), 7.0, 2.4, leaf, A[0], null);
               }
            }

            if (!(n < len - 1.0)) {
               int fx = round(x);
               int fy = round(y);

               for (int[] p : PETALS) {
                  s.px(fx + p[0], fy + p[1], A[4]);
                  s.px(fx + p[0] - Integer.signum(p[0]), fy + p[1] + (p[1] < 0 ? 1 : -1), CloverTexelSurface.mix(A[4], A[5], 0.5));
               }

               s.px(fx, fy, A[5]);
            }
         }

         if (c.motion) {
            for (int ix = 0; ix < 8; ix++) {
               boolean burst = ix < 4 && tb < 1.4;
               double ph = burst ? tb / 1.4 : frac(c.t / (5.0 + rnd(ix, 1) * 3.0) + rnd(ix, 2));
               double x = burst ? c.cx + cos(rnd(ix, 3) * (Math.PI * 2)) * 150.0 * easeOut(ph) : c.cx - 118 + rnd(ix, 3) * 236.0 + sin(ph * 7.0 + ix) * 9.0;
               double y = burst ? c.cy + sin(rnd(ix, 3) * (Math.PI * 2)) * 150.0 * easeOut(ph) + 30.0 * ph * ph : c.by - 20 + ph * (c.bh + 30);
               double a = (burst ? 1.0 - ph : sin(Math.PI * ph)) * 0.9 * clamp(tb / 0.3);
               over(s, x, y, A[4], a);
               over(s, x + 1.0, y, A[4], a);
               over(s, x, y + 1.0, CloverTexelSurface.mix(A[4], A[1], 0.3), a);
               over(s, x + 1.0, y - 1.0, A[5], a * 0.8);
            }
         }
      }
   }

   private static void ice(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         double t = c.t;
         double snap = c.motion ? easeOut(clamp(tb / 0.28)) : 1.0;

         for (int i = 0; i < 15; i++) {
            boolean top = i < 9;
            boolean right = i % 2 == 0;
            double f = top ? (i + 0.5) / 9.0 : 0.0;
            double x0 = top ? c.bx + 8 + f * (c.bw - 16) : (right ? c.bx + c.bw - 2 : c.bx + 2);
            double y0 = top ? c.by + 3 : c.by + 30 + (i - 9 >> 1) * 70;
            double a = top ? (-Math.PI / 2) + (f - 0.5) * 1.5 : (right ? 0.0 : Math.PI) + (right ? -1 : 1) * (0.55 - (i - 9 >> 1) * 0.5);
            double len = (top ? 34.0 + rnd(i, 1) * 44.0 + (i == 4 ? 22 : 0) : 26.0 + rnd(i, 1) * 14.0) * snap;
            double wid = top ? 3.4 : 2.6;
            double dx = cos(a);
            double dy = sin(a);

            for (int k = 0; k < len; k++) {
               double half = wid * (1.0 - k / len);

               for (int q = -((int)Math.ceil(half)); q <= half; q++) {
                  over(s, x0 + dx * k - dy * q, y0 + dy * k + dx * q, q < -0.3 ? G.hOrL() : (q > half - 0.8 ? G.b() : G.l()), 0.92);
               }
            }

            if (c.motion && snap == 1.0) {
               star(s, round(x0 + dx * len), round(y0 + dy * len), 3, G.hOrL(), StrictMath.pow(Math.max(0.0, sin(t * 1.9 + i * 2.4)), 6.0));
            }
         }

         if (c.motion) {
            if (tb < 0.6) {
               bloom(s, c.cx, c.cy, 150.0, 170.0, G.hOrL(), 0.4 * (1.0 - tb / 0.6));
            }

            for (int i = 0; i < 7; i++) {
               double ph = frac(t / (6.0 + rnd(i, 2) * 3.0) + rnd(i, 3));
               dot(s, c.cx - 120 + rnd(i, 4) * 240.0 + sin(ph * 6.0 + i) * 6.0, c.by - 60 + ph * (c.bh + 80), G.hOrL(), 0.7 * sin(Math.PI * ph) * snap);
            }
         }
      }
   }

   private static void wind(GrimoireRevealFx.Ctx c) {
      CloverTexelSurface s = c.s;
      CloverUiThemes.Tones G = c.G;
      double tb = c.tb;
      if (!c.motion) {
         if (!c.front) {
            for (int i = 0; i < 3; i++) {
               for (int k = 0; k < 60; k++) {
                  double a = Math.PI * (1.1 + k / 60.0 * 0.8);
                  over(s, c.cx + cos(a) * 124.0, c.cy - 70 + i * 70 + sin(a) * 30.0, G.l(), 0.5 * sin(Math.PI * k / 60.0));
               }
            }
         }
      } else {
         if (!c.front && tb < 1.0) {
            for (int arm = 0; arm < 3; arm++) {
               for (int k = 0; k < 46; k++) {
                  double u = tb - k * 0.004;
                  double r = 40.0 + 250.0 * easeOut(clamp(u));
                  double a = arm * (Math.PI * 2) / 3.0 + u * 5.5 - k * 0.022;
                  over(s, c.cx + cos(a) * r, c.cy + sin(a) * r * 0.8, k < 8 ? G.hOrL() : G.l(), (1.0 - tb) * (1.0 - k / 46.0) * 0.85);
               }
            }
         }

         double k0 = clamp(tb / 0.6);

         for (int i = 0; i < 4; i++) {
            double head = c.t * (1.9 + i * 0.23) + i * 1.7;
            int yc = c.cy - 84 + i * 56;
            int rx = 122 + i % 2 * 6;
            int ry = 26 + i % 3 * 5;
            double tilt = (i % 2 != 0 ? 1 : -1) * 0.1;

            for (int k = 0; k < 90; k++) {
               double a = head - k * 0.017;
               double z = sin(a);
               if (z > 0.0 == c.front) {
                  double x = cos(a) * rx;
                  double y = z * ry + x * tilt;
                  double f = (1.0 - k / 90.0) * k0;
                  over(s, c.cx + x, yc + y, k < 14 ? G.hOrL() : G.l(), f * (c.front ? 0.9 : 0.75));
                  if (k < 60) {
                     over(s, c.cx + x, yc + y + 1.0, k < 14 ? G.hOrL() : G.l(), f * 0.7);
                  }

                  if (k < 30) {
                     over(s, c.cx + x, yc + y - 1.0, G.b(), f * 0.6);
                  }
               }
            }
         }
      }
   }

   private static void bronze(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         int[] A = c.A;
         CloverUiThemes.Tones G = c.G;

         for (int i = 0; i < 8; i++) {
            double at = c.motion ? c.tb - i * 0.07 : 1.0;
            if (!(at < 0.0)) {
               boolean right = i < 4;
               int n = right ? i : 7 - i;
               int x = right ? c.bx + c.bw + 21 : c.bx - 22;
               int y = round(c.by + 22 + n * (c.bh - 44) / 3.0);
               int r = 7;
               double a = right ? 0.0 : Math.PI;
               double hot = c.motion ? Math.max(0.0, 1.0 - at / 0.5) : 0.0;
               double gleam = c.motion ? StrictMath.pow(Math.max(0.0, cos(c.t * 0.9 - i / 8.0 * (Math.PI * 2))), 24.0) : 0.0;
               bloom(s, x, y, 18.0, 18.0, G.b(), 0.4 + 0.5 * hot + 0.4 * gleam);

               for (int j = -r; j <= r; j++) {
                  for (int q = -r; q <= r; q++) {
                     double d = StatSheetPaint.hypot(q, j);
                     if (!(d > r + 0.3)) {
                        double lit = (-q - j) / (r * 1.5);
                        int col = d > r - 0.9 ? A[0] : (lit > 0.45 ? A[4] : (lit > 0.0 ? A[3] : (lit > -0.5 ? A[2] : A[1])));
                        if (StatSheetPaint.hypot(q + 2, j + 2) < 1.3) {
                           col = A[5];
                        }

                        s.px(x + q, y + j, CloverTexelSurface.mix(col, G.hOrL(), 0.7 * hot));
                     }
                  }
               }

               if (gleam > 0.3) {
                  star(s, x - 2, y - 2, 4, A[5], gleam);
               }

               if (c.motion && at < 0.45) {
                  for (int k = 0; k < 4; k++) {
                     double sa = a + (rnd(i * 4 + k, 1) - 0.5) * 2.4;
                     double d = 8.0 + 46.0 * easeOut(at / 0.45);
                     seg(
                        s,
                        x + cos(sa) * (d - 5.0),
                        y + sin(sa) * (d - 5.0) + 30.0 * at * at,
                        x + cos(sa) * d,
                        y + sin(sa) * d + 30.0 * at * at,
                        G.hOrL(),
                        0.0,
                        1.0 - at / 0.45
                     );
                  }
               }
            }
         }
      }
   }

   private static void puff(GrimoireRevealFx.Ctx c, double x, double y, double r, double a) {
      bloom(c.s, x, y + r * 0.2, r, r * 0.8, c.A[2], a * 0.8, 2.0);
      bloom(c.s, x, y, r, r * 0.8, c.A[4], a, 2.0);
      bloom(c.s, x - r * 0.25, y - r * 0.25, r * 0.55, r * 0.45, c.G.hOrL(), a * 0.7, 1.5);
   }

   private static void smoke(GrimoireRevealFx.Ctx c) {
      double tb = c.tb;
      double k0 = c.motion ? clamp(tb / 1.2) : 1.0;
      if (c.motion && !c.front && tb < 2.2) {
         for (int i = 0; i < 12; i++) {
            double u = tb / 2.2;
            double a = rnd(i, 1) * (Math.PI * 2);
            double d = (60.0 + rnd(i, 2) * 150.0) * easeOut(u);
            puff(c, c.cx + cos(a) * d * 1.25, c.cy + 40 + sin(a) * d * 0.6 - 20.0 * u, 16.0 + 22.0 * u, 0.55 * (1.0 - u));
         }
      }

      for (int i = 0; i < 12; i++) {
         if (i % 4 == 0 == c.front) {
            double ph = c.motion ? frac(c.t / (7.0 + rnd(i, 3) * 4.0) + rnd(i, 4)) : 0.35 + 0.3 * rnd(i, 4);
            int side = i % 2 != 0 ? 1 : -1;
            double x = c.cx + side * (58.0 + rnd(i, 5) * 62.0) + side * ph * 22.0 + sin(ph * (Math.PI * 2) + i) * 8.0;
            double y = c.by + c.bh - 4 - i / 12.0 * (c.bh * 0.8) - ph * 34.0;
            puff(c, x, y, 24.0 + rnd(i, 7) * 14.0 + ph * 10.0, (c.front ? 0.5 : 0.85) * sin(Math.PI * ph) * k0);
         }
      }
   }

   private static void mineral(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         int[] A = c.A;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         int lightT = CloverTexelSurface.mix(A[4], G.hOrL(), 0.45);
         int midT = CloverTexelSurface.mix(A[2], G.b(), 0.4);
         int darkT = CloverTexelSurface.mix(A[1], G.d(), 0.3);
         int base = c.by + c.bh + 4;

         for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < PRISMS.length; i++) {
               int off = (int)PRISMS[i][0];
               double w = PRISMS[i][1];
               double h = PRISMS[i][2];
               double lean = PRISMS[i][3];
               int n = i + (side > 0 ? 5 : 0);
               double g = c.motion ? clamp((tb - n * 0.05) / 0.32) : 1.0;
               if (!(g <= 0.0)) {
                  int H = round(h * (g < 1.0 ? easeOut(g) * 1.06 : 1.0) * (side > 0 ? 0.92 : 1.0));
                  int x0 = side < 0 ? c.bx - off : c.bx + c.bw + off;

                  for (int j = 0; j < H; j++) {
                     double half = Math.min(w / 2.0, (H - j) * 0.55);
                     double xm = x0 + side * lean * j;

                     for (int q = -((int)Math.ceil(half)); q <= half; q++) {
                        boolean e = Math.abs(q) > half - 1.0;
                        s.px(round(xm + q), base - j, e ? A[0] : (q < -half * 0.25 ? lightT : (q < half * 0.35 ? midT : darkT)));
                     }
                  }

                  if (c.motion && !(g < 1.0)) {
                     double gl = frac(c.t / 4.5 + n * 0.21);
                     if (gl < 0.18) {
                        star(s, round(x0 + side * lean * H * (gl / 0.18) - w * 0.2), round(base - H * (gl / 0.18)), 4, G.hOrL(), sin(Math.PI * gl / 0.18));
                     }
                  }
               }
            }
         }

         if (c.motion && tb < 0.8) {
            for (int ix = 0; ix < 9; ix++) {
               double a = (-Math.PI / 2) + (rnd(ix, 1) - 0.5) * 2.6;
               double d = 150.0 * easeOut(tb / 0.8) * (0.5 + rnd(ix, 2));
               double x = c.cx + cos(a) * d * 1.2;
               double y = c.cy + 60 + sin(a) * d + 120.0 * tb * tb;

               for (int q = -2; q <= 2; q++) {
                  for (int j = -2 + Math.abs(q); j <= 2 - Math.abs(q); j++) {
                     over(s, x + q, y + j, q + j < 0 ? lightT : midT, 1.0 - tb / 0.8);
                  }
               }
            }
         }
      }
   }

   private static void lightning(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         double t = c.t;
         double grow = c.motion ? clamp(tb / 0.25) : 1.0;
         rimGlow(s, c.bx, c.by, c.bw, c.bh, 12, G.l(), 0.72 * grow);
         if (c.motion && tb >= 0.0 && tb < 0.75) {
            double u = tb / 0.75;
            bloom(s, c.cx, c.cy, 150.0 + 40.0 * u, 175.0 + 45.0 * u, G.hOrL(), 0.45 * (1.0 - u));

            for (int i = 0; i < 10; i++) {
               double a = (i + rnd(i, 1)) / 10.0 * (Math.PI * 2);
               double x = c.cx + cos(a) * 56.0;
               double y = c.cy + sin(a) * 76.0;

               for (int k = 1; k <= 6; k++) {
                  double reach = 56.0 + k * 28 * Math.min(1.0, u * 3.2);
                  double nx = c.cx + cos(a) * reach + (rnd(i * 11 + k, 2) - 0.5) * 24.0;
                  double ny = c.cy + sin(a) * (76.0 + k * 24 * Math.min(1.0, u * 3.2)) + (rnd(i * 11 + k, 3) - 0.5) * 20.0;
                  double f = (1.0 - u) * (1.0 - k / 8.0);
                  seg(s, x + 1.0, y + 1.0, nx + 1.0, ny + 1.0, G.b(), f * 0.85, f * 0.85);
                  seg(s, x, y, nx, ny, k < 4 ? G.hOrL() : G.l(), f, f);
                  x = nx;
                  y = ny;
               }
            }
         }

         int beat = c.motion ? (int)Math.floor(t * 8.0) : 0;

         for (int i = 0; i < 6; i++) {
            int seed = beat * 13 + i * 7;
            double a0 = rnd(seed, 4) * (Math.PI * 2);
            double span = 0.45 + rnd(seed, 5) * 0.55;
            double x = c.cx + cos(a0) * (c.bw * 0.5 + 10.0);
            double y = c.cy + sin(a0) * (c.bh * 0.5 + 10.0);

            for (int k = 1; k <= 4; k++) {
               double a = a0 + span * (k / 4.0);
               double r = 10.0 + rnd(seed + k, 6) * 18.0;
               double nx = c.cx + cos(a) * (c.bw * 0.5 + r);
               double ny = c.cy + sin(a) * (c.bh * 0.5 + r);
               seg(s, x + 1.0, y, nx + 1.0, ny, G.b(), 0.55 * grow, 0.55 * grow);
               seg(s, x, y, nx, ny, k < 3 ? G.hOrL() : G.l(), 0.85 * grow, 0.85 * grow);
               x = nx;
               y = ny;
            }
         }

         if (c.motion) {
            for (int i = 0; i < 8; i++) {
               double ph = frac(t / (1.4 + rnd(i, 7) * 1.1) + rnd(i, 8));
               double a = rnd(i, 9) * (Math.PI * 2);
               double d = 78.0 + ph * 68.0;
               double x = c.cx + cos(a) * d;
               double y = c.cy + sin(a) * d * 1.15;
               dot(s, x, y, ph < 0.4 ? G.hOrL() : G.l(), 0.85 * sin(Math.PI * ph) * grow);
               if (i < 4 && ph > 0.3 && ph < 0.65) {
                  star(s, round(x), round(y), 3, G.hOrL(), sin(Math.PI * (ph - 0.3) / 0.35) * 0.85 * grow);
               }
            }
         }
      }
   }

   private static void chain(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         int[] A = c.A;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         double t = c.t;

         for (int i = 0; i < 4; i++) {
            double ts = c.motion ? tb - i * 0.05 : 9.0;
            double a = CHAIN_ANGLES[i];
            if (!(ts <= 0.0)) {
               int x0 = i % 2 != 0 ? c.bx + c.bw - 7 : c.bx + 6;
               int y0 = i > 1 ? c.by + c.bh - 8 : c.by + 7;
               double dx = (i % 2 != 0 ? 1 : -1) * cos(a);
               double dy = sin(a);
               double full = Math.min(((dx > 0.0 ? s.w + 8 : -8) - x0) / dx, ((dy > 0.0 ? s.h + 8 : -8) - y0) / dy);
               int n = (int)Math.floor(full * easeOut(clamp(ts / 0.3)) / 8.0);
               double since = ts - 0.42;
               if (n >= 1) {
                  double slack = 15.0 * (1.0 - clamp(ts / 0.42)) * (1.0 - clamp(ts / 0.42));
                  double snap = since > 0.0 && since < 0.5 ? 1.0 - since / 0.5 : 0.0;
                  double pulse = c.motion && since >= 0.5 ? frac(t / 3.4 + i * 0.27) * (full + 120.0) : -99.0;
                  int[] X = new int[n + 1];
                  int[] Y = new int[n + 1];
                  double[] hot = new double[n + 1];

                  for (int k = 0; k <= n; k++) {
                     int d = k * 8;
                     double off = (sin(d * 0.05 - ts * 17.0 + i * 2) * slack + sin(Math.PI * d / full) * 3.0 * snap * sin(since * 46.0))
                        * Math.min(1.0, d / 48.0);
                     X[k] = round(x0 + dx * d - dy * off);
                     Y[k] = round(y0 + dy * d + dx * off);
                     hot[k] = Math.max(Math.max(snap, 1.0 - Math.abs(d - pulse) / 30.0), 0.0);
                  }

                  for (int k = 0; k <= n; k++) {
                     bloom(s, X[k], Y[k], 10.0, 10.0, hot[k] > 0.5 ? G.l() : G.b(), 0.36 + 0.5 * hot[k]);
                  }

                  if (ts < 0.3) {
                     bloom(s, X[n] + dx * 6.0, Y[n] + dy * 6.0, 16.0, 16.0, G.l(), 0.7);
                  }

                  for (int pass = 0; pass < 2; pass++) {
                     for (int k = 0; k <= n; k++) {
                        int tx = X[Math.min(k + 1, n)] - X[Math.max(k - 1, 0)];
                        int ty = Y[Math.min(k + 1, n)] - Y[Math.max(k - 1, 0)];
                        double len = Math.sqrt(tx * tx + ty * ty);
                        double ux = tx / len;
                        double uy = ty / len;
                        boolean flat = k % 2 == 0;
                        double g = pass != 0 ? 0.0 : 1.2;
                        double ru = 5.5 + g;
                        double rv = (flat ? 3.5 : 1.5) + g;

                        for (int j = -7; j <= 7; j++) {
                           for (int q = -7; q <= 7; q++) {
                              double u = q * ux + j * uy;
                              double v = j * ux - q * uy;
                              double e = flat ? u * u / (ru * ru) + v * v / (rv * rv) : Math.max(Math.abs(u) / ru, Math.abs(v) / rv);
                              if (!(e > 1.0) && (pass == 0 || !flat || !(e < 0.3))) {
                                 s.px(
                                    X[k] + q,
                                    Y[k] + j,
                                    pass != 0 ? CloverTexelSurface.mix(q + j < -1 ? A[4] : (q + j < 2 ? A[3] : A[2]), G.hOrL(), 0.75 * hot[k]) : A[0]
                                 );
                              }
                           }
                        }
                     }
                  }

                  if (ts < 0.3) {
                     for (int j = -12; j <= 12; j++) {
                        for (int qx = -12; qx <= 12; qx++) {
                           double u = qx * dx + j * dy - 6.0;
                           double v = Math.abs(j * dx - qx * dy);
                           double half = u < 0.0 ? 6.0 : (10.0 - u) * 0.6;
                           if (!(u < -4.0) && !(u > 10.0) && !(v > half) && (!(u < 0.0) || !(v < -u * 1.3))) {
                              s.px(
                                 X[n] + qx,
                                 Y[n] + j,
                                 v < 1.2 ? CloverTexelSurface.mix(A[5], G.hOrL(), 0.5) : (v > half - 1.3 ? A[1] : (qx + j < 0 ? A[4] : A[2]))
                              );
                           }
                        }
                     }
                  }

                  if (snap > 0.0) {
                     for (int k = 3; k <= n; k += 7) {
                        star(s, X[k], Y[k], 4, G.hOrL(), snap);
                     }
                  }

                  if (c.motion && !(since < 0.5)) {
                     int pk = round(pulse / 8.0);
                     if (pk <= n) {
                        star(s, X[pk], Y[pk], 4, G.hOrL(), 0.9);
                     }

                     for (int m = 0; m < 2; m++) {
                        double ph = frac(t / (4.0 + rnd(i * 2 + m, 1) * 3.0) + rnd(i * 2 + m, 2));
                        double d = 28.0 + rnd(i * 2 + m, 3) * Math.min(full - 40.0, 190.0);
                        dot(s, x0 + dx * d + sin(ph * 6.0 + m) * 3.0, y0 + dy * d + 4.0 + ph * 30.0, G.l(), 0.75 * sin(Math.PI * ph));
                     }
                  }
               }
            }
         }
      }
   }

   private static void antiMagic(GrimoireRevealFx.Ctx c) {
      if (!c.front) {
         CloverTexelSurface s = c.s;
         CloverUiThemes.Tones G = c.G;
         double tb = c.tb;
         double t = c.t;
         double k0 = c.motion ? clamp(tb / 0.5) : 1.0;
         if (c.motion && tb >= 0.0 && tb < 0.9) {
            double u = tb / 0.9;
            double r = 60.0 + 260.0 * easeOut(u);

            for (int i = 0; i < 700; i++) {
               double a = i / 700.0 * (Math.PI * 2);
               double x = c.cx + cos(a) * r;
               double y = c.cy + sin(a) * r * 0.86;
               over(s, x, y, 656648, 0.9 * (1.0 - u));
               over(s, x + cos(a) * 2.0, y + sin(a) * 2.0, 656648, 0.9 * (1.0 - u));
               if (CloverTexelSurface.hash01(i, 3, 41) < 0.5) {
                  over(s, x + cos(a) * 4.0, y + sin(a) * 4.0, G.b(), 0.7 * (1.0 - u));
               }
            }

            for (int ix = 0; ix < 7; ix++) {
               double a = (ix + rnd(ix, 1)) / 7.0 * (Math.PI * 2);
               double x = c.cx + cos(a) * 70.0;
               double y = c.cy + sin(a) * 90.0;

               for (int k = 1; k <= 7; k++) {
                  double nx = c.cx + cos(a) * (70.0 + k * 24 * Math.min(1.0, u * 3.0)) + (rnd(ix * 9 + k, 2) - 0.5) * 22.0;
                  double ny = c.cy + sin(a) * (90.0 + k * 20 * Math.min(1.0, u * 3.0)) + (rnd(ix * 9 + k, 3) - 0.5) * 16.0;
                  double f = (1.0 - u) * (1.0 - k / 9.0);
                  seg(s, x, y, nx, ny, k < 3 ? G.hOrL() : G.l(), f, f);
                  seg(s, x + 1.0, y + 1.0, nx + 1.0, ny + 1.0, G.b(), f, f);
                  x = nx;
                  y = ny;
               }
            }
         }

         int bw = c.bw;
         int bh = c.bh;

         for (int ix = 0; ix < 26; ix++) {
            int per = 2 * (bw + bh);
            double p = frac(ix / 26.0 + rnd(ix, 11) * 0.02 + (c.motion ? t * 0.006 : 0.0)) * per;
            double out = 4.0 + rnd(ix, 12) * 22.0;
            double x = p < bw ? c.bx + p : (p < bw + bh ? c.bx + bw + out : (p < 2 * bw + bh ? c.bx + bw - (p - bw - bh) : c.bx - out));
            double y = p < bw ? c.by - out : (p < bw + bh ? c.by + p - bw : (p < 2 * bw + bh ? c.by + bh + out : c.by + bh - (p - 2 * bw - bh)));
            double r = (17.0 + rnd(ix, 13) * 14.0) * (c.motion ? 1.0 + 0.12 * sin(t * 0.9 + ix * 1.7) : 1.0) * k0;
            bloom(s, x, y, r * 1.5, r * 1.5, ix % 3 != 0 ? G.b() : G.l(), 0.55, 1.4);
            bloom(s, x + (rnd(ix, 14) - 0.5) * 10.0, y + (rnd(ix, 15) - 0.5) * 10.0, r, r * 0.9, 656648, 0.96, 2.6);
            bloom(s, x + (rnd(ix, 16) - 0.5) * 22.0, y + (rnd(ix, 17) - 0.5) * 22.0, r * 0.6, r * 0.6, 656648, 0.96, 2.6);
         }

         for (int ix = 0; ix < 11; ix++) {
            double ph = c.motion ? frac(t / (3.2 + rnd(ix, 4) * 2.2) + rnd(ix, 5)) : 0.35 + rnd(ix, 5) * 0.3;
            int side = ix % 3;
            double x0 = side == 0 ? c.bx + rnd(ix, 6) * bw : (side == 1 ? c.bx - 16 : c.bx + bw + 16);
            double y0 = side == 0 ? c.by - 4 : c.by + 40 + rnd(ix, 6) * bh * 0.8;
            double x = x0 + sin(ph * 6.0 + ix) * 10.0 * ph;
            double y = y0 - ph * (60.0 + rnd(ix, 7) * 70.0);
            double r = 13.0 + ph * 15.0;
            double a = sin(Math.PI * ph) * k0;
            bloom(s, x, y + r * 0.35, r * 1.25, r * 1.3, G.b(), 0.55 * a);
            bloom(s, x, y, r, r * 1.15, 656648, 0.95 * a, 2.2);
         }

         if (c.motion) {
            for (int ix = 0; ix < 6; ix++) {
               double ph = frac(t / (2.4 + rnd(ix, 8) * 1.6) + rnd(ix, 9));
               dot(
                  s,
                  c.cx - 105 + rnd(ix, 10) * 210.0 + sin(ph * 8.0 + ix) * 5.0,
                  c.by + bh - ph * (bh + 70),
                  ph < 0.5 ? G.hOrL() : G.l(),
                  0.9 * sin(Math.PI * ph) * k0
               );
            }
         }
      }
   }

   record Ctx(
      CloverTexelSurface s, int cx, int cy, int bx, int by, int bw, int bh, double tb, double t, CloverUiThemes.Tones G, int[] A, boolean motion, boolean front
   ) {
      GrimoireRevealFx.Ctx over() {
         return new GrimoireRevealFx.Ctx(this.s, this.cx, this.cy, this.bx, this.by, this.bw, this.bh, this.tb, this.t, this.G, this.A, this.motion, true);
      }
   }
}

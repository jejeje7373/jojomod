package com.blockclover.client.ui.raceroll;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

public final class RaceRollPaint {
   private static final double TAU = Math.PI * 2;

   private RaceRollPaint() {
   }

   public static double turnOf(double dx, double dy) {
      double a = StrictMath.atan2(dx, -dy) / (Math.PI * 2);
      return a < 0.0 ? a + 1.0 : a;
   }

   public static int[] onCircle(int cx, int cy, double r, double turn) {
      return new int[]{(int)Math.round(cx + StrictMath.sin(turn * (Math.PI * 2)) * r), (int)Math.round(cy - StrictMath.cos(turn * (Math.PI * 2)) * r)};
   }

   public static void glowPx(CloverTexelSurface s, int x, int y, int c, double a) {
      if (!(a <= 0.0) && s.inside(x, y)) {
         s.data[y * s.w + x] = Math.min(255, (int)Math.round(a * 255.0)) << 24 | c & 16777215;
      }
   }

   public static void ring(
      CloverTexelSurface s, int cx, int cy, int r0, int r1, List<RaceRollScreenRules.Arc> arcs, IntFunction<CloverUiThemes.Tones> tonesOf, int ink, int only
   ) {
      for (int j = -r1 - 1; j <= r1 + 1; j++) {
         for (int i = -r1 - 1; i <= r1 + 1; i++) {
            double d = StatSheetPaint.hypot(i + 0.5, j + 0.5);
            if (!(d < r0 - 1) && !(d > r1 + 1)) {
               double a = turnOf(i + 0.5, j + 0.5);
               int k = -1;

               for (int n = 0; n < arcs.size(); n++) {
                  if (a >= arcs.get(n).from() && a < arcs.get(n).to()) {
                     k = n;
                     break;
                  }
               }

               if (k < 0) {
                  k = arcs.size() - 1;
                  a++;
               }

               if (only < 0 || k == only) {
                  RaceRollScreenRules.Arc arc = arcs.get(k);
                  double edge = Math.min(a - arc.from(), arc.to() - a) * (Math.PI * 2) * d;
                  if (!(d < r0) && !(d > r1) && !(edge < 0.55)) {
                     CloverUiThemes.Tones T = tonesOf.apply(k);
                     double w = (d - r0) / (r1 - r0);
                     s.px(cx + i, cy + j, w < 0.14 || w > 0.86 ? T.d() : (!(w < 0.3) && !(w > 0.7) ? (!(w < 0.42) && !(w > 0.58) ? T.hOrL() : T.l()) : T.b()));
                  } else if (only < 0) {
                     s.px(cx + i, cy + j, ink);
                  }
               }
            }
         }
      }
   }

   public static void sprite(CloverTexelSurface s, int cx, int cy, String[] rows, Map<Character, Integer> pal, int k) {
      int x = cx - (rows[0].length() * k >> 1);
      int y = cy - (rows.length * k >> 1);

      for (int j = 0; j < rows.length; j++) {
         String row = rows[j];

         for (int i = 0; i < row.length(); i++) {
            Integer c = pal.get(row.charAt(i));
            if (c != null) {
               s.rect(x + i * k, y + j * k, k, k, c);
            }
         }
      }
   }

   public static void sprite(CloverTexelSurface s, int cx, int cy, String[] rows, Map<Character, Integer> pal) {
      sprite(s, cx, cy, rows, pal, 1);
   }

   public static void gem(CloverTexelSurface s, int cx, int cy, int r, CloverUiThemes.Tones T, int ink) {
      double table = r * 0.42;

      for (int j = -r - 1; j <= r; j++) {
         for (int i = -r - 1; i <= r; i++) {
            double x = i + 0.5;
            double y = j + 0.5;
            double m = Math.abs(x) + Math.abs(y);
            if (!(m > r + 1)) {
               s.px(
                  cx + i,
                  cy + j,
                  m > r ? ink : (m <= table ? (x + y < 0.0 ? T.hOrL() : T.l()) : (x < 0.0 && y < 0.0 ? T.l() : (x > 0.0 && y > 0.0 ? T.d() : T.b())))
               );
            }
         }
      }
   }

   public static int[] banner(CloverTexelSurface s, int cx, int y, String text, StatSheetPaint.Pal P) {
      return banner(s, cx, y, text, P, 2, 16);
   }

   public static int[] banner(CloverTexelSurface s, int cx, int y, String text, StatSheetPaint.Pal P, int scale, int pad) {
      int tail = 16;
      int drop = 5;
      CloverUiThemes.Tones T = P.parch;
      CloverTexelSurface.Text o = CloverTexelSurface.Text.of("display").scale(scale).tracking(2);
      int h = CloverTexelSurface.capOf("display", scale) + 10;
      int w = CloverTexelSurface.measure(text, o) + pad * 2;
      int x = (int)Math.round(cx - w / 2.0);

      for (int Y = y - 1; Y <= y + h + drop; Y++) {
         for (int X = x - tail - 1; X <= x + w + tail; X++) {
            int j = Y - y;
            double grain = CloverTexelSurface.hash01(X >> 1, Y, 23);
            boolean front = front(X, Y, x, y, w, h);
            RaceRollPaint.TailAt q = front ? null : tailAt(X, Y, cx, x, y, w, h, tail, drop);
            Integer c = null;
            if (front) {
               int e = Math.min(X - x, x + w - 1 - X);
               c = grain < 0.1 ? T.d() : (grain > 0.92 ? T.l() : T.b());
               if (j == 0) {
                  c = T.l();
               } else if (j == h - 1) {
                  c = T.d();
               } else if (j == 2 || j == h - 3) {
                  c = CloverTexelSurface.hash01(X, Y, 31) < 0.25 ? P.gold.l() : P.gold.b();
               } else if (e < 8 && CloverTexelSurface.hash01(X, Y, 29) < 0.6 - e * 0.07) {
                  c = T.d();
               }
            } else if (q != null) {
               c = q.inn() >= 0
                  ? CloverTexelSurface.shade(T.d(), -0.55)
                  : (grain < 0.15 ? CloverTexelSurface.shade(T.d(), -0.3) : CloverTexelSurface.shade(T.d(), -0.12));
               if (q.inn() < 0) {
                  if (q.j() == 0) {
                     c = T.d();
                  } else if (q.j() == h - 1) {
                     c = CloverTexelSurface.shade(T.d(), -0.45);
                  } else if (q.j() == 2 || q.j() == h - 3) {
                     c = P.gold.d();
                  } else if (q.inn() >= -4 && CloverTexelSurface.hash01(X, Y, 33) < 0.7 + q.inn() * 0.15) {
                     c = CloverTexelSurface.shade(T.d(), -0.45);
                  }
               }
            } else if (any(X + 1, Y, cx, x, y, w, h, tail, drop)
               || any(X - 1, Y, cx, x, y, w, h, tail, drop)
               || any(X, Y + 1, cx, x, y, w, h, tail, drop)
               || any(X, Y - 1, cx, x, y, w, h, tail, drop)) {
               c = P.ink;
            }

            if (c != null) {
               s.px(X, Y, c);
            }
         }
      }

      StatSheetPaint.type(s, text, cx, y + 5, o.colour(P.parchInk).align(CloverTexelSurface.Align.CENTRE).shadow(CloverTexelSurface.shade(T.d(), -0.08)));
      return new int[]{x, y, w, h};
   }

   private static boolean front(int X, int Y, int x, int y, int w, int h) {
      return X >= x && X < x + w && Y >= y && Y < y + h;
   }

   private static RaceRollPaint.TailAt tailAt(int X, int Y, int cx, int x, int y, int w, int h, int tail, int drop) {
      int inn = X < cx ? X - x : x + w - 1 - X;
      int j = Y - y - drop;
      if (inn >= 6 || inn < -tail || j < 0 || j >= h) {
         return null;
      } else if (inn < 0) {
         return inn + tail >= 7.0 - Math.abs(j - (h - 1) / 2.0) * 14.0 / h ? new RaceRollPaint.TailAt(inn, j) : null;
      } else {
         return Y >= y + h && inn + Y - y - h < drop ? new RaceRollPaint.TailAt(inn, j) : null;
      }
   }

   private static boolean any(int X, int Y, int cx, int x, int y, int w, int h, int tail, int drop) {
      return front(X, Y, x, y, w, h) || tailAt(X, Y, cx, x, y, w, h, tail, drop) != null;
   }

   public static void mark(CloverTexelSurface s, int x, int y, boolean plus, CloverUiThemes.Tones T, int ink, int n) {
      int th = n > 7 ? 3 : 1;
      int a = n - th >> 1;
      s.rect(x, y, n, n, T.d());
      s.hline(x, y, n, ink);
      s.vline(x, y, n, ink);
      s.rect(x + 1, y + a, n - 2, th, T.hOrL());
      if (plus) {
         s.rect(x + a, y + 1, th, n - 2, T.hOrL());
      }
   }

   public static void halo(CloverTexelSurface s, int cx, int cy, int r0, int r1, int c) {
      double strength = 0.85;
      int seed = 71;

      for (int j = -r1; j <= r1; j++) {
         for (int i = -r1; i <= r1; i++) {
            double d = StatSheetPaint.hypot(i + 0.5, j + 0.5);
            if (!(d < r0) && !(d > r1)) {
               double k = 1.0 - (d - r0) / (r1 - r0);
               glowPx(s, cx + i, cy + j, c, strength * Math.floor(k * k * 6.0 + CloverTexelSurface.hash01(cx + i, cy + j, seed)) / 6.0);
            }
         }
      }
   }

   public static void burstRing(CloverTexelSurface s, int cx, int cy, int r, int core, int fringe) {
      int seed = 73;

      for (int j = -r - 5; j <= r + 5; j++) {
         for (int i = -r - 5; i <= r + 5; i++) {
            double e = Math.abs(StatSheetPaint.hypot(i + 0.5, j + 0.5) - r);
            double n = CloverTexelSurface.hash01(cx + i, cy + j, seed);
            if (e < 0.9) {
               glowPx(s, cx + i, cy + j, core, 1.0);
            } else if (e < 2.5) {
               if (n < 0.7) {
                  glowPx(s, cx + i, cy + j, fringe, 0.7);
               }
            } else if (e < 5.0 && n < 0.3) {
               glowPx(s, cx + i, cy + j, fringe, 0.4);
            }
         }
      }
   }

   public static void dread(CloverTexelSurface s, int x, int y, int w, int h, int c, int depth) {
      int seed = 79;

      for (int j = 0; j < h; j++) {
         for (int i = 0; i < w; i++) {
            int e = Math.min(Math.min(i, j), Math.min(w - 1 - i, h - 1 - j));
            if (e < depth) {
               double k = 1.0 - (double)e / depth;
               if (CloverTexelSurface.hash01(x + i, y + j, seed) < k * k * 0.85) {
                  glowPx(s, x + i, y + j, c, 0.3 + 0.6 * k);
               }
            }
         }
      }
   }

   public static void keycap(CloverTexelSurface s, int x, int y, int w, String key, StatSheetPaint.Pal P) {
      s.rect(x + 1, y, w - 2, 11, P.ink);
      s.rect(x, y + 1, w, 9, P.ink);
      s.rect(x + 1, y + 1, w - 2, 8, P.keycap);
      s.hline(x + 1, y + 9, w - 2, CloverTexelSurface.shade(P.keycap, -0.35));
      StatSheetPaint.type(s, key, x + w / 2.0, y + 2, CloverTexelSurface.Text.of("text").colour(P.keyInk).align(CloverTexelSurface.Align.CENTRE));
   }

   public static void hair(CloverTexelSurface s, int x, int y, int w, int colour, int seed) {
      for (int i = 0; i < w; i++) {
         int e = Math.min(i, w - 1 - i);
         double a = e < 16 ? e / 16.0 : 1.0;
         if ((i * 7 + seed * 13) % 97 / 97.0 < a) {
            s.px(x + i, y, colour);
         }
      }
   }

   public static CloverTexelSurface book(int W, int H, int[] left, int[] right, int footerY, StatSheetPaint.Pal P) {
      CloverTexelSurface s = new CloverTexelSurface(W, H);
      StatSheetPaint.field(s, 0, 0, W, H, P.cover, "cover", 5);
      StatSheetPaint.rim(s, 0, 0, W, H, P, 4, P.gold, false);
      StatSheetPaint.tooling(s, 6, 6, W - 12, H - 12, P.cover, 3);
      StatSheetPaint.tooling(s, 9, 9, W - 18, H - 18, P.cover, 2);
      int[][] pg = new int[][]{left, right};

      for (int k = 0; k < 2; k++) {
         int[] r = pg[k];
         int[] inner = StatSheetPaint.panel(s, r[0], r[1], r[2], r[3], P, "page", null, true, k == 1 ? 17 : 13, 3, false);
         int deep = k == 1 ? 4 : 6;

         for (int d = 0; d < deep; d++) {
            int gx = k == 1 ? inner[0] + d : inner[0] + inner[2] - 1 - d;

            for (int j = inner[1] + 1; j < inner[1] + inner[3] - 1; j++) {
               if (CloverTexelSurface.hash01(gx, j, 47) < 0.7 * (1.0 - (double)d / deep)) {
                  s.px(gx, j, P.shadow);
               }
            }
         }

         int x1 = r[0] + r[2] - 1;
         int y1 = r[1] + r[3] - 1;
         StatSheetPaint.cornerCap(s, r[0], r[1], "tl", P, 12);
         StatSheetPaint.cornerCap(s, x1, r[1], "tr", P, 12);
         StatSheetPaint.cornerCap(s, r[0], y1, "bl", P, 12);
         StatSheetPaint.cornerCap(s, x1, y1, "br", P, 12);
      }

      int sx = left[0] + left[2];
      int sw = right[0] - sx;
      int spine = sx + (sw >> 1);

      for (int jx = left[1] + 2; jx < left[1] + left[3] - 2; jx++) {
         for (int i = 0; i < sw; i++) {
            s.px(sx + i, jx, i != 0 && i != sw - 1 ? CloverTexelSurface.shade(P.cover.d(), -0.3) : P.ink);
         }

         if (jx % 6 < 2) {
            s.px(spine, jx, jx % 12 >= 6 ? P.leaf.b() : P.gold.d());
         }
      }

      StatSheetPaint.cross(s, spine, H >> 1, P, 6, 9, 4, 1, P.leaf);

      for (int[] r : pg) {
         StatSheetPaint.cross(s, r[0] + (r[2] >> 1), 7, P, 2, 4, 2, 0, null);
      }

      StatSheetPaint.Mask vmask = (x, y) -> !inPage(pg, x, y, 4) && !onCap(pg, x, y);
      int[][] vines = new int[][]{
         {16, H - 8, 1, 0, 236, 52},
         {7, H - 18, 0, -1, 168, 46},
         {W - 17, 7, -1, 0, 204, 50},
         {W - 8, 18, 0, 1, 132, 44},
         {16, 7, 1, 0, 118, 48},
         {7, 18, 0, 1, 86, 42},
         {W - 17, H - 8, -1, 0, 128, 50},
         {W - 8, H - 18, 0, -1, 92, 46}
      };
      double[] phases = new double[]{0.6, 2.1, 3.4, 1.2, 4.0, 0.3, 1.9, 5.1};
      int[] seeds = new int[]{3, 6, 9, 12, 18, 21, 24, 27};
      int[][] clovers = new int[][]{{96, 188}, {84}, {120}, new int[0], {64}, new int[0], {72}, new int[0]};

      for (int i = 0; i < vines.length; i++) {
         int[] v = vines[i];
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(v[0], v[1], v[2], v[3], v[4], 2.0, v[5], phases[i]), P, seeds[i], 11, 30, clovers[i], vmask);
      }

      StatSheetPaint.vine(s, StatSheetPaint.vinePath(spine, left[1] + left[3] + 3, 0, -1, 74, 1.0, 36.0, 0.0), P, 15, 13, 26, new int[0], vmask);
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(spine, left[1] - 4, 0, 1, 58, 1.0, 34.0, 3.1), P, 30, 13, 24, new int[0], vmask);
      StatSheetPaint.cornerCap(s, 0, 0, "tl", P, 22);
      StatSheetPaint.cornerCap(s, W - 1, 0, "tr", P, 22);
      StatSheetPaint.cornerCap(s, 0, H - 1, "bl", P, 22);
      StatSheetPaint.cornerCap(s, W - 1, H - 1, "br", P, 22);
      StatSheetPaint.Mask mmask = (x, y) -> !inPage(pg, x, y, 0);
      StatSheetPaint.Grooves groove = (x, y) -> {
         for (int g : new int[]{6, 7, 9, 10}) {
            if (x == g || y == g || x == W - 1 - g || y == H - 1 - g) {
               return true;
            }
         }

         return false;
      };
      int[][] moss = new int[][]{
         {34, H - 6, 20, 6},
         {6, H - 36, 6, 16},
         {W - 36, 6, 20, 6},
         {W - 6, 36, 6, 15},
         {spine, H - 8, 9, 7},
         {40, 6, 13, 5},
         {6, 40, 5, 11},
         {W - 40, H - 6, 14, 5},
         {W - 6, H - 40, 5, 12},
         {spine, 8, 8, 6},
         {(W >> 1) + 64, 6, 10, 4},
         {(W >> 1) + 150, H - 6, 11, 4},
         {6, (H >> 1) - 24, 4, 9},
         {W - 6, (H >> 1) + 34, 4, 9}
      };

      for (int i = 0; i < moss.length; i++) {
         int[] m = moss[i];
         StatSheetPaint.moss(s, m[0], m[1], m[2], m[3], P, 21 + i, 0.6, mmask, groove);
      }

      hair(s, right[0] + 8, footerY, right[2] - 16, P.gold.d(), 9);
      return s;
   }

   private static boolean inPage(int[][] pg, int x, int y, int inset) {
      for (int[] r : pg) {
         if (x >= r[0] + inset && x < r[0] + r[2] - inset && y >= r[1] + inset && y < r[1] + r[3] - inset) {
            return true;
         }
      }

      return false;
   }

   private static boolean onCap(int[][] pg, int x, int y) {
      for (int[] r : pg) {
         if ((x >= r[0] - 1 && x <= r[0] + 13 || x >= r[0] + r[2] - 14 && x <= r[0] + r[2])
            && (y >= r[1] - 1 && y <= r[1] + 13 || y >= r[1] + r[3] - 14 && y <= r[1] + r[3])) {
            return true;
         }
      }

      return false;
   }

   private record TailAt(int inn, int j) {
   }
}

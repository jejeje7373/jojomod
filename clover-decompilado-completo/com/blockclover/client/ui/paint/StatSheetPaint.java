package com.blockclover.client.ui.paint;

import com.blockclover.client.ui.customize.CustomizeScreenRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import org.jspecify.annotations.Nullable;

public final class StatSheetPaint {
   private static final String[] CLOVER_BULLET = new String[]{".hl.lb.", ".lbbbd.", "l..b..b", "lbbdbbd", ".bd.bd."};
   private static final String[] CLOVER_SPRIG = new String[]{
      "..hl.lb..", ".hlbbbbd.", "..lbbbd..", "hl..b..lb", "lbb.d.bbd", ".lbbdbbd.", "..bd.bd..", "....d....", "...d....."
   };
   private static final String[] DIAMOND = new String[]{"..o..", ".olo.", "olhbo", ".obo.", "..o.."};
   private static final String[] OUTFIT_ICON = new String[]{
      "...oo...oo...",
      "..ogbo.obgo..",
      ".oglbo.obdgo.",
      "ohlbbbobbbbdo",
      "olbollbbbobdo",
      "obbolbbbdobdo",
      ".ooogygygooo.",
      "...olbbbdo...",
      "..oglbbbdgo..",
      "..olbbobbdo..",
      "..oooo.oooo.."
   };
   private static final Map<Character, Integer> OUTFIT_ICON_PAL = Map.of(
      'o', 1446157, 'h', 15891819, 'l', 14044999, 'b', 10759728, 'd', 7215905, 'g', 16048028, 'y', 13212746
   );
   private static final String[][] ALERT = new String[][]{
      {".ooo.", "ohhro", "ohrro", "orrdo", "obrdo", ".ooo.", "orrro", "obrdo", ".ooo."},
      {".ooo.", "ohhro", "ohbro", "obrro", "obrdo", ".oro.", ".ooo.", ".....", "ohrro", "obrdo", ".ooo."},
      {"..ooo..", ".ohhro.", "ohhrrdo", "ohrrrdo", "ohrrbdo", ".orrdo.", ".obrdo.", "..ooo..", ".......", ".ohrro.", ".obrdo.", ".obddo.", "..ooo.."}
   };
   private static final Map<Character, Integer> ALERT_INK = Map.of('o', 2689289, 'h', 16750720, 'r', 16726327, 'b', 16062757, 'd', 13175066);

   private StatSheetPaint() {
   }

   public static CloverUiThemes.Tones tones(int d, int b, int l) {
      return new CloverUiThemes.Tones(d, b, l, null);
   }

   public static CloverUiThemes.Tones tones(int d, int b, int l, int h) {
      return new CloverUiThemes.Tones(d, b, l, h);
   }

   public static double hypot(double a, double b) {
      double x = Math.abs(a);
      double y = Math.abs(b);
      double max = Math.max(x, y);
      if (max == 0.0) {
         return 0.0;
      } else {
         double sum = 0.0;
         double compensation = 0.0;

         for (double v : new double[]{x, y}) {
            double n = v / max;
            double summand = n * n - compensation;
            double preliminary = sum + summand;
            compensation = preliminary - sum - summand;
            sum = preliminary;
         }

         return Math.sqrt(sum) * max;
      }
   }

   static int round(double v) {
      return (int)Math.round(v);
   }

   public static int type(CloverTexelSurface s, String text, double x, int y, CloverTexelSurface.Text o) {
      int w = CloverTexelSurface.measure(text, o);

      int left = switch (o.align()) {
         case CENTRE -> round(x - w / 2.0);
         case RIGHT -> round(x - w);
         case LEFT -> round(x);
      };
      return s.type(text, left, y, o.align(CloverTexelSurface.Align.LEFT));
   }

   public static void field(CloverTexelSurface s, int x, int y, int w, int h, CloverUiThemes.Tones tones, String kind, int seed) {
      for (int j = 0; j < h; j++) {
         double v = (double)j / Math.max(1, h - 1);

         for (int i = 0; i < w; i++) {
            int X = x + i;
            int Y = y + j;
            int c = tones.b();
            double n = CloverTexelSurface.hash01(X, Y, seed);
            if (kind.equals("parchment")) {
               double f = CloverTexelSurface.hash01(X >> 1, Y, seed + 3);
               if (f < 0.09) {
                  c = tones.d();
               } else if (f > 0.93) {
                  c = tones.l();
               }

               int edge = Math.min(Math.min(i, j), Math.min(w - 1 - i, h - 1 - j));
               if (edge < 6 && n < (6 - edge) / 9.0) {
                  c = CloverTexelSurface.mix(c, tones.d(), 0.65);
               }

               if (edge < 2 && n < 0.5) {
                  c = tones.d();
               }
            } else if (!kind.equals("leather") && !kind.equals("cover")) {
               if (n < 0.07) {
                  c = tones.d();
               } else if (n > 0.975) {
                  c = tones.l();
               }

               if (v < 0.08 && CloverTexelSurface.hash01(X, Y, seed + 2) < (0.08 - v) * 6.0) {
                  c = tones.l();
               }
            } else {
               double g = CloverTexelSurface.hash01(X >> 1, Y >> 1, seed + 5);
               if (g < 0.16) {
                  c = tones.d();
               } else if (g > 0.95) {
                  c = tones.l();
               }

               if (n < 0.04) {
                  c = tones.l();
               }

               if (v > 0.62 && CloverTexelSurface.hash01(X, Y, seed + 9) < (v - 0.62) * 1.1) {
                  c = tones.d();
               }
            }

            s.px(X, Y, c);
         }
      }
   }

   public static void shadeOver(CloverTexelSurface s, int x, int y, int w, int h, int colour, StatSheetPaint.ShadeFn fn, int seed) {
      for (int j = 0; j < h; j++) {
         double v = (j + 0.5) / h;

         for (int i = 0; i < w; i++) {
            double a = fn.at((i + 0.5) / w, v);
            if (a > 0.0 && CloverTexelSurface.hash01(x + i, y + j, seed) < a) {
               s.px(x + i, y + j, colour);
            }
         }
      }
   }

   public static int[] rim(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, int cut, CloverUiThemes.Tones gold, boolean thin) {
      boolean[] layers = thin ? new boolean[]{false, true, false} : new boolean[]{false, true, true, false};

      for (int k = 0; k < layers.length; k++) {
         boolean g = layers[k];
         int x0 = x + k;
         int y0 = y + k;
         int x1 = x + w - 1 - k;
         int y1 = y + h - 1 - k;
         int c = Math.max(0, cut - k);
         int top = g ? (k == 1 ? gold.l() : gold.b()) : P.ink;
         int bottom = g ? (k == 1 ? gold.d() : CloverTexelSurface.mix(gold.b(), gold.d(), 0.5)) : P.ink;

         for (int i = x0 + c; i <= x1 - c; i++) {
            s.px(i, y0, top);
            s.px(i, y1, bottom);
         }

         for (int j = y0 + c; j <= y1 - c; j++) {
            s.px(x0, j, top);
            s.px(x1, j, bottom);
         }

         for (int d = 0; d < c; d++) {
            int lit = g ? gold.b() : P.ink;
            int dark = g ? gold.d() : P.ink;
            s.px(x0 + c - d, y0 + d, lit);
            s.px(x0 + d, y0 + c - d, lit);
            s.px(x1 - c + d, y0 + d, lit);
            s.px(x1 - d, y0 + c - d, dark);
            s.px(x0 + c - d, y1 - d, lit);
            s.px(x0 + d, y1 - c + d, dark);
            s.px(x1 - c + d, y1 - d, dark);
            s.px(x1 - d, y1 - c + d, dark);
         }
      }

      int t = layers.length;
      return new int[]{x + t, y + t, w - 2 * t, h - 2 * t};
   }

   public static void cornerCap(CloverTexelSurface s, int x, int y, String corner, StatSheetPaint.Pal P, int arm) {
      cornerCap(s, x, y, corner, P, arm, P.filigree);
   }

   public static void cornerCap(CloverTexelSurface s, int x, int y, String corner, StatSheetPaint.Pal P, int arm, CloverUiThemes.Tones F) {
      int sx = !corner.equals("tr") && !corner.equals("br") ? 1 : -1;
      int sy = !corner.equals("bl") && !corner.equals("br") ? 1 : -1;
      boolean litH = sy > 0;
      boolean litV = sx > 0;

      for (int d = 0; d < 4; d++) {
         int len = arm - d;

         for (int i = d; i < len; i++) {
            boolean end = len - i <= 2 && d != 0 && d != 3;
            s.px(x + sx * i, y + sy * d, end ? F.d() : capLayer(P, F, d, litH));
            s.px(x + sx * d, y + sy * i, end ? F.d() : capLayer(P, F, d, litV));
         }

         s.px(x + sx * len, y + sy * d, P.ink);
         s.px(x + sx * d, y + sy * len, P.ink);
      }

      s.px(x + sx, y + sy, F.hOrL());
      s.px(x + sx * 2, y + sy, F.l());
      s.px(x + sx, y + sy * 2, F.l());
      s.px(x + sx * 2, y + sy * 2, F.d());
      int k = 6;
      CloverUiThemes.Tones G = P.touches ? P.leaf : null;
      boolean big = arm >= 16;
      boolean stone = G != null && big;
      if (!stone) {
         s.px(x + sx * k, y + sy * (k - 1), P.ink);
         s.px(x + sx * (k - 1), y + sy * k, P.ink);
         s.px(x + sx * (k + 1), y + sy * k, P.ink);
         s.px(x + sx * k, y + sy * (k + 1), P.ink);
         s.px(x + sx * k, y + sy * k, G != null ? G.hOrL() : F.l());
      }

      if (big) {
         for (int i = stone ? k + 2 : 6; i < arm - 4; i++) {
            s.px(x + sx * i, y + sy * 5, F.d());
            s.px(x + sx * 5, y + sy * i, F.d());
         }

         s.px(x + sx * (arm - 4), y + sy * 5, F.l());
         s.px(x + sx * (arm - 3), y + sy * 5, P.ink);
         s.px(x + sx * (arm - 4), y + sy * 4, F.b());
         s.px(x + sx * 5, y + sy * (arm - 4), F.l());
         s.px(x + sx * 5, y + sy * (arm - 3), P.ink);
         s.px(x + sx * 4, y + sy * (arm - 4), F.b());
         int a = k + (stone ? 2 : 1);
         int b = k + (stone ? 3 : 2);
         s.px(x + sx * a, y + sy * a, F.b());
         s.px(x + sx * b, y + sy * b, F.d());
      }

      if (stone) {
         int cx = x + sx * k;
         int cy = y + sy * k;
         int[][] ring = new int[][]{{0, -2}, {-2, 0}, {2, 0}, {0, 2}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

         for (int[] o : ring) {
            s.px(cx + o[0], cy + o[1], P.ink);
         }

         s.px(cx, cy - 1, G.hOrL());
         s.px(cx - 1, cy, G.l());
         s.px(cx, cy, G.l());
         s.px(cx + 1, cy, G.d());
         s.px(cx, cy + 1, G.d());
      }
   }

   private static int capLayer(StatSheetPaint.Pal P, CloverUiThemes.Tones F, int d, boolean lit) {
      return d != 0 && d != 3 ? (d == 1 ? (lit ? F.l() : F.b()) : (lit ? F.b() : F.d())) : P.ink;
   }

   public static void tooling(CloverTexelSurface s, int x, int y, int w, int h, CloverUiThemes.Tones tones, int cut) {
      int dark = CloverTexelSurface.shade(tones.d(), -0.35);
      int lip = tones.l();

      for (int i = x + cut; i < x + w - cut; i++) {
         s.px(i, y, dark);
         s.px(i, y + 1, lip);
         s.px(i, y + h - 1, dark);
         s.px(i, y + h, lip);
      }

      for (int j = y + cut; j < y + h - cut; j++) {
         s.px(x, j, dark);
         s.px(x + 1, j, lip);
         s.px(x + w - 1, j, dark);
         s.px(x + w, j, lip);
      }

      for (int d = 0; d < cut; d++) {
         s.px(x + cut - d, y + d, dark);
         s.px(x + w - 1 - cut + d, y + d, dark);
         s.px(x + d, y + h - 1 - cut + d, dark);
         s.px(x + w - 1 - d, y + h - 1 - cut + d, dark);
      }
   }

   public static void dropShadow(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, int depth) {
      for (int k = 1; k <= depth; k++) {
         double a = 0.75 * (1.0 - (double)(k - 1) / depth);

         for (int i = x + k; i < x + w + k; i++) {
            if (CloverTexelSurface.hash01(i, y + h - 1 + k, 41) < a) {
               s.px(i, y + h - 1 + k, P.shadow);
            }
         }

         for (int j = y + k; j < y + h + k - 1; j++) {
            if (CloverTexelSurface.hash01(x + w - 1 + k, j, 43) < a) {
               s.px(x + w - 1 + k, j, P.shadow);
            }
         }
      }
   }

   public static int[] panel(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      int h,
      StatSheetPaint.Pal P,
      String kind,
      @Nullable CloverUiThemes.Tones tones,
      boolean shadow,
      int seed,
      int cut,
      boolean thin
   ) {
      return panel(s, x, y, w, h, P, kind, tones, shadow, seed, cut, thin, P.gold);
   }

   public static int[] panel(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      int h,
      StatSheetPaint.Pal P,
      String kind,
      @Nullable CloverUiThemes.Tones tones,
      boolean shadow,
      int seed,
      int cut,
      boolean thin,
      CloverUiThemes.Tones gold
   ) {
      CloverUiThemes.Tones T = tones != null ? tones : (kind.equals("parchment") ? P.parch : (kind.equals("cover") ? P.cover : P.page));
      if (shadow) {
         dropShadow(s, x, y, w, h, P, 4);
      }

      field(s, x, y, w, h, T, kind, seed);
      int[] inner = rim(s, x, y, w, h, P, cut, gold, thin);
      s.hline(inner[0] + 1, inner[1], inner[2] - 2, kind.equals("parchment") ? T.l() : CloverTexelSurface.shade(T.b(), 0.06));
      s.hline(inner[0] + 1, inner[1] + inner[3] - 1, inner[2] - 2, T.d());
      return inner;
   }

   public static void band(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, boolean corners) {
      s.rect(x, y, w, h, P.band);
      s.hline(x, y, w, P.ink);

      for (int i = 0; i < w; i++) {
         if (CloverTexelSurface.hash01(x + i, y + 1, 91) < 0.55) {
            s.px(x + i, y + 1, CloverTexelSurface.shade(P.band, -0.35));
         }
      }

      s.hline(x, y + h - 1, w, CloverTexelSurface.shade(P.page.b(), 0.07));
      if (corners) {
         CloverUiThemes.Tones g = P.gold;
         int[][] cs = new int[][]{{x, y + 1, 1, 1}, {x + w - 1, y + 1, -1, 1}, {x, y + h - 2, 1, -1}, {x + w - 1, y + h - 2, -1, -1}};

         for (int[] c : cs) {
            for (int k = 0; k < 5; k++) {
               s.px(c[0] + c[2] * k, c[1], k == 0 ? g.l() : g.b());
               s.px(c[0], c[1] + c[3] * k, k == 0 ? g.l() : g.b());
            }
         }
      }
   }

   public static void cross(
      CloverTexelSurface s, int cx, int cy, StatSheetPaint.Pal P, int up, int down, int side, int half, @Nullable CloverUiThemes.Tones stone
   ) {
      CloverUiThemes.Tones G = P.gold;
      int r = Math.max(up, Math.max(down, side)) + 2;

      for (int dy = -r; dy <= r; dy++) {
         for (int dx = -r; dx <= r; dx++) {
            if (!inCross(dx, dy, up, down, side, half)
               && (
                  inCross(dx + 1, dy, up, down, side, half)
                     || inCross(dx - 1, dy, up, down, side, half)
                     || inCross(dx, dy + 1, up, down, side, half)
                     || inCross(dx, dy - 1, up, down, side, half)
               )) {
               s.px(cx + dx, cy + dy, P.ink);
            }
         }
      }

      for (int dy = -up; dy <= down; dy++) {
         for (int dxx = -side; dxx <= side; dxx++) {
            if (inCross(dxx, dy, up, down, side, half)) {
               boolean litEdge = !inCross(dxx - 1, dy, up, down, side, half) || !inCross(dxx, dy - 1, up, down, side, half);
               boolean darkEdge = !inCross(dxx + 1, dy, up, down, side, half) || !inCross(dxx, dy + 1, up, down, side, half);
               s.px(cx + dxx, cy + dy, litEdge && !darkEdge ? G.l() : (darkEdge && !litEdge ? G.d() : G.b()));
            }
         }
      }

      s.px(cx, cy, stone != null ? stone.l() : G.hOrL());
      if (stone != null && half > 0) {
         s.px(cx - 1, cy - 1, stone.hOrL());
         s.px(cx + 1, cy + 1, stone.d());
         s.px(cx + 1, cy - 1, stone.b());
         s.px(cx - 1, cy + 1, stone.b());
      }
   }

   private static boolean inCross(int dx, int dy, int up, int down, int side, int half) {
      boolean v = dy >= -up && dy <= down && Math.abs(dx) <= half + (dy > -up + 1 && dy < down - 1 ? 0 : 1);
      boolean h = Math.abs(dx) <= side && Math.abs(dy) <= half + (Math.abs(dx) >= side - 1 ? 1 : 0);
      return v || h;
   }

   public static void well(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, int fill) {
      s.rect(x, y, w, h, fill);
      s.hline(x, y, w, P.ink);
      s.vline(x, y, h, P.ink);
      s.hline(x + 1, y + h - 1, w - 1, CloverTexelSurface.shade(fill, 0.08));
      s.vline(x + w - 1, y + 1, h - 1, CloverTexelSurface.shade(fill, 0.08));
   }

   public static StatSheetPaint.Path vinePath(int x0, int y0, int ax, int ay, int len, double amp, double period, double phase) {
      int[] xs = new int[len];
      int[] ys = new int[len];

      for (int i = 0; i < len; i++) {
         int off = round(amp * StrictMath.sin(i / period * Math.PI * 2.0 + phase));
         xs[i] = x0 + ax * i + (ay != 0 ? off : 0);
         ys[i] = y0 + ay * i + (ax != 0 ? off : 0);
      }

      return new StatSheetPaint.Path(xs, ys, ax, ay);
   }

   private static long key(int x, int y) {
      return (long)x << 32 ^ y & 4294967295L;
   }

   static StatSheetPaint.LeafShape leafShape(double bx, double by, double dx, double dy, double len, double wid) {
      double px = -dy;
      double py = dx;
      Map<Long, StatSheetPaint.Cell> cells = new LinkedHashMap<>();
      int r = (int)Math.ceil(len + wid + 2.0);
      int x0 = (int)Math.floor(bx) - r;
      int y0 = (int)Math.floor(by) - r;

      for (int Y = y0; Y <= y0 + 2 * r; Y++) {
         for (int X = x0; X <= x0 + 2 * r; X++) {
            double rx = X + 0.5 - bx;
            double ry = Y + 0.5 - by;
            double u = rx * dx + ry * dy;
            double v = rx * px + ry * py;
            if (!(u < 0.0) && !(u > len)) {
               double t = u / len;
               double half = wid * StrictMath.sin(Math.PI * StrictMath.pow(t, 0.8));
               if (Math.abs(v) <= half) {
                  cells.put(key(X, Y), new StatSheetPaint.Cell(X, Y, v, t, half));
               }
            }
         }
      }

      List<int[]> outline = new ArrayList<>();
      int[][] near = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

      for (StatSheetPaint.Cell c : cells.values()) {
         for (int[] o : near) {
            if (!cells.containsKey(key(c.X + o[0], c.Y + o[1]))) {
               outline.add(new int[]{c.X + o[0], c.Y + o[1]});
            }
         }
      }

      return new StatSheetPaint.LeafShape(cells, outline);
   }

   private static void put(CloverTexelSurface s, @Nullable StatSheetPaint.Mask mask, int x, int y, int c) {
      if (mask == null || mask.ok(x, y)) {
         s.px(x, y, c);
      }
   }

   public static void leaf(
      CloverTexelSurface s, double bx, double by, double dx, double dy, double len, double wid, StatSheetPaint.Pal P, @Nullable StatSheetPaint.Mask mask
   ) {
      leaf(s, bx, by, dx, dy, len, wid, P.leaf, P.leafO, mask);
   }

   public static void leaf(
      CloverTexelSurface s,
      double bx,
      double by,
      double dx,
      double dy,
      double len,
      double wid,
      CloverUiThemes.Tones T,
      int outline,
      @Nullable StatSheetPaint.Mask mask
   ) {
      double px = -dy;
      StatSheetPaint.LeafShape shape = leafShape(bx, by, dx, dy, len, wid);

      for (int[] o : shape.outline()) {
         put(s, mask, o[0], o[1], outline);
      }

      double sign = Math.signum(-px - dx);
      double litSide = sign == 0.0 ? 1.0 : sign;
      StatSheetPaint.Cell best = null;

      for (StatSheetPaint.Cell q : shape.cells().values()) {
         boolean lit = Math.signum(q.v) == litSide;
         boolean edge = Math.abs(q.v) > q.half - 0.9;
         int c = lit ? T.l() : T.b();
         if (edge && !lit) {
            c = T.d();
         }

         if (len >= 6.0 && Math.abs(q.v) < 0.5 && q.t > 0.12 && q.t < 0.85) {
            c = T.d();
         }

         put(s, mask, q.X, q.Y, c);
         if (lit && !edge && q.t > 0.2 && q.t < 0.6 && (best == null || Math.abs(q.v) > Math.abs(best.v))) {
            best = q;
         }
      }

      if (best != null) {
         put(s, mask, best.X, best.Y, T.hOrL());
      }
   }

   private static boolean sprigOn(int i, int j) {
      return j >= 0 && j < CLOVER_SPRIG.length && i >= 0 && i < 9 && CLOVER_SPRIG[j].charAt(i) != '.';
   }

   public static void cloverSprig(CloverTexelSurface s, int cx, int cy, StatSheetPaint.Pal P, @Nullable StatSheetPaint.Mask mask) {
      cloverSprig(s, cx, cy, P.leaf, P.leafO, mask);
   }

   public static void cloverSprig(CloverTexelSurface s, int cx, int cy, CloverUiThemes.Tones T, int outline, @Nullable StatSheetPaint.Mask mask) {
      int x0 = cx - 4;
      int y0 = cy - 4;

      for (int j = -1; j <= 9; j++) {
         for (int i = -1; i <= 9; i++) {
            if (!sprigOn(i, j) && (sprigOn(i + 1, j) || sprigOn(i - 1, j) || sprigOn(i, j + 1) || sprigOn(i, j - 1))) {
               put(s, mask, x0 + i, y0 + j, outline);
            }
         }
      }

      for (int j = 0; j < 9; j++) {
         for (int ix = 0; ix < 9; ix++) {
            if (sprigOn(ix, j)) {
               char ch = CLOVER_SPRIG[j].charAt(ix);
               put(s, mask, x0 + ix, y0 + j, ch == 'h' ? T.hOrL() : (ch == 'l' ? T.l() : (ch == 'b' ? T.b() : T.d())));
            }
         }
      }
   }

   public static void vine(
      CloverTexelSurface s, StatSheetPaint.Path pts, StatSheetPaint.Pal P, int seed, int every, int thin, int[] clovers, @Nullable StatSheetPaint.Mask mask
   ) {
      CloverUiThemes.Tones T = P.leaf;
      int n = pts.n();
      int ax = pts.ax();
      int ay = pts.ay();
      int sx = ax != 0 ? 0 : 1;
      int sy = ax != 0 ? 1 : 0;

      for (int i = 0; i < n; i++) {
         int x = pts.x()[i];
         int y = pts.y()[i];
         int k = i < n - thin ? 2 : 1;
         if (CloverTexelSurface.hash01(x, y, seed + 7) < 0.6) {
            put(s, mask, x + sx * k + sy, y + sy * k + sx, P.shadow);
         }
      }

      for (int ix = 0; ix < n; ix++) {
         int x = pts.x()[ix];
         int y = pts.y()[ix];
         put(s, mask, x, y, CloverTexelSurface.hash01(x, y, seed + 11) < 0.18 ? T.l() : T.b());
         if (ix < n - thin) {
            put(s, mask, x + sx, y + sy, T.d());
         }
      }

      int tipX = pts.x()[n - 1];
      int tipY = pts.y()[n - 1];

      for (double a = 0.0; a < Math.PI * 11.0 / 5.0; a += 0.08) {
         double rr = 3.0 - 1.7 * (a / (Math.PI * 11.0 / 5.0));
         double u = rr * StrictMath.sin(a);
         double w = 3.0 - rr * StrictMath.cos(a);
         put(s, mask, round(tipX + ax * u - sx * w), round(tipY + ay * u - sy * w), T.b());
      }

      int side = (seed & 1) != 0 ? 1 : -1;
      int next = 3 + (int)Math.floor(CloverTexelSurface.hash01(seed, 1, 3) * every);
      Set<Integer> skip = new HashSet<>();

      for (int c : clovers) {
         for (int d = -6; d <= 6; d++) {
            skip.add(c + d);
         }
      }

      for (int ixx = 0; ixx < n - 6; ixx++) {
         if (ixx >= next && !skip.contains(ixx)) {
            next = ixx + every - 2 + (int)Math.floor(CloverTexelSurface.hash01(ixx, seed, 5) * 5.0);
            double k = 1.0 - (double)ixx / n;
            int len = 4 + round(3.0 * k);
            double wid = 1.5 + 0.9 * k;
            StatSheetPaint.Placed f = place(s, pts, ixx, side, len, wid, n, thin, mask);
            if (f == null) {
               f = place(s, pts, ixx, -side, len, wid, n, thin, mask);
            }

            if (f != null) {
               put(s, mask, f.baseX, f.baseY, T.d());
               leaf(s, f.bx, f.by, f.dx, f.dy, f.l, wid, P, mask);
            }

            side = -side;
         }
      }

      for (int c : clovers) {
         if (c >= 0 && c < n) {
            cloverSprig(s, pts.x()[c], pts.y()[c], P, mask);
         }
      }
   }

   private static boolean room(CloverTexelSurface s, @Nullable StatSheetPaint.Mask mask, int x, int y) {
      return x >= 1 && y >= 1 && x < s.w - 1 && y < s.h - 1 && (mask == null || mask.ok(x, y));
   }

   @Nullable
   private static StatSheetPaint.Placed place(
      CloverTexelSurface s, StatSheetPaint.Path pts, int i, int sd, int len, double wid, int n, int thin, @Nullable StatSheetPaint.Mask mask
   ) {
      int ax = pts.ax();
      int ay = pts.ay();
      int sx = ax != 0 ? 0 : 1;
      int sy = ax != 0 ? 1 : 0;
      int x = pts.x()[i];
      int y = pts.y()[i];
      int thick = i < n - thin ? 2 : 1;
      double dx = ax * 0.8 + sx * sd;
      double dy = ay * 0.8 + sy * sd;
      double m = hypot(dx, dy);
      dx /= m;
      dy /= m;
      int baseX = sd > 0 ? x + sx * thick : x - sx;
      int baseY = sd > 0 ? y + sy * thick : y - sy;
      double bx = baseX + 0.5 + dx * 0.6;
      double by = baseY + 0.5 + dy * 0.6;

      for (int l = len; l >= Math.max(4, len - 3); l--) {
         StatSheetPaint.LeafShape shape = leafShape(bx, by, dx, dy, l, wid);
         if (room(s, mask, baseX, baseY)) {
            boolean fits = true;

            for (StatSheetPaint.Cell q : shape.cells().values()) {
               if (!room(s, mask, q.X, q.Y)) {
                  fits = false;
                  break;
               }
            }

            if (fits) {
               for (int[] o : shape.outline()) {
                  if (!room(s, mask, o[0], o[1])) {
                     fits = false;
                     break;
                  }
               }
            }

            if (fits) {
               return new StatSheetPaint.Placed(baseX, baseY, bx, by, dx, dy, l);
            }
         }
      }

      return null;
   }

   public static void moss(
      CloverTexelSurface s,
      int cx,
      int cy,
      int rx,
      int ry,
      StatSheetPaint.Pal P,
      int seed,
      double density,
      @Nullable StatSheetPaint.Mask mask,
      @Nullable StatSheetPaint.Grooves grooves
   ) {
      CloverUiThemes.Tones T = P.moss;
      Map<Long, Boolean> memo = new HashMap<>();
      BiPredicate<Integer, Integer> isMoss = (ix, jx) -> {
         long k = key(ix, jx);
         Boolean known = memo.get(k);
         if (known != null) {
            return known;
         } else {
            int Xx = ix * 2 + 1;
            int Yx = jx * 2 + 1;
            double ex = (double)(Xx - cx) / rx;
            double ey = (double)(Yx - cy) / ry;
            double d = ex * ex + ey * ey;
            double ax = d >= 1.0 ? 0.0 : density * StrictMath.pow(1.0 - d, 0.8);
            if (ax > 0.0 && grooves != null && (grooves.at(Xx - 1, Yx - 1) || grooves.at(Xx, Yx))) {
               ax = Math.min(1.0, ax + 0.45 * (1.0 - d) + 0.15);
            }

            boolean v = ax > 0.0 && CloverTexelSurface.hash01(ix, jx, seed) < ax;
            memo.put(k, v);
            return v;
         }
      };
      int i0 = (int)Math.floor((cx - rx) / 2.0) - 1;
      int i1 = (int)Math.ceil((cx + rx) / 2.0) + 1;
      int j0 = (int)Math.floor((cy - ry) / 2.0) - 1;
      int j1 = (int)Math.ceil((cy + ry) / 2.0) + 1;
      int[][] fringe = new int[][]{{0, -1, 0, -1}, {0, 1, 1, 2}, {-1, 0, -1, 1}, {1, 0, 2, 0}};

      for (int j = j0; j <= j1; j++) {
         for (int i = i0; i <= i1; i++) {
            if (isMoss.test(i, j)) {
               for (int b = 0; b < 2; b++) {
                  for (int a = 0; a < 2; a++) {
                     int X = i * 2 + a;
                     int Y = j * 2 + b;
                     int c = T.b();
                     if (b == 0 && !isMoss.test(i, j - 1)) {
                        c = T.l();
                     } else if (b == 1 && !isMoss.test(i, j + 1)) {
                        c = T.d();
                     }

                     double h = CloverTexelSurface.hash01(X, Y, seed + 3);
                     if (h < 0.05) {
                        c = T.d();
                     } else if (h > 0.93 && c != T.d()) {
                        c = T.hOrL();
                     }

                     put(s, mask, X, Y, c);
                  }
               }

               for (int[] f : fringe) {
                  if (!isMoss.test(i + f[0], j + f[1])) {
                     int Xx = i * 2 + f[2];
                     int Yx = j * 2 + f[3];
                     if (CloverTexelSurface.hash01(Xx, Yx, seed + 5) < 0.35) {
                        put(s, mask, Xx, Yx, f[1] < 0 ? T.b() : T.d());
                     }
                  }
               }
            }
         }
      }
   }

   public static void diamond(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P, boolean on) {
      CloverUiThemes.Tones g = on ? P.gold : P.goldDim;
      s.sprite(x, y, DIAMOND, Map.of('o', P.ink, 'l', g.l(), 'h', g.hOrL(), 'b', g.b()));
   }

   public static void cloverBullet(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P) {
      s.sprite(x, y, CLOVER_BULLET, Map.of('h', P.leaf.hOrL(), 'l', P.leaf.l(), 'b', P.leaf.b(), 'd', P.leaf.d()));
   }

   public static int rule(CloverTexelSurface s, int x, int y, int w, String label, StatSheetPaint.Pal P, @Nullable String right, @Nullable Integer rightColour) {
      return rule(s, x, y, w, label, P, right, rightColour, "text");
   }

   public static int rule(
      CloverTexelSurface s, int x, int y, int w, String label, StatSheetPaint.Pal P, @Nullable String right, @Nullable Integer rightColour, String face
   ) {
      return rule(s, x, y, w, label, P, right, rightColour, face, "micro");
   }

   public static int rule(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      String label,
      StatSheetPaint.Pal P,
      @Nullable String right,
      @Nullable Integer rightColour,
      String face,
      String rightFace
   ) {
      cloverBullet(s, x, y, P);
      int lx = x + 10;
      int cap = CloverTexelSurface.capOf(face, 1);
      int ty = y + 2 - cap / 2;
      int lw = s.type(label.toUpperCase(Locale.ROOT), lx, ty, CloverTexelSurface.Text.of(face).colour(P.head).tracking(2).shadow(P.textShadow));
      int end = x + w;
      if (right != null) {
         int rw = CloverTexelSurface.measure(right, rightFace, 1, 1);
         int ry = y + Math.floorDiv(CloverTexelSurface.capOf("micro", 1) - CloverTexelSurface.capOf(rightFace, 1), 2);
         s.type(
            right,
            x + w,
            ry,
            CloverTexelSurface.Text.of(rightFace).colour(rightColour != null ? rightColour : P.textDim).tracking(1).align(CloverTexelSurface.Align.RIGHT)
         );
         end = x + w - rw - 6;
      }

      int from = lx + lw + 5;
      int len = end - from;
      CloverUiThemes.Tones G = P.touches ? P.leaf : null;

      for (int i = 0; i < len; i++) {
         double fade = i > len - 24 ? (len - i) / 24.0 : 1.0;
         if (CloverTexelSurface.hash01(from + i, y + 2, 17) < fade) {
            s.px(from + i, y + 2, G != null ? (CloverTexelSurface.hash01(from + i, y, 21) < 0.16 ? G.l() : G.b()) : P.gold.d());
            if (CloverTexelSurface.hash01(from + i, y + 3, 19) < fade * 0.6) {
               s.px(from + i, y + 3, P.ink);
            }
         }
      }

      if (G != null && len > 40) {
         int bx = from + len - 25;
         s.px(bx, y + 1, G.d());
         leaf(s, bx + 0.5, y + 1, 0.8, -0.6, 5.0, 1.4, P, null);
      }

      return lx + lw;
   }

   public static int[] plate(CloverTexelSurface s, int cx, int y, String text, StatSheetPaint.Pal P, int minWidth) {
      return plate(s, cx, y, text, P, minWidth, 1, 10);
   }

   public static int[] plate(CloverTexelSurface s, int cx, int y, String text, StatSheetPaint.Pal P, int minWidth, int scale, int pad) {
      CloverUiThemes.Tones T = P.parch;
      int tw = CloverTexelSurface.measure(text, "display", 2, scale);
      int cap = CloverTexelSurface.capOf("display", scale);
      int h = cap + 6 * scale;
      int w = Math.max(minWidth, tw + pad * 2);
      int x = round(cx - w / 2.0);
      int notch = h / 2;

      for (int j = 0; j < h; j++) {
         int cutIn = notch - Math.abs(j - notch);

         for (int i = -4; i < w + 4; i++) {
            int X = x + i;
            int Y = y + j;
            int leftEnd = i < 0 ? -i : 0;
            int rightEnd = i >= w ? i - w + 1 : 0;
            if ((leftEnd == 0 || leftEnd <= 4 - cutIn / 2) && (rightEnd == 0 || rightEnd <= 4 - cutIn / 2)) {
               int c = T.b();
               double f = CloverTexelSurface.hash01(X >> 1, Y, 23);
               if (f < 0.1) {
                  c = T.d();
               } else if (f > 0.92) {
                  c = T.l();
               }

               if (j == 0) {
                  c = T.l();
               }

               if (j == h - 1) {
                  c = T.d();
               }

               if ((leftEnd != 0 || rightEnd != 0) && CloverTexelSurface.hash01(X, Y, 29) < 0.35) {
                  c = T.d();
               }

               s.px(X, Y, c);
            }
         }
      }

      s.hline(x - 2, y - 1, w + 4, P.ink);
      s.hline(x - 2, y + h, w + 4, P.ink);
      s.type(text, cx, y + 3 * scale, CloverTexelSurface.Text.of("display").colour(P.parchInk).tracking(2).scale(scale).align(CloverTexelSurface.Align.CENTRE));
      return new int[]{x, y, w, h};
   }

   public static void bar(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      int h,
      double frac,
      CloverUiThemes.Tones tones,
      StatSheetPaint.Pal P,
      int tick,
      int max,
      boolean sealed,
      double t,
      @Nullable Integer frame
   ) {
      if (frame != null) {
         s.hline(x, y - 1, w, CloverTexelSurface.shade(frame, 0.12));
         s.hline(x, y + h, w, CloverTexelSurface.shade(frame, -0.25));
         s.vline(x - 1, y, h, frame);
         s.vline(x + w, y, h, CloverTexelSurface.shade(frame, -0.25));
      }

      s.rect(x, y, w, h, P.ink);
      int ix = x + 1;
      int iy = y + 1;
      int iw = w - 2;
      int ih = h - 2;
      s.rect(ix, iy, iw, ih, P.track);
      s.hline(ix, iy, iw, CloverTexelSurface.shade(P.track, -0.25));
      int fw = round(iw * Math.max(0.0, Math.min(1.0, frac)));
      if (fw > 0) {
         for (int j = 0; j < ih; j++) {
            s.hline(ix, iy + j, fw, j == 0 ? tones.l() : (j == ih - 1 ? tones.d() : tones.b()));
         }

         int step = (int)Math.floor(t * 6.0);

         for (int i = 0; i < fw; i++) {
            for (int j = 1; j < Math.max(2, ih >> 1); j++) {
               if (CloverTexelSurface.hash01(ix + i + step, iy + j, 31) < 0.18) {
                  s.px(ix + i, iy + j, tones.l());
               }
            }
         }
      }

      if (fw > 0 && fw < iw) {
         s.vline(ix + fw - 1, iy, ih, CloverTexelSurface.shade(tones.l(), 0.35));
      }

      if (sealed) {
         for (int i = 0; i < iw; i++) {
            for (int jx = 0; jx < ih; jx++) {
               if ((i - jx + 64) % 6 < 2) {
                  s.px(ix + i, iy + jx, CloverTexelSurface.mix(s.get(ix + i, iy + jx), P.seal.b(), 0.75));
               }
            }
         }
      }

      if (tick > 0 && max > 0) {
         for (int v = tick; v < max; v += tick) {
            int tx = ix + round((double)(iw * v) / max);
            s.px(tx, iy + ih - 1, P.ink);
            if (ih > 4) {
               s.px(tx, iy + ih - 2, P.ink);
            }
         }
      }
   }

   public static int pips(
      CloverTexelSurface s, int x, int y, int h, int cap, List<StatSheetPaint.Seg> segs, StatSheetPaint.Pal P, int[] notches, int endCap, int cell
   ) {
      int cw = Math.min(cell, 2);
      int width = cellX(x, endCap, cell) - x;

      for (int k = 0; k < endCap; k++) {
         int cx = cellX(x, k, cell);
         s.rect(cx, y, cw, h, P.pipEmpty);
         s.px(cx + cw - 1, y + h - 1, CloverTexelSurface.shade(P.pipEmpty, -0.3));
         if (cell > 2) {
            s.vline(cx + cw, y, h, CloverTexelSurface.shade(P.pipEmpty, -0.45));
         }
      }

      int kx = 0;

      for (StatSheetPaint.Seg seg : segs) {
         for (int n = 0; n < seg.n() && kx < endCap; kx++) {
            int cx = cellX(x, kx, cell);
            if (seg.hatch()) {
               for (int j = 0; j < h; j++) {
                  if ((cx + j & 1) == 0) {
                     s.rect(cx, y + j, cw, 1, seg.colour().b());
                  }
               }
            } else {
               int fw = cell > 2 && n < seg.n() - 1 && (kx + 1) % 10 != 0 ? cell : cw;
               s.rect(cx, y, fw, h, seg.colour().b());
               s.hline(cx, y, fw, seg.colour().l());
               s.hline(cx, y + h - 1, fw, seg.colour().d());
            }

            n++;
         }
      }

      for (int at : notches) {
         if (at < endCap) {
            int nx = cellX(x, at, cell) - 1;
            s.vline(nx, y - 3, 2, P.gold.l());
            s.vline(nx, y + h + 1, 2, P.gold.l());
            s.vline(nx, y, h, P.ink);
         }
      }

      int ex = cellX(x, endCap, cell);
      s.vline(ex, y - 2, h + 4, P.gold.b());
      s.vline(ex + 1, y - 2, h + 4, P.ink);
      return width + 2;
   }

   private static int cellX(int x, int k, int cell) {
      return x + k * cell + k / 10;
   }

   public static int button(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, String state, String label, String face) {
      return button(s, x, y, w, h, P, state, label, face, null);
   }

   public static int button(
      CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, String state, String label, String face, @Nullable Integer labelColour
   ) {
      boolean primary = state.startsWith("primary");
      StatSheetPaint.Btn B = primary ? P.primary : P.button;
      int base = !state.equals("hover") && !state.equals("primaryHover")
         ? (state.equals("down") ? B.down() : (state.equals("off") ? B.off() : B.b()))
         : B.hover();
      s.rect(x + 1, y, w - 2, h, P.ink);
      s.rect(x, y + 1, w, h - 2, P.ink);
      s.rect(x + 1, y + 1, w - 2, h - 2, base);
      s.hline(x + 2, y + 1, w - 4, state.equals("down") ? CloverTexelSurface.shade(base, -0.2) : CloverTexelSurface.shade(base, 0.12));
      s.hline(x + 2, y + h - 2, w - 4, CloverTexelSurface.shade(base, -0.22));
      if (state.equals("on") || primary) {
         s.hline(x + 2, y, w - 4, P.gold.l());
         s.hline(x + 2, y + h - 1, w - 4, P.gold.d());
         s.vline(x, y + 2, h - 4, P.gold.l());
         s.vline(x + w - 1, y + 2, h - 4, P.gold.d());
      }

      int ink = state.equals("off") ? P.textMute : (primary ? B.ink() : (state.equals("on") ? P.hi : (B.ink() != null ? B.ink() : P.text)));
      if (!label.isEmpty()) {
         int cap = CloverTexelSurface.capOf(face, 1);
         type(
            s,
            label.toUpperCase(Locale.ROOT),
            x + w / 2.0,
            y + Math.floorDiv(h - cap, 2),
            CloverTexelSurface.Text.of(face)
               .colour(labelColour != null ? labelColour : ink)
               .tracking(1)
               .align(CloverTexelSurface.Align.CENTRE)
               .shadow(primary ? null : P.ink)
         );
      }

      return ink;
   }

   private static void outfitGold(
      CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, CustomizeScreenRules.OutfitsShine sh, boolean hover, boolean tab, boolean on
   ) {
      boolean bright = hover || on;
      int top = bright ? 16772480 : (sh.fresh() ? 16767561 : 15713607);
      int bottom = bright ? 16764466 : (sh.fresh() ? 16760089 : 14984491);
      int rim = bright ? 16775618 : 16770665;
      s.rect(x + 1, y, w - 2, h, P.ink);
      s.rect(x, y + 1, w, h - 2, P.ink);
      s.rect(x + 1, y + 1, w - 2, h - 2, 9128203);
      s.rect(x + 2, y + 2, w - 4, h - 4, top);
      int half = h / 2;
      s.rect(x + 2, y + half, w - 4, h - half - 2, bottom);
      s.hline(x + 2, y + 1, w - 4, 16774819);
      s.vline(x + 1, y + 2, h - 4, rim);
      s.hline(x + 2, y + h - 3, w - 4, 13991182);

      for (int a : new int[]{x + 2, x + w - 4}) {
         s.hline(a, y + 2, 2, rim);
         s.hline(a, y + h - 3, 2, 10378508);
      }

      int centre = (int)Math.round(sh.sheenX() * (w - 4)) + 2;
      if (centre >= -12 && centre < w + 20) {
         for (int j = 1; j < h - 2; j++) {
            int edge = centre - j / 2;

            for (int i = Math.max(2, edge - 12); i <= Math.min(w - 3, edge + 9); i++) {
               int d = i - edge;
               double a = d != -12 && d != -11 ? (d < -6 ? 0.0 : (d < -3 ? 0.32 : (d <= 1 ? 0.9 : (d <= 5 ? 0.56 : 0.24)))) : 0.54;
               if (a > 0.0) {
                  s.px(x + i, y + j, CloverTexelSurface.mix(s.get(x + i, y + j), 16777189, sh.fresh() ? a : a * 0.78));
               }
            }
         }
      }

      if (tab) {
         if (on) {
            s.hline(x + 1, y + h - 2, w - 2, 16774568);
            s.hline(x + 3, y + h - 1, w - 6, 16765769);
         }
      } else {
         for (int side = 0; side < 2; side++) {
            int ry = y + side * (h - 1);
            int cx = side == 1 ? x + 2 : x + w - 3;
            int litX = side == 1 ? w - 1 - centre : centre;

            for (int ix = 2; ix < w - 2; ix++) {
               int d = Math.abs(ix - litX);
               if (d < w * sh.arcHalf()) {
                  s.px(x + ix, ry, d < 6 ? 16776930 : rim);
               }

               if (sh.halo() > 0.0 && d < 8) {
                  s.px(x + ix, ry + (side == 1 ? 1 : -1), d < 3 ? 16773534 : 15971378);
               }
            }

            if (sh.sparkles() && Math.abs(centre - w + 3) < 14) {
               s.hline(cx - 2, ry, 5, 16771706);
               s.vline(cx, ry - 2, 5, 16771706);
               s.px(cx, ry, 16777215);
            }
         }
      }
   }

   public static void outfitsButton(
      CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, boolean hover, boolean fresh, double t, String label
   ) {
      outfitGold(s, x, y, w, h, P, CustomizeScreenRules.outfitsShineState(t, fresh), hover, false, false);
      int iconW = OUTFIT_ICON[0].length();
      int gap = 6;
      String upper = label.toUpperCase(Locale.ROOT);
      int textW = CloverTexelSurface.measure(upper, "display", 1, 1);
      int start = x + Math.floorDiv(w - iconW - gap - textW, 2);
      s.sprite(start, y + (h - OUTFIT_ICON.length) / 2, OUTFIT_ICON, OUTFIT_ICON_PAL);
      s.type(
         upper,
         start + iconW + gap,
         y + (h - CloverTexelSurface.capOf("display", 1)) / 2,
         CloverTexelSurface.Text.of("display").tracking(1).colour(3742474).shadow(16772491)
      );
   }

   public static void outfitsTab(
      CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, boolean hover, boolean on, double t, String label, int tracking
   ) {
      int top = on ? y : y + 2;
      outfitGold(s, x, top, w, h - (top - y) + (on ? 2 : 0), P, CustomizeScreenRules.outfitsShineState(t, true), hover, true, on);
      type(
         s,
         label.toUpperCase(Locale.ROOT),
         x + w / 2.0,
         top + (y + h - top - 9) / 2 + (on ? 1 : 0),
         CloverTexelSurface.Text.of("display").tracking(tracking).align(CloverTexelSurface.Align.CENTRE).colour(3742474).shadow(16772491)
      );
   }

   public static int keycap(CloverTexelSurface s, int x, int y, String key, StatSheetPaint.Pal P) {
      return keycap(s, x, y, key, P, P.keycap, P.keyInk);
   }

   public static int keycap(CloverTexelSurface s, int x, int y, String key, StatSheetPaint.Pal P, int cap, int keyInk) {
      int w = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      int h = 9;
      s.rect(x + 1, y, w - 2, h, P.ink);
      s.rect(x, y + 1, w, h - 2, P.ink);
      s.rect(x + 1, y + 1, w - 2, h - 3, cap);
      s.hline(x + 1, y + h - 2, w - 2, CloverTexelSurface.shade(cap, -0.35));
      type(s, key, x + w / 2.0, y + 2, CloverTexelSurface.Text.of("micro").colour(keyInk).align(CloverTexelSurface.Align.CENTRE));
      return w;
   }

   public static int tab(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, String state, String label) {
      boolean on = state.equals("on");
      int top = on ? y : y + 2;
      int fill = on ? P.tabOn : (state.equals("hover") ? P.button.hover() : P.button.b());
      int bottom = y + h;

      for (int j = top; j < bottom + (on ? 2 : 0); j++) {
         int k = j - top;
         int inset = k == 0 ? 2 : (k == 1 ? 1 : 0);

         for (int i = x + inset; i < x + w - inset; i++) {
            boolean edge = i == x + inset || i == x + w - 1 - inset || k == 0;
            s.px(i, j, edge ? P.ink : fill);
         }
      }

      if (on) {
         s.hline(x + 2, top + 1, w - 4, P.gold.l());
         s.vline(x + 1, top + 2, h - 1, P.gold.l());
         s.vline(x + w - 2, top + 2, h - 1, P.gold.d());
         s.hline(x + 3, top + 2, w - 6, CloverTexelSurface.shade(fill, 0.1));
      } else {
         s.hline(x + 2, top + 1, w - 4, CloverTexelSurface.shade(fill, 0.12));
      }

      StatSheetPaint.Btn B = P.button;
      int ink = on ? P.hi : (state.equals("hover") ? (B.ink() != null ? B.ink() : P.text) : (B.inkDim() != null ? B.inkDim() : P.textDim));
      int ly = top + Math.floorDiv(bottom - top - CloverTexelSurface.capOf("micro", 1), 2) + (on ? 1 : 0);
      if (!label.isEmpty()) {
         type(
            s,
            label.toUpperCase(Locale.ROOT),
            x + w / 2.0,
            ly,
            CloverTexelSurface.Text.of("micro").colour(ink).tracking(1).align(CloverTexelSurface.Align.CENTRE).shadow(on ? null : P.ink)
         );
      }

      return ink;
   }

   public static int badgeFrame(double t) {
      int n = (int)Math.floor(t * 10.0) % 16;
      return n >= 3 && n <= 13 ? (n >= 6 && n <= 10 ? 2 : 1) : 0;
   }

   public static void badge(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P, double t) {
      int i = badgeFrame(t);
      s.sprite(x - (i == 2 ? 1 : 0), y - 2 - i, ALERT[i], ALERT_INK);
   }

   public static void medallion(CloverTexelSurface s, int cx, int cy, int r, StatSheetPaint.Pal P, int face) {
      medallion(s, cx, cy, r, P, face, P.gold);
   }

   public static void medallion(CloverTexelSurface s, int cx, int cy, int r, StatSheetPaint.Pal P, int face, CloverUiThemes.Tones gold) {
      for (int j = -r - 1; j <= r + 1; j++) {
         for (int i = -r - 1; i <= r + 1; i++) {
            double d = Math.sqrt((i + 0.5) * (i + 0.5) + (j + 0.5) * (j + 0.5));
            int X = cx + i;
            int Y = cy + j;
            if (!(d > r + 1)) {
               if (d > r) {
                  s.px(X, Y, P.ink);
               } else if (d > r - 3) {
                  boolean lit = i + j < 0;
                  s.px(X, Y, d > r - 1 ? (lit ? gold.l() : gold.d()) : (d > r - 2 ? gold.b() : P.ink));
               } else {
                  int c = face;
                  if (CloverTexelSurface.hash01(X, Y, 37) < 0.06) {
                     c = CloverTexelSurface.shade(face, 0.08);
                  }

                  if (d > r - 6 && i + j < -r * 0.6 && CloverTexelSurface.hash01(X, Y, 39) < 0.5) {
                     c = CloverTexelSurface.shade(face, 0.1);
                  }

                  s.px(X, Y, c);
               }
            }
         }
      }
   }

   public static void glowRing(CloverTexelSurface s, int cx, int cy, int r, StatSheetPaint.Pal P, double k, CloverUiThemes.Tones halo) {
      int grow = (int)Math.floor(k * 4.0);
      int core = r + 1 + grow;
      double cover = 1.0 - k;

      for (int j = -core - 4; j <= core + 4; j++) {
         for (int i = -core - 4; i <= core + 4; i++) {
            double d = Math.sqrt((i + 0.5) * (i + 0.5) + (j + 0.5) * (j + 0.5));
            int X = cx + i;
            int Y = cy + j;
            double n = CloverTexelSurface.hash01(X, Y, 53);
            if (d > core - 1 && d <= core) {
               if (n < 0.35 + cover * 0.65) {
                  s.px(X, Y, P.hi);
               }
            } else if (d > core && d <= core + 2) {
               if (n < cover * 0.8) {
                  s.px(X, Y, halo.l());
               }
            } else if (d > core + 2 && d <= core + 4 && n < cover * 0.35) {
               s.px(X, Y, halo.b());
            }
         }
      }
   }

   public static int[] tooltip(
      CloverTexelSurface s, int x, int y, String title, List<StatSheetPaint.Row> rows, StatSheetPaint.Pal P, int width, @Nullable String note
   ) {
      List<String> noteLines = note != null ? wrapWords(note, "micro", width - 12, 1) : List.of();
      int h = tooltipHeight(rows.size(), noteLines.size());
      int w = width;
      dropShadow(s, x, y, width, h, P, 3);
      field(s, x, y, width, h, P.tip, "page", 61);
      rim(s, x, y, width, h, P, 2, P.gold, true);
      int tx = P.touches ? x + 15 : x + 6;
      if (P.touches) {
         cloverBullet(s, x + 6, y + 7, P);
      }

      s.type(title, tx, y + 6, CloverTexelSurface.Text.of("text").colour(P.gold.hOrL()).shadow(P.ink));
      s.hline(x + 6, y + 15, width - 12, P.gold.d());
      int yy = y + 19;

      for (StatSheetPaint.Row row : rows) {
         s.type(row.label(), x + 6, yy, CloverTexelSurface.Text.of("text").colour(P.textDim));
         if (row.value() != null) {
            s.type(
               row.value(),
               x + w - 6,
               yy,
               CloverTexelSurface.Text.of("text").colour(row.colour() != null ? row.colour() : P.text).align(CloverTexelSurface.Align.RIGHT)
            );
         }

         yy += 10;
      }

      for (int i = 0; i < noteLines.size(); i++) {
         s.type(noteLines.get(i), x + 6, yy + 2 + i * 8, CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1));
      }

      return new int[]{w, h};
   }

   public static int tooltipHeight(int rows, int noteLines) {
      return 18 + rows * 10 + (noteLines > 0 ? 4 + noteLines * 8 : 0) + 4;
   }

   public static List<String> wrapWords(String text, String face, int maxWidth, @Nullable Integer tracking) {
      List<String> lines = new ArrayList<>();
      String line = "";

      for (String w : text.split("\\s+")) {
         String next = !line.isEmpty() ? line + " " + w : w;
         if (CloverTexelSurface.measure(next, face, tracking, 1) > maxWidth && !line.isEmpty()) {
            lines.add(line);
            line = w;
         } else {
            line = next;
         }
      }

      if (!line.isEmpty()) {
         lines.add(line);
      }

      return lines;
   }

   public static void iconAt(CloverTexelSurface s, String name, int x, int y, CloverUiThemes.Tones tones, StatSheetPaint.Pal P, boolean outline) {
      String[] rows = CloverUiIcons.get("sheet", name);
      if (rows == null) {
         throw new IllegalArgumentException("No sheet icon " + name);
      } else {
         Map<Character, Integer> pal = new HashMap<>();
         if (outline) {
            pal.put('o', P.ink);
         }

         pal.put('h', tones.hOrL());
         pal.put('l', tones.l());
         pal.put('b', tones.b());
         pal.put('d', tones.d());
         s.sprite(x, y, rows, pal);
      }
   }

   public record Btn(int b, int hover, int down, int off, @Nullable Integer ink, @Nullable Integer inkDim) {
   }

   record Cell(int X, int Y, double v, double t, double half) {
   }

   @FunctionalInterface
   public interface Grooves {
      boolean at(int var1, int var2);
   }

   record LeafShape(Map<Long, StatSheetPaint.Cell> cells, List<int[]> outline) {
   }

   @FunctionalInterface
   public interface Mask {
      boolean ok(int var1, int var2);
   }

   public static class Pal {
      public final int ink;
      public final int shadow;
      public final int text;
      public final int textDim;
      public final int textMute;
      public final int head;
      public final int hi;
      public final int bright;
      public final int up;
      public final int down;
      public final int track;
      public final int well;
      public final int pipEmpty;
      public final int rowHover;
      public final int rowOn;
      public final int band;
      public final int tabOn;
      public final int medal;
      public final int keycap;
      public final int keyInk;
      public final int leafO;
      public final int parchInk;
      @Nullable
      public final Integer textShadow;
      public final boolean touches;
      public final CloverUiThemes.Tones gold;
      public final CloverUiThemes.Tones goldDim;
      public final CloverUiThemes.Tones filigree;
      public final CloverUiThemes.Tones leaf;
      public final CloverUiThemes.Tones moss;
      public final CloverUiThemes.Tones health;
      public final CloverUiThemes.Tones mana;
      public final CloverUiThemes.Tones bad;
      public final CloverUiThemes.Tones xp;
      public final CloverUiThemes.Tones seal;
      public final CloverUiThemes.Tones accent;
      public final CloverUiThemes.Tones cover;
      public final CloverUiThemes.Tones page;
      public final CloverUiThemes.Tones parch;
      public final CloverUiThemes.Tones tip;
      public final CloverUiThemes.Tones glow;
      public final StatSheetPaint.Btn button;
      public final StatSheetPaint.Btn primary;
      public final Map<String, CloverUiThemes.Tones> rarity = new HashMap<>();

      public Pal(CloverUiThemes.Palette p) {
         this.ink = p.c("ink");
         this.shadow = p.c("shadow");
         this.text = p.c("text");
         this.textDim = p.c("textDim");
         this.textMute = p.c("textMute");
         this.textShadow = p.orNull("textShadow");
         this.head = p.c("head");
         this.hi = p.c("hi");
         this.bright = p.c("bright");
         this.up = p.c("up");
         this.down = p.c("down");
         this.track = p.c("track");
         this.well = p.c("well");
         this.pipEmpty = p.c("pipEmpty");
         this.rowHover = p.c("rowHover");
         this.rowOn = p.c("rowOn");
         this.band = p.c("band");
         this.tabOn = p.c("tabOn");
         this.medal = p.c("medal");
         this.keycap = p.c("keycap");
         this.keyInk = p.c("keyInk");
         this.touches = p.flag("touches");
         this.gold = p.tones("gold");
         this.goldDim = p.tones("goldDim");
         this.filigree = p.has("filigree") ? p.tones("filigree") : this.gold;
         this.leaf = p.tones("leaf");
         this.leafO = p.c("leaf.o");
         this.moss = p.tones("moss");
         this.health = p.tones("health");
         this.mana = p.tones("mana");
         this.bad = p.tones("bad");
         this.xp = p.tones("xp");
         this.seal = p.tones("seal");
         this.accent = p.tones("accent");
         this.cover = p.tones("cover");
         this.page = p.tones("page");
         this.parch = p.tones("parch");
         this.parchInk = p.c("parch.ink");
         this.tip = p.tones("tip");
         this.glow = p.tones("glow");
         this.button = new StatSheetPaint.Btn(
            p.c("button.b"), p.c("button.hover"), p.c("button.down"), p.c("button.off"), p.orNull("button.ink"), p.orNull("button.inkDim")
         );
         this.primary = new StatSheetPaint.Btn(
            p.c("primary.b"), p.c("primary.hover"), p.c("primary.down"), p.c("primary.off"), p.orNull("primary.ink"), p.orNull("primary.inkDim")
         );

         for (String id : p.at("rarity").getAsJsonObject().keySet()) {
            this.rarity.put(id, p.tones("rarity." + id));
         }
      }
   }

   public record Path(int[] x, int[] y, int ax, int ay) {
      public int n() {
         return this.x.length;
      }
   }

   private record Placed(int baseX, int baseY, double bx, double by, double dx, double dy, int l) {
   }

   public record Row(String label, @Nullable String value, @Nullable Integer colour) {
      public Row(String label, @Nullable String value) {
         this(label, value, null);
      }
   }

   public record Seg(int n, CloverUiThemes.Tones colour, boolean hatch) {
   }

   @FunctionalInterface
   public interface ShadeFn {
      double at(double var1, double var3);
   }
}

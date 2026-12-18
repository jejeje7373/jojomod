package com.blockclover.client.ui.skilltree;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.ScrollRail;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.WornSeal;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import javax.imageio.ImageIO;
import org.jspecify.annotations.Nullable;

public final class SkillTreePaint {
   private static final String[] NO_ICON = new String[]{".......", "...5...", "..545..", ".54345.", "..545..", "...5...", "......."};
   private static final String[] MOVEMENT_ICON = new String[]{
      "......44..", ".....4554.", "....34554.", "....3444..", "...344....", "..........", "...44.....", "..4554....", ".34554....", ".3444.....", "..33......"
   };
   private static final String[] EITHER = new String[]{".k.k.", "klklk", "kbbdk", ".kdk.", "..k.."};
   private static final String[] LOCK = new String[]{".hhh..", "khkhk.", "khkhk.", "lllllk", "llkllk", "bbbbbk", "kkkkk."};
   private static final String[] STORY_SEAL = new String[]{".kkk.", "klllk", "klbdk", "kbddk", ".kkk."};
   private static final double[] RAMP = new double[]{0.2, 0.3, 0.4, 0.5, 0.6, 0.7};
   private static final Map<String, SkillTreePaint.EditionIcon> EDITION_ICONS = new ConcurrentHashMap<>();
   private static final int MOTIF_R = 4;
   private static final int MOTIF_AT = 6;
   private static final int POINTS_INSET = 128;
   static final int POINTS_BADGE_Y = 11;

   private SkillTreePaint() {
   }

   public static double contrast(int a, int b) {
      double la = lum(a);
      double lb = lum(b);
      double hi = Math.max(la, lb);
      double lo = Math.min(la, lb);
      return (hi + 0.05) / (lo + 0.05);
   }

   private static double lum(int c) {
      double r = lin(c >> 16 & 0xFF);
      double g = lin(c >> 8 & 0xFF);
      double b = lin(c & 0xFF);
      return r * 0.2126 + g * 0.7152 + b * 0.0722;
   }

   private static double lin(int ch) {
      double v = ch / 255.0;
      return v <= 0.03928 ? v / 12.92 : StrictMath.pow((v + 0.055) / 1.055, 2.4);
   }

   public static int legible(int c, int bg) {
      while (contrast(c, bg) < 4.5) {
         c = CloverTexelSurface.mix(c, 16777215, 0.15);
      }

      return c;
   }

   public static SkillTreePaint.Grounds grounds(StatSheetPaint.Pal P, int[] A) {
      int field = SkillTreeTheme.world(P).ground();
      int wash = CloverTexelSurface.mix(CloverTexelSurface.mix(P.page.b(), P.well, 0.35), A[2], 0.13);
      int plate = CloverTexelSurface.mix(P.page.b(), P.gold.l(), 0.22);
      return new SkillTreePaint.Grounds(field, wash, plate);
   }

   public static int litTone(int[] A, StatSheetPaint.Pal P) {
      int nextTone = linkTone("next", P);

      for (int i = 3; i < A.length; i++) {
         int c = A[i];
         if (SkillTreeTheme.chroma(c) >= 48 || contrast(c, nextTone) >= 2.5) {
            return c;
         }
      }

      return A[A.length - 1];
   }

   public static SkillTreePaint.Inks inks(String state, boolean traced, int[] A, StatSheetPaint.Pal P) {
      SkillTreePaint.Grounds g = grounds(P, A);

      return switch (state) {
         case "written" -> new SkillTreePaint.Inks(P.hi, legible(SkillTreeTheme.ownedTones(A, P).ink(), g.wash()));
         case "available" -> new SkillTreePaint.Inks(P.bright, P.gold.hOrL());
         default -> new SkillTreePaint.Inks(P.bright, P.text);
      };
   }

   public static void paintEditionIcon(CloverTexelSurface s, String id, int x, int y) {
      SkillTreePaint.EditionIcon icon = EDITION_ICONS.computeIfAbsent(id, k -> {
         String path = "/assets/blockclover/textures/item/" + k + "_grimoire.png";

         try {
            SkillTreePaint.EditionIcon var6x;
            try (InputStream in = SkillTreePaint.class.getResourceAsStream(path)) {
               if (in == null) {
                  return new SkillTreePaint.EditionIcon(0, 0, new int[0]);
               }

               BufferedImage img = ImageIO.read(in);
               int w = img.getWidth();
               int h = img.getHeight();
               var6x = new SkillTreePaint.EditionIcon(w, h, img.getRGB(0, 0, w, h, null, 0, w));
            }

            return var6x;
         } catch (IOException var9) {
            throw new UncheckedIOException(var9);
         }
      });
      if (icon.w() > 0 && icon.h() > 0) {
         for (int dy = 0; dy < 16; dy++) {
            int row = (int)Math.floor((dy + 0.5) * icon.h() / 16.0) * icon.w();

            for (int dx = 0; dx < 16; dx++) {
               int pixel = icon.argb()[row + (int)Math.floor((dx + 0.5) * icon.w() / 16.0)];
               if (pixel >>> 24 >= 128) {
                  s.px(x + dx, y + dy, pixel & 16777215);
               }
            }
         }
      }
   }

   public static void paintLoading(CloverTexelSurface s, StatSheetPaint.Pal P, SkillTreeLayout.Frame F, SkillTreeText text) {
      StatSheetPaint.field(s, 0, 0, F.w(), F.h(), P.cover, "cover", 5);
      StatSheetPaint.rim(s, 0, 0, F.w(), F.h(), P, 4, P.gold, false);
      StatSheetPaint.plate(s, F.w() >> 1, 7, text.title(), P, 0);
      s.type(text.loading(), F.w() >> 1, F.h() >> 1, CloverTexelSurface.Text.of("text").colour(P.textDim).align(CloverTexelSurface.Align.CENTRE).shadow(P.ink));
   }

   public static void paintBase(CloverTexelSurface s, StatSheetPaint.Pal P, SkillTreeData.Tree book, SkillTreeLayout.Frame F) {
      int[] A = book.tones();
      int W = F.w();
      int H = F.h();
      SkillTreeLayout.Rect r = F.tree();
      StatSheetPaint.field(s, 0, 0, W, H, P.cover, "cover", 5);
      StatSheetPaint.rim(s, 0, 0, W, H, P, 4, P.gold, false);
      StatSheetPaint.tooling(s, 6, 6, W - 12, H - 12, P.cover, 3);
      int[] inner = StatSheetPaint.panel(s, r.x(), r.y(), r.w(), r.h(), P, "page", null, true, r.x(), 3, false);
      int top = Math.max(A[1] >> 16 & 0xFF, Math.max(A[1] >> 8 & 0xFF, A[1] & 0xFF));
      int glow = CloverTexelSurface.mix(0, A[1], Math.min(1.0, 128.0 / top));
      StatSheetPaint.shadeOver(s, inner[0], inner[1] + inner[3] - 50, inner[2], 50, CloverTexelSurface.mix(P.page.b(), glow, 0.5), (u, v) -> v * v * 0.4, 71);
      int x1 = r.x() + r.w() - 1;
      int y1 = r.y() + r.h() - 1;
      StatSheetPaint.cornerCap(s, r.x(), r.y(), "tl", P, 10);
      StatSheetPaint.cornerCap(s, x1, r.y(), "tr", P, 10);
      StatSheetPaint.cornerCap(s, r.x(), y1, "bl", P, 10);
      StatSheetPaint.cornerCap(s, x1, y1, "br", P, 10);
      int spine = W >> 1;
      StatSheetPaint.Mask vmask = (x, y) -> !inRect(r, x, y, 4) && !onCap(r, x, y);
      Object[][] vines = new Object[][]{
         {16, H - 7, 1, 0, 236, 52.0, 0.6, 3, new int[]{96, 188}},
         {6, H - 18, 0, -1, 150, 46.0, 2.1, 6, new int[]{84}},
         {W - 17, 6, -1, 0, 24, 50.0, 3.4, 9, new int[0]},
         {W - 7, 18, 0, 1, 132, 44.0, 1.2, 12, new int[0]},
         {16, 6, 1, 0, 118, 48.0, 4.0, 18, new int[]{64}},
         {6, 18, 0, 1, 86, 42.0, 0.3, 21, new int[0]},
         {W - 17, H - 7, -1, 0, 128, 50.0, 1.9, 24, new int[]{72}},
         {W - 7, H - 18, 0, -1, 92, 46.0, 5.1, 27, new int[0]}
      };

      for (Object[] v : vines) {
         StatSheetPaint.Path path = StatSheetPaint.vinePath(
            (Integer)v[0], (Integer)v[1], (Integer)v[2], (Integer)v[3], (Integer)v[4], 2.0, (Double)v[5], (Double)v[6]
         );
         StatSheetPaint.vine(s, path, P, (Integer)v[7], 11, 30, (int[])v[8], vmask);
      }

      StatSheetPaint.Pal capP = SkillTreeTheme.world(P).motif() != null ? SkillTreeTheme.caps(P) : P;
      StatSheetPaint.cornerCap(s, 0, 0, "tl", capP, 18);
      StatSheetPaint.cornerCap(s, W - 1, 0, "tr", capP, 18);
      StatSheetPaint.cornerCap(s, 0, H - 1, "bl", capP, 18);
      StatSheetPaint.cornerCap(s, W - 1, H - 1, "br", capP, 18);
      StatSheetPaint.Grooves groove = (x, y) -> x == 6 || x == 7 || y == 6 || y == 7 || x == W - 7 || x == W - 8 || y == H - 7 || y == H - 8;
      StatSheetPaint.Mask mmask = (x, y) -> !inRect(r, x, y, 0);
      int[][] mosses = new int[][]{
         {34, H - 5, 20, 5, 21},
         {5, H - 36, 5, 16, 22},
         {W - 36, 5, 20, 5, 23},
         {W - 5, 36, 5, 15, 24},
         {spine, H - 6, 9, 6, 25},
         {40, 5, 13, 4, 26},
         {5, 40, 4, 11, 27},
         {W - 40, H - 5, 14, 4, 28},
         {W - 5, H - 40, 4, 12, 29},
         {spine, 6, 8, 5, 30}
      };

      for (int[] m : mosses) {
         StatSheetPaint.moss(s, m[0], m[1], m[2], m[3], P, m[4], 0.6, mmask, groove);
      }

      int k = 6;
      int[][] corners = new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

      for (int[] c : corners) {
         paintMotif(s, P, c[0] > 0 ? k : W - 1 - k, c[1] > 0 ? k : H - 1 - k, c[0], c[1]);
      }
   }

   public static void paintMotif(CloverTexelSurface s, StatSheetPaint.Pal P, int cx, int cy, int sx, int sy) {
      SkillTreeTheme.World w = SkillTreeTheme.world(P);
      SkillTreeTheme.Motif m = w.motif();
      if (m != null) {
         int fx = "none".equals(m.flip()) ? 1 : sx;
         int fy = "xy".equals(m.flip()) ? sy : 1;

         for (int j = 0; j < m.rows().size(); j++) {
            String row = m.rows().get(j);

            for (int i = 0; i < row.length(); i++) {
               Integer c = w.motifPal().get(row.charAt(i));
               if (c != null) {
                  s.px(cx + fx * (i - 4), cy + fy * (j - 4), c);
               }
            }
         }
      }
   }

   private static boolean inRect(SkillTreeLayout.Rect r, int x, int y, int inset) {
      return x >= r.x() + inset && x < r.x() + r.w() - inset && y >= r.y() + inset && y < r.y() + r.h() - inset;
   }

   private static boolean onCap(SkillTreeLayout.Rect r, int x, int y) {
      boolean xHit = x >= r.x() - 1 && x <= r.x() + 11 || x >= r.x() + r.w() - 12 && x <= r.x() + r.w();
      boolean yHit = y >= r.y() - 1 && y <= r.y() + 11 || y >= r.y() + r.h() - 12 && y <= r.y() + r.h();
      return xHit && yHit;
   }

   static int pointsBadgeX(SkillTreeLayout.Frame F) {
      return F.w() - 128 + 2;
   }

   public static void paintHead(CloverTexelSurface s, StatSheetPaint.Pal P, SkillTreeLayout.Frame F, SkillTreePaint.HeadModel m) {
      paintHead(s, P, F, m, true);
   }

   static void paintHead(CloverTexelSurface s, StatSheetPaint.Pal P, SkillTreeLayout.Frame F, SkillTreePaint.HeadModel m, boolean includeBadge) {
      int[] A = m.book().tones();
      SkillTreeText T = m.text();
      int[] b = F.back();
      StatSheetPaint.button(s, b[0], b[1], b[2], b[3], P, "back".equals(m.hover()) ? "hover" : "idle", "< " + T.back(), "micro");
      int[] z = F.zoom();
      StatSheetPaint.button(s, z[0], z[1], z[2], z[3], P, "zoom".equals(m.hover()) ? "hover" : "idle", T.zoom(m.zoom()), "micro");

      for (int i = 0; i < m.owned().size(); i++) {
         SkillTreePaint.OwnedBook o = m.owned().get(i);
         int[] xy = SkillTreeLayout.bookCell(F, i);
         int x = xy[0];
         int y = xy[1];
         boolean on = o.id().equals(m.book().book());
         int rimCol = on ? P.gold.l() : (("book." + o.id()).equals(m.hover()) ? P.gold.b() : P.goldDim.b());
         s.rect(x, y, 20, 20, P.ink);
         s.rect(x + 1, y + 1, 18, 18, rimCol);
         s.rect(x + 2, y + 2, 16, 16, P.well);
         paintEditionIcon(s, o.id(), x + 2, y + 2);
         if (o.equipped()) {
            WornSeal.paint(s, x + 13, y + 13, P);
         }
      }

      int nx0 = SkillTreeLayout.bookCell(F, m.owned().size())[0] + 4;
      s.type(m.book().magic(), nx0, 6, CloverTexelSurface.Text.of("display").colour(A[4]).shadow(P.ink));
      s.type(T.level(m.level()) + (m.equipped() ? "  " + T.worn() : ""), nx0, 19, SkillTreeLayout.MICRO.colour(P.textDim).shadow(P.ink));
      int pw = CloverTexelSurface.measure(T.title(), "display", 2, 1) + 20;
      int px0 = (int)Math.round(F.w() / 2.0 - pw / 2.0);
      SkillTreeTheme.World X = SkillTreeTheme.world(P);
      int nameEnd = nx0 + CloverTexelSurface.measure(m.book().magic(), CloverTexelSurface.Text.of("display"));
      int[][] ends = new int[][]{{px0 - 2, -1}, {px0 + pw + 1, 1}};

      for (int[] e : ends) {
         int ex = e[0];
         int out = e[1];
         StatSheetPaint.leaf(s, ex + 0.5, 11.5, out * 0.86, -0.5, 8.0, 2.0, X.leaf(), X.leafO(), null);
         StatSheetPaint.leaf(s, ex + 0.5, 17.5, out * 0.86, 0.5, 7.0, 1.8, X.leaf(), X.leafO(), null);
         int mx = ex + out * 15;
         if (out > 0 || mx - 4 > nameEnd + 6) {
            paintMotif(s, P, mx, 14, -out, 1);
         }
      }

      StatSheetPaint.plate(s, F.w() >> 1, 7, T.title(), P, 0);
      int left = Math.max(0, m.points().left());
      int nx = F.w() - 128;
      s.type(
         String.valueOf(left),
         nx,
         5,
         CloverTexelSurface.Text.of("display").scale(2).colour(left > 0 ? P.hi : P.textMute).align(CloverTexelSurface.Align.RIGHT).shadow(P.ink)
      );
      if (includeBadge && left > 0) {
         StatSheetPaint.badge(s, pointsBadgeX(F), 11, P, 0.0);
      }

      s.type(left == 1 ? T.point1() : T.points(), nx + 10, 8, SkillTreeLayout.MICRO.colour(left > 0 ? P.head : P.textDim).shadow(P.ink));
      s.type(T.cost(), nx + 10, 17, SkillTreeLayout.MICRO.colour(P.textDim).shadow(P.ink));
   }

   private static double metric(String shape, int i, int j) {
      return switch (shape) {
         case "keystone" -> Math.min(Math.max(Math.abs(i), Math.abs(j)) / 0.7, (double)(Math.abs(i) + Math.abs(j)));
         case "modifier" -> Math.abs(i) + Math.abs(j);
         case "active" -> Math.max(Math.abs(i) / 0.8, Math.max(Math.abs(j) / 1.15, (i / 0.8 - j / 1.15) / 1.5));
         default -> StatSheetPaint.hypot(i, j);
      };
   }

   private static String bands(String shape) {
      return switch (shape) {
         case "minor" -> "gg";
         case "notable" -> "ggkg";
         default -> "gk";
      };
   }

   private static String[] iconRows(@Nullable String move, @Nullable String element) {
      String[] r = move == null ? null : CloverUiIcons.get("moves", move);
      if (r != null) {
         return r;
      } else {
         r = element == null ? null : CloverUiIcons.get("sigils", element);
         return r != null ? r : NO_ICON;
      }
   }

   private static Map<Character, Integer> palette(int[] A) {
      Map<Character, Integer> m = new HashMap<>(6);

      for (int i = 0; i < 6; i++) {
         m.put((char)(49 + i), A[i]);
      }

      return m;
   }

   private static int[] dimmed(int[] A, StatSheetPaint.Pal P) {
      int[] out = new int[A.length];

      for (int i = 0; i < A.length; i++) {
         out[i] = CloverTexelSurface.mix(A[i], P.well, 0.65);
      }

      return out;
   }

   public static void paintNode(CloverTexelSurface s, int cx, int cy, SkillTreePaint.SealView v, int[] A, StatSheetPaint.Pal P) {
      String shape = v.role() != null ? SkillTreeLayout.sealType(v.role()) : v.type();
      int r = v.radius() != null ? v.radius() : SkillTreeLayout.radius(shape);
      int[] ru = SkillTreeLayout.reach(shape);
      int glow = v.glow();
      String bandStr = bands(shape);
      boolean taken = "written".equals(v.state());
      boolean open = !"locked".equals(v.state());
      boolean can = "available".equals(v.state());
      CloverUiThemes.Tones F = taken || can
         ? P.gold
         : (
            open
               ? new CloverUiThemes.Tones(P.gold.d(), P.gold.b(), P.gold.l(), P.gold.l())
               : new CloverUiThemes.Tones(P.goldDim.d(), P.goldDim.b(), P.goldDim.l(), P.goldDim.l())
         );
      boolean deep = "modifier".equals(v.type()) || "active".equals(v.type());
      int span = (int)Math.ceil(r * 1.2) + 4;
      SkillTreeTheme.Owned halo = SkillTreeTheme.ownedTones(A, P);
      int dark = can
         ? (deep ? CloverTexelSurface.mix(P.well, P.gold.d(), 0.4) : CloverTexelSurface.mix(P.well, P.gold.l(), 0.85))
         : CloverTexelSurface.mix(P.well, A[1], open ? 0.3 : 0.0);

      for (int j = -span; j <= span; j++) {
         for (int i = -span; i <= span; i++) {
            double m = metric(shape, i, j);
            int X = cx + i;
            int Y = cy + j;
            double n = CloverTexelSurface.hash01(X, Y, 83);
            if (m > r + 1) {
               if (taken && m <= r + 3.2 && j >= -ru[0] - glow && j <= ru[1] + glow && n < (m <= r + 2.1 ? 0.8 : 0.35) * v.fill()) {
                  s.px(X, Y, m <= r + 2.1 ? halo.haloInner() : halo.haloOuter());
               }
            } else if (m > r) {
               s.px(X, Y, P.ink);
            } else {
               int k = (int)Math.floor(r - m);
               boolean lit = i + j < 0;
               if (k < bandStr.length()) {
                  char b = bandStr.charAt(k);
                  boolean first = b == 'g' && (k == 0 || bandStr.charAt(k - 1) != 'g');
                  int col = b == 'k' ? P.ink : (first ? (lit ? F.hOrL() : F.d()) : (lit ? F.l() : F.b()));
                  s.px(X, Y, col);
               } else {
                  int c = n < 0.08 ? CloverTexelSurface.shade(dark, 0.08) : dark;
                  if (can && !deep && lit && m > r * 0.45) {
                     c = CloverTexelSurface.mix(dark, P.gold.hOrL(), 0.5);
                  }

                  if (taken && n * 0.999 < v.fill()) {
                     c = deep ? CloverTexelSurface.mix(P.well, A[1], 0.55) : A[1];
                     if (!deep && lit && m > r * 0.35 && CloverTexelSurface.hash01(X, Y, 85) < 0.55) {
                        c = A[2];
                     }

                     if (!deep && m < r * 0.3) {
                        c = A[2];
                     }
                  }

                  s.px(X, Y, c);
               }
            }
         }
      }

      if ("active".equals(shape)) {
         int by = cy + (int)Math.round(r * 1.15) + 1;
         int cxx = taken ? A[2] : (open ? P.gold.b() : P.goldDim.b());

         for (int j = 0; j < 3; j++) {
            for (int ix = -2; ix < 2; ix++) {
               if (j < 2 || ix != -1 && ix != 0) {
                  s.px(cx + ix, by + j, cxx);
               }
            }
         }

         s.vline(cx - 3, by, 2, P.ink);
         s.vline(cx + 2, by, 2, P.ink);
      }

      int[] tones = new int[6];

      for (int idx = 0; idx < 6; idx++) {
         double k = RAMP[idx];
         if (taken) {
            tones[idx] = A[idx];
         } else if (can) {
            tones[idx] = deep ? CloverTexelSurface.mix(P.gold.d(), P.gold.hOrL(), k * 2.0 - 0.4) : CloverTexelSurface.mix(P.ink, P.gold.d(), k * 1.2 - 0.24);
         } else if (open) {
            tones[idx] = CloverTexelSurface.mix(A[idx], P.well, 0.35);
         } else {
            tones[idx] = CloverTexelSurface.mix(P.well, P.textMute, k * 1.3);
         }
      }

      String[] rows = deep ? iconRows(v.move(), v.element()) : null;
      if (rows != null && !v.legend()) {
         int inner = Math.max(2, r - bandStr.length());
         int rh = rows.length;
         int rw = rows[0].length();

         for (int j = -inner; j <= inner; j++) {
            for (int ixx = -inner; ixx <= inner; ixx++) {
               if (!(metric(shape, ixx, j) > inner)) {
                  String row = rows[(int)Math.floor((double)(j + inner) * rh / (2 * inner + 1))];
                  char ch = row.charAt((int)Math.floor((double)(ixx + inner) * rw / (2 * inner + 1)));
                  if (ch >= '1' && ch <= '6') {
                     s.px(cx + ixx, cy + j, tones[ch - '1']);
                  }
               }
            }
         }
      } else if (!v.legend()) {
         s.px(cx, cy - 1, tones[5]);
         s.hline(cx - 1, cy, 3, tones[4]);
         s.px(cx, cy + 1, tones[3]);
      }

      if ("story".equals(v.gate())) {
         s.sprite(cx + r - 4, cy - r - 1, STORY_SEAL, Map.of('k', P.ink, 'l', P.seal.l(), 'b', P.seal.b(), 'd', P.seal.d()));
      }

      if ("locked".equals(v.state()) && !v.legend()) {
         int lx = "active".equals(shape) ? cx + 8 : cx + r - 3;
         int ly = cy + Math.min(3, r - 4);
         s.sprite(lx, ly, LOCK, Map.of('k', P.ink, 'h', P.hi, 'l', P.textDim, 'b', P.textMute));
      }

      if (v.either()) {
         CloverUiThemes.Tones T = v.shut() ? P.bad : P.gold;
         s.sprite(cx - r - 1, cy - r - 1, EITHER, Map.of('k', P.ink, 'l', T.l(), 'b', T.b(), 'd', T.d()));
      }
   }

   public static void paintFocus(CloverTexelSurface s, int cx, int cy, String shape, StatSheetPaint.Pal P) {
      int[] wh = SkillTreeLayout.focusSpan(shape);
      int w = wh[0];
      int h = wh[1];
      int lit = SkillTreeTheme.world(P).accent().l();
      int[][] corners = new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

      for (int[] c : corners) {
         int sx = c[0];
         int sy = c[1];

         for (int k = 0; k <= 4; k++) {
            int x1 = cx + sx * (w - k);
            int y1 = cy + sy * h;
            s.px(x1 + 1, y1 + 1, P.ink);
            s.px(x1, y1, lit);
            int x2 = cx + sx * w;
            int y2 = cy + sy * (h - k);
            s.px(x2 + 1, y2 + 1, P.ink);
            s.px(x2, y2, lit);
         }
      }
   }

   public static void paintRow(
      CloverTexelSurface s, SkillTreeLayout.NodeLayout N, int up, SkillTreePaint.SealView v, boolean traced, int[] A, StatSheetPaint.Pal P
   ) {
      SkillTreePaint.Inks ink = inks(v.state(), traced, A, P);
      if ("available".equals(v.state())) {
         int[] pb = SkillTreeLayout.plateBox(N);
         int tone = grounds(P, A).plate();
         s.rect(pb[0], pb[1] - up, pb[2], pb[3], tone);
         s.hline(pb[0], pb[1] - up, pb[2], CloverTexelSurface.mix(tone, P.gold.l(), 0.45));
         s.hline(pb[0], pb[1] - up + pb[3] - 1, pb[2], P.ink);
      }

      String role = SkillTreeLayout.roleOf(N.n());
      paintNode(s, N.cx(), N.cy() - up, v.withRoleAndGlow(role, N.glow(), v.fill()), A, P);
      int roleCol = "newMove".equals(role) ? P.gold.hOrL() : P.text;

      for (SkillTreeLayout.TextLine tl : N.textLines()) {
         int col = "name".equals(tl.kind()) ? ink.name() : ("effect".equals(tl.kind()) ? ink.line() : roleCol);
         s.type(tl.text(), tl.box()[0], tl.box()[1] - up, tl.font().colour(col).shadow(P.ink));
      }
   }

   public static List<int[]> paintBand(
      CloverTexelSurface s,
      SkillTreeLayout.BandLayout bd,
      int up,
      boolean open,
      String start,
      SkillTreeLayout.Overview heading,
      String element,
      int ownedCount,
      int allCount,
      int[] A,
      StatSheetPaint.Pal P,
      SkillTreeText text
   ) {
      int x = bd.x();
      int w = bd.w();
      int h = bd.h();
      int tx = bd.tx();
      int y = bd.y() - up;
      int ox = bd.origin()[0];
      int oy = bd.origin()[1];
      SkillTreePaint.Grounds g = grounds(P, A);
      SkillTreeTheme.World X = SkillTreeTheme.world(P);
      int panel = X.panel() != null ? X.panel() : CloverTexelSurface.mix(g.field(), A[1], 0.15);
      StatSheetPaint.well(s, x, y, w, h, P, g.field());
      s.rect(x + 1, y + 1, bd.startW() - 14, h - 2, panel);
      s.hline(x + 2, y + 1, bd.startW() - 16, X.panel() == null ? CloverTexelSurface.mix(P.gold.d(), A[2], 0.44) : X.accent().b());
      StatSheetPaint.medallion(s, ox, oy - up, 11, P, open ? CloverTexelSurface.mix(P.well, A[1], 0.5) : P.page.d());
      String[] rows = "movement".equals(heading.icon()) ? MOVEMENT_ICON : iconRows(heading.icon(), element);
      s.sprite(ox - (rows[0].length() >> 1), oy - up - (rows.length >> 1), rows, palette(open ? A : dimmed(A, P)));
      List<int[]> labels = new ArrayList<>();
      int yy = bd.ty();

      for (String ln : bd.title()) {
         int width = s.type(ln, tx, yy - up, bd.branchTitleFont().colour(P.hi).shadow(P.ink));
         labels.add(new int[]{tx, yy, width + bd.branchTitleFont().scale(), CloverTexelSurface.inkHeight(ln, bd.branchTitleFont(), true)});
         yy += bd.branchTitleH();
      }

      yy++;
      int quiet = legible(P.textDim, panel);
      String description = open ? heading.line() : start;

      for (String ln : StatSheetPaint.wrapWords(
         description.toUpperCase(Locale.ROOT), bd.branchFont().face(), bd.branchW() / bd.branchFont().scale(), bd.branchFont().tracking()
      )) {
         int width = s.type(ln, tx, yy - up, bd.branchFont().colour(open ? quiet : P.text).shadow(P.ink));
         labels.add(new int[]{tx, yy, width + bd.branchFont().scale(), CloverTexelSurface.inkHeight(ln, bd.branchFont(), true)});
         yy += bd.branchLineH();
      }

      yy += 2;
      String countStr = text.count(ownedCount, allCount).toUpperCase(Locale.ROOT);
      int cw = s.type(countStr, tx, yy - up, bd.branchFont().colour(ownedCount > 0 ? P.hi : P.textDim).shadow(P.ink));
      labels.add(new int[]{tx, yy, cw + bd.branchFont().scale(), CloverTexelSurface.inkHeight(countStr, bd.branchFont(), true)});
      return labels;
   }

   public static List<int[]> paintGroup(CloverTexelSurface s, SkillTreeLayout.GroupLayout g, int up, int[] A, StatSheetPaint.Pal P, @Nullable String key) {
      int y = g.y() - up;
      int tone = grounds(P, A).wash();
      s.rect(g.x(), y, g.w(), g.h(), tone);
      s.hline(g.x(), y, g.w(), CloverTexelSurface.mix(tone, A[3], 0.5));
      s.vline(g.x(), y, g.h(), CloverTexelSurface.mix(tone, A[3], 0.5));
      s.hline(g.x(), y + g.h() - 1, g.w(), P.ink);
      int width = s.type(g.label(), g.tag()[0], g.tag()[1] - up, g.font().colour(legible(A[4], tone)).shadow(P.ink));
      List<int[]> labels = new ArrayList<>();
      labels.add(new int[]{g.tag()[0], g.tag()[1], width + g.font().scale(), CloverTexelSurface.inkHeight(g.label(), g.font(), true)});
      if (key != null && CloverTexelSurface.measure(key, SkillTreeLayout.MICRO) + 12 < g.w() - g.tag()[2] - 8) {
         int kx = g.tag()[0] + g.tag()[2] + 4;
         int ky = g.tag()[1] - 2;
         int kw = StatSheetPaint.keycap(s, kx, ky - up, key, P);
         labels.add(new int[]{kx, ky, kw, 9});
      }

      return labels;
   }

   public static String linkLook(String before, String state) {
      if (!"written".equals(before)) {
         return "unlit";
      } else if ("written".equals(state)) {
         return "lit";
      } else {
         return "available".equals(state) ? "open" : "next";
      }
   }

   public static int linkTone(String look, StatSheetPaint.Pal P) {
      return !"unlit".equals(look) && !"next".equals(look)
         ? ("open".equals(look) ? P.gold.b() : P.gold.l())
         : CloverTexelSurface.mix(P.page.b(), P.textMute, 0.7);
   }

   public static void paintLink(CloverTexelSurface s, List<int[]> pts, int up, String look, int[] A, StatSheetPaint.Pal P, double k, int from) {
      int end = "lit".equals(look) ? from + (int)Math.floor((pts.size() - from) * k) : from;
      int dim = linkTone(look, P);
      int lit = litTone(A, P);

      for (int i = end; i < pts.size(); i++) {
         if (!"unlit".equals(look) || i % 4 < 2) {
            int[] pt = pts.get(i);
            s.rect(pt[0], pt[1] - up, 2, 2, dim);
         }
      }

      for (int ix = from; ix < end; ix++) {
         int[] pt = pts.get(ix);
         s.rect(pt[0] - 1, pt[1] - up - 1, 4, 4, A[1]);
      }

      for (int ix = from; ix < end; ix++) {
         int[] pt = pts.get(ix);
         s.rect(pt[0], pt[1] - up, 2, 2, lit);
      }
   }

   public static void paintTrace(CloverTexelSurface s, List<int[]> pts, int up, StatSheetPaint.Pal P, int from) {
      for (int i = from; i < pts.size(); i++) {
         int[] pt = pts.get(i);
         s.rect(pt[0] - 1, pt[1] - up - 1, 4, 4, P.ink);
      }

      int lit = SkillTreeTheme.world(P).accent().l();

      for (int i = from; i < pts.size(); i++) {
         int[] pt = pts.get(i);
         s.rect(pt[0], pt[1] - up, 2, 2, lit);
      }

      int[] tip = pts.getLast();
      int tx = tip[0];
      int ty = tip[1];

      for (int k = 0; k <= 3; k++) {
         for (int j = -k; j <= k; j++) {
            s.px(tx + 1 - k, ty - up + j + (j >= 0 ? 1 : 0), lit);
         }
      }
   }

   public static List<SkillTreePaint.PaintedHeading> paintTree(
      CloverTexelSurface s, SkillTreeLayout.Frame F, SkillTreePaint.TreePaintModel m, int[] A, StatSheetPaint.Pal P
   ) {
      SkillTreeLayout.TreeLayout L = m.L();
      int up = m.up();
      SkillTreeData.Tree tree = m.tree();
      SkillTreeText text = m.text();
      SkillTreeLayout.Rect V = F.view();
      s.setClip(V.x(), L.top(), V.w(), L.rowsH());
      List<SkillTreePaint.PaintedHeading> headings = new ArrayList<>();

      for (SkillTreeLayout.BandLayout bd : L.bands()) {
         List<SkillTreeData.Node> mine = tree.nodes().stream().filter(n -> n.branch() == bd.branch()).toList();
         int ownedCount = 0;

         for (SkillTreeData.Node n : mine) {
            String st = m.states().get(n.id());
            if ("written".equals(st)) {
               ownedCount++;
            }
         }

         SkillTreeLayout.Overview ov = SkillTreeLayout.branchOverview(tree.branches().get(bd.branch()), m.keyForMove(), tree.branches(), mine, text);

         for (int[] box : paintBand(s, bd, up, m.open().get(bd.branch()), m.starts().get(bd.branch()), ov, tree.element(), ownedCount, mine.size(), A, P, text)) {
            headings.add(new SkillTreePaint.PaintedHeading("branch." + bd.branch(), box));
         }
      }

      for (SkillTreeLayout.GroupLayout g : L.groups()) {
         for (int[] box : paintGroup(s, g, up, A, P, g.move() != null ? m.keyForMove().apply(g.move()) : null)) {
            headings.add(new SkillTreePaint.PaintedHeading("group." + g.move(), box));
         }
      }

      Map<String, SkillTreePaint.SealView> vs = new HashMap<>();

      for (SkillTreeData.Node nx : tree.nodes()) {
         vs.put(nx.id(), m.v().apply(nx, m.states().get(nx.id())));
      }

      Function<SkillTreeLayout.LinkLayout, Integer> linkFrom = lx -> {
         SkillTreeLayout.NodeLayout p = lx.from() != null ? L.nodes().get(lx.from()) : null;
         if (p == null) {
            return 0;
         } else {
            int minX = p.lx() + SkillTreeLayout.wordsWidth(p) + 3;

            for (int i = 0; i < lx.pts().size(); i++) {
               if (lx.pts().get(i)[0] >= minX) {
                  return i;
               }
            }

            return 0;
         }
      };
      Function<SkillTreeLayout.LinkLayout, String> lookOf = lx -> linkLook(
         lx.from() != null ? m.states().get(lx.from()) : (m.open().get(lx.branch()) ? "written" : "locked"), m.states().get(lx.to())
      );
      String[] order = new String[]{"unlit", "next", "open", "lit"};

      for (String want : order) {
         for (SkillTreeLayout.LinkLayout l : L.links()) {
            if (want.equals(lookOf.apply(l))) {
               Double tl = m.local().apply(l.to());
               double k = tl == null ? 1.0 : stepK(tl, 0.0, 0.375);
               paintLink(s, l.pts(), up, want, A, P, k, linkFrom.apply(l));
            }
         }
      }

      for (SkillTreeLayout.NodeLayout N : L.nodes().values()) {
         Double tl = m.local().apply(N.n().id());
         double fill = tl == null ? 1.0 : stepK(tl, 0.25, 0.375);
         paintRow(s, N, up, vs.get(N.n().id()).withRoleAndGlow(SkillTreeLayout.roleOf(N.n()), N.glow(), fill), false, A, P);
      }

      if (m.trace() != null && !m.trace().isEmpty()) {
         for (int y = L.top(); y < L.top() + L.rowsH(); y++) {
            for (int x = V.x(); x < V.x() + V.w(); x++) {
               s.blend(x, y, P.ink, 0.38);
            }
         }

         for (SkillTreeLayout.LinkLayout lx : L.links()) {
            if (m.trace().contains(lx.to())) {
               paintTrace(s, lx.pts(), up, P, linkFrom.apply(lx));
            }
         }

         for (String id : m.trace()) {
            SkillTreeLayout.NodeLayout N = L.nodes().get(id);
            if (N != null) {
               Double tl = m.local().apply(id);
               double fill = tl == null ? 1.0 : stepK(tl, 0.25, 0.375);
               paintRow(s, N, up, vs.get(id).withRoleAndGlow(SkillTreeLayout.roleOf(N.n()), N.glow(), fill), true, A, P);
            }
         }

         SkillTreeData.Node fNode = L.nodes().get(m.trace().getFirst()).n();
         if (fNode.exclusive() != null) {
            for (SkillTreeLayout.NodeLayout N : L.nodes().values()) {
               if (fNode.exclusive().equals(N.n().exclusive()) && !N.n().id().equals(fNode.id())) {
                  Double tl = m.local().apply(N.n().id());
                  double fill = tl == null ? 1.0 : stepK(tl, 0.25, 0.375);
                  paintRow(s, N, up, vs.get(N.n().id()).withRoleAndGlow(SkillTreeLayout.roleOf(N.n()), N.glow(), fill), true, A, P);
               }
            }
         }
      }

      SkillTreeLayout.NodeLayout focused = m.focus() != null ? L.nodes().get(m.focus()) : null;
      if (focused != null) {
         paintFocus(s, focused.cx(), focused.cy() - up, SkillTreeLayout.sealType(SkillTreeLayout.roleOf(focused.n())), P);
      }

      for (SkillTreeLayout.NodeLayout Nx : L.nodes().values()) {
         Double tl = m.local().apply(Nx.n().id());
         if (tl != null) {
            if (tl >= 0.375 && tl < 1.0) {
               StatSheetPaint.glowRing(s, Nx.cx(), Nx.cy() - up, Nx.r() + 1, P, stepK(tl, 0.375, 0.625), StatSheetPaint.tones(A[2], A[2], A[3]));
            }

            if (tl >= 0.5 && tl < 1.25) {
               paintWritten(s, Nx.cx(), Nx.cy() - up - Nx.r(), text.written(), P, stepK(tl, 0.5, 0.75));
            }
         }
      }

      s.clearClip();
      return headings;
   }

   private static double stepK(double t, double from, double len) {
      return Math.max(0.0, Math.min(1.0, Math.floor((t - from) * 8.0) / (len * 8.0)));
   }

   public static void paintCard(
      CloverTexelSurface s, StatSheetPaint.Pal P, int[] A, SkillTreeLayout.CardLayout card, SkillTreeLayout.CardDetail d, SkillTreeText text, int first
   ) {
      int[] box = card.box();
      int x = box[0];
      int y = box[1];
      int w = box[2];
      int h = box[3];
      int[] a = card.connector()[0];
      int[] b = card.connector()[1];
      int span = Math.max(Math.abs(a[0] - b[0]), Math.max(Math.abs(a[1] - b[1]), 1));

      for (int i = 0; i <= span; i++) {
         int px = (int)Math.round(a[0] + (double)(b[0] - a[0]) * i / span);
         int py = (int)Math.round(a[1] + (double)(b[1] - a[1]) * i / span);
         s.rect(px - 1, py - 1, 3, 3, P.ink);
      }

      SkillTreeTheme.World X = SkillTreeTheme.world(P);

      for (int i = 0; i <= span; i++) {
         int px = (int)Math.round(a[0] + (double)(b[0] - a[0]) * i / span);
         int py = (int)Math.round(a[1] + (double)(b[1] - a[1]) * i / span);
         s.px(px, py, X.edge().l());
      }

      s.rect(a[0] - 1, a[1] - 1, 3, 3, X.accent().l());
      s.rect(x + 3, y + 4, w, h, P.ink);
      SkillTreeLayout.CardLocal local = card.local();
      CloverTexelSurface panel = new CloverTexelSurface(local.box()[2], local.box()[3]);
      paintCardSurface(panel, P, A, local, d, text, first);
      int scale = card.scale();
      int[] scanline = new int[w];

      for (int iy = 0; iy < panel.h; iy++) {
         int srcOff = iy * panel.w;
         if (scale == 1) {
            System.arraycopy(panel.data, srcOff, scanline, 0, w);
         } else {
            for (int ix = 0; ix < panel.w; ix++) {
               int px = panel.data[srcOff + ix];
               int dst = ix * scale;

               for (int k = 0; k < scale; k++) {
                  scanline[dst + k] = px;
               }
            }
         }

         for (int j = 0; j < scale; j++) {
            int dy = y + iy * scale + j;
            if (dy >= 0 && dy < s.h) {
               int start = dy * s.w + x;

               for (int ix = 0; ix < w; ix++) {
                  int dx = x + ix;
                  if (dx >= 0 && dx < s.w && scanline[ix] != 0) {
                     s.data[start + ix] = scanline[ix];
                  }
               }
            }
         }
      }
   }

   private static void paintCardSurface(
      CloverTexelSurface s, StatSheetPaint.Pal P, int[] A, SkillTreeLayout.CardLocal card, SkillTreeLayout.CardDetail d, SkillTreeText text, int first
   ) {
      int x = card.box()[0];
      int y = card.box()[1];
      int w = card.box()[2];
      int h = card.box()[3];
      SkillTreeTheme.World X = SkillTreeTheme.world(P);
      StatSheetPaint.panel(s, x, y, w, h, P, "page", null, true, 29, 3, false, X.edge());
      s.hline(x + 4, y + 1, w - 8, A[3]);
      if (!d.preview()) {
         int[] close = card.close();
         StatSheetPaint.button(s, close[0], close[1], close[2], close[3], P, d.closeHover() ? "hover" : "idle", "", "micro");

         for (int i = 0; i < 5; i++) {
            s.px(close[0] + 4 + i, close[1] + 3 + i, P.hi);
            s.px(close[0] + 8 - i, close[1] + 3 + i, P.hi);
         }
      }

      int headCol = legible(A[4], P.page.b());

      for (int i = 0; i < card.heading().size(); i++) {
         s.type(card.heading().get(i), x + 8, y + 6 + i * 7, SkillTreeLayout.MICRO.colour(headCol).shadow(P.ink));
      }

      int headerY = y + 8 + card.heading().size() * 7;
      paintNode(s, x + 17, headerY + 9, d.seal().forCard(d.node().role()), A, P);
      int titleOff = Math.max(2, 18 - card.title().size() * 10 >> 1);

      for (int i = 0; i < card.title().size(); i++) {
         s.type(card.title().get(i), x + 33, headerY + titleOff + i * 10, CloverTexelSurface.Text.of("text").colour(P.hi).shadow(P.ink));
      }

      s.type(text.costOne(), x + 8, card.body()[1] - 14, SkillTreeLayout.MICRO.colour(P.gold.hOrL()).shadow(P.ink));
      s.type(
         text.state(d.state()),
         x + w - 9,
         card.body()[1] - 14,
         SkillTreeLayout.MICRO.align(CloverTexelSurface.Align.RIGHT).colour("locked".equals(d.state()) ? P.textDim : P.bright).shadow(P.ink)
      );
      s.hline(x + 7, card.body()[1] - 4, w - 14, X.accent().d());
      int bx = card.body()[0];
      int by = card.body()[1];
      int bw = card.body()[2];
      int bh = card.body()[3];
      int limit = bx + bw - 6;
      ScrollRail rail = card.rail();
      int at = rail.clamp(first);
      int shift = rail.shift(at);
      if (rail.max() > 0) {
         int rx = x + (w >> 1);
         int ry = by - 12;
         if (at > 0) {
            paintScrollArrow(s, rx, ry - 3, -1, P.head);
         }

         if (at < rail.max()) {
            paintScrollArrow(s, rx, ry + 2, 1, P.head);
         }
      }

      s.setClip(bx, by, bw, bh);
      int end = rail.end(at);

      for (int i = at; i < end; i++) {
         SkillTreeLayout.CardRow r = card.rows().get(i);
         int yy = r.top() - shift;
         if ("head".equals(r.kind())) {
            int mw = s.type(r.text(), bx, yy + 3, SkillTreeLayout.MICRO.colour(P.head).shadow(P.ink));
            if (bx + mw + 6 < limit) {
               s.hline(bx + mw + 4, yy + 5, limit - bx - mw - 4, X.accent().d());
            }
         } else if ("fact".equals(r.kind())) {
            s.type(r.label() != null ? r.label() : "", bx, yy, CloverTexelSurface.Text.of("text").colour(P.textDim).shadow(P.ink));
            int col = r.compare() && r.gain() != null ? (r.gain() ? P.up : P.down) : P.bright;
            s.type(r.text(), limit, yy, CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.RIGHT).colour(col).shadow(P.ink));
         } else {
            int col = r.colour() != null ? r.colour() : ("label".equals(r.kind()) ? P.textDim : ("heading".equals(r.kind()) ? P.head : P.text));
            s.type(r.text(), bx, yy, CloverTexelSurface.Text.of("text").colour(col).shadow(P.ink));
         }
      }

      s.clearClip();
      rail.paint(s, P, at);
      if (!card.fixedRows().isEmpty()) {
         s.hline(bx, card.fixedRows().getFirst().top() - 4, bw - 2, X.accent().d());

         for (SkillTreeLayout.FixedRow r : card.fixedRows()) {
            s.type(r.text(), bx, r.top(), CloverTexelSurface.Text.of("text").colour("choice".equals(r.kind()) ? P.gold.hOrL() : P.bright).shadow(P.ink));
         }
      }

      if (!d.preview() || "available".equals(d.state())) {
         int[] act = card.action();
         String actState = d.action().enabled() ? (d.action().hover() ? "hover" : "on") : "off";
         String actLabel = d.action().label() != null ? d.action().label() : text.state(d.state());
         StatSheetPaint.button(s, act[0], act[1], act[2], act[3], P, actState, actLabel, "micro");
      }
   }

   private static void paintScrollArrow(CloverTexelSurface s, int rx, int ry, int dir, int colour) {
      for (int k = 0; k < 3; k++) {
         s.hline(rx - k, ry - dir * k, 2 * k + 1, colour);
      }
   }

   public static void paintAsk(CloverTexelSurface s, StatSheetPaint.Pal P, int[] A, SkillTreeLayout.AskLayout a, SkillTreePaint.AskModel m) {
      int x = a.box()[0];
      int y = a.box()[1];
      int w = a.box()[2];
      int h = a.box()[3];
      s.rect(x + 3, y + 4, w, h, P.ink);
      StatSheetPaint.panel(s, x, y, w, h, P, "page", null, true, 31, 3, false, SkillTreeTheme.world(P).edge());
      s.hline(x + 4, y + 1, w - 8, A[3]);
      s.type(m.title(), x + 8, y + 7, SkillTreeLayout.MICRO.colour(P.gold.hOrL()).shadow(P.ink));

      for (int i = 0; i < a.name().size(); i++) {
         s.type(a.name().get(i), x + 8, y + 16 + i * 10, CloverTexelSurface.Text.of("text").colour(P.hi).shadow(P.ink));
      }

      for (int i = 0; i < m.lines().size(); i++) {
         s.type(m.lines().get(i), x + 8, y + 18 + a.name().size() * 10 + i * 7, SkillTreeLayout.MICRO.colour(P.bright).shadow(P.ink));
      }

      int[] yes = a.yes();
      int[] no = a.no();
      StatSheetPaint.button(
         s, yes[0], yes[1], yes[2], yes[3], P, !m.ready() ? "off" : ("ask.yes".equals(m.hover()) ? "primaryHover" : "primary"), m.yes(), "micro"
      );
      if (m.ready()) {
         int g = P.gold.hOrL();
         s.hline(yes[0] + 1, yes[1] - 1, yes[2] - 2, g);
         s.hline(yes[0] + 1, yes[1] + yes[3], yes[2] - 2, g);
         s.vline(yes[0] - 1, yes[1] + 1, yes[3] - 2, g);
         s.vline(yes[0] + yes[2], yes[1] + 1, yes[3] - 2, g);
      }

      StatSheetPaint.button(s, no[0], no[1], no[2], no[3], P, "ask.no".equals(m.hover()) ? "hover" : "idle", m.no(), "micro");
   }

   public static SkillTreePaint.FootWords footWords(
      SkillTreeText t, boolean equipped, boolean combat, @Nullable String ask, @Nullable String enter, boolean focused
   ) {
      String idle = ask != null
         ? t.foot("unlock".equals(ask) ? "ask_unlock" : "ask_refund")
         : (!equipped ? t.foot("other") : (combat ? t.foot("combat") : t.foot("clean")));
      List<String[]> hints = new ArrayList<>();
      if (ask != null) {
         hints.add(new String[]{t.key("enter"), t.hint("yes")});
         hints.add(new String[]{t.key("back"), t.hint("no")});
      } else {
         hints.add(new String[]{t.key("move"), t.hint("move")});
         if (enter != null) {
            hints.add(new String[]{t.key("enter"), t.hint(enter)});
         }

         hints.add(new String[]{t.key("zoom"), t.hint("zoom")});
         hints.add(new String[]{t.key("back"), focused ? t.hint("close") : t.hint("back")});
      }

      return new SkillTreePaint.FootWords(idle, hints);
   }

   public static void paintNote(CloverTexelSurface s, StatSheetPaint.Pal P, SkillTreeLayout.Frame F, String line, @Nullable Integer colour) {
      for (SkillTreeLayout.NoteLine nl : SkillTreeLayout.noteLines(F, line)) {
         s.type(nl.text(), 31, nl.y(), CloverTexelSurface.Text.of("text").colour(colour != null ? colour : P.textDim).shadow(P.ink));
      }
   }

   public static void paintFoot(
      CloverTexelSurface s,
      StatSheetPaint.Pal P,
      int[] A,
      SkillTreeLayout.Frame F,
      List<String[]> legend,
      List<String[]> hints,
      SkillTreePaint.EraseButton erase,
      String element,
      SkillTreeText text
   ) {
      int y = F.note();
      int ink = P.hi;
      int dim = P.textDim;
      CloverTexelSurface.Text font = SkillTreeLayout.MICRO;
      int x = 16;

      for (String kind : List.of("newMove", "upgrade", "passive")) {
         String label = text.role(kind);
         SkillTreePaint.SealView sv = new SkillTreePaint.SealView(
            SkillTreeLayout.sealType(kind), kind, "written", null, element, null, false, false, "", 1.0, 0, 3, true
         );
         paintNode(s, x + 6, y + 3, sv, A, P);
         x += 17 + s.type(label, x + 15, y, font.colour(ink).shadow(P.ink)) + 9;
      }

      s.vline(x, y - 2, 9, SkillTreeTheme.world(P).accent().d());
      x += 10;

      for (String[] pair : legend) {
         String state = pair[0];
         String word = pair[1];
         int c = stateTone(state, A, P);
         s.rect(x, y, 5, 5, P.ink);
         if ("locked".equals(state)) {
            s.hline(x, y, 5, c);
            s.hline(x, y + 4, 5, c);
            s.vline(x, y, 5, c);
            s.vline(x + 4, y, 5, c);
         } else {
            s.rect(x, y, 5, 5, c);
            if ("written".equals(state)) {
               s.px(x + 2, y + 2, P.ink);
            }
         }

         x += 10 + s.type(word, x + 8, y, font.colour(c).shadow(P.ink)) + 6;
      }

      int hintsWidth = 0;

      for (String[] h : hints) {
         hintsWidth += CloverTexelSurface.measure(h[0], font) + CloverTexelSurface.measure(h[1], font) + 23;
      }

      int hx = F.w() - 14 - hintsWidth;
      if (hx > x + 10) {
         for (String[] h : hints) {
            hx += StatSheetPaint.keycap(s, hx, y - 2, h[0], P) + 3;
            hx += s.type(h[1], hx, y, font.colour(dim).shadow(P.ink)) + 8;
         }
      }

      int[] e = F.eraseAll();
      StatSheetPaint.button(s, e[0], e[1], e[2], e[3], P, erase.off() ? "off" : (erase.hover() ? "hover" : "idle"), erase.label(), "micro");
   }

   public static int stateTone(String state, int[] A, StatSheetPaint.Pal P) {
      return "written".equals(state) ? SkillTreeTheme.ownedTones(A, P).ink() : ("available".equals(state) ? P.gold.hOrL() : P.textDim);
   }

   public static void paintTip(CloverTexelSurface s, StatSheetPaint.Pal P, int[] A, int[] box, String name, String word, String state) {
      int x = box[0];
      int y = box[1];
      int w = box[2];
      int h = box[3];
      s.rect(x + 2, y + 2, w, h, P.ink);
      s.rect(x, y, w, h, P.ink);
      s.rect(x + 1, y + 1, w - 2, h - 2, P.page.b());
      s.hline(x + 2, y + 1, w - 4, A[3]);
      int nx = x + 6 + s.type(name, x + 6, y + 3, CloverTexelSurface.Text.of("text").colour(P.hi).shadow(P.ink));
      s.type(word, nx + 6, y + 5, SkillTreeLayout.MICRO.colour(stateTone(state, A, P)).shadow(P.ink));
   }

   public static void paintWritten(CloverTexelSurface s, int cx, int top, String word, StatSheetPaint.Pal P, double k) {
      int w = CloverTexelSurface.measure(word, SkillTreeLayout.MICRO) + 8;
      int x = cx - (w >> 1);
      int y = top - 12 - (int)Math.floor(k * 4.0);
      s.rect(x + 1, y, w - 2, 11, P.ink);
      s.rect(x, y + 1, w, 9, P.ink);
      s.rect(x + 1, y + 1, w - 2, 9, P.gold.b());
      s.hline(x + 1, y + 1, w - 2, P.gold.hOrL());
      s.type(word, cx, y + 3, SkillTreeLayout.MICRO.colour(P.ink).align(CloverTexelSurface.Align.CENTRE));
   }

   public static void paintMore(CloverTexelSurface s, StatSheetPaint.Pal P, int[] box, int dir) {
      int x = box[0];
      int w = box[2];
      int top = dir > 0 ? box[1] + box[3] - 14 : box[1];

      for (int j = 0; j < 14; j++) {
         double a = (dir > 0 ? j + 1 : 14 - j) / 16.0;

         for (int i = x; i < x + w - 6; i++) {
            s.blend(i, top + j, P.ink, a);
         }
      }

      for (int k = 0; k < 4; k++) {
         for (int i = -k; i <= k; i++) {
            s.px(x + (w >> 1) + i, top + 7 + dir * (2 - k), P.hi);
         }
      }
   }

   public static void magnify(CloverTexelSurface s, CloverTexelSurface tv, SkillTreeLayout.Frame F, SkillTreeLayout.TreeWindow win) {
      SkillTreeLayout.Rect V = F.view();
      int z = win.zoom();
      int wx = win.box()[0];
      int wy = win.box()[1];

      for (int j = 0; j < V.h(); j++) {
         int from = (wy + j / z) * tv.w + wx;
         int to = (V.y() + j) * s.w + V.x();

         for (int i = 0; i < V.w(); i++) {
            s.data[to + i] = tv.data[from + i / z];
         }
      }
   }

   public record AskModel(String title, List<String> lines, String yes, String no, boolean ready, @Nullable String hover) {
   }

   private record EditionIcon(int w, int h, int[] argb) {
   }

   public record EraseButton(String label, boolean off, boolean hover) {
   }

   public record FootWords(String idle, List<String[]> hints) {
   }

   public record Grounds(int field, int wash, int plate) {
   }

   public record HeadModel(
      SkillTreeData.Tree book,
      List<SkillTreePaint.OwnedBook> owned,
      boolean equipped,
      int level,
      SkillTreeRules.Points points,
      int zoom,
      @Nullable String hover,
      SkillTreeText text
   ) {
   }

   public record Inks(int name, int line) {
   }

   public record OwnedBook(String id, boolean equipped) {
   }

   public record PaintedHeading(String id, int[] box) {
   }

   public record SealView(
      String type,
      @Nullable String role,
      String state,
      @Nullable String move,
      String element,
      @Nullable String gate,
      boolean either,
      boolean shut,
      String line,
      double fill,
      int glow,
      @Nullable Integer radius,
      boolean legend
   ) {
      public SkillTreePaint.SealView withRoleAndGlow(String role, int glow, double fill) {
         return new SkillTreePaint.SealView(
            this.type, role, this.state, this.move, this.element, this.gate, this.either, this.shut, this.line, fill, glow, this.radius, this.legend
         );
      }

      public SkillTreePaint.SealView forCard(String role) {
         return new SkillTreePaint.SealView(this.type, role, this.state, this.move, this.element, this.gate, false, this.shut, this.line, 1.0, 0, null, false);
      }
   }

   public record TreePaintModel(
      SkillTreeData.Tree tree,
      SkillTreeLayout.TreeLayout L,
      int up,
      Map<String, String> states,
      BiFunction<SkillTreeData.Node, String, SkillTreePaint.SealView> v,
      List<Boolean> open,
      List<String> starts,
      @Nullable List<String> trace,
      @Nullable String focus,
      Function<String, Double> local,
      Function<String, String> keyForMove,
      SkillTreeText text
   ) {
   }
}

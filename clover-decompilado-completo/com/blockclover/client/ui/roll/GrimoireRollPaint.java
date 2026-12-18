package com.blockclover.client.ui.roll;

import com.blockclover.appearance.CloverPng;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.paint.GrimoireRoleEmblems;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.UiJson;
import com.blockclover.client.ui.raceroll.RaceRollPaint;
import com.blockclover.rerolls.RerollStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class GrimoireRollPaint {
   private static final double TAU = Math.PI * 2;
   private static final CloverUiThemes.Tones CONFIRM_SEAL = new CloverUiThemes.Tones(3933964, 9378854, 14172734, 16759204);
   private static final CloverUiThemes.Tones CONFIRM_ASH = new CloverUiThemes.Tones(1776414, 5723997, 10263716, 14277087);
   private static final Map<String, GrimoireRollPaint.Cover> COVERS = new HashMap<>();
   @Nullable
   private static int[] vault;
   private static int vaultW;
   private static int vaultH;

   public static GrimoireRollPaint.Catalog catalog(GrimoireRollPaint.Names names) {
      JsonObject json = UiJson.load("grimoire_roll.json");
      List<GrimoireRollPaint.Book> ring = new ArrayList<>();

      for (JsonElement e : json.getAsJsonArray("carousel")) {
         String id = e.getAsString();
         String rarity = GrimoireBagData.rarity(id);
         JsonObject tier = json.getAsJsonObject("rarities").getAsJsonObject(rarity);
         JsonObject look = json.getAsJsonObject("books").getAsJsonObject(id);
         JsonObject g = look.getAsJsonObject("glow");
         ring.add(
            new GrimoireRollPaint.Book(
               id,
               names.name(id),
               names.magic(id),
               names.moves(id),
               GrimoireBagData.leaves(id),
               names.rarity(rarity),
               tier.get("order").getAsInt(),
               tier.get("power").getAsDouble(),
               GrimoireBagData.tones(rarity),
               look.get("element").getAsString(),
               tones(g.get("d").getAsInt(), g.get("b").getAsInt(), g.get("l").getAsInt(), g.get("h").getAsInt()),
               GrimoireBagData.chance(id)
            )
         );
      }

      return new GrimoireRollPaint.Catalog(List.copyOf(ring), GrimoireBagData.tones("legendary"), GrimoireBagData.tones("mythical"));
   }

   private GrimoireRollPaint() {
   }

   public static void release() {
      vault = null;
   }

   static double sin(double x) {
      return StrictMath.sin(x);
   }

   static double cos(double x) {
      return StrictMath.cos(x);
   }

   static int round(double x) {
      return (int)Math.round(x);
   }

   private static CloverUiThemes.Tones tones(int d, int b, int l, int h) {
      return new CloverUiThemes.Tones(d, b, l, h);
   }

   public static void pxLine(CloverTexelSurface s, double ax, double ay, double bx, double by, int colour, double alpha) {
      int x0 = (int)ax;
      int y0 = (int)ay;
      int x1 = (int)bx;
      int y1 = (int)by;
      int dx = Math.abs(x1 - x0);
      int dy = Math.abs(y1 - y0);
      int sx = x0 < x1 ? 1 : -1;
      int sy = y0 < y1 ? 1 : -1;
      int err = dx - dy;
      int step = 0;
      int limit = dx + dy + 2;

      while (step++ < limit) {
         if (alpha >= 0.99) {
            s.px(x0, y0, colour);
         } else if (alpha > 0.02) {
            s.blend(x0, y0, colour, alpha);
         }

         if (x0 == x1 && y0 == y1) {
            break;
         }

         int e2 = err * 2;
         if (e2 > -dy) {
            err -= dy;
            x0 += sx;
         }

         if (e2 < dx) {
            err += dx;
            y0 += sy;
         }
      }
   }

   private static void put(CloverTexelSurface s, int x, int y, int c, double a) {
      if (a >= 0.99) {
         s.px(x, y, c);
      } else if (a > 0.03) {
         s.blend(x, y, c, a);
      }
   }

   static void runeCircle(
      CloverTexelSurface s,
      int cx,
      int cy,
      int rx,
      int ry,
      double rot,
      int colour,
      double alpha,
      int ticks,
      int tickLen,
      int star,
      boolean doubleRing,
      int dotEvery
   ) {
      int steps = Math.max(48, round(Math.max(rx, ry) * 6.5));
      double asp = (double)ry / Math.max(1, rx);

      for (int i = 0; i < steps; i++) {
         if (dotEvery <= 1 || i % dotEvery == 0) {
            double th = (double)i / steps * (Math.PI * 2) + rot;
            put(s, round(cx + cos(th) * rx), round(cy + sin(th) * ry), colour, alpha);
            if (doubleRing) {
               put(s, round(cx + cos(th) * (rx - 4)), round(cy + sin(th) * (ry - 4.0 * asp)), colour, alpha * 0.65);
            }
         }
      }

      for (int k = 0; k < ticks; k++) {
         double th = (double)k / ticks * (Math.PI * 2) + rot;
         double c = cos(th);
         double sn = sin(th);
         int rIn = rx - tickLen;
         int rOut = rx + 2;
         pxLine(s, cx + c * rIn, cy + sn * rIn * asp, cx + c * rOut, cy + sn * rOut * asp, colour, alpha * 0.9);
      }

      if (star >= 3) {
         int[][] pts = new int[star][];

         for (int k = 0; k < star; k++) {
            double th = (double)k / star * (Math.PI * 2) + rot;
            pts[k] = new int[]{round(cx + cos(th) * (rx - 5)), round(cy + sin(th) * (ry - 5.0 * asp))};
         }

         int jump = star == 8 ? 3 : 2;

         for (int k = 0; k < star; k++) {
            int[] a = pts[k];
            int[] b = pts[(k + jump) % star];
            pxLine(s, a[0], a[1], b[0], b[1], colour, alpha * 0.45);
         }
      }
   }

   static void skylightShaft(CloverTexelSurface s, int cx, int cy, int halfW, CloverUiThemes.Tones T, double strength, int seed) {
      if (!(strength <= 0.02)) {
         int h = Math.min(s.h, cy + 88);

         for (int y = 0; y < h; y++) {
            double v = (double)y / Math.max(1, h);
            int hw = round(halfW * (1.28 - 0.35 * v));
            double yFade = v > 0.72 ? Math.max(0.0, 1.0 - (v - 0.72) / 0.28) : 1.0;

            for (int dx = -hw; dx <= hw; dx++) {
               double u = (double)Math.abs(dx) / Math.max(1, hw);
               double k = (1.0 - u * u) * yFade * strength;
               if (!(k < 0.04)) {
                  int X = cx + dx;
                  if (CloverTexelSurface.hash01(X, y, seed) < k * 0.85) {
                     s.blend(X, y, u < 0.28 ? T.hOrL() : (u < 0.62 ? T.l() : T.b()), Math.min(0.75, k * 0.65));
                  }
               }
            }
         }
      }
   }

   static void shockRing(CloverTexelSurface s, int cx, int cy, int radius, int thickness, CloverUiThemes.Tones T, double alpha, int seed) {
      if (!(alpha <= 0.02) && radius >= 4) {
         int r1 = radius + thickness;
         int x0 = Math.max(0, cx - r1);
         int x1 = Math.min(s.w - 1, cx + r1);
         int y0 = Math.max(0, cy - r1);
         int y1 = Math.min(s.h - 1, cy + r1);

         for (int y = y0; y <= y1; y++) {
            int dy = y - cy;

            for (int x = x0; x <= x1; x++) {
               double dist = Math.abs(StatSheetPaint.hypot(x - cx, dy) - radius);
               if (!(dist > thickness)) {
                  double k = (1.0 - dist / thickness) * alpha;
                  if (dist < 1.2) {
                     s.blend(x, y, T.hOrL(), Math.min(1.0, k * 1.15));
                  } else if (CloverTexelSurface.hash01(x, y, seed) < k * 0.9) {
                     s.blend(x, y, dist < thickness * 0.5 ? T.l() : T.b(), Math.min(0.85, k));
                  }
               }
            }
         }
      }
   }

   static void crackBolt(CloverTexelSurface s, double x0, double y0, double x1, double y1, int core, int fringe, int seed, double alpha) {
      int segs = 7;
      double px = x0;
      double py = y0;

      for (int k = 1; k <= segs; k++) {
         double u = (double)k / segs;
         double jit = k < segs ? (CloverTexelSurface.hash01(k, seed, 91) - 0.5) * 26.0 : 0.0;
         double jitY = k < segs ? (CloverTexelSurface.hash01(k, seed, 97) - 0.5) * 18.0 : 0.0;
         int nx = round(x0 + (x1 - x0) * u + jit);
         int ny = round(y0 + (y1 - y0) * u + jitY);
         pxLine(s, px - 1.0, py, nx - 1, ny, fringe, alpha * 0.7);
         pxLine(s, px + 1.0, py, nx + 1, ny, fringe, alpha * 0.7);
         pxLine(s, px, py, nx, ny, core, alpha);
         px = nx;
         py = ny;
      }
   }

   static void dread(CloverTexelSurface s, int w, int h, int c, int depth) {
      for (int j = 0; j < h; j++) {
         for (int i = 0; i < w; i++) {
            int e = Math.min(Math.min(i, j), Math.min(w - 1 - i, h - 1 - j));
            if (e < depth) {
               double k = 1.0 - (double)e / depth;
               if (CloverTexelSurface.hash01(i, j, 89) < k * k * 0.85) {
                  RaceRollPaint.glowPx(s, i, j, c, 0.3 + 0.6 * k);
               }
            }
         }
      }
   }

   public static int pill(CloverTexelSurface s, String text, int x, int y, CloverUiThemes.Tones T, StatSheetPaint.Pal P, String face) {
      int w = CloverTexelSurface.measure(text, face, 1, 1) + 10;
      int c = CloverTexelSurface.capOf(face, 1);
      int m = c >> 1;
      s.rect(x + 1, y - 3, w - 2, c + 6, P.ink);
      s.rect(x, y - 2, w, c + 4, P.ink);
      s.rect(x + 1, y - 2, w - 2, c + 4, T.b());
      s.hline(x + 1, y - 2, w - 2, T.l());
      s.dither(x + 1, y + m, w - 2, 2, T.d(), 0.5, 41);
      s.rect(x + 1, y + m + 2, w - 2, c - m, T.d());
      s.type(text, x + 5, y, CloverTexelSurface.Text.of(face).colour(T.hOrL()).tracking(1).shadow(CloverTexelSurface.shade(T.d(), -0.5)));
      return w;
   }

   private static void flutterPage(CloverTexelSurface s, int x, int y, double ph, double alpha, StatSheetPaint.Pal P) {
      if (!(alpha <= 0.03)) {
         if (ph > 0.82) {
            s.blend(x + 1, y, P.gold.hOrL(), alpha * 0.9);
            s.blend(x + 2, y + 1, P.parch.l(), alpha * 0.55);
         } else {
            int tilt = (int)Math.floor(ph * 10.0) % 3;
            if (tilt == 0) {
               for (int i = 0; i < 5; i++) {
                  s.blend(x + i, y, P.parch.l(), alpha);
               }

               for (int i = 0; i < 5; i++) {
                  s.blend(x + i, y + 1, P.parch.b(), alpha * 0.92);
               }

               for (int i = 1; i < 4; i++) {
                  s.blend(x + i, y + 2, P.parch.d(), alpha * 0.72);
               }
            } else if (tilt == 1) {
               for (int i = 0; i < 4; i++) {
                  s.blend(x + i, y + (i > 1 ? 1 : 0), P.parch.l(), alpha);
               }

               for (int i = 0; i < 4; i++) {
                  s.blend(x + i, y + 1 + (i > 1 ? 1 : 0), P.parch.b(), alpha * 0.88);
               }
            } else {
               for (int i = 1; i < 5; i++) {
                  s.blend(x + i, y + 1, P.gold.hOrL(), alpha * 0.85);
               }

               for (int i = 0; i < 4; i++) {
                  s.blend(x + i, y + 2, P.parch.b(), alpha * 0.8);
               }
            }
         }
      }
   }

   private static void heroClover(
      CloverTexelSurface s,
      int cx,
      int cy,
      int totalLeaves,
      int litLeaves,
      CloverUiThemes.Tones T,
      StatSheetPaint.Pal P,
      double scale,
      boolean corrupt,
      @Nullable double[] leafProgress,
      @Nullable double[] leafFlash
   ) {
      double[] angles = totalLeaves == 5
         ? new double[]{-Math.PI / 2, -Math.PI / 10, Math.PI * 3.0 / 10.0, Math.PI * 7.0 / 10.0, 3.4557519189487724}
         : (
            totalLeaves == 4
               ? new double[]{-Math.PI * 3.0 / 4.0, -Math.PI / 4, Math.PI / 4, Math.PI * 3.0 / 4.0}
               : new double[]{-Math.PI / 2, Math.PI / 5, Math.PI * 4.0 / 5.0}
         );
      if (totalLeaves <= 4 && litLeaves >= 1) {
         int stemLen = round(11.0 * scale);
         int sw = Math.max(1, round(scale));

         for (int k = 0; k < stemLen; k++) {
            int sx = round(cx + sin((double)k / stemLen * 1.4) * 2.0 * scale);
            int sy = round(cy + 2.0 * scale) + k;
            s.rect(sx - 1, sy, sw + 2, 1, P.ink);
            s.rect(sx, sy, sw, 1, k < stemLen * 0.6 ? T.b() : T.d());
         }
      }

      double baseLen = (totalLeaves == 5 ? 12.6 : (totalLeaves == 4 ? 13.6 : 14.0)) * scale;
      double lobeSepFrac = totalLeaves == 5 ? 0.162 : (totalLeaves == 4 ? 0.195 : 0.24);
      double rLobeFrac = totalLeaves == 5 ? 0.182 : (totalLeaves == 4 ? 0.222 : 0.275);
      double rimW = Math.max(0.85, Math.min(1.5, 0.88 + 0.26 * scale));
      double bevelW = Math.max(1.0, 1.35 * scale);

      for (int idx = 0; idx < angles.length; idx++) {
         double ang = angles[idx];
         boolean lit = idx < litLeaves;
         double prog = leafProgress != null ? leafProgress[idx] : (lit ? 1.0 : 0.0);
         double fl = leafFlash != null ? leafFlash[idx] : 0.0;
         double leafScale = lit ? 0.45 + 0.55 * GrimoireRollRules.easeOut(prog) + fl * 0.14 : 0.92;
         double L = baseLen * leafScale;
         double u0 = L * 0.08;
         double uC = L * 0.72;
         double lobeSep = L * lobeSepFrac;
         double rLobe = L * rLobeFrac;
         double dxB = uC - u0;
         double hB = StatSheetPaint.hypot(dxB, lobeSep);
         double alpha = StrictMath.atan2(lobeSep, dxB) + StrictMath.asin(Math.min(0.95, rLobe / hB));
         double sinA = sin(alpha);
         double cosA = cos(alpha);
         double lTan = Math.sqrt(Math.max(0.0, hB * hB - rLobe * rLobe));
         double uT = u0 + lTan * cosA;
         double vT = lTan * sinA;
         double chLen = StatSheetPaint.hypot(vT, uC - uT);
         if (chLen == 0.0) {
            chLen = 1.0;
         }

         double chNx = vT / chLen;
         double chNy = (uC - uT) / chLen;
         int pad = (int)Math.ceil(L + rimW + 3.0);
         double ca = cos(ang);
         double sa = sin(ang);
         boolean isFifth = corrupt && idx == 4;
         int fill = !lit ? 1709588 : (isFifth ? 590598 : (corrupt ? 1705227 : T.b()));
         int mid = !lit ? 2367516 : (isFifth ? 6425628 : (corrupt ? 9967142 : T.l()));
         int hi = !lit ? 3024932 : (isFifth ? 16734824 : (corrupt ? 15221842 : T.hOrL()));
         int rim = !lit ? P.ink : (isFifth ? 16728144 : (corrupt ? 14689846 : P.ink));

         for (int dy = -pad; dy <= pad; dy++) {
            for (int dx = -pad; dx <= pad; dx++) {
               double u = dx * ca + dy * sa;
               double v = -dx * sa + dy * ca;
               double av = Math.abs(v);
               double dLobe = StatSheetPaint.hypot(u - uC, av - lobeSep) - rLobe;
               double dFlank = -(u - u0) * sinA + av * cosA;
               double dChord = (u - uC) * chNx + av * chNy;
               double d = Math.min(dLobe, Math.max(Math.max(dFlank, dChord), u0 - u));
               if (!(d > rimW)) {
                  int col = d > 0.0 ? rim : (lit && d > -bevelW ? mid : (lit && u > uC - rLobe * 0.55 && u < uC + rLobe * 0.45 && v < 0.0 ? hi : fill));
                  s.px(cx + dx, cy + dy, col);
                  if (lit && fl > 0.05 && d <= 0.0) {
                     s.blend(cx + dx, cy + dy, isFifth ? 16750752 : 16776416, Math.min(0.9, fl * 0.9));
                  }
               }
            }
         }

         if (lit && fl > 0.04) {
            int lcx = round(cx + ca * L * 0.58);
            int lcy = round(cy + sa * L * 0.58);
            int rRay = round(6.0 + (1.0 - fl) * 18.0);
            int spCol = isFifth ? 16740476 : 16775368;
            pxLine(s, lcx - rRay, lcy, lcx + rRay, lcy, spCol, fl * 0.9);
            pxLine(s, lcx, lcy - rRay, lcx, lcy + rRay, spCol, fl * 0.9);

            for (int k = 0; k < 6; k++) {
               double sa2 = k / 6.0 * (Math.PI * 2) + idx * 0.5;
               double sd = 6.0 + (1.0 - fl) * 24.0;
               s.blend(round(lcx + cos(sa2) * sd), round(lcy + sin(sa2) * sd), spCol, fl);
            }
         }
      }

      int kr = Math.max(1, round(scale * 0.85));
      s.rect(cx - kr, cy - kr, kr * 2 + 1, kr * 2 + 1, P.ink);
      s.rect(cx - kr + 1, cy - kr + 1, Math.max(1, kr * 2 - 1), Math.max(1, kr * 2 - 1), corrupt ? 16730200 : T.hOrL());
   }

   private static void leafSockets(
      CloverTexelSurface s,
      int cx,
      int y,
      int totalSockets,
      int litCount,
      CloverUiThemes.Tones T,
      StatSheetPaint.Pal P,
      String title,
      String subtitle,
      boolean corrupt,
      boolean big
   ) {
      int gap = 16;
      int startX = cx - ((totalSockets - 1) * gap >> 1);
      if (totalSockets > 1) {
         s.hline(startX, y, (totalSockets - 1) * gap, corrupt ? 6951968 : P.goldDim.b());
      }

      for (int i = 0; i < totalSockets; i++) {
         int sx = startX + i * gap;
         boolean lit = i < litCount;
         CloverUiThemes.Tones g = !lit ? tones(1183757, 1907222, 2959394, 3880237) : (corrupt && i == 4 ? tones(1836040, 8392734, 16726858, 16758976) : T);
         RaceRollPaint.gem(s, sx, y, lit ? 5 : 4, g, P.ink);
         if (lit && (i >= 3 || corrupt)) {
            s.blend(sx, y - 7, g.hOrL(), 0.85);
            s.blend(sx, y + 7, g.hOrL(), 0.85);
         }
      }

      if (!title.isEmpty()) {
         int ty = y + 11;
         int titleW = CloverTexelSurface.measure(title, "display", 2, big ? 2 : 1);
         int subW = subtitle.isEmpty() ? 0 : CloverTexelSurface.measure(subtitle, "text", 1, 1);
         int plateW = Math.max(titleW, subW) + 30;
         int plateH = !subtitle.isEmpty() ? (big ? 38 : 27) : (big ? 24 : 15);
         int plateX = cx - (plateW >> 1);
         s.tint(plateX, ty - 3, plateW, plateH, 591365, 0.72);
         if (big) {
            int ruleCol = corrupt ? 13116468 : 14464072;
            s.hline(plateX + 8, ty - 3, plateW - 16, ruleCol);
            s.hline(plateX + 8, ty - 3 + plateH - 1, plateW - 16, ruleCol);
         }

         s.type(
            title,
            cx,
            ty,
            CloverTexelSurface.Text.of("display")
               .scale(big ? 2 : 1)
               .colour(corrupt ? 16752292 : (big ? 16774846 : T.hOrL()))
               .align(CloverTexelSurface.Align.CENTRE)
               .tracking(2)
               .shadow(P.ink)
         );
         if (!subtitle.isEmpty()) {
            s.type(
               subtitle,
               cx,
               ty + (big ? 23 : 14),
               CloverTexelSurface.Text.of("text").colour(corrupt ? 16756912 : 16773296).align(CloverTexelSurface.Align.CENTRE).tracking(1).shadow(P.ink)
            );
         }
      } else if (!subtitle.isEmpty()) {
         int tyx = y + 12;
         int subWx = CloverTexelSurface.measure(subtitle, "text", 1, 1) + 20;
         s.tint(cx - (subWx >> 1), tyx - 2, subWx, 13, 591365, 0.58);
         s.type(subtitle, cx, tyx, CloverTexelSurface.Text.of("text").colour(16771232).align(CloverTexelSurface.Align.CENTRE).tracking(1).shadow(P.ink));
      }
   }

   private static void cloverCrown(
      CloverTexelSurface s, int cx, int cy, GrimoireRollPaint.Book book, GrimoireRollPaint.Catalog cat, StatSheetPaint.Pal P, double t
   ) {
      int leaves = book.leaves();
      boolean is5 = leaves >= 5;
      boolean is4 = leaves == 4;
      double pulse = 0.5 + 0.5 * sin(t * 4.2);
      if (is4 || is5) {
         for (int dir = -1; dir <= 1; dir += 2) {
            if (is4) {
               double[][] feathers = new double[][]{{15.0, 47.0, 1.0, -10.0, 4.0, -2.2}, {15.0, 40.0, 4.0, -3.0, 3.5, -1.4}, {15.0, 31.0, 7.0, 4.0, 3.0, -0.8}};

               for (double[] f : feathers) {
                  int steps = (int)(f[1] - f[0]);

                  for (int i = 0; i <= steps; i++) {
                     double u = (double)i / steps;
                     int px = cx + dir * ((int)f[0] + i);
                     double yMid = cy + f[2] + (f[3] - f[2]) * u + sin(u * Math.PI) * f[5];
                     double half = Math.max(0.5, f[4] * 0.5 * (1.0 - u * 0.82));
                     int yTop = round(yMid - half);
                     int yBot = round(yMid + half);
                     s.px(px, yTop - 1, P.ink);
                     s.px(px, yBot + 1, P.ink);

                     for (int py = yTop; py <= yBot; py++) {
                        s.px(px, py, py == yTop ? 16775372 : (py == yBot ? 10187296 : 15912284));
                     }
                  }
               }
            } else {
               for (int dx = 15; dx <= 47; dx++) {
                  double u = (dx - 15) / 32.0;
                  double yTop = u < 0.44 ? 2.0 - u / 0.44 * 11.0 : -9.0 - (u - 0.44) / 0.56 * 3.0;
                  double yBot;
                  if (u < 0.4) {
                     double su = u / 0.4;
                     yBot = 9.0 - su * 3.0 - sin(su * Math.PI) * 3.2;
                  } else if (u < 0.72) {
                     double su = (u - 0.4) / 0.32;
                     yBot = 6.0 - su * 5.0 - sin(su * Math.PI) * 3.0;
                  } else {
                     double su = (u - 0.72) / 0.28;
                     yBot = 1.0 - su * 12.0 - sin(su * Math.PI) * 2.0;
                  }

                  int px = cx + dir * dx;
                  int yt = round(cy + yTop);
                  int yb = round(cy + Math.max(yTop + 1.0, yBot));
                  s.px(px, yt - 1, P.ink);
                  s.px(px, yb + 1, P.ink);

                  for (int py = yt; py <= yb; py++) {
                     s.px(px, py, py <= yt + 1 ? (py == yt ? 16734824 : 12852268) : (py == yb ? 9967142 : 1705227));
                  }
               }

               pxLine(s, cx + dir * 29, cy - 9, cx + dir * 27, cy - 14, 16736880, 1.0);
               s.px(cx + dir * 28, cy - 12, 12852268);
               pxLine(s, cx + dir * 29, cy - 8, cx + dir * 28, cy + 5, 8524834, 0.9);
               pxLine(s, cx + dir * 30, cy - 8, cx + dir * 38, cy + 1, 8524834, 0.9);
            }
         }

         if (is4) {
            int rl = round(21.0 + pulse * 6.0);
            pxLine(s, cx - rl, cy, cx + rl, cy, 16775368, 0.42 + 0.25 * pulse);
            pxLine(s, cx, cy - rl, cx, cy + rl, 16775368, 0.42 + 0.25 * pulse);
         }
      }

      StatSheetPaint.medallion(s, cx, cy, !is4 && !is5 ? 14 : 18, P, is5 ? 1245959 : (is4 ? 2497286 : CloverTexelSurface.shade(book.tones().d(), -0.55)));
      heroClover(s, cx, cy, leaves, leaves, cat.leafTones(leaves, P), P, !is4 && !is5 ? 0.74 : 0.88, is5, null, null);
   }

   private static void elementParticles(CloverTexelSurface s, int cx, int cy, GrimoireRollPaint.Book book, double since, double strength) {
      if (!(since < 0.0)) {
         CloverUiThemes.Tones G = book.glow();
         int count = 26 + 8 * book.order();
         String elem = book.element();

         for (int i = 0; i < count; i++) {
            double h1 = CloverTexelSurface.hash01(i, 1, 131);
            double h2 = CloverTexelSurface.hash01(i, 2, 137);
            double h3 = CloverTexelSurface.hash01(i, 3, 139);
            double h4 = CloverTexelSurface.hash01(i, 4, 149);
            if (i < count * 0.55) {
               double u = since / (0.85 + h1 * 0.9);
               if (!(u > 1.0)) {
                  double ang = h2 * (Math.PI * 2);
                  double dist = (28.0 + h3 * 185.0) * GrimoireRollRules.easeOut(u);
                  int px = round(cx + cos(ang) * dist);
                  int py = round(cy + sin(ang) * dist * 0.78);
                  if (elem.equals("fire") || elem.equals("anti_magic")) {
                     py -= round(u * u * 34.0);
                  }

                  if (elem.equals("water")) {
                     py += round(u * u * 26.0);
                  }

                  if (elem.equals("wind")) {
                     px += round(sin(u * 6.0 + i) * 14.0);
                  }

                  double a = (1.0 - u) * strength;
                  int col = h4 > 0.65 ? G.hOrL() : (h4 > 0.3 ? G.l() : G.b());
                  if (elem.equals("anti_magic") && i % 2 == 0) {
                     s.rect(px - 2, py - 2, 4, 4, 591371);
                     s.blend(px - 2, py, G.l(), a);
                     s.blend(px + 2, py, G.l(), a);
                     s.blend(px, py - 2, G.hOrL(), a);
                     s.blend(px, py + 2, G.b(), a);
                  } else if (!elem.equals("ice") && !elem.equals("arcane")) {
                     if (elem.equals("wind")) {
                        pxLine(s, px - 5, py + 2, px + 5, py - 2, col, a);
                        pxLine(s, px - 3, py + 1, px + 3, py - 1, G.hOrL(), a * 0.9);
                     } else {
                        int sz = h4 > 0.45 ? 2 : 1;

                        for (int jj = 0; jj < sz; jj++) {
                           for (int ii = 0; ii < sz; ii++) {
                              s.blend(px + ii, py + jj, col, a);
                           }
                        }

                        if (h4 > 0.72) {
                           s.blend(px, py - 1, G.hOrL(), a * 0.8);
                        }
                     }
                  } else {
                     s.blend(px, py, G.hOrL(), a);
                     cross(s, px, py, 1, col, a * 0.85);
                     cross(s, px, py, 2, G.b(), a * 0.5);
                  }
               }
            } else {
               double life = 2.0 + h1 * 1.8;
               double ph = (since + h2 * life) % life / life;
               int pxx = round(cx + (h3 - 0.5) * 260.0 + sin(ph * 5.0 + i) * 6.0);
               int pyx = round(cy + 80 - ph * (130.0 + h4 * 75.0));
               double a = sin(Math.PI * ph) * 0.85 * strength;
               s.blend(pxx, pyx, i % 3 == 0 ? G.hOrL() : G.l(), a);
               if (i % 4 == 0) {
                  cross(s, pxx, pyx, 1, G.b(), a * 0.55);
               }

               if (elem.equals("anti_magic") && i % 5 == 0) {
                  s.blend(pxx + 1, pyx + 1, 591626, a * 0.8);
               }
            }
         }

         if (elem.equals("lightning") && since < 0.55) {
            double ax = (1.0 - since / 0.55) * strength;

            for (int b = 0; b < 5; b++) {
               double angx = b / 5.0 * (Math.PI * 2) + Math.floor(since * 18.0) * 0.7;
               double r = 90.0 + CloverTexelSurface.hash01(b, (int)Math.floor(since * 16.0), 211) * 70.0;
               crackBolt(s, cx, cy, cx + cos(angx) * r, cy + sin(angx) * r * 0.75, G.hOrL(), G.b(), b * 17 + (int)Math.floor(since * 16.0), ax);
            }
         }
      }
   }

   private static void cross(CloverTexelSurface s, int x, int y, int r, int c, double a) {
      s.blend(x - r, y, c, a);
      s.blend(x + r, y, c, a);
      s.blend(x, y - r, c, a);
      s.blend(x, y + r, c, a);
   }

   private static int[] quadPt(int x0, int y0, int cx, int cy, int x1, int y1, double u) {
      double m = 1.0 - u;
      return new int[]{round(m * m * x0 + 2.0 * m * u * cx + u * u * x1), round(m * m * y0 + 2.0 * m * u * cy + u * u * y1)};
   }

   private static void shelfBurst(CloverTexelSurface s, int x, int y, CloverUiThemes.Tones T, double age, int dirX) {
      double u = age / 0.28;
      if (!(u < 0.0) && !(u > 1.0)) {
         double a = 1.0 - u;
         int ray = round(5.0 + u * 16.0);
         pxLine(s, x - ray, y, x + ray, y, T.hOrL(), a * 0.9);
         pxLine(s, x, y - round(ray * 0.75), x, y + round(ray * 0.75), T.hOrL(), a * 0.85);
         int diag = round(ray * 0.6);
         pxLine(s, x - diag, y - diag, x + diag, y + diag, T.l(), a * 0.65);
         pxLine(s, x - diag, y + diag, x + diag, y - diag, T.l(), a * 0.65);

         for (int p = 0; p < 6; p++) {
            int px = round(x + dirX * (4.0 + u * (14 + p * 5)));
            int py = round(y + (CloverTexelSurface.hash01(p, x, 307) - 0.5) * 26.0 * u);
            s.blend(px, py, p % 2 == 0 ? T.hOrL() : T.l(), a * 0.85);
         }
      }
   }

   private static GrimoireRollPaint.Cover cover(String id, boolean large) {
      return COVERS.computeIfAbsent(
         large ? id : id + "_sm",
         k -> {
            String path = "/assets/blockclover/ui/grimoire_covers/" + k + ".png";

            try {
               GrimoireRollPaint.Cover x2;
               try (InputStream in = Objects.requireNonNull(
                     GrimoireRollPaint.class.getResourceAsStream(path), () -> "Missing " + path + ": run node tools/gui-lab/export_grimoire_roll.mjs"
                  )) {
                  CloverPng.Image image = CloverPng.decode(in.readAllBytes());
                  x2 = new GrimoireRollPaint.Cover(image.width(), image.height(), image.argb());
               }

               return x2;
            } catch (IOException var7) {
               throw new UncheckedIOException(var7);
            }
         }
      );
   }

   private static void bookCover(
      CloverTexelSurface s,
      String id,
      int x,
      int y,
      int w,
      int h,
      StatSheetPaint.Pal P,
      boolean large,
      @Nullable CloverUiThemes.Tones glow,
      boolean silhouette,
      double flash,
      boolean shadow,
      double dim
   ) {
      GrimoireRollPaint.Cover cov = cover(id, large || w > 44);
      int spineW = w >= 52 ? 3 : 2;
      int pagesW = w >= 52 ? 3 : 2;
      int boardW = Math.max(4, w - spineW - pagesW);
      if (shadow) {
         for (int j = 2; j < h + 2; j++) {
            s.blend(x + w, y + j, P.shadow, 0.7);
            if (w >= 44) {
               s.blend(x + w + 1, y + j, P.shadow, 0.4);
            }
         }

         for (int i = 2; i < w + 1; i++) {
            s.blend(x + i, y + h, P.shadow, 0.7);
            if (w >= 44) {
               s.blend(x + i, y + h + 1, P.shadow, 0.4);
            }
         }
      }

      if (glow != null) {
         s.hline(x, y - 1, w, glow.l());
         s.hline(x, y + h, w, glow.b());
         s.vline(x - 1, y, h, glow.l());
         s.vline(x + w, y, h, glow.b());
      }

      s.rect(x, y, w, h, P.ink);
      int spDark = silhouette ? 789005 : CloverTexelSurface.shade(P.cover.d(), -0.35);
      int spLit = silhouette ? (glow != null ? glow.d() : 2498596) : P.cover.l();

      for (int jx = 1; jx < h - 1; jx++) {
         for (int ix = 1; ix <= spineW; ix++) {
            int c = ix == 1 ? spLit : spDark;
            if (jx % 12 == 4 || jx % 12 == 5) {
               c = silhouette ? (glow != null ? glow.b() : 3813942) : P.gold.d();
            }

            s.px(x + ix, y + jx, c);
         }
      }

      int pgX = x + w - 1 - pagesW;

      for (int jx = 2; jx < h - 2; jx++) {
         for (int ix = 0; ix < pagesW; ix++) {
            int c = silhouette ? (ix == 0 ? 1709340 : 2761517) : (ix == 0 ? P.parch.d() : (jx % 2 == 0 ? P.parch.l() : P.parch.b()));
            s.px(pgX + ix, y + jx, dim > 0.0 ? CloverTexelSurface.mix(c, P.well, dim) : c);
         }
      }

      int bx = x + 1 + spineW;
      int by = y + 1;
      int bw = boardW - 1;
      int bh = h - 2;

      for (int jx = 0; jx < bh; jx++) {
         int sy = Math.min(cov.h - 1, (int)Math.floor((jx + 0.5) * cov.h / bh));

         for (int ix = 0; ix < bw; ix++) {
            int v = cov.px[sy * cov.w + Math.min(cov.w - 1, (int)Math.floor((ix + 0.5) * cov.w / bw))];
            int c = v >>> 24 < 128 ? 2761758 : v & 16777215;
            if (silhouette) {
               double lum = ((c >> 16 & 0xFF) * 3 + (c >> 8 & 0xFF) * 5 + (c & 0xFF) * 2) / 2550.0;
               c = glow != null ? CloverTexelSurface.mix(789006, glow.d(), 0.35 + lum * 0.45) : 1446420;
            } else if (dim > 0.0) {
               c = CloverTexelSurface.mix(c, P.well, dim);
            }

            if (flash > 0.01) {
               c = CloverTexelSurface.mix(c, glow != null ? glow.hOrL() : 16777215, Math.min(1.0, flash));
            }

            s.px(bx + ix, by + jx, c);
         }
      }

      if (!silhouette) {
         for (int ix = 0; ix < bw; ix++) {
            s.blend(bx + ix, by, 16777215, 0.14);
         }

         for (int jx = 0; jx < bh; jx++) {
            s.blend(bx, by + jx, 16777215, 0.1);
         }
      }
   }

   private static int pillarWidth(int w) {
      return Math.max(36, (int)Math.floor(w * 0.095));
   }

   private static int[] vault(int w, int h, StatSheetPaint.Pal P) {
      if (vault != null && vaultW == w && vaultH == h) {
         return vault;
      } else {
         CloverTexelSurface s = new CloverTexelSurface(w, h);
         int cx = w >> 1;
         int cy = h >> 1;

         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               double r = StatSheetPaint.hypot((x - cx) / (w * 0.55), (y - cy) / (h * 0.65));
               double n = CloverTexelSurface.hash01(x, y, 17);
               s.px(x, y, !(r > 0.85) && (!(r > 0.65) || !(n < (r - 0.65) * 3.5)) ? (r > 0.42 && n < (r - 0.42) * 2.2 ? 1117707 : 1380621) : 723207);
            }
         }

         int pillarW = pillarWidth(w);
         int[] spinePalette = new int[]{2760472, 3349785, 2042655, 1975604, 3155737, 2497579};

         for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 0 : w - pillarW;

            for (int y = 0; y < h; y++) {
               int shelfRow = y / 28;
               int inShelf = y % 28;

               for (int i = 0; i < pillarW; i++) {
                  int X = x0 + i;
                  int edge = side == 0 ? pillarW - 1 - i : i;
                  if (edge == 0) {
                     s.px(X, y, P.goldDim.b());
                  } else if (edge == 1) {
                     s.px(X, y, P.gold.d());
                  } else if (edge == 2) {
                     s.px(X, y, P.ink);
                  } else if (inShelf < 4) {
                     s.px(X, y, inShelf == 0 ? 3352348 : (inShelf == 1 ? 2366227 : 1248778));
                  } else if (inShelf >= 5 && inShelf <= 25 && edge >= 4 && edge < pillarW - 3) {
                     int slot = i / 5;
                     int slotH = 6 + (int)Math.floor(CloverTexelSurface.hash01(slot, shelfRow + side * 37, 43) * 4.0);
                     if (inShelf >= slotH && i % 5 != 0) {
                        int spCol = spinePalette[(int)Math.floor(CloverTexelSurface.hash01(slot, shelfRow, 59 + side) * spinePalette.length)];
                        boolean band = (inShelf == slotH + 3 || inShelf == 22) && (i % 5 == 2 || i % 5 == 3);
                        s.px(X, y, band ? 5390880 : spCol);
                     } else {
                        s.px(X, y, 854536);
                     }
                  } else if (CloverTexelSurface.hash01(X >> 1, y >> 2, 23) < 0.25) {
                     s.px(X, y, 1249036);
                  }
               }
            }
         }

         StatSheetPaint.cornerCap(s, 2, 2, "tl", P, 18);
         StatSheetPaint.cornerCap(s, w - 3, 2, "tr", P, 18);
         StatSheetPaint.cornerCap(s, 2, h - 3, "bl", P, 18);
         StatSheetPaint.cornerCap(s, w - 3, h - 3, "br", P, 18);
         vault = s.data;
         vaultW = w;
         vaultH = h;
         return vault;
      }
   }

   public static List<GrimoireRollPaint.Region> paint(
      CloverTexelSurface s, GrimoireRollPaint.Catalog cat, StatSheetPaint.Pal P, GrimoireRollPaint.Words words, GrimoireRollPaint.Options o
   ) {
      GrimoireRollRules.Plan plan = o.plan();
      double rt = o.rt();
      double t = o.t();
      int w = s.w;
      int h = s.h;
      int cx = w >> 1;
      int cy = round(h * 0.46);
      int pillarW = pillarWidth(w);
      List<GrimoireRollPaint.Region> regions = new ArrayList<>();
      GrimoireRollPaint.Book book = Objects.requireNonNull(cat.find(plan.resultId()), plan.resultId());
      CloverUiThemes.Tones rar = book.tones();
      GrimoireRollRules.Phase phase = GrimoireRollRules.phase(plan, rt);
      double breath = 0.5 + 0.5 * sin(t * (Math.PI * 2) / 2.8);
      int N = cat.ring().size();
      s.clearClip();
      System.arraycopy(vault(w, h, P), 0, s.data, 0, s.data.length);
      boolean isDecision = phase == GrimoireRollRules.Phase.DECISION;
      double decU = isDecision ? GrimoireRollRules.ease((rt - plan.decisionAt()) / 0.35) : 0.0;
      int focusY = round(cy - decU * Math.min(72.0, h * 0.16));
      double fadeU = GrimoireRollRules.ease(rt / 0.25);
      double circleGrow = phase == GrimoireRollRules.Phase.SUMMON ? 0.38 + 0.62 * GrimoireRollRules.easeOut(rt / plan.t0()) : 1.0;
      int circleColor = phase == GrimoireRollRules.Phase.REVEAL || phase == GrimoireRollRules.Phase.DECISION
         ? rar.l()
         : (phase == GrimoireRollRules.Phase.TWIST ? (book.leaves() >= 5 ? cat.mythical().b() : cat.legendary().hOrL()) : P.gold.b());
      int outerR = round(Math.min(w, h) * 0.31 * circleGrow);
      int innerR = round(outerR * 0.68);
      double shrink = phase != GrimoireRollRules.Phase.CONVERGE && phase != GrimoireRollRules.Phase.TWIST ? 1.0 : 0.88 + 0.06 * sin(rt * 10.0);
      runeCircle(s, cx, focusY, round(outerR * shrink), round(outerR * 0.42 * shrink), rt * 0.48, circleColor, 0.55 * fadeU, 12, 5, 0, true, 1);
      runeCircle(s, cx, focusY, round(innerR * shrink), round(innerR * 0.42 * shrink), -rt * 0.85, P.gold.l(), 0.45 * fadeU, 0, 4, 8, false, 2);
      if (phase == GrimoireRollRules.Phase.SUMMON || phase == GrimoireRollRules.Phase.ORBIT) {
         orbit(s, cat, P, words, plan, rt, cx, cy, pillarW, N);
      }

      if (phase == GrimoireRollRules.Phase.CONVERGE || phase == GrimoireRollRules.Phase.TWIST) {
         awaken(s, cat, P, words, plan, book, phase == GrimoireRollRules.Phase.TWIST, rt, cx, focusY, pillarW);
      }

      if (phase == GrimoireRollRules.Phase.REVEAL || phase == GrimoireRollRules.Phase.DECISION) {
         reveal(s, cat, P, words, o, book, isDecision, decU, breath, cx, focusY, regions);
      }

      int headerY = Math.max(10, round(h * 0.036));
      double twistFrac = phase == GrimoireRollRules.Phase.TWIST && plan.twistDur() != 0.0 ? (rt - plan.twistAt()) / plan.twistDur() : 0.0;
      boolean revealed5 = book.leaves() >= 5 && phase == GrimoireRollRules.Phase.TWIST && twistFrac >= 0.34;

      String phaseLabel = words.say(
         switch (phase) {
            case SUMMON -> "phase.summon";
            case ORBIT -> "phase.orbit";
            case CONVERGE -> "phase.converge";
            case TWIST -> revealed5 ? "phase.twist5" : "phase.twist4";
            default -> o.altar().result() != null
               ? "phase." + o.altar().result().kind()
               : (
                  o.altar().confirm() != null && phase == GrimoireRollRules.Phase.DECISION
                     ? "phase.confirm." + o.altar().confirm().kind()
                     : (o.altar().picker() != null && phase == GrimoireRollRules.Phase.DECISION ? "phase.picker" : "phase.reveal")
               );
         }
      );
      CloverUiThemes.Tones asking = o.altar().confirm() != null && o.altar().result() == null && phase == GrimoireRollRules.Phase.DECISION
         ? (o.altar().confirm().kind().equals("deny") ? CONFIRM_ASH : CONFIRM_SEAL)
         : null;
      int hw = Math.max(180, CloverTexelSurface.measure(phaseLabel, "display", 2, 1) + 28);
      s.tint(cx - (hw >> 1), headerY - 4, hw, 26, asking != null ? asking.d() : 591621, 0.58);
      s.type(
         words.say("title"),
         cx,
         headerY,
         CloverTexelSurface.Text.of("micro").colour(P.gold.l()).tracking(2).align(CloverTexelSurface.Align.CENTRE).shadow(P.ink)
      );
      s.type(
         phaseLabel,
         cx,
         headerY + 9,
         CloverTexelSurface.Text.of("display")
            .colour(
               phase == GrimoireRollRules.Phase.TWIST
                  ? (revealed5 ? cat.mythical() : cat.legendary()).hOrL()
                  : (asking != null ? asking.hOrL() : P.gold.hOrL())
            )
            .tracking(2)
            .align(CloverTexelSurface.Align.CENTRE)
            .shadow(P.ink)
      );
      return regions;
   }

   private static int orbitSize(double z) {
      return z > 0.85 ? 44 : (z > 0.25 ? 34 : (z > -0.35 ? 28 : 22));
   }

   private static void orbit(
      CloverTexelSurface s,
      GrimoireRollPaint.Catalog cat,
      StatSheetPaint.Pal P,
      GrimoireRollPaint.Words words,
      GrimoireRollRules.Plan plan,
      double rt,
      int cx,
      int cy,
      int pillarW,
      int N
   ) {
      int w = s.w;
      int h = s.h;
      double pos = GrimoireRollRules.carouselPos(plan, rt);
      double speed = GrimoireRollRules.carouselSpeed(plan, rt);
      double formU = GrimoireRollRules.easeOut(Math.min(1.0, rt / (plan.t0() * 0.92)));
      int rx = round(Math.min(w * 0.34, 248.0) * (0.72 + 0.28 * formU));
      int ry = round(Math.min(h * 0.14, 62.0) * (0.72 + 0.28 * formU));
      skylightShaft(s, cx, cy + ry + 10, 42, P.gold, 0.32 * GrimoireRollRules.ease((rt - plan.t0() * 0.35) / (plan.t0() * 0.65)), 55);
      List<GrimoireRollPaint.Item> items = new ArrayList<>();
      int arrived = 0;

      for (int i = 0; i < N; i++) {
         GrimoireRollPaint.Book g = cat.ring().get(i);
         CloverUiThemes.Tones gr = g.tones();
         GrimoireRollRules.Shelf sched = GrimoireRollRules.shelfSchedule(i, N);
         int dirX = sched.side() == 0 ? 1 : -1;
         int shelfX = sched.side() == 0 ? pillarW - 8 : w - pillarW + 8;
         int shelfY = round(sched.yFrac() * h);
         double delta = ((i - pos) % N + N) % N;
         double ang = delta / N * (Math.PI * 2);
         double orbZ = cos(ang);
         int orbX = round(cx + sin(ang) * rx);
         int orbY = round(cy + cos(ang) * ry + sin(rt * 3.2 + i) * 2.0);
         double flightAge = rt - sched.launchAt();
         if (flightAge < 0.0) {
            double pullU = Math.max(0.0, 1.0 + flightAge / 0.26);
            int bx = round(shelfX + dirX * pullU * 9.0);

            for (int j = -14; j <= 14; j++) {
               for (int k = -10; k <= 10; k++) {
                  double d = StatSheetPaint.hypot(k, j);
                  if (d <= 14.0 && CloverTexelSurface.hash01(bx + k, shelfY + j, 251 + i) < (1.0 - d / 14.0) * (0.42 + 0.35 * pullU)) {
                     s.blend(bx + k, shelfY + j, pullU > 0.4 ? gr.l() : P.gold.b(), 0.55);
                  }
               }
            }

            items.add(new GrimoireRollPaint.Item(g, -1.4 + pullU * 0.2, bx, shelfY, 16, 22, 0.15, false, false, pullU * 0.35));
         } else if (flightAge < sched.flightDur()) {
            double f = GrimoireRollRules.easeOut(flightAge / sched.flightDur());
            int arcLift = i % 3 == 0 ? -58 : (i % 3 == 1 ? -34 : 38);
            int ctrlX = round(cx + dirX * (-rx * 0.52) + sin(ang) * 44.0);
            int ctrlY = round((shelfY + orbY) * 0.5 + arcLift);
            int[] at = quadPt(shelfX, shelfY, ctrlX, ctrlY, orbX, orbY, f);
            if (flightAge < 0.28) {
               shelfBurst(s, shelfX, shelfY, gr, flightAge, dirX);
            }

            int prevX = at[0];
            int prevY = at[1];

            for (int seg = 1; seg <= 8; seg++) {
               int[] tp = quadPt(shelfX, shelfY, ctrlX, ctrlY, orbX, orbY, Math.max(0.0, f - seg * 0.055));
               double ta = (1.0 - seg / 9.0) * (1.0 - f * 0.35) * 0.85;
               pxLine(s, prevX, prevY, tp[0], tp[1], seg <= 2 ? gr.hOrL() : (seg <= 5 ? gr.l() : P.gold.b()), ta);
               if (seg <= 4) {
                  pxLine(s, prevX, prevY + 1, tp[0], tp[1] + 1, gr.b(), ta * 0.55);
               }

               if (seg == 3 || seg == 6) {
                  flutterPage(s, tp[0] - 2, tp[1] + round(sin(rt * 14.0 + i + seg) * 4.0), (f + seg * 0.1) % 1.0, ta * 0.9, P);
               }

               prevX = tp[0];
               prevY = tp[1];
            }

            double rawBw = 16.0 + (orbitSize(orbZ) - 16) * f;
            int bw = rawBw >= 38.0 ? 44 : (rawBw >= 30.0 ? 34 : (rawBw >= 24.0 ? 28 : (rawBw >= 19.0 ? 22 : 16)));
            items.add(new GrimoireRollPaint.Item(g, -0.6 + f * (orbZ + 0.6), at[0], at[1], bw, round(bw * 1.4), 0.0, true, f > 0.82, (1.0 - f) * 0.32));
         } else {
            arrived++;
            int bw = orbitSize(orbZ);
            items.add(new GrimoireRollPaint.Item(g, orbZ, orbX, orbY, bw, round(bw * 1.4), orbZ < 0.0 ? Math.min(0.6, -orbZ * 0.55) : 0.0, false, true, 0.0));
         }
      }

      items.sort(Comparator.comparingDouble(GrimoireRollPaint.Item::z));
      double pageVis = GrimoireRollRules.ease(speed / 0.35);
      if (pageVis > 0.02) {
         for (int p = 0; p < 16; p++) {
            double ph = (rt * 0.95 + CloverTexelSurface.hash01(p, 7, 173)) % 1.0;
            double a = StrictMath.pow(sin(Math.PI * ph), 0.78) * pageVis * 0.92;
            if (!(a <= 0.03)) {
               double ang = (ph * 1.35 + CloverTexelSurface.hash01(p, 9, 179)) * (Math.PI * 2);
               double spread = 0.72 + CloverTexelSurface.hash01(p, 3, 181) * 0.42 + ph * 0.14;
               flutterPage(s, round(cx + sin(ang) * (rx * spread)), round(cy + cos(ang) * (ry * 1.12) - ph * 34.0 + sin(ph * 10.0 + p) * 4.0), ph, a, P);
            }
         }
      }

      GrimoireRollPaint.Book frontBook = null;

      for (GrimoireRollPaint.Item it : items) {
         boolean isFront = it.inOrbit && it.z > 0.94;
         if (isFront) {
            frontBook = it.g;
         }

         CloverUiThemes.Tones gt = it.g.tones();
         bookCover(
            s,
            it.g.id(),
            it.x - (it.bw >> 1),
            it.y - (it.bh >> 1),
            it.bw,
            it.bh,
            P,
            false,
            isFront || it.flying ? gt : (it.inOrbit && it.z > 0.35 ? new CloverUiThemes.Tones(gt.d(), gt.d(), gt.b(), null) : null),
            false,
            isFront ? 0.22 * (1.0 - speed * 0.5) : it.flash,
            it.z > -0.1 || it.flying,
            it.dim
         );
         if (it.inOrbit && it.z > 0.3) {
            RaceRollPaint.gem(s, it.x, it.y - (it.bh >> 1) - 8, isFront ? 4 : 3, gt, P.ink);
         }
      }

      if (arrived >= 3 || rt > plan.t0() * 0.65) {
         int spotY = cy + ry;
         int retW = 54;
         int retH = 74;
         int rx0 = cx - (retW >> 1);
         int ry0 = spotY - (retH >> 1);
         int[][] corners = new int[][]{{rx0, ry0, 1, 1}, {rx0 + retW - 1, ry0, -1, 1}, {rx0, ry0 + retH - 1, 1, -1}, {rx0 + retW - 1, ry0 + retH - 1, -1, -1}};

         for (int[] c : corners) {
            for (int kx = 0; kx < 8; kx++) {
               s.px(c[0] + c[2] * kx, c[1], kx < 2 ? P.gold.hOrL() : P.gold.l());
               s.px(c[0], c[1] + c[3] * kx, kx < 2 ? P.gold.hOrL() : P.gold.l());
            }
         }

         GrimoireRollPaint.Book shown = frontBook != null ? frontBook : cat.ring().get(((int)Math.round(pos) % N + N) % N);
         int readY = spotY + 46;
         s.type(
            upper(shown.name()),
            cx,
            readY,
            CloverTexelSurface.Text.of("display").scale(2).colour(shown.tones().hOrL()).align(CloverTexelSurface.Align.CENTRE).tracking(2).shadow(P.ink)
         );
         String tier = shown.tierLabel();
         String lf = words.say("leaf", shown.leaves());
         int pw = CloverTexelSurface.measure(tier, "micro", 1, 1) + 10;
         int px0 = cx - (pw + 8 + CloverTexelSurface.measure(lf, "micro", 1, 1) + 10 >> 1);
         pill(s, tier, px0, readY + 25, shown.tones(), P, "micro");
         pill(s, lf, px0 + pw + 8, readY + 25, cat.leafTones(shown.leaves(), P), P, "micro");
      }
   }

   private static String upper(String text) {
      return text.toUpperCase(Locale.ROOT);
   }

   private static void awaken(
      CloverTexelSurface s,
      GrimoireRollPaint.Catalog cat,
      StatSheetPaint.Pal P,
      GrimoireRollPaint.Words words,
      GrimoireRollRules.Plan plan,
      GrimoireRollPaint.Book book,
      boolean isTwist,
      double rt,
      int cx,
      int focusY,
      int pillarW
   ) {
      int w = s.w;
      int h = s.h;
      double convU = isTwist ? 1.0 : Math.min(1.0, (rt - plan.convergeAt()) / 1.08);
      double twistDur = plan.twistDur() != 0.0 ? plan.twistDur() : 1.5;
      double twistU = isTwist ? Math.min(1.0, (rt - plan.twistAt()) / twistDur) : 0.0;
      boolean five = book.leaves() >= 5;
      boolean four = book.leaves() == 4;
      boolean is5Corrupt = five && isTwist && twistU >= 0.34;
      boolean is5Fake4 = five && isTwist && twistU >= 0.06 && twistU < 0.34;
      boolean bloom4 = four && isTwist && twistU >= 0.16;
      boolean is4Miracle = bloom4 || is5Fake4;
      double twistAge = is5Corrupt ? (twistU - 0.34) / 0.66 : (bloom4 ? (twistU - 0.16) / 0.84 : (is5Fake4 ? (twistU - 0.06) / 0.28 : 0.0));
      CloverUiThemes.Tones shaftT = is5Corrupt ? cat.mythical() : (is4Miracle ? cat.legendary() : P.gold);
      int shaftW = is4Miracle
         ? round(54.0 + 108.0 * GrimoireRollRules.easeOut(twistAge))
         : (is5Corrupt ? round(58.0 + 38.0 * sin(twistAge * 16.0)) : round(30.0 + 28.0 * GrimoireRollRules.ease(convU)));
      skylightShaft(s, cx, focusY, shaftW, shaftT, is5Corrupt ? 0.62 : 0.42 + 0.48 * GrimoireRollRules.ease(convU), 63);
      if (is4Miracle) {
         double bloomK = GrimoireRollRules.easeOut(twistAge);
         s.tint(0, 0, pillarW, h, 15779912, 0.14 * bloomK);
         s.tint(w - pillarW, 0, pillarW, h, 15779912, 0.14 * bloomK);

         for (double delay : new double[]{0.0, 0.22}) {
            double wu = (twistAge - delay) / 0.78;
            if (wu >= 0.0 && wu <= 1.0) {
               shockRing(s, cx, focusY, round(24.0 + GrimoireRollRules.easeOut(wu) * 195.0), 11, cat.legendary(), (1.0 - GrimoireRollRules.ease(wu)) * 0.95, 77);
            }
         }

         for (int r = 0; r < 8; r++) {
            double ang = r / 8.0 * (Math.PI * 2) + rt * 0.35;
            int rayLen = round((r % 2 == 0 ? 185 : 130) * (0.35 + 0.65 * bloomK));
            double ra = (r % 2 == 0 ? 0.72 : 0.45) * (0.45 + 0.55 * (1.0 - bloomK * 0.3));
            pxLine(s, cx, focusY, cx + cos(ang) * rayLen, focusY + sin(ang) * rayLen * 0.85, 16775368, ra);
            if (r % 2 == 0) {
               pxLine(s, cx + 1, focusY, cx + 1 + cos(ang) * rayLen, focusY + sin(ang) * rayLen * 0.85, 15781732, ra * 0.65);
            }
         }

         for (int st = 0; st < 32; st++) {
            double ang = CloverTexelSurface.hash01(st, 3, 503) * (Math.PI * 2);
            double sd = (36.0 + CloverTexelSurface.hash01(st, 4, 509) * 180.0) * GrimoireRollRules.easeOut(Math.min(1.0, twistAge * 1.15));
            int sx = round(cx + cos(ang) * sd);
            int sy = round(focusY + sin(ang) * sd * 0.78);
            double sa = (0.45 + 0.55 * sin(rt * 9.0 + st)) * Math.min(1.0, twistAge * 2.5);
            s.blend(sx, sy, 16776416, sa);
            cross(s, sx, sy, 1, 15781732, sa * 0.75);
         }
      }

      if (is5Corrupt) {
         double dreadK = GrimoireRollRules.ease(twistAge / 0.45);
         s.tint(0, 0, w, h, 1442310, 0.36 * dreadK);
         dread(s, w, h, 3802124, round(38.0 + 48.0 * dreadK));

         for (double delayx : new double[]{0.0, 0.24}) {
            double wu = (twistAge - delayx) / 0.76;
            if (wu >= 0.0 && wu <= 1.0) {
               shockRing(s, cx, focusY, round(22.0 + GrimoireRollRules.easeOut(wu) * 210.0), 11, cat.mythical(), (1.0 - GrimoireRollRules.ease(wu)) * 0.98, 91);
            }
         }

         for (int b = 0; b < 6; b++) {
            double ang = b * (Math.PI / 3) + 0.32;
            int rad = 165 + b % 2 * 45;
            crackBolt(
               s, cx, focusY, cx + cos(ang) * rad, focusY + sin(ang) * rad * 0.78, 16765140, 13113386, b * 31 + (int)Math.floor(rt * 16.0), 0.95 * dreadK
            );
         }

         for (int f = 0; f < 36; f++) {
            double ph = (rt * 1.5 + CloverTexelSurface.hash01(f, 5, 521)) % 1.0;
            int fx = round(cx + (CloverTexelSurface.hash01(f, 6, 523) - 0.5) * 180.0 + sin(ph * 8.0 + f) * 6.0);
            int fy = round(focusY + 72 - ph * 160.0);
            double fa = sin(Math.PI * ph) * dreadK;
            s.rect(fx - 1, fy - 1, 3, 3, 590856);
            s.blend(fx, fy - 2, 16728144, fa);
            s.blend(fx, fy + 2, 9441824, fa * 0.7);
         }
      }

      int uprightR = round((!is4Miracle && !is5Corrupt ? 78 : 88) + 8.0 * sin(rt * 6.0));
      runeCircle(s, cx, focusY, uprightR, uprightR, rt * (is5Corrupt ? -2.4 : (is4Miracle ? 1.8 : 0.95)), shaftT.l(), 0.78, 16, 6, 8, true, 1);

      for (int i = 0; i < 28; i++) {
         double ph = (rt * 1.45 + CloverTexelSurface.hash01(i, 5, 221)) % 1.0;
         double ang = CloverTexelSurface.hash01(i, 8, 223) * (Math.PI * 2);
         double rx = (1.0 - ph) * 195.0 + 26.0;
         int mx = round(cx + cos(ang) * rx);
         int my = round(focusY + sin(ang) * rx * 0.8);
         s.blend(mx, my, shaftT.hOrL(), sin(Math.PI * ph) * 0.9);
         s.blend(mx + 1, my, shaftT.l(), sin(Math.PI * ph) * 0.55);
      }

      int shakeAmt = is5Corrupt ? (twistAge < 0.25 ? 5 : 3) : (is4Miracle ? 2 : (convU > 0.65 ? 1 : 0));
      int jx = shakeAmt != 0 ? round((CloverTexelSurface.hash01((int)Math.floor(rt * 34.0), 1, 241) - 0.5) * 2.0 * shakeAmt) : 0;
      int jy = shakeAmt != 0 ? round((CloverTexelSurface.hash01((int)Math.floor(rt * 34.0), 2, 247) - 0.5) * 2.0 * shakeAmt) : 0;
      int bw = 82;
      int bh = 114;
      double tomeFlash = is5Corrupt && twistAge < 0.14
         ? (1.0 - twistAge / 0.14) * 0.95
         : (
            is4Miracle && twistAge < 0.16
               ? (1.0 - twistAge / 0.16) * 0.88
               : (isTwist ? (twistU > 0.84 ? (twistU - 0.84) / 0.16 : 0.14) : (convU > 0.86 ? (convU - 0.86) / 0.14 * 0.65 : 0.0))
         );
      bookCover(s, book.id(), cx - (bw >> 1) + jx, focusY - (bh >> 1) + jy, bw, bh, P, true, shaftT, true, tomeFlash, true, 0.0);
      double[] leafStart3 = new double[]{0.14, 0.42, 0.7};
      int showLeaves = 3;
      int litLeaves = 0;
      double[] leafProgress = new double[5];
      double[] leafFlash = new double[5];
      if (!isTwist) {
         for (int k = 0; k < 3; k++) {
            if (convU >= leafStart3[k]) {
               litLeaves = k + 1;
               double age = (convU - leafStart3[k]) / 0.22;
               leafProgress[k] = Math.min(1.0, age);
               leafFlash[k] = Math.max(0.0, 1.0 - age * 1.15);
            }
         }
      } else if (is5Corrupt) {
         showLeaves = 5;
         litLeaves = 5;

         for (int kx = 0; kx < 4; kx++) {
            leafProgress[kx] = 1.0;
            leafFlash[kx] = Math.max(0.0, 1.0 - twistAge * 3.5);
         }

         leafProgress[4] = Math.min(1.0, twistAge / 0.28);
         leafFlash[4] = Math.max(0.0, 1.0 - twistAge * 2.0);
      } else if (is4Miracle) {
         showLeaves = 4;
         litLeaves = 4;

         for (int kx = 0; kx < 3; kx++) {
            leafProgress[kx] = 1.0;
            leafFlash[kx] = Math.max(0.0, 1.0 - twistAge * 3.2);
         }

         leafProgress[3] = Math.min(1.0, twistAge / 0.28);
         leafFlash[3] = Math.max(0.0, 1.0 - twistAge * 1.8);
      } else {
         litLeaves = 3;

         for (int kx = 0; kx < 3; kx++) {
            leafProgress[kx] = 1.0;
         }
      }

      heroClover(s, cx + jx, focusY + jy, showLeaves, litLeaves, shaftT, P, !is5Corrupt && !is4Miracle ? 2.1 : 2.25, is5Corrupt, leafProgress, leafFlash);
      if ((is4Miracle || is5Corrupt) && twistAge < 0.16) {
         s.tint(0, 0, w, h, is5Corrupt ? 16720952 : 16774848, (1.0 - twistAge / 0.16) * 0.42);
      }

      int sockY = focusY + (bh >> 1) + 18;
      if (is5Corrupt) {
         leafSockets(s, cx, sockY, 5, 5, cat.mythical(), P, words.say("five.title"), words.say("five.sub"), true, true);
      } else if (is4Miracle) {
         leafSockets(s, cx, sockY, 4, 4, cat.legendary(), P, words.say("four.title"), words.say("four.sub"), false, true);
      } else {
         leafSockets(
            s,
            cx,
            sockY,
            3,
            litLeaves,
            P.gold,
            P,
            litLeaves >= 3 ? words.say("three.title") : "",
            litLeaves >= 1 ? words.say("three.sub" + Math.min(3, litLeaves)) : "",
            false,
            false
         );
      }
   }

   private static void reveal(
      CloverTexelSurface s,
      GrimoireRollPaint.Catalog cat,
      StatSheetPaint.Pal P,
      GrimoireRollPaint.Words words,
      GrimoireRollPaint.Options o,
      GrimoireRollPaint.Book book,
      boolean isDecision,
      double decU,
      double breath,
      int cx,
      int focusY,
      List<GrimoireRollPaint.Region> regions
   ) {
      int w = s.w;
      int h = s.h;
      GrimoireRollRules.Plan plan = o.plan();
      double rt = o.rt();
      double t = o.t();
      CloverUiThemes.Tones rar = book.tones();
      CloverUiThemes.Tones glow = book.glow();
      double since = rt - plan.revealAt();
      double kick = StrictMath.exp(-since / 0.34);
      boolean five = book.leaves() >= 5;
      boolean four = book.leaves() == 4;
      boolean high = book.leaves() >= 4;
      int shelfW = Math.min(88, round(w * 0.105));
      if (five) {
         dread(s, w, h, 2884616, 46);
         s.tint(0, 0, shelfW, h, 7342612, 0.16);
         s.tint(w - shelfW, 0, shelfW, h, 7342612, 0.16);
      } else if (four) {
         s.tint(0, 0, shelfW, h, 9069586, 0.14);
         s.tint(w - shelfW, 0, shelfW, h, 9069586, 0.14);

         for (int k = 0; k < 20; k++) {
            double ang = k / 20.0 * (Math.PI * 2) + t * 0.22;
            double rad = 72.0 + CloverTexelSurface.hash01(k, 1, 613) * 110.0;
            int sx = round(cx + cos(ang) * rad * 1.18);
            int sy = round(focusY + sin(ang) * rad * 0.68);
            double tw = 0.25 + 0.75 * StrictMath.pow(0.5 + 0.5 * sin(t * 4.5 + k * 2.1), 2.0);
            int col = k % 2 == 0 ? 16775368 : 15912284;
            s.blend(sx, sy, col, tw * 0.85);
            cross(s, sx, sy, 1, col, tw * 0.45);
         }
      }

      int rank = book.order();
      skylightShaft(s, cx, focusY, 54 + 8 * rank, glow, 0.24 + 0.045 * rank + 0.35 * kick + 0.08 * breath, 67);
      double[] waves = rank == GrimoirePoolRules.RARITIES.indexOf("mythical")
         ? new double[]{0.0, 0.18, 0.36}
         : (book.rareTier() ? new double[]{0.0, 0.2} : new double[]{0.0});

      for (double delay : waves) {
         double wu = (since - delay) / 0.92;
         if (wu >= 0.0 && wu <= 1.0) {
            shockRing(
               s,
               cx,
               focusY,
               round(32.0 + GrimoireRollRules.easeOut(wu) * Math.min(w, h) * (0.4 + 0.04 * rank)),
               6 + rank,
               delay == 0.0 ? glow : rar,
               (1.0 - GrimoireRollRules.ease(wu)) * (0.6 + 0.4 * book.power()),
               79
            );
         }
      }

      int haloX = round(72 + rank * 5 + breath * 4.0);
      int haloY = round(63.0 + breath * 4.0);
      runeCircle(
         s,
         cx,
         focusY,
         haloX,
         haloY,
         rt * 0.35,
         rar.l(),
         0.65 + 0.25 * breath,
         8 + 2 * rank,
         4 + rank,
         rank >= GrimoirePoolRules.RARITIES.indexOf("epic") ? 8 : 4,
         rank >= GrimoirePoolRules.RARITIES.indexOf("uncommon"),
         1
      );
      int auraR = 76;

      for (int j = -auraR; j <= auraR; j++) {
         for (int i = -auraR; i <= auraR; i++) {
            double d = StatSheetPaint.hypot(i, j);
            if (!(d < 40.0) && !(d > auraR)) {
               double k = 1.0 - (d - 40.0) / (auraR - 40);
               if (CloverTexelSurface.hash01(cx + i, focusY + j, 107) < k * k * (0.55 + 0.3 * breath)) {
                  s.blend(cx + i, focusY + j, d < 54.0 ? glow.l() : glow.b(), 0.48 * k + 0.2 * kick);
               }
            }
         }
      }

      elementParticles(s, cx, focusY, book, since, 1.0);
      double pop = since < 0.16 ? 1.0 + (1.0 - since / 0.16) * 0.16 : 1.0;
      int bw = round(80.0 * pop);
      int bh = round(112.0 * pop);
      int baseBy = focusY - (bh >> 1);
      int by = baseBy + round(sin(t * 2.6) * 2.0);
      bookCover(s, book.id(), cx - (bw >> 1), by, bw, bh, P, true, rar, false, StrictMath.exp(-since / 0.11) * 0.58, true, 0.0);
      cloverCrown(s, cx, by - (high ? 22 : 17), book, cat, P, t);
      if (kick > 0.04) {
         s.tint(0, 0, w, h, five ? 15214648 : glow.hOrL(), 0.28 * book.power() * kick);
      }

      String name = upper(book.name());
      String tier = !isDecision ? book.tierLabel() : upper(book.rarityName());
      String leafText = words.say("leaf", book.leaves());
      CloverUiThemes.Tones leafT = cat.leafTones(book.leaves(), P);
      if (!isDecision) {
         int ty = baseBy + bh + 18;
         s.type(
            name, cx, ty, CloverTexelSurface.Text.of("display").scale(2).colour(rar.hOrL()).align(CloverTexelSurface.Align.CENTRE).tracking(2).shadow(P.ink)
         );
         int lW = CloverTexelSurface.measure(leafText, "text", 1, 1) + 10;
         int pW = CloverTexelSurface.measure(tier, "text", 1, 1) + 10;
         String mText = upper(book.magic());
         int x0 = cx - (lW + 8 + pW + 10 + CloverTexelSurface.measure(mText, "text", 1, 1) >> 1);
         pill(s, leafText, x0, ty + 26, leafT, P, "text");
         pill(s, tier, x0 + lW + 8, ty + 26, rar, P, "text");
         s.type(mText, x0 + lW + 8 + pW + 10, ty + 26, CloverTexelSurface.Text.of("text").colour(P.bright).tracking(1).shadow(P.ink));
         GrimoireRoleEmblems.paint(
            s,
            book.id(),
            cx - (GrimoireRoleEmblems.size(book.id(), GrimoireRoleEmblems.Form.TAG, 0)[0] >> 1),
            ty + 42,
            P,
            book.glow(),
            GrimoireRoleEmblems.Form.TAG,
            0
         );
      } else {
         GrimoireRollPaint.Altar a = o.altar();
         String hover = o.hover();
         GrimoireRollPaint.Result res = a.result();
         GrimoireRoleEmblems.Words role = GrimoireRoleEmblems.words(book.id());
         int roleH = role != null ? 10 : 0;
         int lineH = role == null || res == null && (a.confirm() != null || a.picker() != null) ? 0 : 10;
         int plateW = Math.min(w - 28, 520);
         int plateH = 148 + lineH;
         int px = cx - (plateW >> 1);
         int py = round(
            Math.min(h - 148 - roleH - 16, baseBy + bh + 16) + (1.0 - (res != null ? GrimoireRollRules.ease((o.rt() - res.at()) / 0.35) : decU)) * 28.0
         );
         GrimoireRollPaint.Confirm ask = res == null ? a.confirm() : null;
         CloverUiThemes.Tones CT = ask == null ? null : (ask.kind().equals("deny") ? CONFIRM_ASH : CONFIRM_SEAL);
         if (CT != null) {
            s.tint(0, 0, w, h, CT.d(), (ask.kind().equals("deny") ? 0.62 : 0.4) * GrimoireRollRules.ease((o.rt() - ask.at()) / 0.18));
         }

         StatSheetPaint.panel(s, px, py, plateW, plateH, P, "page", null, true, 41, 3, false, CT != null ? CT : rar);
         if (CT != null) {
            s.tint(px + 3, py + 3, plateW - 6, plateH - 6, CT.d(), 0.36);
         }

         StatSheetPaint.cornerCap(s, px, py, "tl", P, 11);
         StatSheetPaint.cornerCap(s, px + plateW - 1, py, "tr", P, 11);
         StatSheetPaint.cornerCap(s, px, py + plateH - 1, "bl", P, 11);
         StatSheetPaint.cornerCap(s, px + plateW - 1, py + plateH - 1, "br", P, 11);
         GrimoireRoleEmblems.paint(s, book.id(), px + 14, py - 11, P, book.glow(), GrimoireRoleEmblems.Form.TAG, 0);
         int ix = px + 14;
         int iw = plateW - 28;
         int btnY = py + 96 + lineH;
         int btnH = 28;
         int gap = 8;
         int bw3 = (iw - gap * 2) / 3;
         int denX = ix + (bw3 + gap) * 2;
         int footY = py + 129 + lineH;
         GrimoireRollPaint.Book eq = a.current();
         if (CT != null) {
            boolean acc = ask.kind().equals("accept");
            boolean over = ask.kind().equals("overwrite");
            GrimoireRollPaint.Book old = over ? Objects.requireNonNull(a.stored().get(ask.slot())) : null;
            s.type(
               over
                  ? words.say("confirm.overwrite.title", ask.slot() + 1)
                  : words.say(acc ? (eq != null ? "confirm.accept.title" : "confirm.bind.title") : "confirm.deny.title"),
               ix,
               py + 12,
               CloverTexelSurface.Text.of("display").scale(2).colour(CT.hOrL()).tracking(2).shadow(P.ink)
            );
            s.type(
               over
                  ? words.say("confirm.overwrite.line", old.name(), book.name())
                  : (
                     acc
                        ? (eq != null ? words.say("confirm.accept.line", eq.name(), book.name()) : words.say("confirm.bind.line", book.name()))
                        : (eq != null ? words.say("confirm.deny.line", book.name(), eq.name()) : words.say("confirm.deny.line_none", book.name()))
                  ),
               ix,
               py + 36,
               CloverTexelSurface.Text.of("text").colour(P.text)
            );
            s.type(
               words.say("confirm.undone"),
               ix + iw,
               py + 37,
               CloverTexelSurface.Text.of("micro").colour(P.down).align(CloverTexelSurface.Align.RIGHT).tracking(1)
            );
            StatSheetPaint.band(s, ix - 2, py + 50, iw + 4, 24, P, true);
            GrimoireRollPaint.Book lost = over ? old : (acc ? eq : book);
            GrimoireRollPaint.Book kept = !over && !acc ? eq : book;
            int half = iw >> 1;
            s.type(words.say("confirm.lose"), ix + 6, py + 58, CloverTexelSurface.Text.of("micro").colour(P.down).tracking(1));
            s.type(
               lost != null ? lost.named(words) : words.say("confirm.nothing"),
               ix + 40,
               py + 57,
               CloverTexelSurface.Text.of("text").colour(lost != null ? lost.tones().l() : P.textMute)
            );
            s.type(
               words.say(over ? "confirm.store" : (acc ? "confirm.gain" : "confirm.keep")),
               ix + half + 6,
               py + 58,
               CloverTexelSurface.Text.of("micro").colour(P.up).tracking(1)
            );
            s.type(
               kept != null ? kept.named(words) : words.say("confirm.nothing"),
               ix + half + 40,
               py + 57,
               CloverTexelSurface.Text.of("text").colour(kept != null ? kept.tones().l() : P.textMute)
            );
            s.type(
               words.say(
                  over
                     ? (a.freeSlot() >= 0 ? "confirm.prompt_slot" : "confirm.prompt_overwrite")
                     : (acc && a.freeSlot() >= 0 ? "confirm.prompt_store" : "confirm.prompt")
               ),
               ix,
               py + 80,
               CloverTexelSurface.Text.of("text").colour(P.textDim).maxWidth(iw)
            );
            int cw = bw3 * 2 + gap;
            StatSheetPaint.button(s, ix, btnY, cw, btnH, P, "roll.confirm".equals(hover) ? "hover" : "on", "", "micro");
            s.hline(ix + 2, btnY, cw - 4, CT.l());
            s.hline(ix + 2, btnY + btnH - 1, cw - 4, CT.b());
            s.vline(ix, btnY + 2, btnH - 4, CT.l());
            s.vline(ix + cw - 1, btnY + 2, btnH - 4, CT.b());
            int fill = round((cw - 4) * Math.max(0.0, Math.min(1.0, ask.hold())));
            if (fill > 0) {
               s.rect(ix + 2, btnY + 2, fill, btnH - 4, CT.b());
               s.rect(ix + 2, btnY + btnH - 5, fill, 3, CT.l());
            }

            s.type(
               words.say(over ? "confirm.overwrite.button" : (acc ? (eq != null ? "confirm.accept.button" : "confirm.bind.button") : "confirm.deny.button")),
               ix + (cw >> 1),
               btnY + Math.floorDiv(btnH - CloverTexelSurface.capOf("micro", 1), 2),
               CloverTexelSurface.Text.of("micro").colour(CT.hOrL()).tracking(1).align(CloverTexelSurface.Align.CENTRE).shadow(P.ink)
            );
            regions.add(new GrimoireRollPaint.Region("roll.confirm", ix, btnY, cw, btnH));
            StatSheetPaint.button(s, denX, btnY, bw3, btnH, P, "roll.back".equals(hover) ? "hover" : "idle", words.say("back"), "micro");
            regions.add(new GrimoireRollPaint.Region("roll.back", denX, btnY, bw3, btnH));
            keyHints(s, P, words, ix, footY, new String[][]{{"ENTER", "key.confirm"}, {"ESC", "key.back"}});
            s.type(
               words.say("left", a.rolls()),
               ix + iw,
               footY,
               CloverTexelSurface.Text.of("micro").colour(a.rolls() > 0 ? P.gold.l() : P.textMute).align(CloverTexelSurface.Align.RIGHT).tracking(1)
            );
         } else {
            GrimoireRollPaint.Picker pick = res == null ? a.picker() : null;
            if (pick != null) {
               int sel = pick.sel();
               boolean open = a.freeSlot() >= 0;
               boolean noted = !a.note().isEmpty();
               String rolled = book.named(words);
               pill(s, rolled, ix + iw - CloverTexelSurface.measure(rolled, "micro", 1, 1) - 10, py - 7, rar, P, "micro");
               s.type(words.say("picker.title"), ix, py + 12, CloverTexelSurface.Text.of("display").scale(2).colour(P.gold.hOrL()).tracking(2).shadow(P.ink));
               s.type(
                  words.say("picker.used", a.used(), a.slots()),
                  ix + iw,
                  py + 14,
                  CloverTexelSurface.Text.of("text").colour(open ? P.up : P.down).align(CloverTexelSurface.Align.RIGHT).shadow(P.ink)
               );
               s.type(
                  noted ? a.note() : words.say("picker.hint"), ix, py + 36, CloverTexelSurface.Text.of("text").colour(noted ? P.down : P.textDim).maxWidth(iw)
               );
               int ty = py + 48;
               int tw = 60;
               int th = 74;
               int tg = 5;

               for (int ixx = 0; ixx < a.maxSlots(); ixx++) {
                  int x = ix + ixx * (tw + tg);
                  boolean on = sel == ixx;
                  GrimoireRollPaint.Book item = ixx < a.slots() ? a.stored().get(ixx) : null;
                  if (item != null) {
                     CloverUiThemes.Tones ir = item.tones();
                     StatSheetPaint.well(s, x, ty, tw, th, P, on ? P.rowHover : P.band);
                     bookCover(s, item.id(), x + 10, ty + 5, 40, 56, P, false, on ? ir : null, false, 0.0, true, 0.0);
                     s.type(
                        upper(item.name()),
                        x + (tw >> 1),
                        ty + 65,
                        CloverTexelSurface.Text.of("micro").colour(on ? ir.hOrL() : ir.l()).align(CloverTexelSurface.Align.CENTRE).maxWidth(tw - 4)
                     );
                  } else if (ixx < a.slots()) {
                     StatSheetPaint.well(s, x, ty, tw, th, P, on ? P.rowHover : P.well);
                     bagIcon(s, "clover3", x + (tw - 11 >> 1), ty + 25, on ? P.gold : P.goldDim, P, false);
                     s.type(
                        words.say("picker.open"),
                        x + (tw >> 1),
                        ty + 44,
                        CloverTexelSurface.Text.of("micro").colour(P.up).align(CloverTexelSurface.Align.CENTRE).tracking(1)
                     );
                  } else {
                     StatSheetPaint.well(s, x, ty, tw, th, P, CloverTexelSurface.shade(P.well, -0.22));
                     StatSheetPaint.iconAt(s, "lock", x + (tw - 9 >> 1), ty + 25, tones(P.goldDim.d(), P.goldDim.b(), P.goldDim.l(), P.goldDim.l()), P, true);
                     s.type(
                        words.say("picker.locked"),
                        x + (tw >> 1),
                        ty + 44,
                        CloverTexelSurface.Text.of("micro").colour(P.pipEmpty).align(CloverTexelSurface.Align.CENTRE).tracking(1)
                     );
                  }

                  if (on) {
                     s.hline(x + 1, ty, tw - 2, P.gold.l());
                     s.hline(x + 1, ty + th - 1, tw - 2, P.gold.b());
                     s.vline(x, ty + 1, th - 2, P.gold.l());
                     s.vline(x + tw - 1, ty + 1, th - 2, P.gold.b());
                  }

                  if (ixx < a.slots()) {
                     StatSheetPaint.keycap(s, x + 2, ty + 2, String.valueOf(ixx + 1), P);
                  } else {
                     s.type(String.valueOf(ixx + 1), x + 5, ty + 4, CloverTexelSurface.Text.of("micro").colour(P.pipEmpty));
                  }

                  regions.add(new GrimoireRollPaint.Region("roll.slot." + ixx, x, ty, tw, th));
               }

               int rx = ix + a.maxSlots() * (tw + tg) + 4;
               int rw = ix + iw - rx;
               GrimoireRollPaint.Book at = sel < a.slots() ? a.stored().get(sel) : null;
               boolean locked = sel >= a.slots();
               s.type(words.say("picker.slot", sel + 1), rx, ty + 3, CloverTexelSurface.Text.of("micro").colour(P.head).tracking(1));
               if (at != null) {
                  s.type(
                     upper(at.rarityName()),
                     rx + rw,
                     ty + 3,
                     CloverTexelSurface.Text.of("micro").colour(at.tones().l()).tracking(1).align(CloverTexelSurface.Align.RIGHT)
                  );
               }

               s.type(
                  at != null ? upper(at.name()) : words.say(locked ? "picker.locked" : "picker.open"),
                  rx,
                  ty + 13,
                  CloverTexelSurface.Text.of("text").colour(at != null ? at.tones().l() : (locked ? P.textMute : P.up)).maxWidth(rw)
               );
               if (!locked) {
                  s.type(
                     words.say(at != null ? "picker.overwrites" : "picker.at_once"),
                     rx,
                     ty + 28,
                     CloverTexelSurface.Text.of("micro").colour(at != null ? P.down : P.textMute).tracking(1)
                  );
               }

               StatSheetPaint.button(s, rx, ty + th - 26, rw, 26, P, "roll.back".equals(hover) ? "hover" : "idle", words.say("back"), "micro");
               regions.add(new GrimoireRollPaint.Region("roll.back", rx, ty + th - 26, rw, 26));
               keyHints(
                  s, P, words, ix, footY, new String[][]{{a.slots() > 1 ? "1-" + a.slots() : "1", "key.slot"}, {"ENTER", "key.here"}, {"ESC", "key.back"}}
               );
               s.type(
                  words.say("left", a.rolls()),
                  ix + iw,
                  footY,
                  CloverTexelSurface.Text.of("micro").colour(a.rolls() > 0 ? P.gold.l() : P.textMute).align(CloverTexelSurface.Align.RIGHT).tracking(1)
               );
            } else {
               boolean dup = res != null && res.kind().equals("duplicate");
               if (dup) {
                  int rwx = 132;
                  int ry = focusY - 10;
                  s.tint(cx - (rwx >> 1), ry, rwx, 20, P.ink, 0.86);
                  s.hline(cx - (rwx >> 1), ry, rwx, P.gold.l());
                  s.hline(cx - (rwx >> 1), ry + 19, rwx, P.gold.d());
                  s.type(
                     words.say("duplicate.stamp"),
                     cx,
                     ry + 6,
                     CloverTexelSurface.Text.of("display").colour(P.gold.hOrL()).tracking(2).align(CloverTexelSurface.Align.CENTRE).shadow(P.ink)
                  );
               }

               int nw = s.type(name, ix, py + 12, CloverTexelSurface.Text.of("display").scale(2).colour(rar.hOrL()).tracking(2).shadow(P.ink));
               int pW = pill(s, tier, ix + nw + 10, py + 18, rar, P, "micro");
               pill(s, leafText, ix + nw + 10 + pW + 6, py + 18, leafT, P, "micro");
               s.type(
                  res == null
                     ? words.say("chance", a.chanceLabel(), GrimoireRollRules.pctLabel(book.tierChance()))
                     : words.say("result." + res.kind(), res.slot() + 1),
                  ix + iw,
                  py + 14,
                  CloverTexelSurface.Text.of("text")
                     .colour(res == null ? P.gold.hOrL() : (res.kind().equals("deny") ? P.down : P.up))
                     .align(CloverTexelSurface.Align.RIGHT)
                     .shadow(P.ink)
               );
               s.type(words.say("line", upper(book.magic()), book.moves()), ix, py + 36, CloverTexelSurface.Text.of("text").colour(P.textDim).maxWidth(iw));
               if (role != null) {
                  s.type(role.line(), ix, py + 46, CloverTexelSurface.Text.of("text").colour(P.text).maxWidth(iw));
               }

               int by2 = py + lineH;
               StatSheetPaint.band(s, ix - 2, by2 + 50, iw + 4, 24, P, true);
               GrimoireRollPaint.Book gone = res != null && res.replaced() != null ? cat.find(res.replaced()) : null;
               s.type(
                  words.say(dup ? "held" : (gone != null ? "replaced" : "current")),
                  ix + 6,
                  by2 + 58,
                  CloverTexelSurface.Text.of("micro").colour(gone != null ? P.down : P.head).tracking(1)
               );
               s.type(
                  dup
                     ? (res.slot() < 0 ? words.say("held.equipped") : words.say("held.slot", res.slot() + 1))
                     : (gone != null ? gone.named(words) : (eq != null ? eq.named(words) : words.say("current.none"))),
                  ix + (gone != null ? 62 : 56),
                  by2 + 57,
                  CloverTexelSurface.Text.of("text").colour(dup ? rar.l() : (gone != null ? gone.tones().l() : (eq != null ? eq.tones().l() : P.textMute)))
               );
               if (!dup) {
                  s.type(
                     !a.bagOwned() ? words.say("bag.none") : words.say("bag.used", a.used(), a.slots()),
                     ix + iw - 6,
                     by2 + 58,
                     CloverTexelSurface.Text.of("micro")
                        .colour(!a.bagOwned() ? P.textMute : (a.freeSlot() >= 0 ? P.up : P.down))
                        .align(CloverTexelSurface.Align.RIGHT)
                        .tracking(1)
                  );
               }

               boolean noted = !a.note().isEmpty();
               if (res != null) {
                  boolean more = a.rolls() > 0;
                  s.type(
                     noted
                        ? a.note()
                        : words.say(dup ? "prompt.duplicate" : (!more ? "prompt.none" : (res.kind().equals("store") ? "prompt.stored" : "prompt.again"))),
                     ix,
                     by2 + 80,
                     CloverTexelSurface.Text.of("text").colour(noted ? P.down : (dup ? P.text : P.textDim)).maxWidth(iw)
                  );
                  int againW = bw3 * 2 + gap;
                  String againId = more ? "roll.again" : "roll.buy_rerolls";
                  StatSheetPaint.button(
                     s,
                     ix,
                     btnY,
                     againW,
                     btnH,
                     P,
                     againId.equals(hover) ? "primaryHover" : "primary",
                     more ? words.say("again", a.rolls()) : words.say("buy_rerolls", String.format(Locale.US, "%,d", RerollStore.price("grimoire_reroll"))),
                     "micro"
                  );
                  regions.add(new GrimoireRollPaint.Region(againId, ix, btnY, againW, btnH));
                  StatSheetPaint.button(s, denX, btnY, bw3, btnH, P, "roll.done".equals(hover) ? "hover" : "idle", words.say("done"), "micro");
                  regions.add(new GrimoireRollPaint.Region("roll.done", denX, btnY, bw3, btnH));
                  keyHints(s, P, words, ix, footY, new String[][]{{"R", more ? "key.again" : "key.buy_rerolls"}, {"ESC", "key.done"}});
                  s.type(
                     words.say("left", a.rolls()),
                     ix + iw,
                     footY,
                     CloverTexelSurface.Text.of("micro").colour(more ? P.gold.l() : P.textMute).align(CloverTexelSurface.Align.RIGHT).tracking(1)
                  );
               } else {
                  boolean store = a.bagOwned();
                  boolean open = a.freeSlot() >= 0;
                  boolean expand = a.offerSlot();
                  int width = expand ? (iw - 3 * gap) / 4 : bw3;
                  s.type(
                     noted ? a.note() : words.say(!store ? "prompt.buy_bag" : (open ? "prompt.store" : (expand ? "prompt.expand" : "prompt.full"))),
                     ix,
                     by2 + 80,
                     CloverTexelSurface.Text.of("text").colour(noted ? P.down : P.textDim).maxWidth(iw)
                  );
                  StatSheetPaint.button(
                     s,
                     ix,
                     btnY,
                     width,
                     btnH,
                     P,
                     "roll.accept".equals(hover) ? "primaryHover" : "primary",
                     words.say(eq != null ? "accept" : "accept_equip"),
                     "micro"
                  );
                  regions.add(new GrimoireRollPaint.Region("roll.accept", ix, btnY, width, btnH));
                  int midX = ix + width + gap;
                  String midId = store ? "roll.store" : "roll.buy_bag";
                  int ink = StatSheetPaint.button(
                     s,
                     midX,
                     btnY,
                     width,
                     btnH,
                     P,
                     store ? (midId.equals(hover) ? "hover" : "on") : (midId.equals(hover) ? "primaryHover" : "primary"),
                     expand ? words.say("store") : (store ? "" : words.say("buy_bag", String.format(Locale.US, "%,d", RerollStore.price("bag")))),
                     "micro"
                  );
                  if (store && !expand) {
                     int ly = btnY + Math.floorDiv(btnH - CloverTexelSurface.capOf("micro", 1), 2);
                     String count = words.say("store.count", a.used(), a.slots());
                     bagIcon(s, "bag", midX + 8, btnY + 6, P.gold, P, true);
                     s.type(words.say("store"), midX + 31, ly, CloverTexelSurface.Text.of("micro").colour(ink).tracking(1).shadow(P.ink));
                     pill(s, count, midX + bw3 - 8 - (CloverTexelSurface.measure(count, "micro", 1, 1) + 10), ly, open ? P.gold : CONFIRM_SEAL, P, "micro");
                  }

                  regions.add(new GrimoireRollPaint.Region(midId, midX, btnY, width, btnH));
                  int denyX = midX + width + gap;
                  StatSheetPaint.button(s, denyX, btnY, width, btnH, P, "roll.deny".equals(hover) ? "hover" : "idle", words.say("deny"), "micro");
                  regions.add(new GrimoireRollPaint.Region("roll.deny", denyX, btnY, width, btnH));
                  if (expand) {
                     int slotX = denyX + width + gap;
                     StatSheetPaint.button(
                        s,
                        slotX,
                        btnY,
                        width,
                        btnH,
                        P,
                        "roll.buy_slot".equals(hover) ? "primaryHover" : "primary",
                        words.say("buy_slot", String.format(Locale.US, "%,d", RerollStore.price("slot"))),
                        "micro"
                     );
                     regions.add(new GrimoireRollPaint.Region("roll.buy_slot", slotX, btnY, width, btnH));
                  }

                  keyHints(
                     s,
                     P,
                     words,
                     ix,
                     footY,
                     expand
                        ? new String[][]{{"1", "key.accept"}, {"2", "key.store"}, {"3", "key.deny"}, {"4", "key.buy_slot"}}
                        : new String[][]{{"1", "key.accept"}, {"2", store ? "key.store" : "key.buy_bag"}, {"3", "key.deny"}}
                  );
                  s.type(
                     words.say("left", a.rolls()),
                     ix + iw,
                     footY,
                     CloverTexelSurface.Text.of("micro").colour(a.rolls() > 0 ? P.gold.l() : P.textMute).align(CloverTexelSurface.Align.RIGHT).tracking(1)
                  );
               }
            }
         }
      }
   }

   private static void bagIcon(CloverTexelSurface s, String name, int x, int y, CloverUiThemes.Tones T, StatSheetPaint.Pal P, boolean outline) {
      Map<Character, Integer> pal = new HashMap<>();
      if (outline) {
         pal.put('o', P.ink);
      }

      pal.put('h', T.hOrL());
      pal.put('l', T.l());
      pal.put('b', T.b());
      pal.put('d', T.d());
      s.sprite(x, y, Objects.requireNonNull(CloverUiIcons.get("bag", name)), pal);
   }

   private static void keyHints(CloverTexelSurface s, StatSheetPaint.Pal P, GrimoireRollPaint.Words words, int x, int footY, String[][] hints) {
      int hx = x;

      for (String[] hint : hints) {
         StatSheetPaint.keycap(s, hx, footY - 2, hint[0], P);
         hx += CloverTexelSurface.measure(hint[0], "micro", null, 1) + 6 + 4;
         hx += s.type(words.say(hint[1]), hx, footY, CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1)) + 10;
      }
   }

   public record Altar(
      @Nullable GrimoireRollPaint.Book current,
      boolean bagOwned,
      int used,
      int slots,
      List<GrimoireRollPaint.Book> stored,
      String kind,
      int freeSlot,
      int maxSlots,
      int rolls,
      String chanceLabel,
      String note,
      @Nullable GrimoireRollPaint.Result result,
      @Nullable GrimoireRollPaint.Confirm confirm,
      @Nullable GrimoireRollPaint.Picker picker
   ) {
      boolean offerSlot() {
         return this.bagOwned && this.freeSlot < 0 && this.slots < this.maxSlots;
      }
   }

   public record Book(
      String id,
      String name,
      String magic,
      String moves,
      int leaves,
      String rarityName,
      int order,
      double power,
      CloverUiThemes.Tones tones,
      String element,
      CloverUiThemes.Tones glow,
      double tierChance
   ) {
      boolean rareTier() {
         return this.order >= GrimoirePoolRules.RARITIES.indexOf("rare");
      }

      String tierLabel() {
         return GrimoireRollPaint.upper(this.rarityName) + "  " + GrimoireRollRules.pctLabel(this.tierChance);
      }

      String named(GrimoireRollPaint.Words words) {
         return words.say("current.book", GrimoireRollPaint.upper(this.name), GrimoireRollPaint.upper(this.rarityName), this.leaves);
      }
   }

   public record Catalog(List<GrimoireRollPaint.Book> ring, CloverUiThemes.Tones legendary, CloverUiThemes.Tones mythical) {
      @Nullable
      public GrimoireRollPaint.Book find(String id) {
         return this.ring.stream().filter(b -> b.id().equals(id)).findFirst().orElse(null);
      }

      CloverUiThemes.Tones leafTones(int leaves, StatSheetPaint.Pal P) {
         return leaves >= 5 ? this.mythical : (leaves == 4 ? this.legendary : P.gold);
      }
   }

   public record Confirm(String kind, double at, double hold, int slot) {
      public Confirm(String kind, double at, double hold) {
         this(kind, at, hold, -1);
      }
   }

   private record Cover(int w, int h, int[] px) {
   }

   private record Item(GrimoireRollPaint.Book g, double z, int x, int y, int bw, int bh, double dim, boolean flying, boolean inOrbit, double flash) {
   }

   public interface Names {
      String name(String var1);

      String magic(String var1);

      String moves(String var1);

      String rarity(String var1);
   }

   public record Options(GrimoireRollRules.Plan plan, double rt, double t, GrimoireRollPaint.Altar altar, @Nullable String hover) {
   }

   public record Picker(int sel) {
   }

   public record Region(String id, int x, int y, int w, int h) {
   }

   public record Result(String kind, int slot, double at, @Nullable String replaced) {
      public Result(String kind, int slot, double at) {
         this(kind, slot, at, null);
      }
   }

   public interface Words {
      String say(String var1, Object... var2);
   }
}

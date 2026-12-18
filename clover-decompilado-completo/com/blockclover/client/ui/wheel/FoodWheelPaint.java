package com.blockclover.client.ui.wheel;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.farming.FoodWheelRules;
import java.util.List;

public final class FoodWheelPaint {
   public static final int SIZE = 256;
   public static final int C = 128;
   public static final int ICON = 32;
   public static final int GLOW = 4;
   private static final int OUTER = 118;
   private static final int INNER = 64;
   private static final int ICON_R = 91;
   public static final int TEXT = 0;
   public static final int GOOD = 1;
   public static final int BAD = 2;
   public static final int DIM = 3;
   private static StatSheetPaint.Pal pal;
   private static CloverUiThemes.Tones food;

   private FoodWheelPaint() {
   }

   public static int iconX(int i, int n) {
      return 128 + (int)Math.round(Math.sin(FoodWheelRules.angle(i, n)) * 91.0) - 16;
   }

   public static int iconY(int i, int n) {
      return 128 - (int)Math.round(Math.cos(FoodWheelRules.angle(i, n)) * 91.0) - 16;
   }

   public static void paint(CloverTexelSurface s, CloverTexelSurface marks, FoodWheelPaint.Model m) {
      if (pal == null) {
         pal = new StatSheetPaint.Pal(CloverUiThemes.grimoire());
         food = CloverUiThemes.hud().tones("food");
      }

      StatSheetPaint.Pal P = pal;
      CloverUiThemes.Tones G = P.gold;
      CloverUiThemes.Tones F = P.filigree;
      CloverUiThemes.Tones D = P.goldDim;
      int n = m.sectors().size();
      int outer = n == 0 ? 64 : 118;
      double k = m.glow() / 4.0;
      int veil = (int)Math.round(147.89999999999998) << 24 | P.ink & 16777215;

      for (int y = 0; y < 256; y++) {
         for (int x = 0; x < 256; x++) {
            double dx = x - 128 + 0.5;
            double dy = y - 128 + 0.5;
            double d = Math.sqrt(dx * dx + dy * dy);
            if (!(d > outer + 1)) {
               boolean lit = dx + dy < 0.0;
               double turn = Math.atan2(dx, -dy) / (Math.PI * 2);
               int rope = Math.floorMod((int)Math.floor(turn * d * 1.6), 2) == 0 ? F.b() : F.l();
               int c;
               if (d > outer) {
                  c = P.ink;
               } else if (!(d > 117.0) && (!(d <= 64.0) || !(d > 63.0))) {
                  if (!(d > 115.0) && (!(d <= 63.0) || !(d > 61.0))) {
                     if (!(d > 114.0) && (!(d <= 65.0) || !(d > 60.0))) {
                        if (d > 64.0) {
                           double pos = turn * n + 0.5;
                           int si = Math.floorMod((int)Math.floor(pos), n);
                           double frac = pos - Math.floor(pos);
                           double edge = Math.min(frac, 1.0 - frac) / n * 2.0 * Math.PI * d;
                           double on = si == m.selected() ? k : 0.0;
                           if (n > 1 && edge < 0.75) {
                              c = P.ink;
                           } else if (n > 1 && edge < 1.75) {
                              c = D.b();
                           } else {
                              double h = CloverTexelSurface.hash01(x, y, 91);
                              c = h < 0.1 ? P.cover.d() : (h > 0.93 ? P.cover.l() : P.cover.b());
                              boolean seam = d > 110.0 || d < 69.0;
                              if (seam) {
                                 c = CloverTexelSurface.mix(c, P.ink, 0.4);
                              }

                              boolean thread = d > 108.0 && d <= 109.0 || d >= 70.0 && d < 71.0;
                              if (thread) {
                                 c = D.b();
                              }

                              if (on > 0.0) {
                                 c = !thread && (n <= 1 || !(edge < 3.75) || !(edge >= 2.75) || seam)
                                    ? CloverTexelSurface.mix(c, h < 0.5 ? P.leaf.b() : P.leaf.d(), 0.8 * on)
                                    : CloverTexelSurface.mix(c, G.hOrL(), on);
                              }

                              if (m.sectors().get(si).dim()) {
                                 marks.data[y * 256 + x] = on > 0.0 ? veil & 16777215 | (int)Math.round(76.5) << 24 : veil;
                              }
                           }
                        } else {
                           c = P.medal;
                           if (CloverTexelSurface.hash01(x, y, 37) < 0.06) {
                              c = CloverTexelSurface.shade(c, 0.08);
                           }

                           if (d > 55.0 && dx + dy < -38.4 && CloverTexelSurface.hash01(x, y, 39) < 0.5) {
                              c = CloverTexelSurface.shade(c, 0.1);
                           }
                        }
                     } else {
                        c = P.ink;
                     }
                  } else {
                     c = rope;
                  }
               } else {
                  c = lit ? G.hOrL() : G.d();
               }

               s.px(x, y, c);
            }
         }
      }

      CloverTexelSurface.Text micro = CloverTexelSurface.Text.of("micro").align(CloverTexelSurface.Align.CENTRE);

      for (int i = 0; i < n; i++) {
         double a = FoodWheelRules.angle(i, n);
         double b = FoodWheelRules.angle(i, n) + Math.PI / n;
         boolean on = i == m.selected() && m.glow() > 0;

         for (int r = 116; n > 1 && r >= 62; r -= 54) {
            StatSheetPaint.diamond(s, 128 + (int)Math.round(Math.sin(b) * r) - 2, 128 - (int)Math.round(Math.cos(b) * r) - 2, P, true);
         }

         int sx = 128 + (int)Math.round(Math.sin(a) * 119.0);
         int sy = 128 - (int)Math.round(Math.cos(a) * 119.0);
         StatSheetPaint.medallion(s, sx, sy, 7, P, on ? P.leaf.b() : P.medal, on ? G : D);
         s.type(String.valueOf(i + 1), sx, sy - 3, micro.colour(on ? P.bright : P.textDim));
         FoodWheelPaint.Sector sector = m.sectors().get(i);
         if (sector.last()) {
            int xx = iconX(i, n) + 32 - 6;
            int y = iconY(i, n);
            marks.rect(xx + 1, y, 4, 6, P.ink);
            marks.rect(xx, y + 1, 6, 4, P.ink);
            marks.rect(xx + 1, y + 1, 4, 4, G.b());
            marks.rect(xx + 1, y + 1, 2, 2, G.hOrL());
         }

         if (sector.count() > 1) {
            String count = String.valueOf(sector.count());
            CloverTexelSurface.Text o = CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.CENTRE);
            int xx = iconX(i, n) + 16;
            int y = iconY(i, n) + 32 - 7;

            for (int j = 0; j < 9; j++) {
               if (j != 4) {
                  marks.type(count, xx - 1 + j % 3, y - 1 + j / 3, o.colour(P.ink));
               }
            }

            marks.type(count, xx, y, o.colour(sector.dim() ? P.textMute : P.bright));
         }
      }

      StatSheetPaint.cloverSprig(s, 128, 77, P, null);
      CloverTexelSurface.Text name = CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.CENTRE).colour(P.head).shadow(P.ink).maxWidth(88);
      int y = 128 - (m.name().size() > 1 ? 41 : 36);

      for (int i = 0; i < Math.min(2, m.name().size()); y += 10) {
         s.type(m.name().get(i), 128, y, name);
         i++;
      }

      int var43 = 122;
      if (m.food() >= 0) {
         for (int i = 0; i < 20; i++) {
            int xx = 89 + (i >> 1) * 8 + (i & 1) * 3;
            if ((i & 1) == 0) {
               s.rect(xx - 1, 110, 8, 7, P.ink);
            }

            CloverUiThemes.Tones T = i < m.food() ? food : (i < m.food() + m.gain() ? P.leaf : null);
            s.rect(xx, 111, 3, 5, T == null ? P.pipEmpty : T.b());
            if (T != null) {
               s.hline(xx, 111, 3, T.hOrL());
               s.hline(xx, 115, 3, T.d());
            }
         }
      } else {
         var43 = 114;
      }

      for (FoodWheelPaint.Row row : m.rows()) {
         int tone = switch (row.tone()) {
            case 1 -> P.leaf.hOrL();
            case 2 -> P.bad.l();
            case 3 -> P.textMute;
            default -> P.text;
         };
         s.type(row.text(), 128, var43, micro.colour(tone).shadow(P.ink).maxWidth(96));
         var43 += 9;
      }

      if (m.pages() > 1) {
         s.type(m.page() + 1 + " / " + m.pages(), 128, 171, micro.colour(P.head).shadow(P.ink));
      }
   }

   public record Model(
      List<FoodWheelPaint.Sector> sectors, int selected, int glow, int page, int pages, List<String> name, int food, int gain, List<FoodWheelPaint.Row> rows
   ) {
   }

   public record Row(String text, int tone) {
   }

   public record Sector(int count, boolean dim, boolean last) {
      public Sector(int count, boolean dim) {
         this(count, dim, false);
      }
   }
}

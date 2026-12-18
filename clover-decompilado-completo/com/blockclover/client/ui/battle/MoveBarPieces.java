package com.blockclover.client.ui.battle;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import org.jspecify.annotations.Nullable;

public final class MoveBarPieces {
   private static final String[] CAP_Z = new String[]{"####", "...#", "..#.", ".#..", "####"};
   private static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro");
   @Nullable
   private static volatile MoveBarPieces.Cached cached;

   private MoveBarPieces() {
   }

   static StatSheetPaint.Pal pal(CloverUiThemes.Palette P) {
      MoveBarPieces.Cached c = cached;
      if (c == null || c.from() != P) {
         c = new MoveBarPieces.Cached(P, new StatSheetPaint.Pal(P));
         cached = c;
      }

      return c.pal();
   }

   public static int hudKeycap(CloverTexelSurface s, int x, int y, String key, CloverUiThemes.Palette P) {
      return hudKeycap(s, x, y, key, P, P.c("keycap"), P.c("keyInk"));
   }

   static int hudKeycap(CloverTexelSurface s, int x, int y, String key, CloverUiThemes.Palette P, int cap, int ink) {
      if (!key.equals("Z")) {
         return StatSheetPaint.keycap(s, x, y, key, pal(P), cap, ink);
      } else {
         int w = StatSheetPaint.keycap(s, x, y, "", pal(P), cap, ink);

         for (int j = 0; j < CAP_Z.length; j++) {
            for (int i = 0; i < CAP_Z[j].length(); i++) {
               if (CAP_Z[j].charAt(i) == '#') {
                  s.rect(x + (w - 4 >> 1) + i, y + 2 + j, 1, 1, ink);
               }
            }
         }

         return w;
      }
   }

   private static int keyWidth(@Nullable String key) {
      return key != null ? Math.max(9, CloverTexelSurface.measure(key, MICRO) + 6) + 3 : 0;
   }

   private static int textWidth(String text) {
      return CloverTexelSurface.measure(text, "micro", 1, 1);
   }

   private static int costWidth(@Nullable Integer cost) {
      return cost != null ? 10 + CloverTexelSurface.measure(String.valueOf(cost), "micro", 1, 1) : 0;
   }

   static int tagWidth(MoveBarPaint.Tag g) {
      return 12 + keyWidth(g.key()) + textWidth(g.text()) + costWidth(g.cost());
   }

   static void tag(CloverTexelSurface s, int x, int y, CloverUiThemes.Palette P, MoveBarPaint.Tag g) {
      int kw = keyWidth(g.key());
      int w = tagWidth(g);
      int ink = P.c("ink");
      StatSheetPaint.dropShadow(s, x, y, w, 13, pal(P), 2);
      StatSheetPaint.panel(s, x, y, w, 13, pal(P), "page", null, false, 61, 2, true);
      if (g.key() != null) {
         hudKeycap(s, x + 6, y + 2, g.key(), P);
      }

      CloverTexelSurface.Text text = MICRO.tracking(1).shadow(ink);
      s.type(g.text(), x + 6 + kw, y + 4, text.colour(g.colour()));
      if (g.cost() != null) {
         int cx = x + 6 + kw + textWidth(g.text()) + 5;
         CloverUiThemes.Tones T = P.tones("mana");
         s.sprite(cx, y + 4, new String[]{".h.", ".l.", "hlb", "lbd", ".b."}, T.palette(null));
         s.type(String.valueOf(g.cost()), cx + 5, y + 4, text.colour(g.costColour() != null ? g.costColour() : T.hOrL()));
      }
   }

   public static void clearCorners(CloverTexelSurface s, int x, int y, int w, int h, int cut) {
      for (int d = 0; d < cut; d++) {
         for (int k = 0; k < cut - d; k++) {
            s.data[(y + d) * s.w + x + k] = 0;
            s.data[(y + d) * s.w + x + w - 1 - k] = 0;
            s.data[(y + h - 1 - d) * s.w + x + k] = 0;
            s.data[(y + h - 1 - d) * s.w + x + w - 1 - k] = 0;
         }
      }
   }

   static void wreath(CloverTexelSurface s, int cx, int cy, int r, int[][] leaves, CloverUiThemes.Palette P) {
      for (int[] lf : leaves) {
         double th = lf[0] * Math.PI / 180.0;
         double c = Math.cos(th);
         double sn = Math.sin(th);
         int side = lf[1];
         double dx = (side > 0 ? -sn : sn) + c * 0.35;
         double dy = (side > 0 ? c : -c) + sn * 0.35;
         double len = Math.hypot(dx, dy);
         StatSheetPaint.leaf(s, cx + 0.5 + (r + 2) * c, cy + 0.5 + (r + 2) * sn, dx / len, dy / len, 6.0, 1.7, pal(P), null);
      }
   }

   private record Cached(CloverUiThemes.Palette from, StatSheetPaint.Pal pal) {
   }
}

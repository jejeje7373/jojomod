package com.blockclover.client.ui.paint;

import java.util.List;

public final class GrimoirePanelPieces {
   private static final CloverTexelSurface.Text TEXT = CloverTexelSurface.Text.of("text");

   private GrimoirePanelPieces() {
   }

   private static int capWidth(String key) {
      return Math.max(13, CloverTexelSurface.measure(key, "text", null, 1) + 8);
   }

   public static void cap(CloverTexelSurface s, int x, int y, String key, StatSheetPaint.Pal P) {
      int w = capWidth(key);
      int h = 13;
      s.rect(x + 1, y, w - 2, h, P.ink);
      s.rect(x, y + 1, w, h - 2, P.ink);
      s.rect(x + 1, y + 1, w - 2, h - 3, P.keycap);
      s.hline(x + 1, y + h - 2, w - 2, CloverTexelSurface.shade(P.keycap, -0.35));
      StatSheetPaint.type(s, key, x + w / 2.0, y + 3, TEXT.colour(P.keyInk).align(CloverTexelSurface.Align.CENTRE));
   }

   public static void hintRow(CloverTexelSurface s, int x, int y, List<GrimoirePanelPieces.Part> parts, StatSheetPaint.Pal P, int colour, boolean centre) {
      if (centre) {
         int total = 5 * (parts.size() - 1);

         for (GrimoirePanelPieces.Part p : parts) {
            total += p.width();
         }

         x = (int)Math.round(x - total / 2.0);
      }

      for (GrimoirePanelPieces.Part p : parts) {
         if (p.key()) {
            cap(s, x, y, p.text(), P);
         } else {
            s.type(p.text(), x, y + 3, TEXT.colour(colour).shadow(P.ink));
         }

         x += p.width() + 5;
      }
   }

   public static CloverUiThemes.Tones tint(CloverUiThemes.Tones tones, CloverUiThemes.Tones G, double k) {
      return new CloverUiThemes.Tones(
         CloverTexelSurface.mix(tones.d(), G.d(), k),
         CloverTexelSurface.mix(tones.b(), G.b(), k),
         CloverTexelSurface.mix(tones.l(), G.l(), k),
         CloverTexelSurface.mix(tones.hOrL(), G.hOrL(), k)
      );
   }

   public static int[] sidePanel(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, CloverUiThemes.Tones glow, int arm) {
      int[] inner = StatSheetPaint.panel(s, x, y, w, h, P, "cover", null, true, 3, 4, false, tint(P.gold, glow, 0.3));
      CloverUiThemes.Tones F = tint(P.filigree, glow, 0.25);
      StatSheetPaint.cornerCap(s, x, y, "tl", P, arm, F);
      StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", P, arm, F);
      StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", P, arm, F);
      StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", P, arm, F);
      return inner;
   }

   public static void pageSlot(
      CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P, CloverUiThemes.Tones rim, int[] A, String icon, String element, boolean locked
   ) {
      CloverUiThemes.Tones D = P.goldDim;
      int[] inner = StatSheetPaint.rim(s, x, y, 22, 22, P, 2, rim, true);
      int ix = inner[0];
      int iy = inner[1];
      s.rect(ix, iy, 16, 16, CloverTexelSurface.mix(P.well, A[0], 0.3));
      String[] art = CloverUiIcons.get("moves", icon);
      if (art == null) {
         art = CloverUiIcons.get("sigils", element);
      }

      if (art != null) {
         int ox = ix + (16 - art[0].length() >> 1);
         int oy = iy + (16 - art.length >> 1);

         for (int j = 0; j < art.length; j++) {
            for (int i = 0; i < art[j].length(); i++) {
               char ch = art[j].charAt(i);
               if (ch != '.') {
                  s.px(ox + i, oy + j, locked ? CloverTexelSurface.mix(A[ch - '1'], P.well, 0.66) : A[ch - '1']);
               }
            }
         }
      }

      if (locked) {
         StatSheetPaint.iconAt(s, "lock", ix + 3, iy + 3, StatSheetPaint.tones(D.d(), D.b(), D.l(), D.l()), P, true);
      }
   }

   public record Part(String text, boolean key) {
      int width() {
         return this.key ? GrimoirePanelPieces.capWidth(this.text) : CloverTexelSurface.measure(this.text, "text", null, 1);
      }
   }
}

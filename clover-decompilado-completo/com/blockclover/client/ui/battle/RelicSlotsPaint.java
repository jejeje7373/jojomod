package com.blockclover.client.ui.battle;

import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.RelicPaint;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.Arrays;

public final class RelicSlotsPaint {
   private static final int CY = 32;

   private RelicSlotsPaint() {
   }

   private static void paintSlot(CloverTexelSurface s, int x, int y, RelicSlotsRules.Slot v, StatSheetPaint.Pal P) {
      CloverUiThemes.Tones G = P.gold;
      CloverUiThemes.Tones D = P.goldDim;
      int N = 26;
      String look = v.look();
      boolean usable = look.equals("ready") || look.equals("cooling") || look.equals("casting");
      CloverUiThemes.Tones T = !v.hasRelic() ? D : (v.tome() != null ? RelicPaint.tomeGlow(v.tome().tint()) : RelicPaint.element(v.scroll().element()));
      CloverUiThemes.Tones gold = v.pulse() != 0
         ? new CloverUiThemes.Tones(T.d(), T.b(), v.pulse() == 2 ? T.hOrL() : T.l(), null)
         : (
            v.glow()
               ? new CloverUiThemes.Tones(G.b(), G.l(), G.hOrL(), null)
               : (usable ? new CloverUiThemes.Tones(D.b(), G.d(), G.b(), null) : new CloverUiThemes.Tones(D.d(), D.d(), D.b(), null))
         );
      if (v.pulse() != 0) {
         for (int k = 1; k < N - 1; k++) {
            if (v.pulse() == 2 || (k * 5 + 3) % 8 >= 3) {
               int[][] at = new int[][]{{k, -1}, {k, N}, {-1, k}, {N, k}};

               for (int[] p : at) {
                  s.px(x + p[0], y + p[1], T.b());
               }
            }
         }
      }

      int[] in = StatSheetPaint.rim(s, x, y, N, N, P, 2, gold, true);
      int ix = in[0];
      int iy = in[1];
      int iw = in[2];
      int ih = in[3];
      int lit = CloverTexelSurface.mix(P.well, T.d(), v.pulse() != 0 ? 0.7 : 0.4);
      int dark = CloverTexelSurface.mix(P.well, P.ink, 0.6);

      for (int j = 0; j < ih; j++) {
         for (int i = 0; i < iw; i++) {
            s.px(ix + i, iy + j, !usable ? CloverTexelSurface.mix(P.well, P.ink, 0.3) : (RelicPaint.sweptSquare(i, j, iw, ih, v.done()) ? lit : dark));
         }
      }

      s.hline(ix, iy, iw, CloverTexelSurface.mix(P.well, P.ink, 0.7));
      s.vline(ix, iy, ih, CloverTexelSurface.mix(P.well, P.ink, 0.7));
      CloverTexelSurface art = new CloverTexelSurface(iw, ih);
      RelicCatalog.Tome tome = v.kind().equals("tome") ? (v.tome() != null ? v.tome() : RelicCatalog.get().tomes.get(1)) : null;
      String base = look.equals("empty") ? "unknown" : (look.equals("held") ? "grey" : (look.equals("spent") ? "dim" : "lit"));
      icon(art, tome, v, P, base);
      CloverTexelSurface sunk = new CloverTexelSurface(iw, ih);
      if (look.equals("cooling")) {
         int[] keep = (int[])art.data.clone();
         Arrays.fill(art.data, 0);
         icon(art, tome, v, P, "dim");
         System.arraycopy(art.data, 0, sunk.data, 0, art.data.length);
         System.arraycopy(keep, 0, art.data, 0, keep.length);
      }

      for (int j = 0; j < ih; j++) {
         for (int i = 0; i < iw; i++) {
            CloverTexelSurface src = look.equals("cooling") && !RelicPaint.sweptSquare(i, j, iw, ih, v.done()) ? sunk : art;
            if (src.data[j * iw + i] != 0) {
               s.px(ix + i, iy + j, src.get(i, j));
            }
         }
      }

      if (v.seconds() != null) {
         String text = String.valueOf(v.seconds());
         String face = text.length() > 2 ? "micro" : "text";
         RelicPaint.inkText(
            s,
            text,
            ix + iw / 2.0,
            iy + (face.equals("text") ? 7 : 8),
            P,
            CloverTexelSurface.Text.of(face).colour(P.hi).align(CloverTexelSurface.Align.CENTRE).tracking(face.equals("micro") ? 1 : null)
         );
      }

      int capX = x + (N - RelicPaint.capWidth(v.key()) >> 1);
      if (!look.equals("ready") && !look.equals("casting")) {
         RelicPaint.keycap(s, capX, y + N + 1, v.key(), P, P.button.b(), look.equals("cooling") ? P.textDim : P.textMute);
      } else {
         RelicPaint.keycap(s, capX, y + N + 1, v.key(), P);
      }

      if (v.count() != null) {
         String text = v.count() > 9999 ? "9999+" : String.valueOf(v.count());
         int w = text.length() * 4 + 4;
         int tx = x + N - w + 2;
         int ty = y - 3;
         s.rect(tx + 1, ty, w - 2, 9, P.ink);
         s.rect(tx, ty + 1, w, 7, P.ink);
         s.rect(tx + 1, ty + 1, w - 2, 7, P.button.b());
         RelicPaint.inkText(
            s,
            text,
            tx + w / 2.0,
            ty + 2,
            P,
            CloverTexelSurface.Text.of("micro").colour(v.count() > 0 ? G.hOrL() : P.down).align(CloverTexelSurface.Align.CENTRE)
         );
      }
   }

   private static void icon(CloverTexelSurface art, RelicCatalog.Tome tome, RelicSlotsRules.Slot v, StatSheetPaint.Pal P, String look) {
      if (v.kind().equals("tome")) {
         RelicPaint.paintTomeIcon(art, 2, 0, tome, P, look, 1);
      } else {
         RelicPaint.paintScrollIcon(art, 2, 2, v.scroll(), P, look, 1);
      }
   }

   public static void paint(CloverTexelSurface s, RelicSlotsRules.Slots m, int strap, StatSheetPaint.Pal P) {
      int bx = 0;
      int by = 12;
      int bw = 64;
      int bh = 40;
      CloverUiThemes.Tones D = P.goldDim;
      CloverUiThemes.Tones St = RelicPaint.STONE;
      int[] strapTones = new int[]{P.ink, D.l(), P.cover.b(), P.cover.d(), D.d(), P.ink};

      for (int j = 0; j < strapTones.length; j++) {
         s.hline(bx + bw - 2, 30 + j, strap + 2, strapTones[j]);
      }

      StatSheetPaint.dropShadow(s, bx, by, bw, bh, P, 2);

      for (int j = 0; j < bh; j++) {
         for (int i = 0; i < bw; i++) {
            int X = bx + i;
            int Y = by + j;
            double n = hashStone(X, Y);
            int c = n < 0.1 ? St.d() : (n > 0.93 ? St.l() : St.b());
            if (j < 5 && hashStone(X, Y + 50) < (5 - j) / 7.0) {
               c = St.l();
            }

            if (j > bh - 8 && hashStone(X, Y + 90) < (j - bh + 8) / 9.0) {
               c = St.d();
            }

            s.px(X, Y, c);
         }
      }

      for (int[] cr : new int[][]{{30, 3, 9, 1}, {61, 22, 12, -1}}) {
         int cx = cr[0];

         for (int k = 0; k < cr[2]; k++) {
            s.px(bx + cx, by + cr[1] + k, P.ink);
            s.px(bx + cx + 1, by + cr[1] + k, St.l());
            if (k % 3 == 2) {
               cx += cr[3];
            }
         }
      }

      StatSheetPaint.rim(s, bx, by, bw, bh, P, 3, new CloverUiThemes.Tones(D.d(), D.b(), D.l(), null), false);
      MoveBarPieces.clearCorners(s, bx, by, bw, bh, 3);
      if (P.touches) {
         StatSheetPaint.moss(s, bx + 7, by + bh - 4, 6, 2, P, 5, 0.7, null, null);
      }

      paintSlot(s, 4, 19, m.tome(), P);
      paintSlot(s, 34, 19, m.scroll(), P);
   }

   static double hashStone(int x, int y) {
      int h = x * 374761393 + y * 668265263 + 1013904223;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 4294967295L) / 4.2949673E9F;
   }
}

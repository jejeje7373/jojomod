package com.blockclover.client.ui.battle;

import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

public final class UnlockBarPaint {
   private static final CloverTexelSurface.Text TEXT = CloverTexelSurface.Text.of("text");
   private static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro").tracking(1);

   private UnlockBarPaint() {
   }

   private static int measure(String text) {
      return CloverTexelSurface.measure(text, TEXT);
   }

   private static int needWidth(ClientUnlocks.Need r) {
      return 11 + measure(r.text()) + (r.note() != null ? 6 + measure(r.note()) : 0);
   }

   public static int[] size(UnlockBarPaint.Needs tag) {
      int w = measure(tag.title());

      for (ClientUnlocks.Need r : tag.rows()) {
         w = Math.max(w, needWidth(r));
      }

      return new int[]{16 + w, 18 + tag.rows().size() * 11};
   }

   public static void checkbox(CloverTexelSurface s, int x, int y, boolean done, CloverUiThemes.Palette P) {
      CloverUiThemes.Tones gold = P.tones("gold");
      checkbox(s, x, y, done, done ? gold.b() : P.c("textDim"), done ? gold.l() : P.c("well"), P.c("ink"));
   }

   public static void checkbox(CloverTexelSurface s, int x, int y, boolean done, StatSheetPaint.Pal P) {
      checkbox(s, x, y, done, done ? P.gold.b() : P.textDim, done ? P.gold.l() : P.well, P.ink);
   }

   private static void checkbox(CloverTexelSurface s, int x, int y, boolean done, int rim, int fill, int ink) {
      s.rect(x, y, 8, 8, rim);
      s.rect(x + 1, y + 1, 6, 6, fill);
      if (done) {
         for (int[] ij : new int[][]{{0, 2}, {1, 3}, {2, 4}, {3, 3}, {4, 2}, {5, 1}}) {
            s.px(x + 1 + ij[0], y + 1 + ij[1], ink);
            s.px(x + 1 + ij[0], y + 2 + ij[1], ink);
         }
      }
   }

   public static int needRow(CloverTexelSurface s, int x, int y, ClientUnlocks.Need r, CloverUiThemes.Palette P) {
      checkbox(s, x, y, r.done(), P);
      int w = s.type(r.text(), x + 11, y + 1, TEXT.colour(P.c(r.done() ? "textDim" : "bright")).shadow(P.c("ink")));
      if (r.note() != null) {
         s.type(r.note(), x + 17 + w, y + 1, TEXT.colour(P.c("textMute")).shadow(P.c("ink")));
      }

      return needWidth(r);
   }

   public static void needsTag(CloverTexelSurface s, int x, int y, CloverUiThemes.Palette P, UnlockBarPaint.Needs tag) {
      int[] wh = size(tag);
      StatSheetPaint.Pal Q = MoveBarPieces.pal(P);
      StatSheetPaint.dropShadow(s, x, y, wh[0], wh[1], Q, 2);
      StatSheetPaint.panel(s, x, y, wh[0], wh[1], Q, "page", null, false, 61, 2, true);
      s.type(tag.title(), x + 8, y + 5, TEXT.colour(P.c("down")).shadow(P.c("ink")));

      for (int i = 0; i < tag.rows().size(); i++) {
         needRow(s, x + 8, y + 16 + i * 11, tag.rows().get(i), P);
      }
   }

   static int newMark(CloverTexelSurface s, int x, int y, CloverUiThemes.Palette P) {
      return newMark(s, x, y, P, I18n.get("blockclover.hud.unlock.fresh", new Object[0]));
   }

   public static int newMark(CloverTexelSurface s, int x, int y, CloverUiThemes.Palette P, String word) {
      CloverUiThemes.Tones gold = P.tones("gold");
      int ink = P.c("ink");
      int w = CloverTexelSurface.measure(word, MICRO) + 6;
      s.rect(x + 1, y, w - 2, 9, ink);
      s.rect(x, y + 1, w, 7, ink);
      s.rect(x + 1, y + 1, w - 2, 7, gold.l());
      s.hline(x + 1, y + 7, w - 2, gold.b());
      s.hline(x + 1, y + 1, w - 2, gold.hOrL());
      s.type(word, x + 3, y + 2, MICRO.colour(ink));
      return w;
   }

   public record Needs(int at, String title, List<ClientUnlocks.Need> rows) {
   }
}

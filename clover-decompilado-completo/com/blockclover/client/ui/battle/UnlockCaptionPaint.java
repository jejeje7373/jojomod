package com.blockclover.client.ui.battle;

import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.GrimoirePanelPieces;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class UnlockCaptionPaint {
   public static final int W = 500;
   public static final int H = 62;
   public static final int BOTTOM = 8;
   public static final int SPLIT = 318;
   public static final int TOP = 18;
   public static final int SURFACE_H = 98;
   private static final CloverTexelSurface.Text TEXT = CloverTexelSurface.Text.of("text");

   private UnlockCaptionPaint() {
   }

   public static int top(int rows) {
      return rows - 62 - 8 - 16 - 18;
   }

   public static void paint(CloverTexelSurface s, CloverUiThemes.Palette theme, UnlockCaptionPaint.Model m, double alpha, boolean ready, int ox, int oy) {
      if (!(alpha <= 0.0)) {
         StatSheetPaint.Pal P = MoveBarPieces.pal(theme);
         CloverUiThemes.Tones G = m.glow();
         int pw = m.next() != null ? 500 : 332;
         int x = 500 - pw >> 1;
         int y = 18;
         int mid = 250;
         int[] in = GrimoirePanelPieces.sidePanel(s, x, y, pw, 62, P, G, 9);
         int ix = in[0];
         int iy = in[1];
         int iw = in[2];
         StatSheetPaint.plate(s, mid, y - 8, m.title(), P, 0, 1, 12);
         MoveBarPaint.slot(
            s,
            ix + 6,
            iy + 12,
            theme,
            m.look().tones(),
            new MoveBarPaint.Slot(true, m.id(), m.look().element(), m.key(), MoveBarPaint.Cap.KEY, MoveBarPaint.Tint.LIT, true, 0, null)
         );
         int tx = ix + 40;
         int split = m.next() != null ? x + 318 : ix + iw;
         s.type(m.name(), tx, iy + 9, TEXT.colour(CloverTexelSurface.mix(G.hOrL(), P.bright, 0.5)).shadow(P.ink).maxWidth(split - tx - 6));
         GrimoirePanelPieces.hintRow(s, tx, iy + 20, m.hint(), P, P.text, false);
         s.type(m.desc(), tx, iy + 38, TEXT.colour(CloverTexelSurface.mix(G.l(), P.bright, 0.5)).shadow(P.ink).maxWidth(split - tx - 6));
         if (m.next() != null) {
            int nx = split + 4;

            for (int j = 10; j < 46; j += 2) {
               s.px(split - 2, iy + j, P.goldDim.b());
            }

            StatSheetPaint.rule(s, nx, iy + 8, ix + iw - nx - 4, m.nextLabel(), P, null, null);
            s.type(m.next().name(), nx, iy + 20, TEXT.colour(P.textDim).shadow(P.ink).maxWidth(ix + iw - nx - 4));

            for (int i = 0; i < m.next().needs().size(); i++) {
               UnlockBarPaint.needRow(s, nx, iy + 31 + i * 10, m.next().needs().get(i), theme);
            }
         }

         List<GrimoirePanelPieces.Part> foot = new ArrayList<>();
         if (m.count() != null) {
            foot.add(new GrimoirePanelPieces.Part(m.count(), false));
         }

         if (ready) {
            foot.add(new GrimoirePanelPieces.Part(m.closeKey(), true));
            foot.add(new GrimoirePanelPieces.Part(m.close(), false));
         }

         if (!foot.isEmpty()) {
            GrimoirePanelPieces.hintRow(s, mid, y + 62 + 3, foot, P, P.textDim, true);
         }

         if (alpha < 1.0) {
            int[] bayer = new int[]{0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
            int cut = (int)Math.ceil(alpha * 4.0) * 4;

            for (int j = 0; j < s.h; j++) {
               for (int i = 0; i < s.w; i++) {
                  if (bayer[(j + oy & 3) * 4 + (i + ox & 3)] >= cut) {
                     s.data[j * s.w + i] = 0;
                  }
               }
            }
         }
      }
   }

   public record Model(
      String id,
      String name,
      String key,
      List<GrimoirePanelPieces.Part> hint,
      String desc,
      @Nullable String count,
      String title,
      String nextLabel,
      String closeKey,
      String close,
      MoveBarPaint.Look look,
      CloverUiThemes.Tones glow,
      @Nullable UnlockCaptionPaint.Next next
   ) {
   }

   public record Next(String name, List<ClientUnlocks.Need> needs) {
   }
}

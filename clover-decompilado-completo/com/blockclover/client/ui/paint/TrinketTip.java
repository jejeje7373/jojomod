package com.blockclover.client.ui.paint;

import com.blockclover.loot.TrinketCompare;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class TrinketTip {
   private static final String[] UP_MARK = new String[]{"...l...", "..lbb..", ".lbbbb.", "lbbbbbd", "..lbd..", "..lbd..", "..lbd.."};
   private static final String[] DOWN_MARK = new String[]{UP_MARK[6], UP_MARK[5], UP_MARK[4], UP_MARK[3], UP_MARK[2], UP_MARK[1], UP_MARK[0]};
   private static final int PAD = 6;
   private static final int ICON = 34;
   private static final int WRAP = 190;
   private static final int MIN_W = 150;
   private static final int GAP = 4;

   private TrinketTip() {
   }

   private static int copiesW(List<TrinketTip.Copy> copies) {
      int w = 0;

      for (int i = 0; i < copies.size(); i++) {
         w += (i > 0 ? 8 : 0) + text(copies.get(i).label());
      }

      return w;
   }

   public static void mark(CloverTexelSurface s, int x, int y, boolean gain, StatSheetPaint.Pal P) {
      int c = gain ? P.up : P.down;
      s.sprite(x, y, gain ? UP_MARK : DOWN_MARK, Map.of('l', CloverTexelSurface.shade(c, 0.35), 'b', c, 'd', CloverTexelSurface.shade(c, -0.35)));
   }

   private static int text(String t) {
      return CloverTexelSurface.measure(t, "text", null, 1);
   }

   private static int micro(String t) {
      return CloverTexelSurface.measure(t.toUpperCase(Locale.ROOT), "micro", 1, 1);
   }

   private static List<String> lines(TrinketCompare.Card card) {
      List<String> out = new ArrayList<>();

      for (String e : card.effects()) {
         out.addAll(StatSheetPaint.wrapWords(e, "text", 190, null));
      }

      return out;
   }

   private static int[] size(TrinketCompare.Card card, TrinketCompare.Compare model, boolean tag, boolean block, List<TrinketTip.Copy> copies) {
      int head = Math.max(
         text(card.name()) + (tag ? 8 + micro(model.wornTag()) + 12 : 0), Math.max(micro(card.tierName()) + 5 + micro(card.slotName()), text(card.fit()))
      );
      int w = Math.max(150, 46 + head + 6);
      List<String> lines = lines(card);

      for (String l : lines) {
         w = Math.max(w, text(l) + 12);
      }

      int h = 46 + lines.size() * 10 + 4;
      if (!copies.isEmpty()) {
         w = Math.max(w, copiesW(copies) + 12);
         h += 10;
      }

      if (block && !model.deltas().isEmpty()) {
         for (TrinketCompare.Delta d : model.deltas()) {
            w = Math.max(w, 17 + text(d.label()) + 14 + text(d.text()) + 6);
         }

         h += 15 + model.deltas().size() * 10;
      } else if (block && model.note() != null) {
         w = Math.max(w, 17 + text(model.note()) + 6);
         h += 15;
      }

      return new int[]{w, h};
   }

   public static TrinketTip.Layout layout(TrinketCompare.Compare model, int maxW, boolean fill) {
      return layout(model, maxW, fill, List.of());
   }

   public static TrinketTip.Layout layout(TrinketCompare.Compare model, int maxW, boolean fill, List<TrinketTip.Copy> copies) {
      int[] a = size(model.card(), model, model.state() == TrinketCompare.State.WORN, true, copies);
      if (model.worn() == null) {
         int w = fill ? maxW : a[0];
         return new TrinketTip.Layout(w, a[1], List.of(new int[]{0, 0, w, a[1]}));
      } else {
         int[] b = size(model.worn(), model, true, false, List.of());
         if (!fill && a[0] + 4 + b[0] <= maxW) {
            int h = Math.max(a[1], b[1]);
            return new TrinketTip.Layout(a[0] + 4 + b[0], h, List.of(new int[]{0, 0, a[0], h}, new int[]{a[0] + 4, 0, b[0], h}));
         } else {
            int w = fill ? maxW : Math.max(a[0], b[0]);
            return new TrinketTip.Layout(w, a[1] + 4 + b[1], List.of(new int[]{0, 0, w, a[1]}, new int[]{0, a[1] + 4, w, b[1]}));
         }
      }
   }

   private static void card(
      CloverTexelSurface s,
      StatSheetPaint.Pal P,
      TrinketCompare.Card c,
      TrinketCompare.Compare model,
      boolean tag,
      boolean block,
      int x,
      int y,
      int w,
      int h,
      List<TrinketTip.Copy> copies
   ) {
      CloverUiThemes.Tones t = RoadEquipmentPage.tones(c.rarity());
      StatSheetPaint.dropShadow(s, x, y, w, h, P, 3);
      StatSheetPaint.field(s, x, y, w, h, P.tip, "page", 61);
      StatSheetPaint.rim(s, x, y, w, h, P, 2, P.gold, true);
      int ix = x + 6;
      int iy = y + 5;
      s.rect(ix, iy, 34, 34, CloverTexelSurface.mix(P.band, t.d(), 0.6));
      s.hline(ix, iy, 34, t.b());
      s.hline(ix, iy + 34 - 1, 34, t.b());
      s.vline(ix, iy, 34, t.b());
      s.vline(ix + 34 - 1, iy, 34, t.b());
      s.px(ix, iy, t.l());
      s.px(ix + 34 - 1, iy, t.l());
      s.px(ix, iy + 34 - 1, t.l());
      s.px(ix + 34 - 1, iy + 34 - 1, t.l());
      RoadEquipmentPage.icon(s, c.base(), ix + 1, iy + 1, 2, false, 0);
      int tx = ix + 34 + 6;
      CloverTexelSurface.Text micro = CloverTexelSurface.Text.of("micro").tracking(1);
      s.type(c.name(), tx, y + 7, CloverTexelSurface.Text.of("text").colour(t.l()).shadow(P.ink));
      int tw = s.type(c.tierName().toUpperCase(Locale.ROOT), tx, y + 19, micro.colour(t.l()));
      s.type(c.slotName().toUpperCase(Locale.ROOT), tx + tw + 5, y + 19, micro.colour(P.textDim));
      s.type(c.fit(), tx, y + 29, CloverTexelSurface.Text.of("text").colour(!c.fits() ? P.down : (c.restricted() ? P.up : P.textMute)));
      if (tag) {
         WornSeal.paint(s, x + w - 6 - 9, y + 5, P);
         s.type(model.wornTag().toUpperCase(Locale.ROOT), x + w - 6 - 12, y + 7, micro.colour(P.gold.l()).align(CloverTexelSurface.Align.RIGHT));
      }

      int yy = y + 5 + 34 + 3;
      s.hline(x + 6, yy, w - 12, P.gold.d());
      yy += 4;

      for (String line : lines(c)) {
         s.type(line, x + 6, yy, CloverTexelSurface.Text.of("text").colour(c.fits() ? P.text : P.textDim));
         yy += 10;
      }

      int cx = x + 6;

      for (int i = 0; i < copies.size(); i++) {
         TrinketTip.Copy cp = copies.get(i);
         cx += (i > 0 ? 8 : 0)
            + s.type(cp.label(), cx + (i > 0 ? 8 : 0), yy, CloverTexelSurface.Text.of("text").colour(RoadEquipmentPage.tones(cp.rarity()).l()));
      }

      if (!copies.isEmpty()) {
         yy += 10;
      }

      if (block && (!model.deltas().isEmpty() || model.note() != null)) {
         s.hline(x + 6, yy + 1, w - 12, P.gold.d());
         swapRows(s, x + 6, yy + 5, w - 12, model.state(), model.deltas(), model.note(), model.swapTitle(), P);
      }
   }

   public static int swapRowCount(List<TrinketCompare.Delta> deltas, @Nullable String note) {
      return !deltas.isEmpty() ? 1 + deltas.size() : (note != null ? 1 : 0);
   }

   public static void swapRows(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      TrinketCompare.State state,
      List<TrinketCompare.Delta> deltas,
      @Nullable String note,
      String title,
      StatSheetPaint.Pal P
   ) {
      if (deltas.isEmpty()) {
         if (note != null) {
            boolean empty = state == TrinketCompare.State.EMPTY;
            if (empty) {
               mark(s, x, y, true, P);
            }

            s.type(
               note,
               x + (empty ? 11 : 0),
               y,
               CloverTexelSurface.Text.of("text").colour(empty ? P.up : (state == TrinketCompare.State.UNFIT ? P.down : P.textDim))
            );
         }
      } else {
         s.type(title.toUpperCase(Locale.ROOT), x, y + 1, CloverTexelSurface.Text.of("micro").tracking(1).colour(P.head));

         for (int k = 0; k < deltas.size(); k++) {
            TrinketCompare.Delta d = deltas.get(k);
            int yy = y + 10 + k * 10;
            mark(s, x, yy, d.gain(), P);
            s.type(d.label(), x + 11, yy, CloverTexelSurface.Text.of("text").colour(P.text));
            s.type(d.text(), x + w, yy, CloverTexelSurface.Text.of("text").colour(d.gain() ? P.up : P.down).align(CloverTexelSurface.Align.RIGHT));
         }
      }
   }

   public static void paint(CloverTexelSurface s, StatSheetPaint.Pal P, TrinketCompare.Compare model, TrinketTip.Layout L, int x, int y) {
      paint(s, P, model, L, x, y, List.of());
   }

   public static void paint(
      CloverTexelSurface s, StatSheetPaint.Pal P, TrinketCompare.Compare model, TrinketTip.Layout L, int x, int y, List<TrinketTip.Copy> copies
   ) {
      for (int i = 0; i < L.cards().size(); i++) {
         int[] r = L.cards().get(i);
         card(
            s,
            P,
            i > 0 ? model.worn() : model.card(),
            model,
            i > 0 || model.state() == TrinketCompare.State.WORN,
            i == 0,
            x + r[0],
            y + r[1],
            r[2],
            r[3],
            i > 0 ? List.of() : copies
         );
      }
   }

   public static int[] place(TrinketTip.Layout L, @Nullable int[] pointer, @Nullable StatSheetLayout.Region reg, int sheetW, int sheetH) {
      int px = 400;
      int py = 200;
      if (pointer != null) {
         px = pointer[0] + 10;
         py = pointer[1] + 10;
         if (px + L.w() > sheetW - 8) {
            px = pointer[0] - L.w() - 8;
         }
      } else if (reg != null) {
         px = reg.x() + reg.w() / 2.0 > sheetW / 2.0 ? reg.x() + reg.w() - L.w() : reg.x();
         py = reg.y() + reg.h() + 4;
         if (py + L.h() > sheetH - 8) {
            py = reg.y() - L.h() - 4;
         }
      }

      if (py + L.h() > sheetH - 8) {
         py = sheetH - 8 - L.h();
      }

      return new int[]{Math.max(8, Math.min(px, sheetW - 8 - L.w())), Math.max(8, py)};
   }

   public record Copy(String rarity, String label) {
   }

   public record Layout(int w, int h, List<int[]> cards) {
   }
}

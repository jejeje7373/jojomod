package com.blockclover.client.loot;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.GrimoirePanelPieces;
import com.blockclover.client.ui.paint.RelicPaint;
import com.blockclover.client.ui.paint.RoadEquipmentPage;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.TrinketTip;
import com.blockclover.client.ui.paint.WornSeal;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.TrinketCompare;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class LootRevealPaint {
   public static final int CARD_W = 196;
   public static final int GAP = 6;
   public static final int PAD = 12;
   public static final int OX = 6;
   public static final int OY = 9;
   public static final int HEAD = 20;
   public static final int FOOT = 40;
   public static final int HINT = 23;
   public static final int RISE = 10;
   public static final double GUARD = 0.5;
   public static final double PLATE_IN = 0.18;
   public static final double FIRST = 0.1;
   public static final double STAGGER = 0.11;
   public static final double ARRIVE = 0.32;
   public static final double SCRIM = 0.42;

   private LootRevealPaint() {
   }

   private static double clamp(double k) {
      return k < 0.0 ? 0.0 : (k > 1.0 ? 1.0 : k);
   }

   private static String upper(String text) {
      return text.toUpperCase(Locale.ROOT);
   }

   private static int pillWidth(String text) {
      return CloverTexelSurface.measure(text, "micro", 1, 1) + 10;
   }

   public static double plateArrival(double t, boolean reduced) {
      return reduced ? 1.0 : clamp(t / 0.18);
   }

   public static double[] arrival(int i, double t, boolean reduced) {
      if (reduced) {
         return new double[]{1.0, 0.0};
      } else {
         double u = clamp((t - 0.1 - i * 0.11) / 0.32);
         double e = 1.0 - (1.0 - u) * (1.0 - u) * (1.0 - u);
         return new double[]{e, Math.floor(10.0 * (1.0 - e) + 0.5)};
      }
   }

   public static double arrivedAt(int n, boolean reduced) {
      return reduced ? 0.0 : 0.1 + (n - 1) * 0.11 + 0.32;
   }

   public static LootRevealPaint.CardLayout cardLayout(List<LootRevealPaint.Item> cards, int scale) {
      int well = 16 * scale + 12;
      int nameRows = 0;
      int lineRows = 0;

      for (LootRevealPaint.Item c : cards) {
         nameRows = Math.max(nameRows, StatSheetPaint.wrapWords(upper(c.name()), "display", 176, null).size());
         lineRows = Math.max(lineRows, TrinketTip.swapRowCount(c.swap().deltas(), c.swap().note()));
      }

      int nameY = 9 + well + 7;
      int pillY = nameY + nameRows * 12 + 4;
      int metaY = pillY + 13;
      int fitY = metaY + 10;
      int ruleY = fitY + 10;
      int linesY = ruleY + 6;
      int buttonY = linesY + lineRows * 10 + 3;
      return new LootRevealPaint.CardLayout(scale, well, nameRows, lineRows, nameY, pillY, metaY, fitY, ruleY, linesY, buttonY, buttonY + 20 + 9);
   }

   public static LootRevealPaint.Layout layout(int rows, List<LootRevealPaint.Item> cards, LootRevealPaint.Words text) {
      int n = cards.size();
      int perRow = n <= 4 ? n : (n + 1) / 2;
      int lanes = n <= 4 ? 1 : 2;
      int w = 24 + perRow * 196 + (perRow - 1) * 6;
      LootRevealPaint.CardLayout card = null;
      int h = 0;

      for (int scale = 3; scale >= 1; scale--) {
         card = cardLayout(cards, scale);
         h = 20 + lanes * card.h() + (lanes - 1) * 6 + 40 + (text.bonus().isEmpty() ? 0 : 31) + 31 * text.scrolls().size();
         if (h + 46 <= rows) {
            break;
         }
      }

      List<int[]> slots = new ArrayList<>();

      for (int i = 0; i < n; i++) {
         int lane = i / perRow;
         int inLane = Math.min(perRow, n - lane * perRow);
         int left = 6 + Math.floorDiv(w - inLane * 196 - (inLane - 1) * 6, 2);
         slots.add(new int[]{left + (i - lane * perRow) * 202, 29 + lane * (card.h() + 6)});
      }

      int by = 9 + h - 32;
      int vw = CloverTexelSurface.measure(upper(text.collection()), "micro", 1, 1) + 24;
      int cw = Math.max(64, CloverTexelSurface.measure(upper(text.close()), "micro", 1, 1) + 24);
      int bx = 6 + Math.floorDiv(w - vw - 8 - cw, 2);
      List<LootRevealPaint.Control> controls = new ArrayList<>();

      for (int i = 0; i < n; i++) {
         if (cards.get(i).equip()) {
            controls.add(new LootRevealPaint.Control("equip" + i, slots.get(i)[0] + 10, slots.get(i)[1] + card.buttonY(), 176, 20));
         }
      }

      controls.add(new LootRevealPaint.Control("collection", bx, by, vw, 22));
      controls.add(new LootRevealPaint.Control("close", bx + vw + 8, by, cw, 22));
      return new LootRevealPaint.Layout(6, 9, w, h, w + 12, 9 + h + 23, card, slots, controls);
   }

   public static LootRevealPaint.Item best(List<LootRevealPaint.Item> cards) {
      LootRevealPaint.Item a = cards.getFirst();

      for (LootRevealPaint.Item c : cards) {
         if (c.order() > a.order()) {
            a = c;
         }
      }

      return a;
   }

   public static void paintPlate(
      CloverTexelSurface s,
      LootRevealPaint.Layout L,
      List<LootRevealPaint.Item> cards,
      StatSheetPaint.Pal P,
      LootRevealPaint.Words text,
      @Nullable String focus,
      boolean hint
   ) {
      int ox = L.ox();
      int oy = L.oy();
      int w = L.w();
      int h = L.h();
      LootRevealPaint.Item top = best(cards);
      CloverUiThemes.Tones T = top.tones();
      boolean rare = top.order() >= 4;
      CloverUiThemes.Tones gold = top.order() >= 3 ? T : (top.order() >= 1 ? GrimoirePanelPieces.tint(P.gold, T, 0.3) : P.gold);
      StatSheetPaint.panel(s, ox, oy, w, h, P, "page", null, true, 41, 3, false, gold);
      CloverUiThemes.Tones F = top.order() >= 1 ? GrimoirePanelPieces.tint(P.filigree, T, 0.25) : P.filigree;
      int arm = rare ? 16 : 11;
      StatSheetPaint.cornerCap(s, ox, oy, "tl", P, arm, F);
      StatSheetPaint.cornerCap(s, ox + w - 1, oy, "tr", P, arm, F);
      StatSheetPaint.cornerCap(s, ox, oy + h - 1, "bl", P, arm, F);
      StatSheetPaint.cornerCap(s, ox + w - 1, oy + h - 1, "br", P, arm, F);
      if (rare) {
         s.hline(ox - 2, oy - 2, w + 4, T.hOrL());
         s.vline(ox - 2, oy - 2, h + 4, T.hOrL());
         s.hline(ox - 2, oy + h + 1, w + 4, T.l());
         s.vline(ox + w + 1, oy - 2, h + 4, T.l());
         GrimoireRevealPaint.gem(s, ox + (w >> 1), oy + h, 3, T, P.ink);
         GrimoireRevealPaint.gem(s, ox - 1, oy + (h >> 1), 3, T, P.ink);
         GrimoireRevealPaint.gem(s, ox + w, oy + (h >> 1), 3, T, P.ink);
      }

      StatSheetPaint.plate(s, ox + (w >> 1), oy - 7, upper(text.title()), P, 92);
      int fy = oy + h - 39;
      if (!text.bonus().isEmpty()) {
         int width = Math.min(w - 24, 236);
         int x = ox + (w >> 1) - (width >> 1);
         int y = fy - 29;
         StatSheetPaint.panel(s, x, y, width, 25, P, "page", null, true, 29, 2, false, P.goldDim);
         GrimoireRevealPaint.gem(s, x + 11, y + 12, 4, P.gold, P.ink);
         s.type(upper(text.bonus()), x + 23, y + 4, CloverTexelSurface.Text.of("text").colour(P.head).tracking(1).shadow(P.ink));
         s.type(upper(text.destination()), x + 23, y + 15, CloverTexelSurface.Text.of("micro").colour(P.text).tracking(1));
      }

      for (int k = 0; k < text.scrolls().size(); k++) {
         LootRevealPaint.ScrollRow row = text.scrolls().get(k);
         int width = Math.min(w - 24, 236);
         int x = ox + (w >> 1) - (width >> 1);
         int y = fy - 29 - (text.bonus().isEmpty() ? 0 : 31) - 31 * k;
         StatSheetPaint.panel(s, x, y, width, 25, P, "page", null, true, 29, 2, false, P.goldDim);
         RelicPaint.paintReceipt(s, x + 5, y + 4, row.id(), P);
         s.type(upper(row.name()), x + 25, y + 4, CloverTexelSurface.Text.of("text").colour(P.head).tracking(1).shadow(P.ink));
         s.type(upper(row.line()), x + 25, y + 15, CloverTexelSurface.Text.of("micro").colour(P.text).tracking(1));
      }

      s.hline(ox + 12, fy, w - 24, P.ink);
      s.hline(ox + 12, fy + 1, w - 24, CloverTexelSurface.shade(P.page.b(), 0.1));

      for (LootRevealPaint.Control c : L.controls()) {
         boolean on = c.id().equals(focus);
         if (c.id().equals("collection")) {
            StatSheetPaint.button(s, c.x(), c.y(), c.w(), c.h(), P, on ? "hover" : "on", text.collection(), "micro");
         } else if (c.id().equals("close")) {
            StatSheetPaint.button(s, c.x(), c.y(), c.w(), c.h(), P, on ? "hover" : "idle", text.close(), "micro");
         }
      }

      if (hint) {
         GrimoirePanelPieces.hintRow(
            s,
            ox + (w >> 1),
            oy + h + 8,
            List.of(
               new GrimoirePanelPieces.Part(upper(text.hintBefore()), false),
               new GrimoirePanelPieces.Part(upper(text.key()), true),
               new GrimoirePanelPieces.Part(upper(text.hintAfter()), false)
            ),
            P,
            P.text,
            true
         );
      }
   }

   private static int rimChip(CloverTexelSurface s, String text, int x, int y, int rim, int lit, int top, int low, int ink, StatSheetPaint.Pal P, String face) {
      int w = CloverTexelSurface.measure(text, face, 1, 1) + 10;
      int c = CloverTexelSurface.capOf(face, 1);
      int m = c >> 1;
      s.rect(x + 1, y - 3, w - 2, c + 6, P.ink);
      s.rect(x, y - 2, w, c + 4, P.ink);
      s.rect(x + 1, y - 2, w - 2, c + 4, rim);
      s.hline(x + 1, y - 2, w - 2, lit);
      s.rect(x + 2, y - 1, w - 4, c + 2, top);
      s.dither(x + 2, y + m, w - 4, 2, low, 0.5, 41);
      s.rect(x + 2, y + m + 2, w - 4, c - m - 1, low);
      s.type(text, x + 5, y, CloverTexelSurface.Text.of(face).colour(ink).tracking(1).shadow(P.ink));
      return w;
   }

   private static int cardPill(CloverTexelSurface s, int k, String text, int x, int y, LootRevealPaint.Item card, StatSheetPaint.Pal P) {
      CloverUiThemes.Tones T = card.tones();
      CloverUiThemes.Tones G = P.goldDim;
      CloverUiThemes.Tones A = P.gold;
      CloverUiThemes.Tones H = P.health;
      CloverUiThemes.Tones B = P.bad;
      int o = card.order();
      if (k == 0 && o == 0) {
         int well = CloverTexelSurface.mix(P.well, T.d(), 0.35);
         return rimChip(s, text, x, y, T.b(), T.l(), well, well, T.hOrL(), P, "micro");
      } else if (k == 0) {
         return rimChip(
            s, text, x, y, o >= 3 ? T.l() : T.b(), o >= 3 ? T.hOrL() : T.l(), CloverTexelSurface.mix(T.b(), T.d(), 0.7), T.d(), T.hOrL(), P, "micro"
         );
      } else if (k == 1 && card.tagText() != null && !card.upgrade()) {
         return rimChip(s, text, x, y, G.l(), A.b(), CloverTexelSurface.mix(G.b(), G.d(), 0.5), G.d(), A.l(), P, "micro");
      } else {
         return k == 1 && card.tagText() != null
            ? rimChip(s, text, x, y, A.l(), A.hOrL(), CloverTexelSurface.mix(H.d(), A.d(), 0.3), H.d(), P.up, P, "micro")
            : rimChip(
               s,
               text,
               x,
               y,
               CloverTexelSurface.mix(A.b(), B.l(), 0.5),
               A.l(),
               CloverTexelSurface.mix(B.d(), A.d(), 0.5),
               CloverTexelSurface.mix(B.d(), P.well, 0.4),
               P.hi,
               P,
               "micro"
            );
      }
   }

   public static void paintCard(
      CloverTexelSurface s, int x, int y, LootRevealPaint.Item card, LootRevealPaint.CardLayout C, StatSheetPaint.Pal P, boolean focus
   ) {
      int w = 196;
      int h = C.h();
      int o = card.order();
      int cx = x + (w >> 1);
      CloverUiThemes.Tones T = card.tones();
      StatSheetPaint.panel(s, x, y, w, h, P, "cover", null, false, 7, o >= 2 ? 3 : 2, o < 2, T);
      if (o >= 3) {
         s.hline(x + 9, y + 6, w - 18, T.b());
         s.vline(x + 6, y + 9, h - 18, T.b());
         s.hline(x + 9, y + h - 7, w - 18, T.d());
         s.vline(x + w - 7, y + 9, h - 18, T.d());
      }

      if (o >= 2) {
         CloverUiThemes.Tones F = GrimoirePanelPieces.tint(P.filigree, T, 0.6);
         int arm = o >= 4 ? 11 : 7;
         StatSheetPaint.cornerCap(s, x, y, "tl", P, arm, F);
         StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", P, arm, F);
         StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", P, arm, F);
         StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", P, arm, F);
      }

      if (o >= 3) {
         GrimoireRevealPaint.gem(s, cx, y + 3, 3, T, P.ink);
         GrimoireRevealPaint.gem(s, cx, y + h - 4, 3, T, P.ink);
      }

      if (o >= 4) {
         GrimoireRevealPaint.gem(s, x + 3, y + (h >> 1), 3, T, P.ink);
         GrimoireRevealPaint.gem(s, x + w - 4, y + (h >> 1), 3, T, P.ink);
      }

      int well = C.well();
      int wx = cx - (well >> 1);
      int wy = y + 9;
      int[] inner = StatSheetPaint.rim(s, wx, wy, well, well, P, 2, T, true);
      int ix = inner[0];
      int iy = inner[1];
      int iw = inner[2];
      s.rect(ix, iy, iw, iw, CloverTexelSurface.mix(P.well, T.d(), 0.45));
      double glow = 0.24 + 0.07 * o;
      double reach = iw * 0.62;

      for (int j = 0; j < iw; j++) {
         for (int i = 0; i < iw; i++) {
            double dx = i + 0.5 - iw / 2.0;
            double dy = j + 0.5 - iw / 2.0;
            s.blend(ix + i, iy + j, T.b(), glow * (1.0 - clamp((Math.sqrt(dx * dx + dy * dy) - 2.0) / reach)));
         }
      }

      RoadEquipmentPage.icon(s, card.base(), ix + 3, iy + 3, C.scale(), false, 0);
      if (card.worn()) {
         WornSeal.paint(s, wx + well - 7, wy - 2, P);
      }

      List<String> names = StatSheetPaint.wrapWords(upper(card.name()), "display", w - 20, null);
      int ny = y + C.nameY() + ((C.nameRows() - names.size()) * 12 >> 1);
      CloverTexelSurface.Text display = CloverTexelSurface.Text.of("display").colour(T.hOrL()).align(CloverTexelSurface.Align.CENTRE).shadow(P.ink);

      for (int k = 0; k < names.size(); k++) {
         s.type(names.get(k), cx, ny + k * 12, display);
      }

      List<String> pillText = new ArrayList<>();
      pillText.add(upper(card.tierName()));
      if (card.tagText() != null) {
         pillText.add(upper(card.tagText()));
      }

      if (card.keepsake() != null) {
         pillText.add(upper(card.keepsake()));
      }

      int total = 4 * (pillText.size() - 1);

      for (String text : pillText) {
         total += pillWidth(text);
      }

      int px = x + (w - total >> 1);

      for (int k = 0; k < pillText.size(); k++) {
         px += cardPill(s, k, pillText.get(k), px, y + C.pillY(), card, P) + 4;
      }

      CloverTexelSurface.Text micro = CloverTexelSurface.Text.of("micro").tracking(1);
      s.type(upper(card.meta()), cx, y + C.metaY(), micro.colour(card.bound() ? P.head : P.textDim).align(CloverTexelSurface.Align.CENTRE).maxWidth(w - 16));
      String fit = upper(card.fit());
      int ink = card.fits() ? P.up : P.down;
      int fx = cx - (CloverTexelSurface.measure(fit, "micro", 1, 1) + 9 >> 1);
      int fy = y + C.fitY();
      if (card.fits()) {
         for (int[] p : new int[][]{{0, 2}, {1, 3}, {2, 4}, {3, 3}, {4, 2}, {5, 1}}) {
            s.px(fx + p[0], fy + p[1], ink);
         }
      } else {
         for (int i = 0; i < 5; i++) {
            s.px(fx + i, fy + i, ink);
            s.px(fx + 4 - i, fy + i, ink);
         }
      }

      s.type(fit, fx + 9, fy, micro.colour(ink));
      s.hline(x + 10, y + C.ruleY(), w - 20, P.ink);
      s.hline(x + 10, y + C.ruleY() + 1, w - 20, CloverTexelSurface.shade(P.cover.l(), 0.08));
      LootRevealPaint.Swap swap = card.swap();
      TrinketTip.swapRows(s, x + 10, y + C.linesY(), w - 20, swap.state(), swap.deltas(), swap.note(), swap.swapTitle(), P);
      if (card.equip()) {
         StatSheetPaint.button(s, x + 10, y + C.buttonY(), w - 20, 20, P, focus ? "primaryHover" : "primary", card.actionText(), "micro");
      } else {
         StatSheetPaint.button(
            s, x + 10, y + C.buttonY(), w - 20, 20, P, "off", card.actionText(), "micro", card.actionTone() == LootPopupRules.Tone.UP ? P.up : null
         );
      }
   }

   public record CardLayout(
      int scale, int well, int nameRows, int lineRows, int nameY, int pillY, int metaY, int fitY, int ruleY, int linesY, int buttonY, int h
   ) {
   }

   public record Control(String id, int x, int y, int w, int h) {
   }

   public record Item(
      String base,
      int order,
      CloverUiThemes.Tones tones,
      String name,
      String tierName,
      @Nullable String tagText,
      boolean upgrade,
      @Nullable String keepsake,
      boolean bound,
      boolean worn,
      String meta,
      boolean fits,
      String fit,
      LootRevealPaint.Swap swap,
      boolean equip,
      String actionText,
      LootPopupRules.Tone actionTone
   ) {
   }

   public record Layout(
      int ox, int oy, int w, int h, int sw, int sh, LootRevealPaint.CardLayout card, List<int[]> slots, List<LootRevealPaint.Control> controls
   ) {
   }

   public record ScrollRow(String id, String name, String line) {
   }

   public record Swap(TrinketCompare.State state, List<TrinketCompare.Delta> deltas, @Nullable String note, String swapTitle) {
   }

   public record Words(
      String title,
      String collection,
      String close,
      String hintBefore,
      String hintAfter,
      String key,
      String bonus,
      String destination,
      List<LootRevealPaint.ScrollRow> scrolls
   ) {
      public Words(
         String title,
         String collection,
         String close,
         String hintBefore,
         String hintAfter,
         String key,
         String bonus,
         String destination,
         List<LootRevealPaint.ScrollRow> scrolls
      ) {
         scrolls = List.copyOf(scrolls);
         this.title = title;
         this.collection = collection;
         this.close = close;
         this.hintBefore = hintBefore;
         this.hintAfter = hintAfter;
         this.key = key;
         this.bonus = bonus;
         this.destination = destination;
         this.scrolls = scrolls;
      }

      public Words(String title, String collection, String close, String hintBefore, String hintAfter, String key, String bonus, String destination) {
         this(title, collection, close, hintBefore, hintAfter, key, bonus, destination, List.of());
      }

      public Words(String title, String collection, String close, String hintBefore, String hintAfter, String key) {
         this(title, collection, close, hintBefore, hintAfter, key, "", "");
      }
   }
}

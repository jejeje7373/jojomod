package com.blockclover.client.ui.battle;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class BaseBarPaint {
   public static final boolean GUARD = false;
   public static final int OFFHAND_W = 32;
   public static final int OFFHAND_H = 28;
   public static final int OFFHAND_ITEM_Y = 4;
   public static final int OFFHAND_REACH = 22;
   static final int[] TONES = new int[]{2365972, 5916212, 9665112, 12888962, 15127984, 16511964};
   private static final int FILLED = 3682342;
   private static final int[][] WIDE = new int[][]{{45, 18, 244, 28}, {32, 12, 270, 40}, {20, 12, 294, 40}};
   private static final int[][] BODIES = new int[][]{{45, 18, 244, 28}, {32, 12, 257, 40}, {20, 12, 269, 40}};
   private static final int R = 12;
   private static final int CY = 32;
   private static final int POUCH = 20;
   private static final int PITCH = 22;
   private static final int PX = 69;
   private static final int PY = 22;
   private static final int PLATE_Y = 19;
   private static final int LMB = 37;
   private static final int RMB = 271;
   static final int TAG_MAX = BODIES[0][2] - 12;
   public static final int ITEM_Y = 24;
   private static final String[] PALM = new String[]{
      "....l.l..", "..l.l.l.b", "..l.l.l.b", "h.l.l.l.b", "h.lllllbb", "hllllllbd", ".lllbbbbd", ".llbbbbd.", "..bbbbd..", "..bbdd..."
   };
   private static final String[] LOCKED_BOOK = new String[]{
      ".ooooooooo.",
      "ollbbbbbllo",
      "olbbbbbbblo",
      "obbbhhhbbbo",
      "obbbhbhbbbo",
      "obbhhhhhbbo",
      "obbhhohhbbo",
      "obbhhohhbbo",
      "obbhhhhhbbo",
      "obbbbbbbbbo",
      "olbbbbbbblo",
      "ollbbbbbllo",
      ".ooooooooo."
   };
   public static final int TAG_GRIMOIRE = -3;
   public static final int OFFHAND_Y = 20;

   private BaseBarPaint() {
   }

   public static int itemX(int i) {
      return 69 + i * 22 + 2;
   }

   public static int[] reach(double open) {
      int[] b = bodyAt(BODIES, open);
      return new int[]{b[0] - 12 - 1, b[0] + b[2] + 12 + 1};
   }

   public static int offhandX(double open, int side) {
      int[] b = bodyAt(BODIES, open);
      return side < 0 ? b[0] - 12 - 28 : b[0] + b[2] - 2 + 12;
   }

   private static int[] bodyAt(int[][] poses, double open) {
      double n = Math.min(open, 2.0);
      int index = (int)n;
      if (index == n) {
         return poses[index];
      } else {
         int[] body = new int[4];

         for (int i = 0; i < body.length; i++) {
            int start = poses[index][i];
            body[i] = (int)Math.round(start + (poses[index + 1][i] - start) * (n - index));
         }

         return body;
      }
   }

   public static int offhandItemX(int side) {
      return (side < 0 ? 0 : 6) + 4;
   }

   private static int wearTone(StatSheetPaint.Pal P, double k, boolean top) {
      int g = top ? P.health.hOrL() : P.health.l();
      int a = top ? P.xp.l() : P.xp.b();
      int r = top ? P.bad.l() : P.bad.b();
      return k >= 0.5 ? CloverTexelSurface.mix(a, g, k * 2.0 - 1.0) : CloverTexelSurface.mix(r, a, k * 2.0);
   }

   static void stackMarks(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P, BaseBarPaint.Stack v) {
      if (v.cooldown() != null) {
         for (int j = 0; j < 18; j++) {
            for (int i = 0; i < 18; i++) {
               if ((Math.atan2(i - 8.5, 8.5 - j) / (Math.PI * 2) + 1.0) % 1.0 >= v.cooldown()) {
                  int at = (y - 1 + j) * s.w + x - 1 + i;
                  if (s.data[at] == 0) {
                     s.data[at] = (int)Math.round(168.3) << 24 | P.ink & 16777215;
                  } else {
                     s.blend(x - 1 + i, y - 1 + j, P.ink, 0.66);
                  }
               }
            }
         }
      }

      if (v.wear() != null) {
         int w = Math.max(1, (int)Math.round(12.0 * v.wear()));
         s.rect(x + 1, y + 12, 14, 4, P.ink);
         s.rect(x + 2, y + 13, 12, 2, P.pipEmpty);
         s.hline(x + 2, y + 13, w, v.tint() != null ? v.tint() : wearTone(P, v.wear(), true));
         s.hline(x + 2, y + 14, w, v.tint() != null ? CloverTexelSurface.shade(v.tint(), -0.25) : wearTone(P, v.wear(), false));
      }

      if (v.count() > 1) {
         CloverTexelSurface.Text o = CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.RIGHT);
         String n = String.valueOf(v.count());

         for (int k = 0; k < 9; k++) {
            if (k != 4) {
               s.type(n, x + 15 + k % 3, y + 8 + k / 3, o.colour(P.ink));
            }
         }

         s.type(n, x + 16, y + 9, o.colour(P.bright));
      }
   }

   private static void plateCap(CloverTexelSurface s, int x, String key, StatSheetPaint.Pal P) {
      int w = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      StatSheetPaint.keycap(s, x + (26 - w >> 1), 46, key, P);
   }

   private static void pouch(
      CloverTexelSurface s,
      CloverTexelSurface marks,
      int x,
      int y,
      StatSheetPaint.Pal P,
      @Nullable BaseBarPaint.Stack stack,
      boolean selected,
      @Nullable String key
   ) {
      CloverUiThemes.Tones G = selected ? StatSheetPaint.tones(P.gold.b(), P.gold.b(), P.gold.l()) : P.goldDim;
      int well = selected ? CloverTexelSurface.mix(P.well, TONES[1], stack != null ? 0.9 : 0.55) : (stack != null ? 3682342 : P.page.d());

      for (int j = 0; j < 20; j++) {
         for (int i = 0; i < 20; i++) {
            boolean rim = i == 0 || j == 0 || i == 19 || j == 19;
            if (i != 0 && i != 19 || j != 0 && j != 19) {
               double n = CloverTexelSurface.hash01(x + i, y + j, 79);
               s.px(
                  x + i,
                  y + j,
                  rim
                     ? (i + j < 19 ? G.l() : G.d())
                     : (i != 1 && j != 1 ? (n < 0.08 ? CloverTexelSurface.shade(well, -0.25) : well) : CloverTexelSurface.mix(well, P.ink, 0.6))
               );
            }
         }
      }

      if (selected) {
         for (int k = 1; k < 19; k++) {
            s.px(x + k, y - 1, P.gold.hOrL());
            s.px(x - 1, y + k, P.gold.hOrL());
            s.px(x + k, y + 20, P.gold.l());
            s.px(x + 20, y + k, P.gold.l());
         }

         if (stack == null) {
            s.sprite(x + 6, y + 5, PALM, Map.of('h', TONES[4], 'l', TONES[4], 'b', TONES[3], 'd', TONES[1]));
         }
      }

      if (stack != null) {
         stackMarks(marks, x + 2, y + 2, P, stack);
      }

      if (key != null) {
         StatSheetPaint.keycap(s, x + 5, 46, key, P, selected ? P.gold.l() : P.button.b(), selected ? P.ink : P.textDim);
      }
   }

   public static void paint(CloverTexelSurface s, CloverTexelSurface marks, CloverUiThemes.Palette palette, BaseBarPaint.Bar m) {
      paint(s, marks, palette, m, m.open());
   }

   static void paint(CloverTexelSurface s, CloverTexelSurface marks, CloverUiThemes.Palette palette, BaseBarPaint.Bar m, double p) {
      StatSheetPaint.Pal P = MoveBarPieces.pal(palette);
      int[] body = bodyAt(BODIES, p);
      int bx = body[0];
      int by = body[1];
      int bw = body[2];
      int rx = bx + bw - 1;

      for (MoveBarPaint.Tag g : m.tags()) {
         int w = MoveBarPieces.tagWidth(g);

         int mid = switch (g.at()) {
            case -3 -> rx;
            case -1 -> bx;
            default -> 69 + g.at() * 22 + 10;
         };
         MoveBarPieces.tag(s, Math.max(bx + 6, Math.min(bx + bw - 6 - w, mid - (w >> 1))), by - 12, palette, g);
      }

      leather(s, P, body);
      if (p >= 1.0) {
         for (int i = 0; i <= 9; i++) {
            rivet(s, P, 69 + i * 22 - 2, by + 6);
         }
      }

      for (int i = 0; i < 9; i++) {
         pouch(s, marks, 69 + i * 22, 22, P, m.items().get(i), i == m.hand(), p >= 5.0 ? m.keys().get(i) : null);
      }

      StatSheetPaint.diamond(s, 69 + m.hand() * 22 + 8, by - 2, P, true);
      plate(s, palette, 37, p, 3, m.lmb().icon(), false, m.lmb().pulse(), m.lmb().done());
      if (p >= 5.0) {
         plateCap(s, 37, m.lmb().key(), P);
         Integer pips = m.lmb().pips();
         if (pips != null) {
            int count = m.lmb().capacity();

            for (int k = 0; k < count; k++) {
               s.rect(51 - count * 2 + k * 4, by + 4, 2, 2, k < pips ? TONES[k == pips - 1 ? 5 : 3] : P.goldDim.b());
            }
         }
      }

      handMedal(s, palette, bx, m.key());
      if (m.book() != null) {
         MoveBarPaint.bookMedal(s, rx, 32, palette, m.book(), false);
      } else {
         lockedMedal(s, P, rx);
      }
   }

   private static void leather(CloverTexelSurface s, StatSheetPaint.Pal P, int[] b) {
      StatSheetPaint.dropShadow(s, b[0], b[1], b[2], b[3], P, 2);
      StatSheetPaint.field(s, b[0], b[1], b[2], b[3], P.cover, "cover", 9);
      StatSheetPaint.rim(s, b[0], b[1], b[2], b[3], P, 3, P.goldDim, false);
      MoveBarPieces.clearCorners(s, b[0], b[1], b[2], b[3], 3);
   }

   private static void rivet(CloverTexelSurface s, StatSheetPaint.Pal P, int x, int y) {
      CloverUiThemes.Tones D = P.goldDim;
      s.px(x, y, D.l());
      s.px(x + 1, y, D.b());
      s.px(x, y + 1, D.b());
      s.px(x + 1, y + 1, D.d());
   }

   private static void handMedal(CloverTexelSurface s, CloverUiThemes.Palette palette, int x, @Nullable String key) {
      StatSheetPaint.Pal P = MoveBarPieces.pal(palette);
      StatSheetPaint.medallion(s, x, 32, 12, P, CloverTexelSurface.mix(TONES[1], P.ink, 0.45));
      s.sprite(x - 4, 27, PALM, P.gold.palette(null));
      if (key != null) {
         MoveBarPieces.hudKeycap(s, x - 4, 42, key, palette);
      }
   }

   private static void lockedMedal(CloverTexelSurface s, StatSheetPaint.Pal P, int x) {
      CloverUiThemes.Tones D = P.goldDim;
      StatSheetPaint.medallion(s, x, 32, 12, P, P.page.d(), D);
      s.sprite(x - 5, 26, LOCKED_BOOK, Map.of('o', P.ink, 'b', D.d(), 'l', D.b(), 'h', P.gold.l()));
   }

   public static void paintSpells(CloverTexelSurface s, CloverUiThemes.Palette palette, MoveBarPaint.Bar m) {
      paintSpells(s, palette, m, m.open());
   }

   static void paintSpells(CloverTexelSurface s, CloverUiThemes.Palette palette, MoveBarPaint.Bar m, double p) {
      StatSheetPaint.Pal P = MoveBarPieces.pal(palette);
      int pages = Math.clamp((long)((int)Math.ceil((p - 2.0) * 3.0)), 0, 9);
      int[] body = bodyAt(WIDE, p);
      int bx = body[0];
      int by = body[1];
      int bw = body[2];
      if (m.tag() != null && p == 6.0) {
         int w = MoveBarPieces.tagWidth(m.tag());
         int mid = m.tag().at() == -1 ? bx : MoveBarPaint.pageX(m.tag().at()) + 13;
         MoveBarPieces.tag(s, Math.max(bx + 6, Math.min(bx + bw - 6 - w, mid - (w >> 1))), by - 12, palette, m.tag());
      }

      leather(s, P, body);

      for (int i = 0; i < pages - 1; i++) {
         rivet(s, P, MoveBarPaint.pageX(i) + 27, by + 6);
      }

      for (int i = 0; i < pages; i++) {
         int x = MoveBarPaint.pageX(i);
         int width = MoveBarPaint.pageWidth(p, i);
         if (width < 30) {
            s.setClip(x - 1, 0, width, s.h);
         }

         MoveBarPaint.slot(s, x, 19 - MoveBarPaint.pageLift(p, i), palette, m.look().tones(), m.slots().get(i));
         if (width < 30) {
            s.clearClip();
         }
      }

      for (int i = 0; i < m.slots().size() && p == 6.0; i++) {
         if (m.slots().get(i).selected()) {
            StatSheetPaint.diamond(s, MoveBarPaint.pageX(i) + 10, by - 1, P, true);
         }
      }

      handMedal(s, palette, bx, m.key());
      lockedMedal(s, P, bx + bw - 1);
   }

   private static void plate(
      CloverTexelSurface s, CloverUiThemes.Palette palette, int x, double p, int peak, String icon, boolean selected, int pulse, @Nullable Double done
   ) {
      int width = (int)Math.round(Math.clamp(p - peak + 1.0, 0.0, 1.0) * 30.0);
      if (width != 0) {
         if (width < 30) {
            s.setClip(x - 1, 0, width, s.h);
         }

         int lift = (int)Math.round(2.0 * Math.clamp(peak + 1 - p, 0.0, 1.0));
         MoveBarPaint.slot(
            s, x, 19 - lift, palette, TONES, new MoveBarPaint.Slot(true, icon, null, "", MoveBarPaint.Cap.NONE, MoveBarPaint.Tint.LIT, selected, pulse, done)
         );
         if (width < 30) {
            s.clearClip();
         }
      }
   }

   public static void paintOffhand(CloverTexelSurface s, CloverTexelSurface marks, CloverUiThemes.Palette palette, BaseBarPaint.Stack offhand, int side) {
      StatSheetPaint.Pal P = MoveBarPieces.pal(palette);
      CloverUiThemes.Tones D = P.goldDim;
      int x = side < 0 ? 0 : 6;
      int sx = side < 0 ? 22 : 0;
      int[] strap = new int[]{P.ink, D.l(), P.cover.b(), P.cover.d(), D.d(), P.ink};

      for (int j = 0; j < strap.length; j++) {
         s.hline(sx, 9 + j, 10, strap[j]);
      }

      StatSheetPaint.dropShadow(s, x, 0, 24, 24, P, 2);
      StatSheetPaint.field(s, x, 0, 24, 24, P.cover, "cover", 9);
      StatSheetPaint.rim(s, x, 0, 24, 24, P, 2, D, true);
      MoveBarPieces.clearCorners(s, x, 0, 24, 24, 2);
      pouch(s, marks, x + 2, 2, P, offhand, false, null);
   }

   public record Bar(
      int open,
      @Nullable String key,
      List<String> keys,
      int hand,
      List<BaseBarPaint.Stack> items,
      BaseBarPaint.Lmb lmb,
      @Nullable BaseBarPaint.Rmb rmb,
      @Nullable MoveBarPaint.Look book,
      List<MoveBarPaint.Tag> tags
   ) {
   }

   public record Lmb(String key, String icon, int pulse, @Nullable Double done, @Nullable Integer pips, int capacity) {
   }

   public record Rmb(String key, boolean held, @Nullable Double done) {
   }

   public record Stack(int count, @Nullable Double wear, @Nullable Integer tint, @Nullable Double cooldown) {
   }
}

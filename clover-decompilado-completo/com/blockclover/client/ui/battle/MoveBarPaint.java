package com.blockclover.client.ui.battle;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class MoveBarPaint {
   public static final int SLOTS = 9;
   public static final int W = 334;
   public static final int H = 55;
   public static final int OPEN = 6;
   public static final int NOTICE_H = 13;
   private static final int BX = 20;
   private static final int BY = 12;
   private static final int BW = 294;
   static final int MEDAL_X = 313;
   private static final int BH = 40;
   private static final int SLOT = 26;
   private static final int PITCH = 30;
   private static final int SX = 34;
   private static final int SY = 19;
   private static final int R = 12;
   private static final int[][] WREATH = new int[][]{{150, 1}, {180, 1}, {210, 1}};
   private static final String[] CLOVER4 = new String[]{
      ".hl...lb.", "hllb.lbbd", "llbb.bbbd", ".bbb.bbd.", "....b....", ".lbb.bbb.", "llbb.bbbd", "lbbd.bbdd", ".bd...dd."
   };
   private static final String[] CLOVER5 = new String[]{
      "....hlb....", "....lbb....", ".hl..b..lb.", "hlbb...lbbd", "llbd.b.bbdd", ".bd.....dd.", "...lb.lb...", "..hlb.bbd..", "..lbb.bbd..", "...bd.dd..."
   };
   private static final Map<String, MoveBarPaint.Look> LOOKS = Map.ofEntries(
      Map.entry("heath", new MoveBarPaint.Look("heath", 3, "ice", new int[]{1517931, 2774950, 5280210, 9423082, 13692151, 16777215})),
      Map.entry("mars", new MoveBarPaint.Look("mars", 0, "mineral", new int[]{4936543, 7107969, 9542052, 12041670, 14409701, 15659253})),
      Map.entry("mimosa", new MoveBarPaint.Look("mimosa", 3, "plant", new int[]{735780, 1872953, 5032784, 11923599, 15903674, 16318166})),
      Map.entry("lotus", new MoveBarPaint.Look("lotus", 0, "smoke", new int[]{2368553, 3815745, 5657950, 7829117, 10724006, 13882324})),
      Map.entry("sekke", new MoveBarPaint.Look("sekke", 3, "bronze", new int[]{868188, 1337996, 2267316, 3983581, 6285806, 15007741})),
      Map.entry("hage", new MoveBarPaint.Look("hage", 3, "mana", new int[]{3432630, 5013716, 6988008, 9486068, 12376826, 15266815}, 5388828, null)),
      Map.entry(
         "asta",
         new MoveBarPaint.Look(
            "asta",
            5,
            "anti_magic",
            new int[]{724252, 5902110, 10097190, 14166588, 16022146, 16762052},
            6949914,
            new CloverUiThemes.Tones(329498, 922150, 2041664, 3818592)
         )
      ),
      Map.entry("magna", new MoveBarPaint.Look("magna", 3, "fire", new int[]{3804430, 11019290, 15493662, 16300074, 16642174, 16776682})),
      Map.entry("luck", new MoveBarPaint.Look("luck", 3, "lightning", new int[]{1452122, 2319782, 4436439, 10546674, 13892602, 16777215})),
      Map.entry("revchi", new MoveBarPaint.Look("revchi", 3, "chain", new int[]{1447711, 3158846, 5527650, 8553867, 12894908, 16777215})),
      Map.entry("noelle", new MoveBarPaint.Look("noelle", 3, "water", new int[]{662092, 1590674, 2914760, 6730724, 12839158, 15793149})),
      Map.entry("yuno", new MoveBarPaint.Look("yuno", 4, "wind", new int[]{4162681, 7254685, 10803651, 14087138, 16383994, 16777215}))
   );
   private static final String[] DIAMOND_STAR = new String[]{
      "....h....", "....l....", "...hlb...", "..hllbb..", "hlllbbbdd", "..lbbbd..", "...bbd...", "....d....", "....d...."
   };
   static final MoveBarPaint.Look BELT = new MoveBarPaint.Look("belt", 0, "mana", LOOKS.get("hage").tones());
   private static final String[] SWORD_AWAY = new String[]{"..h..", "..h..", "..h..", ".ddd.", "..d.."};
   public static final int DODGE_W = 53;
   public static final int DODGE_H = 55;
   public static final int DODGE_X = 305;
   public static final int DODGE_BASE_X = 280;
   public static final int DODGE_BASE_LEFT_OFFHAND_X = 309;
   public static final int DODGE_GLOW = 4;
   private static final int DODGE_R = 10;
   private static final int DCX = 34;
   private static final int DCY = 32;
   static final String[] DODGE_GLYPH = new String[]{
      "23...46....", ".23...46...", "..23...46..", "...23...46.", "....23...56", "...12...35.", "..12...35..", ".12...35...", "12...35...."
   };

   @Nullable
   public static MoveBarPaint.Look look(String bookId) {
      return LOOKS.get(bookId.equals("hage_three_leaf") ? "hage" : bookId);
   }

   private MoveBarPaint() {
   }

   private static int deep(int[] A) {
      double k = Math.min(1.0, 72.0 / Math.max(A[0] >> 16, Math.max(A[0] >> 8 & 0xFF, A[0] & 0xFF)));
      return CloverTexelSurface.mix(0, A[0], k);
   }

   static int pageX(int i) {
      return 34 + i * 30;
   }

   private static int[] mapMix(int[] A, int toward, double t) {
      int[] out = new int[A.length];

      for (int i = 0; i < A.length; i++) {
         out[i] = CloverTexelSurface.mix(A[i], toward, t);
      }

      return out;
   }

   private static int[] hueTones(int well, int colour) {
      double[] ks = new double[]{0.22, 0.34, 0.46, 0.6, 0.74, 0.88};
      int[] out = new int[ks.length];

      for (int i = 0; i < ks.length; i++) {
         out[i] = CloverTexelSurface.mix(well, colour, ks[i]);
      }

      return out;
   }

   private static boolean swept(int i, int j, @Nullable Double done) {
      return done == null || (Math.atan2(i - 9.5, 9.5 - j) / (Math.PI * 2) + 1.0) % 1.0 < done;
   }

   private static String[] iconRows(@Nullable String icon, @Nullable String element) {
      String[] rows = icon == null ? null : CloverUiIcons.get("moves", icon);
      return rows != null ? rows : CloverUiIcons.get("sigils", element);
   }

   static void slot(CloverTexelSurface s, int x, int y, CloverUiThemes.Palette P, int[] A, MoveBarPaint.Slot v) {
      boolean move = v.move();
      boolean locked = v.tint() == MoveBarPaint.Tint.LOCKED;
      CloverUiThemes.Tones G = P.tones("gold");
      CloverUiThemes.Tones D = P.tones("goldDim");
      int ink = P.c("ink");
      int well = P.c("well");
      CloverUiThemes.Tones gold = v.pulse() != 0
         ? new CloverUiThemes.Tones(A[2], A[3], A[v.pulse() == 2 ? 5 : 3], null)
         : (
            v.selected()
               ? new CloverUiThemes.Tones(G.b(), G.l(), G.hOrL(), null)
               : (move && !locked ? new CloverUiThemes.Tones(D.b(), G.d(), G.b(), null) : new CloverUiThemes.Tones(D.d(), D.d(), D.b(), null))
         );

      for (int k = 1; k < 25; k++) {
         if (v.pulse() != 0 ? v.pulse() == 2 || CloverTexelSurface.hash01(x + k, y, 71) < 0.6 : v.selected() && (k < 6 || k > 19)) {
            int c = A[v.pulse() != 0 ? 3 : 2];
            s.px(x + k, y - 1, c);
            s.px(x + k, y + 26, c);
            s.px(x - 1, y + k, c);
            s.px(x + 26, y + k, c);
         }
      }

      int[] in = StatSheetPaint.rim(s, x, y, 26, 26, MoveBarPieces.pal(P), 2, gold, true);
      int ix = in[0];
      int iy = in[1];
      int iw = in[2];
      int ih = in[3];
      int page = move ? CloverTexelSurface.mix(well, deep(A), v.pulse() != 0 ? 0.8 : (v.done() != null ? 0.6 : 0.35)) : P.c("page.b");
      int dark = CloverTexelSurface.mix(well, ink, 0.6);

      for (int j = 0; j < ih; j++) {
         for (int i = 0; i < iw; i++) {
            double n = CloverTexelSurface.hash01(ix + i, iy + j, 73);
            s.px(
               ix + i,
               iy + j,
               !swept(i, j, v.done()) ? dark : (n < 0.08 ? CloverTexelSurface.shade(page, -0.25) : (n > 0.97 ? CloverTexelSurface.shade(page, 0.08) : page))
            );
         }
      }

      s.hline(ix, iy, iw, CloverTexelSurface.mix(page, ink, 0.6));
      s.vline(ix, iy, ih, CloverTexelSurface.mix(page, ink, 0.6));
      if (move) {
         String[] rows = iconRows(v.icon(), v.element());
         int ox = ix + (iw - rows[0].length() >> 1);
         int oy = iy + (ih - rows.length >> 1);
         boolean drawn = v.icon() != null && CloverUiIcons.get("moves", v.icon()) != null;
         int[] on;
         int[] off;
         if (locked) {
            on = off = mapMix(A, well, 0.62);
         } else if (v.tint() == MoveBarPaint.Tint.LIT) {
            on = drawn ? A : mapMix(A, well, 0.3);
            off = mapMix(A, well, 0.62);
         } else {
            int tint = v.tint() == MoveBarPaint.Tint.MANA ? P.c("mana.l") : P.c("seal.l");
            on = hueTones(well, tint);
            off = hueTones(well, CloverTexelSurface.mix(tint, well, 0.45));
         }

         for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
               char ch = rows[j].charAt(i);
               if (ch != '.') {
                  s.px(ox + i, oy + j, (swept(ox + i - ix, oy + j - iy, v.done()) ? on : off)[ch - '1']);
               }
            }
         }

         if (locked) {
            StatSheetPaint.iconAt(
               s, "lock", ix + (iw - 9 >> 1), iy + (ih - 9 >> 1), new CloverUiThemes.Tones(D.d(), D.b(), D.l(), D.l()), MoveBarPieces.pal(P), true
            );
         }

         if (v.tint() == MoveBarPaint.Tint.SEAL) {
            for (int j = 1; j < ih; j++) {
               for (int ixx = 1; ixx < iw; ixx++) {
                  if ((ixx + j & 3) == 0) {
                     s.px(ix + ixx, iy + j, P.c("seal.b"));
                  }
               }
            }
         }
      } else {
         int pip = P.c("pipEmpty");
         StatSheetPaint.cloverSprig(s, ix + 10, iy + 10, new CloverUiThemes.Tones(pip, pip, pip, pip), page, null);
      }

      if (v.cap() != MoveBarPaint.Cap.NONE) {
         int cap;
         int capInk;
         if (v.cap() == MoveBarPaint.Cap.KEY) {
            cap = v.selected() ? G.l() : P.c("keycap");
            capInk = v.selected() ? ink : P.c("keyInk");
         } else {
            cap = P.c("button.b");
            capInk = v.selected() ? G.hOrL() : P.c(move && !locked ? "textDim" : "textMute");
         }

         int kw = Math.max(9, CloverTexelSurface.measure(v.key(), "micro", null, 1) + 6);
         StatSheetPaint.keycap(s, x + (26 - kw >> 1), y + 26 + 1, v.key(), MoveBarPieces.pal(P), cap, capInk);
      }
   }

   private static void endMedal(
      CloverTexelSurface s, int cx, int cy, CloverUiThemes.Palette P, int[] A, boolean on, @Nullable Double k, @Nullable Integer enamel
   ) {
      StatSheetPaint.medallion(s, cx, cy, 12, MoveBarPieces.pal(P), on ? CloverTexelSurface.mix(A[1], P.c("ink"), 0.35) : (enamel != null ? enamel : deep(A)));
      if (k != null) {
         StatSheetPaint.glowRing(s, cx, cy, 12, MoveBarPieces.pal(P), k, StatSheetPaint.tones(A[2], A[2], A[3]));
      }
   }

   static void bookMedal(CloverTexelSurface s, int cx, int cy, CloverUiThemes.Palette P, MoveBarPaint.Look look, boolean sealed) {
      CloverUiThemes.Tones gold = P.tones("gold");
      endMedal(s, cx, cy, P, look.tones(), false, null, look.enamel());
      if (sealed) {
         CloverUiThemes.Tones seal = P.tones("seal");
         StatSheetPaint.iconAt(s, "lock", cx - 4, cy - 5, StatSheetPaint.tones(seal.d(), seal.b(), seal.l(), seal.l()), MoveBarPieces.pal(P), true);
      } else if (!"lotus".equals(look.id()) && !"mars".equals(look.id())) {
         if (look.leaves() == 5) {
            s.sprite(cx - 5, cy - 5, CLOVER5, (look.clover() != null ? look.clover() : gold).palette(null));
         } else if (look.leaves() == 4) {
            s.sprite(cx - 4, cy - 4, CLOVER4, gold.palette(null));
         } else {
            StatSheetPaint.cloverSprig(s, cx, cy, gold, P.c("ink"), null);
         }
      } else {
         s.sprite(cx - 4, cy - 4, DIAMOND_STAR, gold.palette(null));
      }
   }

   public static void paint(CloverTexelSurface s, CloverUiThemes.Palette P, MoveBarPaint.Bar m) {
      paint(s, P, m, m.open());
   }

   static void paint(CloverTexelSurface s, CloverUiThemes.Palette P, MoveBarPaint.Bar m, double p) {
      if (m.look() == null) {
         if (m.notice() != null) {
            MoveBarPieces.tag(s, 334 - MoveBarPieces.tagWidth(m.notice()) >> 1, 0, P, m.notice());
         }
      } else {
         int pages = Math.clamp((long)((int)Math.ceil((p - 2.0) * 3.0)), 0, 9);
         int bw = (int)Math.round(294.0 * Math.min(p / 2.0, 1.0));
         int bx = 20 + (294 - bw >> 1);
         int by = 12;
         int bh = 40;
         int[] A = m.look().tones();
         int cy = by + (bh >> 1);
         CloverUiThemes.Tones gold = P.tones("gold");
         if (m.tag() != null && p == 6.0) {
            int at = m.tag().at();
            int w = MoveBarPieces.tagWidth(m.tag());
            int mid = at == -2 ? bx + bw : (at == -1 ? bx : 34 + at * 30 + 13);
            MoveBarPieces.tag(s, Math.max(bx + 6, Math.min(bx + bw - 6 - w, mid - (w >> 1))), by - 12, P, m.tag());
         }

         if (bw != 0) {
            StatSheetPaint.Pal Q = MoveBarPieces.pal(P);
            StatSheetPaint.dropShadow(s, bx, by, bw, bh, Q, 2);
            StatSheetPaint.field(s, bx, by, bw, bh, Q.cover, "cover", 9);
            StatSheetPaint.rim(s, bx, by, bw, bh, Q, 3, gold, false);
            MoveBarPieces.clearCorners(s, bx, by, bw, bh, 3);
            if (m.mode() == null) {
               StatSheetPaint.cornerCap(s, bx + bw - 1, by, "tr", Q, 9);
               StatSheetPaint.cornerCap(s, bx + bw - 1, by + bh - 1, "br", Q, 9);
            }
         }

         for (int i = 0; i < pages - 1; i++) {
            for (int y : new int[]{by + 5, by + bh - 6}) {
               int x = 34 + i * 30 + 26 + 1;
               s.px(x, y, m.modeOn() ? A[3] : P.c("goldDim.l"));
               s.px(x + 1, y, m.modeOn() ? A[2] : P.c("goldDim.b"));
            }
         }

         for (int i = 0; i < m.slots().size() && i < pages; i++) {
            int x = 34 + i * 30;
            int y = 19 - pageLift(p, i);
            int width = pageWidth(p, i);
            if (width < 30) {
               s.setClip(x - 1, 0, width, s.h);
            }

            slot(s, x, y, P, A, m.slots().get(i));
            unlockMarks(s, x, y, P, A, m.slots().get(i));
            if (width < 30) {
               s.clearClip();
            }
         }

         int sel = -1;

         for (int i = 0; i < m.slots().size(); i++) {
            if (m.slots().get(i).selected()) {
               sel = i;
               break;
            }
         }

         if (sel >= 0 && p == 6.0) {
            StatSheetPaint.diamond(s, 34 + sel * 30 + 10, by - 1, MoveBarPieces.pal(P), true);
         }

         MoveBarPieces.wreath(s, bx, cy, 12, WREATH, P);
         Integer enamel = m.look().enamel();
         bookMedal(s, bx, cy, P, m.look(), m.sealed());
         if (m.key() != null) {
            MoveBarPieces.hudKeycap(s, bx - 4, cy + 10, m.key(), P);
         }

         MoveBarPaint.Mode mode = m.mode();
         if (mode != null && bw != 0 && mode.locked()) {
            lockedMedal(s, bx + bw - 1, cy, P, A, mode);
         } else if (mode != null && bw != 0) {
            int cx = bx + bw - 1;
            String[] rows = CloverUiIcons.get("moves", mode.icon());
            endMedal(s, cx, cy, P, A, mode.on(), mode.k(), enamel == null ? null : CloverTexelSurface.mix(enamel, P.c("ink"), 0.5));
            int[] T = m.sealed() ? hueTones(P.c("well"), P.c("seal.l")) : (mode.on() ? A : mapMix(A, P.c("well"), 0.4));

            for (int j = 0; j < rows.length; j++) {
               for (int ix = 0; ix < rows[j].length(); ix++) {
                  char ch = rows[j].charAt(ix);
                  if (ch != '.') {
                     s.px(cx - 8 + ix, cy - 8 + j, T[ch - '1']);
                  }
               }
            }

            StatSheetPaint.keycap(s, cx - 4, cy + 10, mode.key(), MoveBarPieces.pal(P));
            if (mode.fresh()) {
               UnlockBarPaint.newMark(s, cx - 2, cy - 17, P);
            }
         }
      }
   }

   static int pageWidth(double p, int page) {
      return (int)Math.round(Math.clamp((p - 2.0) * 3.0 - page, 0.0, 1.0) * 30.0);
   }

   static int pageLift(double p, int page) {
      return (int)Math.round(2.0 * Math.clamp(4 + page / 3 - p, 0.0, 1.0));
   }

   private static void unlockMarks(CloverTexelSurface s, int x, int y, CloverUiThemes.Palette P, int[] A, MoveBarPaint.Slot v) {
      MoveBarPaint.Unlock u = v.unlock();
      boolean open = v.move() && v.tint() != MoveBarPaint.Tint.LOCKED;
      if (u.ring() && open) {
         for (int k = 0; k < 26; k++) {
            for (int[] pq : new int[][]{{k, -1}, {k, 26}, {-1, k}, {26, k}}) {
               int p = pq[0];
               int q = pq[1];
               s.px(x + p, y + q, A[u.pulse() ? 4 : 3]);
               if (k > 0 && k < 25) {
                  s.px(x + p + (p < 0 ? -1 : (p == 26 ? 1 : 0)), y + q + (q < 0 ? -1 : (q == 26 ? 1 : 0)), A[2]);
               }
            }
         }
      }

      if (u.away() && open) {
         slot(s, x, y, P, mapMix(A, P.c("well"), 0.55), v);
         s.rect(x + 26 - 11, y + 26 - 11, 9, 9, P.c("goldDim.b"));
         s.rect(x + 26 - 10, y + 26 - 10, 7, 7, P.c("ink"));
         s.sprite(x + 26 - 9, y + 26 - 9, SWORD_AWAY, Map.of('h', P.c("text"), 'd', P.c("gold.l")));
      }

      if (u.fresh() && open) {
         UnlockBarPaint.newMark(s, x + 26 - 13, y - 4, P);
      }
   }

   private static void lockedMedal(CloverTexelSurface s, int cx, int cy, CloverUiThemes.Palette P, int[] A, MoveBarPaint.Mode mode) {
      StatSheetPaint.Pal Q = MoveBarPieces.pal(P);
      CloverUiThemes.Tones D = P.tones("goldDim");
      StatSheetPaint.medallion(s, cx, cy, 12, Q, CloverTexelSurface.mix(P.c("well"), P.c("ink"), 0.3), new CloverUiThemes.Tones(D.d(), D.d(), D.b(), null));
      String[] rows = CloverUiIcons.get("moves", mode.icon());
      int[] T = mapMix(A, P.c("well"), 0.7);

      for (int j = 0; rows != null && j < rows.length; j++) {
         for (int i = 0; i < rows[j].length(); i++) {
            char ch = rows[j].charAt(i);
            if (ch != '.' && Math.hypot(i - 7.5, j - 7.5) < 9.0) {
               s.px(cx - 8 + i, cy - 8 + j, T[ch - '1']);
            }
         }
      }

      StatSheetPaint.iconAt(s, "lock", cx - 4, cy - 5, new CloverUiThemes.Tones(D.d(), D.b(), D.l(), D.l()), Q, true);
      StatSheetPaint.keycap(s, cx - 4, cy + 10, mode.key(), Q, P.c("button.b"), P.c("textMute"));
   }

   public static void paintDodge(CloverTexelSurface s, CloverUiThemes.Palette P, MoveBarPaint.Dodge d) {
      StatSheetPaint.Pal Q = MoveBarPieces.pal(P);
      int[] A = d.tones();
      CloverUiThemes.Tones D = Q.goldDim;
      int cx = 34;
      int cy = 32;
      int r = 10;
      int ink = P.c("ink");
      int well = P.c("well");
      boolean ready = !d.held() && d.done() == null;
      boolean plain = d.plain();
      int[] strap = new int[]{ink, D.l(), Q.cover.b(), Q.cover.d(), D.d(), ink};

      for (int j = 0; j < strap.length; j++) {
         s.hline(0, cy - 2 + j, cx - r, strap[j]);
      }

      if (ready && d.glow() != null) {
         StatSheetPaint.glowRing(s, cx, cy, r, Q, d.glow(), plain ? StatSheetPaint.tones(A[3], A[3], A[4]) : StatSheetPaint.tones(A[2], A[2], A[3]));
      }

      int face = d.held()
         ? CloverTexelSurface.mix(well, ink, 0.3)
         : (plain ? CloverTexelSurface.mix(A[1], ink, 0.48) : CloverTexelSurface.mix(A[1], ink, 0.35));
      StatSheetPaint.medallion(s, cx, cy, r, Q, face, !d.held() && !plain ? Q.gold : D);
      if (!d.held()) {
         for (int j = -r; j <= r; j++) {
            for (int i = -r; i <= r; i++) {
               if (Math.sqrt((i + 0.5) * (i + 0.5) + (j + 0.5) * (j + 0.5)) <= r - 3 && !dodgeSwept(i, j, d.done())) {
                  s.px(cx + i, cy + j, CloverTexelSurface.mix(well, ink, 0.6));
               }
            }
         }
      }

      int[] lit = d.held() ? hueTones(well, P.c("textMute")) : A;
      int[] dim = mapMix(A, well, 0.62);

      for (int j = 0; j < DODGE_GLYPH.length; j++) {
         for (int ix = 0; ix < DODGE_GLYPH[j].length(); ix++) {
            char ch = DODGE_GLYPH[j].charAt(ix);
            int x = cx - 5 + ix;
            int y = cy - 4 + j;
            if (ch != '.') {
               s.px(x, y, (!d.held() && !dodgeSwept(x - cx, y - cy, d.done()) ? dim : lit)[ch - '1']);
            }
         }
      }

      int w = Math.max(9, CloverTexelSurface.measure(d.key(), "micro", null, 1) + 6);
      MoveBarPieces.hudKeycap(s, cx - (w >> 1), cy + 9, d.key(), P, d.held() ? P.c("button.b") : Q.keycap, d.held() ? P.c("textMute") : Q.keyInk);
   }

   private static boolean dodgeSwept(int i, int j, @Nullable Double done) {
      return done == null || (Math.atan2(i + 0.5, -(j + 0.5)) / (Math.PI * 2) + 1.0) % 1.0 < done;
   }

   public record Bar(
      @Nullable MoveBarPaint.Look look,
      boolean sealed,
      List<MoveBarPaint.Slot> slots,
      boolean modeOn,
      int open,
      @Nullable String key,
      @Nullable MoveBarPaint.Mode mode,
      @Nullable MoveBarPaint.Tag tag,
      @Nullable MoveBarPaint.Tag notice
   ) {
      public static MoveBarPaint.Bar notice(String text, int colour) {
         return new MoveBarPaint.Bar(null, false, List.of(), false, -1, null, null, null, new MoveBarPaint.Tag(0, null, text, colour, null, null));
      }
   }

   public static enum Cap {
      KEY,
      NUM,
      NONE;
   }

   public record Dodge(int[] tones, String key, @Nullable Double done, boolean held, @Nullable Double glow, boolean plain) {
      public Dodge(int[] tones, String key, @Nullable Double done, boolean held, @Nullable Double glow) {
         this(tones, key, done, held, glow, false);
      }

      @Override
      public boolean equals(Object o) {
         return o instanceof MoveBarPaint.Dodge d
            && Arrays.equals(this.tones, d.tones)
            && this.key.equals(d.key)
            && Objects.equals(this.done, d.done)
            && this.held == d.held
            && Objects.equals(this.glow, d.glow)
            && this.plain == d.plain;
      }

      @Override
      public int hashCode() {
         return Objects.hash(Arrays.hashCode(this.tones), this.key, this.done, this.held, this.glow, this.plain);
      }
   }

   public record Look(String id, int leaves, String element, int[] tones, @Nullable Integer enamel, @Nullable CloverUiThemes.Tones clover) {
      Look(String id, int leaves, String element, int[] tones) {
         this(id, leaves, element, tones, null, null);
      }

      @Override
      public boolean equals(Object o) {
         return o instanceof MoveBarPaint.Look other && other.id.equals(this.id);
      }

      @Override
      public int hashCode() {
         return this.id.hashCode();
      }
   }

   public record Mode(String icon, boolean on, @Nullable Double k, String key, boolean locked, boolean fresh) {
      public Mode(String icon, boolean on, @Nullable Double k, String key) {
         this(icon, on, k, key, false, false);
      }
   }

   public record Slot(
      boolean move,
      @Nullable String icon,
      @Nullable String element,
      String key,
      MoveBarPaint.Cap cap,
      MoveBarPaint.Tint tint,
      boolean selected,
      int pulse,
      @Nullable Double done,
      MoveBarPaint.Unlock unlock
   ) {
      public Slot(
         boolean move,
         @Nullable String icon,
         @Nullable String element,
         String key,
         MoveBarPaint.Cap cap,
         MoveBarPaint.Tint tint,
         boolean selected,
         int pulse,
         @Nullable Double done
      ) {
         this(move, icon, element, key, cap, tint, selected, pulse, done, MoveBarPaint.Unlock.NONE);
      }

      public static MoveBarPaint.Slot blank(String key) {
         return new MoveBarPaint.Slot(false, null, null, key, MoveBarPaint.Cap.NUM, MoveBarPaint.Tint.LIT, false, 0, null);
      }
   }

   public record Tag(int at, @Nullable String key, String text, int colour, @Nullable Integer cost, @Nullable Integer costColour) {
      public static final int BOOK = -1;
      public static final int MODE = -2;
   }

   public static enum Tint {
      LIT,
      MANA,
      SEAL,
      LOCKED;
   }

   public record Unlock(boolean fresh, boolean ring, boolean pulse, boolean away) {
      public static final MoveBarPaint.Unlock NONE = new MoveBarPaint.Unlock(false, false, false, false);
   }
}

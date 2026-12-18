package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class HudVitalsPaint {
   public static final int M = 10;
   public static final int STRIP = 16;
   public static final int W = 236;
   public static final int H = 64;
   private static final int MEDAL_X = 27;
   private static final int MEDAL_Y = 27;
   private static final int MEDAL_R = 19;
   private static final int TAG_X = 2;
   private static final int RIBBON_X = 118;
   public static final int SURFACE_W = 256;
   public static final int SURFACE_H = 100;
   public static final String[] BLADE_IDS = new String[]{"health", "mana", "food"};
   public static final String[] BAND_IDS = new String[]{"health", "mana", "food", "anti"};
   private static final CloverUiThemes.Palette P = CloverUiThemes.grimoire();
   private static final CloverUiThemes.Palette HUD = CloverUiThemes.hud();
   private static final StatSheetPaint.Pal PAL = new StatSheetPaint.Pal(P);
   private static final int INK = P.c("ink");
   private static final int SHADOW = P.c("shadow");
   private static final int MEDAL = P.c("medal");
   private static final int BRIGHT = P.c("bright");
   private static final int TEXT_MUTE = P.c("textMute");
   private static final int PIP_EMPTY = P.c("pipEmpty");
   private static final CloverUiThemes.Tones GOLD = P.tones("gold");
   private static final CloverUiThemes.Tones GOLD_DIM = P.tones("goldDim");
   private static final CloverUiThemes.Tones COVER = P.tones("cover");
   private static final CloverUiThemes.Tones SEAL = P.tones("seal");
   private static final CloverUiThemes.Tones ACCENT = P.tones("accent");
   private static final int[] TRACK = HUD.ints("track");
   private static final String TUBE_REST = HUD.str("tube.rest");
   private static final String TUBE_HOT = HUD.str("tube.hot");
   private static final double HALO_REACH = HUD.num("halo.reach");
   private static final double HALO_POWER = HUD.num("halo.power");
   private static final int BAND_W = (int)HUD.num("band.w");
   private static final double[] BAND_ROWS = doubles(HUD.at("band.rows").getAsJsonArray());
   private static final CloverUiThemes.Tones STEEL = HUD.tones("steel");
   private static final Map<String, int[]> FILL = new HashMap<>();
   public static final CloverUiThemes.Tones ANTI_TONES;
   public static final CloverUiThemes.Tones ANTI_SEAL;
   private static final int[] BLADE;
   private static final int[][] BLADES;
   private static final int[] BUBBLE_BOB;
   private static final int[] BAYER;
   private static final List<HudVitalsPaint.Bar> BARS;
   private static final List<HudVitalsPaint.Bar> BARS_TAGS_ABOVE;
   private static final List<HudVitalsPaint.Bar> BARS_TAGS_ABOVE_EXTRA;
   static final int BADGE_X = 49;

   private HudVitalsPaint() {
   }

   private static double[] doubles(JsonArray a) {
      double[] out = new double[a.size()];

      for (int i = 0; i < out.length; i++) {
         out[i] = a.get(i).getAsDouble();
      }

      return out;
   }

   public static int[] ramp(String id) {
      int[] r = FILL.get(id);
      if (r == null) {
         throw new IllegalArgumentException("No FILL ramp " + id);
      } else {
         return r;
      }
   }

   private static void edge(CloverTexelSurface s, int x, int y, int w, int h, HudVitalsPaint.Has has, int colour) {
      for (int j = -1; j <= h; j++) {
         for (int i = -1; i <= w; i++) {
            if (!has.at(i, j) && (has.at(i + 1, j) || has.at(i - 1, j) || has.at(i, j + 1) || has.at(i, j - 1))) {
               s.px(x + i, y + j, colour);
            }
         }
      }
   }

   private static char cell(String[] rows, int i, int j) {
      return j >= 0 && j < rows.length && i >= 0 && i < rows[j].length() ? rows[j].charAt(i) : '.';
   }

   private static void charm(CloverTexelSurface s, int x, int y, String[] rows, Map<Character, Integer> pal, int line) {
      edge(s, x, y, rows[0].length(), rows.length, (i, j) -> cell(rows, i, j) != '.', line);
      s.sprite(x, y, rows, pal);
   }

   private static int ink(CloverTexelSurface s, String text, int x, int y, CloverTexelSurface.Text o) {
      int w = CloverTexelSurface.measure(text, o);
      int left = o.align() == CloverTexelSurface.Align.CENTRE ? (int)Math.round(x - w / 2.0) : x;
      CloverTexelSurface.Text flat = o.align(CloverTexelSurface.Align.LEFT);

      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            if (i != 0 || j != 0) {
               s.type(text, left + i, y + j, flat.colour(INK));
            }
         }
      }

      return s.type(text, left, y, flat);
   }

   private static boolean inBlade(int len, int i, int j) {
      return j >= 0 && j < BLADE.length && i >= 0 && i < len - BLADE[j];
   }

   public static int barAt(int lo, int len, double f) {
      return lo + (int)Math.round((len - lo) * Math.max(0.0, Math.min(1.0, f)));
   }

   private static void meter(CloverTexelSurface s, int x, int y, int len, int lo, HudVitalsPaint.Meter v) {
      int h = BLADE.length;
      int[] t = v.tones();
      String rows = v.hot() ? TUBE_HOT : TUBE_REST;
      HudVitalsPaint.Has has = (i, jx) -> inBlade(len, i, jx);
      int fill = barAt(lo, len, v.frac());
      int ghostTo = v.preview() != null && v.preview() > v.frac() ? barAt(lo, len, v.preview()) : 0;
      edge(s, x, y, len, h, has, INK);

      for (int j = 0; j < h; j++) {
         for (int i = 0; i < len - BLADE[j]; i++) {
            int k = rows.charAt(j) - '0';
            boolean lip = j == 0 || j == h - 1;
            int c = v.alarm() != null && !lip ? v.alarm() : TRACK[j];
            if (i < lo) {
               c = !has.at(i, j - 1) ? COVER.l() : COVER.b();
            } else if (i < fill) {
               c = t[Math.min(5, k + (i == fill - 1 && fill < len ? 1 : 0))];
            } else if (i < ghostTo) {
               c = (i + j - v.phase() & 3) == 0 ? t[3] : CloverTexelSurface.mix(TRACK[j], t[k], 0.4);
            }

            if (v.cap() != 0.0 && j == 0 && i >= lo && i < Math.min(fill, barAt(lo, len, v.cap()))) {
               c = t[5];
            }

            if (v.sealed() && i >= lo && (i - j + 64) % 6 < 2) {
               c = v.alarm() != null ? CloverTexelSurface.shade(v.seal(), 0.4) : v.seal();
            }

            s.px(x + i, y + j, c);
         }
      }

      if (v.tick()) {
         for (int kx = 1; kx < 10; kx++) {
            int at = barAt(lo, len, kx / 10.0);

            for (int j = h - 3; j < h; j++) {
               if (has.at(at, j)) {
                  s.px(x + at, y + j, INK);
               }
            }
         }
      }
   }

   private static void label(CloverTexelSurface s, int x, int y, int vx, HudVitalsModel.Row v) {
      icon(s, x, y, v.icon(), v.iconTones());
      int w = ink(s, v.now(), vx, y, CloverTexelSurface.Text.of("display").colour(v.nowColour()));
      ink(s, v.max(), vx + w + 2, y + 2, CloverTexelSurface.Text.of("text").colour(v.maxColour()).tracking(1));
   }

   private static void icon(CloverTexelSurface s, int x, int y, String id, CloverUiThemes.Tones tones) {
      String[] own = CloverUiIcons.get("hud", id);
      if (own != null) {
         s.sprite(x, y, own, tones.palette(INK));
      } else {
         StatSheetPaint.iconAt(s, id, x, y, tones, PAL, true);
      }
   }

   private static List<HudVitalsPaint.Cell> ring(int cx, int cy, int r, double a0, double a1, int[] steps) {
      List<HudVitalsPaint.Cell> cells = new ArrayList<>();
      int n = (int)Math.round((a1 - a0) * Math.PI / 180.0 * (r + 1));
      steps[0] = n;

      for (int j = -r - 2; j < r + 2; j++) {
         for (int i = -r - 2; i < r + 2; i++) {
            double d = StrictMath.hypot(i + 0.5, j + 0.5);
            double a = (StrictMath.atan2(j + 0.5, i + 0.5) * 180.0 / Math.PI + 360.0) % 360.0;
            if (d > r && d <= r + 2 && a >= a0 && a < a1) {
               cells.add(new HudVitalsPaint.Cell(cx + i, cy + j, (int)Math.floor((a - a0) / (a1 - a0) * n), d > r + 1));
            }
         }
      }

      return cells;
   }

   private static long key(int x, int y) {
      return (long)x << 32 | y & 4294967295L;
   }

   private static void strand(CloverTexelSurface s, List<HudVitalsPaint.Cell> cells, int n, HudVitalsModel.Xp v, int offL, int offB, int line) {
      Set<Long> own = new HashSet<>();

      for (HudVitalsPaint.Cell c : cells) {
         own.add(key(c.x(), c.y()));
      }

      int[][] around = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

      for (HudVitalsPaint.Cell c : cells) {
         for (int[] d : around) {
            if (!own.contains(key(c.x() + d[0], c.y() + d[1]))) {
               s.px(c.x() + d[0], c.y() + d[1], line);
            }
         }
      }

      CloverUiThemes.Tones t = v.tones();
      int fill = (int)Math.round(n * v.frac());
      int ghost = v.preview() != null && v.preview() > v.frac() ? (int)Math.round(n * v.preview()) : 0;
      int moving = (int)Math.floor(v.t() * 4.0);

      for (HudVitalsPaint.Cell c : cells) {
         int col = c.top() ? offL : offB;
         if (c.k() < fill) {
            col = c.top() ? t.l() : t.b();
         } else if (c.k() < ghost) {
            col = (c.k() + moving & 3) != 0 ? CloverTexelSurface.shade(t.b(), 0.25) : CloverTexelSurface.shade(t.l(), 0.5);
         }

         if (v.sealed() && c.k() % 6 < 2) {
            col = CloverTexelSurface.mix(col, SEAL.b(), 0.75);
         }

         if (!c.top() && c.k() != 0 && Math.floorDiv(c.k() * 10, n) != Math.floorDiv((c.k() - 1) * 10, n)) {
            col = line;
         }

         s.px(c.x(), c.y(), col);
      }
   }

   private static void gear(CloverTexelSurface s, int x, int hang, HudVitalsModel.Gear g, int link) {
      int y = hook(s, x + 4, hang, link);
      Map<Character, Integer> steel = STEEL.palette(INK);
      s.sprite(x, y, CloverUiIcons.get("hud", "armour"), steel);
      ink(s, String.valueOf(g.points()), x + 12, y + 1, CloverTexelSurface.Text.of("text").colour(g.points() != 0 ? BRIGHT : TEXT_MUTE).tracking(1));
      CloverUiThemes.Tones dim = new CloverUiThemes.Tones(PIP_EMPTY, PIP_EMPTY, PIP_EMPTY, PIP_EMPTY);

      for (int i = 0; i < g.slots().size(); i++) {
         HudVitalsModel.Slot v = g.slots().get(i);
         int sx = x + 28 + i * 11;
         int py = hook(s, sx + 3, hang, link) + 1;
         charm(
            s,
            sx,
            py,
            CloverUiIcons.get("armour_pieces", String.valueOf(i)),
            (v != null ? v.tones() : dim).palette(null),
            v != null && v.edge() != null ? v.edge() : INK
         );
         if (v != null && !(v.dur() >= 1.0)) {
            s.rect(sx - 1, py + 7, 9, 3, INK);
            s.hline(sx, py + 8, Math.max(1, (int)Math.round(7.0 * v.dur())), v.dur() > 0.5 ? P.c("health.l") : (v.dur() > 0.2 ? HUD.c("food.l") : P.c("bad.l")));
         }
      }

      HudVitalsModel.Air air = g.air();
      if (air != null) {
         for (int ix = 0; ix < 10; ix++) {
            int bx = x + 78 + ix * 8;
            String look = ix < air.full() ? "full" : (ix < air.full() + air.pop() ? "pop" : "gone");
            charm(s, bx, hang + 5 + BUBBLE_BOB[ix % 6], CloverUiIcons.get("bubble", look), air.tones().palette(null), INK);
         }
      }
   }

   private static int hook(CloverTexelSurface s, int cx, int hang, int link) {
      int y = hang + 1;
      s.vline(cx, y, 2, link);
      return y + 2;
   }

   private static int keyWidth(HudVitalsModel.Tag g) {
      return g.key() != null && !g.key().isEmpty() ? Math.max(9, CloverTexelSurface.measure(g.key(), "micro", null, 1) + 6) + 3 : 0;
   }

   public static int tagWidth(HudVitalsModel.Tag g) {
      return 12 + keyWidth(g) + CloverTexelSurface.measure(g.text(), "micro", 1, 1);
   }

   private static void pennant(CloverTexelSurface s, int x, int y, HudVitalsModel.Tag g) {
      int w = tagWidth(g);
      HudVitalsPaint.Has has = (ix, j) -> j >= 0 && j < 11 && ix >= cut(j) && ix < w - cut(j);
      edge(s, x, y, w, 11, has, INK);

      for (int j = 0; j < 11; j++) {
         for (int i = cut(j); i < w - cut(j); i++) {
            boolean stitch = (j == 1 || j == 9) && (i & 1) != 0;
            int c = stitch
               ? GOLD_DIM.l()
               : (
                  j == 0
                     ? CloverTexelSurface.shade(COVER.l(), 0.12)
                     : (j != 10 && !(CloverTexelSurface.hash01(x + i >> 1, y + j >> 1, 61) < 0.16) ? COVER.l() : COVER.b())
               );
            s.px(x + i, y + j, c);
         }
      }

      int kx = x + 6 + (keyWidth(g) > 0 ? StatSheetPaint.keycap(s, x + 6, y + 1, g.key(), PAL) + 3 : 0);
      s.type(g.text(), kx, y + 3, CloverTexelSurface.Text.of("micro").colour(g.colour()).tracking(1).shadow(INK));
   }

   private static int cut(int j) {
      return Math.max(0, 3 - Math.abs(j - 5));
   }

   private static void stage(CloverTexelSurface s, int cx, int cy, int r, HudVitalsModel m) {
      StatSheetPaint.medallion(s, cx, cy, r, PAL, MEDAL);
      s.type(m.stageLabel(), cx, cy - 13, CloverTexelSurface.Text.of("micro").colour(GOLD.b()).tracking(1).align(CloverTexelSurface.Align.CENTRE));
      s.type(
         String.valueOf(m.stage()),
         cx + 1,
         cy - 6,
         CloverTexelSurface.Text.of("display").scale(2).colour(GOLD.hOrL()).align(CloverTexelSurface.Align.CENTRE).shadow(INK)
      );
   }

   private static List<HudVitalsPaint.Bar> blades(int ox, int oy) {
      List<HudVitalsPaint.Bar> out = new ArrayList<>(3);

      for (int n = 0; n < 3; n++) {
         int[] b = BLADES[n];
         out.add(new HudVitalsPaint.Bar(BLADE_IDS[n], ox + 39, oy + 22 + b[0], b[1], b[2], b[2] + 11));
      }

      return out;
   }

   public static int extraStrip(HudVitalsModel m) {
      return m.fightingTag() == null || m.ribbon() == null && m.tags().isEmpty() ? 0 : 16;
   }

   public static int surfaceHeight(HudVitalsModel m) {
      return 100 + extraStrip(m);
   }

   public static List<HudVitalsPaint.Bar> bars(HudVitalsModel m) {
      if (!m.tagsAbove()) {
         return BARS;
      } else {
         return extraStrip(m) > 0 ? BARS_TAGS_ABOVE_EXTRA : BARS_TAGS_ABOVE;
      }
   }

   private static void blade(CloverTexelSurface s, HudVitalsPaint.Bar b, HudVitalsPaint.Meter v) {
      meter(s, b.x(), b.y(), b.len(), b.lo(), v);
      StatSheetPaint.diamond(s, b.x() + b.len() - 1, b.y() + 4, PAL, true);
   }

   private static void crest(CloverTexelSurface s, int ox, int oy, HudVitalsModel m) {
      int cx = ox + 27;
      int cy = oy + 27;

      for (HudVitalsPaint.Bar b : blades(ox, oy)) {
         HudVitalsModel.Row row = m.row(b.id());
         blade(s, b, HudVitalsPaint.Meter.of(row));
         label(s, b.x() + b.at(), b.y(), b.x() + b.len() + 7, row);
      }

      int[] n = new int[1];
      List<HudVitalsPaint.Cell> xp = ring(cx, cy, 21, 80.0, 280.0, n);
      strand(s, xp, n[0], m.xp(), GOLD_DIM.l(), GOLD_DIM.b(), INK);
      StatSheetPaint.diamond(s, cx + 4, cy + 20, PAL, true);
      StatSheetPaint.cloverSprig(s, cx + 8, cy - 22, PAL, null);
      stage(s, cx, cy, 19, m);
      ink(s, m.xp().text(), cx - 2, cy + 27, CloverTexelSurface.Text.of("micro").colour(m.xp().colour()).tracking(1).align(CloverTexelSurface.Align.CENTRE));
      gear(s, cx + 32, cy + 20, m.gear(), GOLD.d());
   }

   static int badgeY(HudVitalsModel m) {
      return 10 + (m.tagsAbove() ? 16 + extraStrip(m) : 0) + 27 - 19;
   }

   public static void paintHud(CloverTexelSurface s, HudVitalsModel m) {
      paintHud(s, m, true);
   }

   static void paintHud(CloverTexelSurface s, HudVitalsModel m, boolean includeBadge) {
      int extra = extraStrip(m);
      int ox = 10;
      int oy = 10 + (m.tagsAbove() ? 16 + extra : 0);
      crest(s, ox, oy, m);
      int ty = m.tagsAbove() ? oy - 15 : oy + 64 + 4;
      int cord = m.tagsAbove() ? ty + 13 : ty - 3;
      List<HudVitalsModel.Tag> rowTags = m.ribbon() != null
         ? List.of()
         : (!m.tags().isEmpty() ? m.tags() : (m.fightingTag() != null ? List.of(m.fightingTag()) : List.of()));
      if (m.ribbon() != null) {
         int ry = m.tagsAbove() ? oy - 17 : oy + 64 + 2;
         int cx = ox + 118;
         int pw = Math.max(90, CloverTexelSurface.measure(m.ribbon(), "display", 2, 1) + 20);
         int px0 = (int)Math.round(cx - pw / 2.0);
         int[][] ends = new int[][]{{px0 - 2, -1}, {px0 + pw + 1, 1}};

         for (int[] e : ends) {
            StatSheetPaint.leaf(s, e[0] + 0.5, ry + 4.5, e[1] * 0.86, -0.5, 8.0, 2.0, PAL, null);
            StatSheetPaint.leaf(s, e[0] + 0.5, ry + 10.5, e[1] * 0.86, 0.5, 7.0, 1.8, PAL, null);
         }

         StatSheetPaint.plate(s, cx, ry, m.ribbon(), PAL, 90);
      } else {
         int tx = ox + 2;

         for (HudVitalsModel.Tag g : rowTags) {
            int w = tagWidth(g);
            if (tx + w <= ox + 236) {
               s.hline(tx - 5, cord, w + 5, GOLD.b());
               s.hline(tx - 5, cord + 1, w + 5, INK);

               for (int lx : new int[]{tx + 4, tx + w - 5}) {
                  s.vline(lx, Math.min(cord, ty + 11), 3, GOLD.d());
               }

               pennant(s, tx, ty, g);
               tx += w + 5;
            }
         }
      }

      if (extra > 0 && m.fightingTag() != null) {
         pennant(s, ox + 2, m.tagsAbove() ? ty - 16 : ty + 16, m.fightingTag());
      }

      int[] src = (int[])s.data.clone();

      for (int y = 0; y < s.h; y++) {
         for (int x = 0; x < s.w; x++) {
            if (!solid(src, s.w, x, y)) {
               boolean near = solid(src, s.w, x - 1, y - 1) || solid(src, s.w, x - 1, y) || solid(src, s.w, x, y - 1);
               if (near
                  || !underBlade(ox, oy, x, y)
                     && (solid(src, s.w, x - 2, y - 2) || solid(src, s.w, x - 2, y - 1) || solid(src, s.w, x - 1, y - 2))
                     && CloverTexelSurface.hash01(x, y, 41) < 0.5) {
                  s.px(x, y, SHADOW);
               }
            }
         }
      }

      if (m.glow() != null) {
         StatSheetPaint.glowRing(s, ox + 27, oy + 27, 19, PAL, m.glow(), ACCENT);
      }

      if (includeBadge && m.badge()) {
         StatSheetPaint.badge(s, 49, badgeY(m), PAL, 0.0);
      }
   }

   private static boolean solid(int[] src, int w, int x, int y) {
      return x >= 0 && y >= 0 && src[y * w + x] != 0;
   }

   private static boolean underBlade(int ox, int oy, int x, int y) {
      for (int[] b : BLADES) {
         if (y == oy + 34 + b[0] && x >= ox + 39 && x < ox + 39 + b[1]) {
            return true;
         }
      }

      return false;
   }

   private static void pxa(CloverTexelSurface s, int x, int y, int c, double a) {
      s.px(x, y, c);
      if (s.inside(x, y)) {
         s.data[y * s.w + x] = s.data[y * s.w + x] & 16777215 | (int)Math.round(a * 255.0) << 24;
      }
   }

   public static HudVitalsPaint.Layers paintPulse(CloverTexelSurface base, HudVitalsModel m) {
      int w = base.w;
      int h = base.h;
      HudVitalsPaint.Layers l = new HudVitalsPaint.Layers(
         new CloverTexelSurface(w, h),
         new CloverTexelSurface(w, h),
         new CloverTexelSurface(w, h),
         new CloverTexelSurface(w, h),
         new CloverTexelSurface(w, h),
         List.of(new CloverTexelSurface(w, h), new CloverTexelSurface(w, h), new CloverTexelSurface(w, h), new CloverTexelSurface(w, h)),
         new ArrayList<>(3)
      );
      int r = (int)Math.ceil(HALO_REACH);

      for (HudVitalsPaint.Bar b : bars(m)) {
         HudVitalsModel.Row row = m.row(b.id());
         HudVitalsPaint.Meter v = HudVitalsPaint.Meter.of(row).with(row.frac(), ramp(row.ramp()), false, null, null, 0);
         CloverTexelSurface halo = new CloverTexelSurface(w, h);
         if (row.preview() != null && row.preview() > row.frac()) {
            for (int phase = 0; phase < 4; phase++) {
               blade(l.ghost().get(phase), b, v.with(0.0, v.tones(), false, null, 1.0, phase));
            }
         }

         if (row.lowTones() != null) {
            icon(l.icon(), b.x() + b.at(), b.y(), row.icon(), row.lowTones());
         }

         blade(l.hot(), b, v.with(1.0, v.tones(), true, null, null, 0));
         blade(l.alarm(), b, v.with(0.0, v.tones(), false, row.alarmTone(), null, 0));
         if (row.chipRamp() != null) {
            int[] c = ramp(row.chipRamp());
            blade(l.chip(), b, v.with(1.0, c, false, null, null, 0));
            int[] glint = new int[]{c[5], c[5], c[5], c[5], c[5], c[5]};
            blade(l.flash(), b, v.with(1.0, glint, false, null, null, 0));
         }

         for (int j = -r - 1; j < BLADE.length + r + 1; j++) {
            for (int i = -r - 1; i < b.len() + r + 1; i++) {
               int x = b.x() + i;
               int y = b.y() + j;
               if (base.inside(x, y) && !inBlade(b.len(), i, j) && (base.data[y * w + x] == 0 || base.get(x, y) == SHADOW)) {
                  double d = r + 1;

                  for (int q = -r; q <= r; q++) {
                     for (int p = -r; p <= r; p++) {
                        if (inBlade(b.len(), i + p, j + q)) {
                           d = Math.min(d, StrictMath.hypot(p, q));
                        }
                     }
                  }

                  if (d < HALO_REACH + 1.0) {
                     pxa(halo, x, y, row.glow(), StrictMath.pow(1.0 - (d - 1.0) / HALO_REACH, HALO_POWER));
                  }
               }
            }
         }

         l.halo().add(halo);
      }

      return l;
   }

   public static CloverTexelSurface paintBand(int tone) {
      int n = BAND_ROWS.length;
      CloverTexelSurface s = new CloverTexelSurface(BAND_W + n - 1, n);

      for (int j = 0; j < n; j++) {
         double k = BAND_ROWS[j];
         if (k != 0.0) {
            for (int i = 0; i < BAND_W; i++) {
               double sin = StrictMath.sin(Math.PI * (i + 0.5) / BAND_W);
               pxa(s, i + n - 1 - j, j, tone, k * StrictMath.pow(sin, 2.0));
            }
         }
      }

      return s;
   }

   public static void ditherOut(CloverTexelSurface s, double cover) {
      if (!(cover >= 1.0)) {
         for (int y = 0; y < s.h; y++) {
            for (int x = 0; x < s.w; x++) {
               if ((BAYER[(y & 3) * 4 + (x & 3)] + 0.5) / 16.0 >= cover) {
                  s.data[y * s.w + x] = 0;
               }
            }
         }
      }
   }

   static {
      for (String id : new String[]{"health", "mana", "food", "loss", "spent"}) {
         FILL.put(id, HUD.ints("fill." + id));
      }

      FILL.put("anti", HUD.ints("gauges.anti.fill"));
      ANTI_TONES = HUD.tones("gauges.anti.tones");
      ANTI_SEAL = HUD.tones("gauges.anti.seal");
      BLADE = new int[]{8, 6, 4, 3, 2, 1, 0, 0, 1, 2};
      BLADES = new int[][]{{-15, 110, 6}, {0, 102, 11}, {15, 92, 6}};
      BUBBLE_BOB = new int[]{0, -1, -1, 0, 1, 1};
      BAYER = new int[]{0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
      BARS = List.copyOf(blades(10, 10));
      BARS_TAGS_ABOVE = List.copyOf(blades(10, 26));
      BARS_TAGS_ABOVE_EXTRA = List.copyOf(blades(10, 42));
   }

   public record Bar(String id, int x, int y, int len, int at, int lo) {
   }

   private record Cell(int x, int y, int k, boolean top) {
   }

   @FunctionalInterface
   private interface Has {
      boolean at(int var1, int var2);
   }

   public record Layers(
      CloverTexelSurface hot,
      CloverTexelSurface chip,
      CloverTexelSurface flash,
      CloverTexelSurface alarm,
      CloverTexelSurface icon,
      List<CloverTexelSurface> ghost,
      List<CloverTexelSurface> halo
   ) {
   }

   private record Meter(
      double frac, int[] tones, boolean hot, @Nullable Integer alarm, @Nullable Double preview, boolean sealed, boolean tick, double cap, int phase, int seal
   ) {
      static HudVitalsPaint.Meter of(HudVitalsModel.Row v) {
         return new HudVitalsPaint.Meter(
            v.frac(),
            HudVitalsPaint.ramp(v.ramp()),
            false,
            null,
            v.preview(),
            v.sealed(),
            v.tick(),
            v.cap(),
            0,
            "anti".equals(v.ramp()) ? HudVitalsPaint.ANTI_SEAL.l() : HudVitalsPaint.SEAL.l()
         );
      }

      HudVitalsPaint.Meter with(double f, int[] t, boolean h, @Nullable Integer a, @Nullable Double p, int ph) {
         return new HudVitalsPaint.Meter(f, t, h, a, p, this.sealed, this.tick, this.cap, ph, this.seal);
      }
   }
}

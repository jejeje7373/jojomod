package com.blockclover.client.ui.reveal;

import com.blockclover.appearance.CloverPng;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.UnlockBarPaint;
import com.blockclover.client.ui.hud.HudVitalsPaint;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.paint.GrimoirePanelPieces;
import com.blockclover.client.ui.paint.GrimoireRoleEmblems;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.UiJson;
import com.blockclover.client.ui.raceroll.RaceRollPaint;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class GrimoireRevealPaint {
   public static final double OUT = 0.35;
   private static final int W = 760;
   private static final int H = 414;
   private static final int[] BOOK = new int[]{297, 46, 167, 226};
   private static final int PANEL_W = 232;
   private static final int GAP = 44;
   private static final int ROW = 26;
   @Nullable
   private static volatile JsonObject books;
   private static final Map<String, GrimoireRevealPaint.Cover> COVERS = new ConcurrentHashMap<>();
   @Nullable
   private static GrimoireRevealPaint.Vignette vignette;
   private static final double[] BURST = new double[]{1.45, 1.58, 1.7, 2.0, 2.4, 3.0};
   private static final CloverUiThemes.Tones GOLD = new CloverUiThemes.Tones(7295252, 12752426, 15781732, 16774852);
   private static final CloverUiThemes.Tones CRIMSON = new CloverUiThemes.Tones(6033944, 11805740, 15357522, 16758954);
   private static final GrimoireRevealPaint.Tier FOUR = new GrimoireRevealPaint.Tier(
      GOLD, GOLD, new CloverUiThemes.Tones(1002028, 1870412, 5230720, 12910550), 16774848
   );
   private static final GrimoireRevealPaint.Tier FIVE = new GrimoireRevealPaint.Tier(
      CRIMSON, new CloverUiThemes.Tones(590598, 1705227, 6425628, 16734824), CRIMSON, 16720952
   );

   private GrimoireRevealPaint() {
   }

   public static void preload() {
      JsonObject all = books();

      for (String id : all.keySet()) {
         try {
            cover(id);
         } catch (RuntimeException var4) {
         }
      }
   }

   private static JsonObject books() {
      JsonObject cached = books;
      if (cached == null) {
         cached = UiJson.load("grimoire_reveal.json").getAsJsonObject("books");
         books = cached;
      }

      return cached;
   }

   @Nullable
   public static GrimoireRevealPaint.Book book(String id, double chance, List<GrimoireRevealPaint.Move> spells, @Nullable GrimoireRevealPaint.Move mode) {
      JsonObject b = books().getAsJsonObject(id);
      if (b == null) {
         return null;
      } else {
         JsonObject glow = b.getAsJsonObject("glow");
         JsonArray tones = b.getAsJsonArray("tones");
         int[] six = new int[tones.size()];

         for (int i = 0; i < six.length; i++) {
            six[i] = tones.get(i).getAsInt();
         }

         JsonElement enamel = b.get("enamel");
         JsonElement clover = b.get("cloverTones");
         GrimoireRevealPaint.CloverTones own = null;
         if (!clover.isJsonNull()) {
            JsonObject c = clover.getAsJsonObject();
            own = new GrimoireRevealPaint.CloverTones(
               c.get("o").getAsInt(), c.get("d").getAsInt(), c.get("b").getAsInt(), c.get("l").getAsInt(), c.get("h").getAsInt()
            );
         }

         return new GrimoireRevealPaint.Book(
            id,
            b.get("magic").getAsString(),
            b.get("leaves").getAsInt(),
            b.get("clover").getAsBoolean(),
            b.get("element").getAsString(),
            new CloverUiThemes.Tones(glow.get("d").getAsInt(), glow.get("b").getAsInt(), glow.get("l").getAsInt(), glow.get("h").getAsInt()),
            six,
            enamel.isJsonNull() ? null : enamel.getAsInt(),
            own,
            chance,
            List.copyOf(spells),
            mode
         );
      }
   }

   public static int texel(int width, int height) {
      return CloverTexelFrame.menu(width, height, 1).t();
   }

   public static GrimoireRevealPaint.Plan plan(GrimoireRevealPaint.Book book, boolean reduced) {
      if (reduced) {
         return new GrimoireRevealPaint.Plan(0.25, 0.0, 0.25, null, 0.25, 0.25, 0.25, 0.25, 0.0, 0.25, 0.5);
      } else {
         double burst = BURST[book.order()];
         double name = burst + 0.6;
         double left = name + 0.4;
         double right = left + 0.3;
         double row0 = right + 0.2;
         double rowGap = 0.13;
         double foot = row0 + book.rows() * rowGap + 0.15;
         return new GrimoireRevealPaint.Plan(0.6, 0.3, burst, book.leaves == 5 ? burst - 0.6 : null, name, left, right, row0, rowGap, foot, foot + 0.35);
      }
   }

   public static GrimoireRevealPaint.Layout layout(int cols, int rows, GrimoireRevealPaint.Book book) {
      int ox = Math.floorDiv(cols - 760, 2);
      int oy = Math.floorDiv(rows - 414, 2);
      int bx = BOOK[0];
      int by = BOOK[1];
      int bw = BOOK[2];
      int bh = BOOK[3];
      int mid = oy + by + (bh >> 1);
      int lh = book.clover ? 206 : 84;
      int rh = 38 + book.rows() * 26 + (book.mode != null ? 18 : 0);
      int over = book.mode != null ? needsWidth(book.mode) - 178 : 0;

      for (GrimoireRevealPaint.Move m : book.spells) {
         over = Math.max(over, needsWidth(m) - 178);
      }

      int rw = 232 + Math.min(40, Math.max(0, over));
      int[] foot = new int[]{ox + 230, oy + 348, 300, 80};
      return new GrimoireRevealPaint.Layout(
         ox,
         oy,
         ox + 380,
         mid,
         new int[]{ox + bx, oy + by, bw, bh},
         new int[]{ox + bx - 44 - 232, mid - (lh >> 1), 232, lh},
         new int[]{ox + bx + bw + 44, mid - (rh >> 1), rw, rh},
         oy + 4,
         oy + 282,
         foot,
         new int[]{foot[0] + 80, foot[1] + 31, 140, 24},
         oy + 324,
         new int[]{Math.floorDiv(cols - 840, 2) + 2, Math.floorDiv(rows - 472, 2) + 2, 836, 468},
         new int[]{ox + 21, foot[1], 201, 80}
      );
   }

   public static String chanceText(double p) {
      String n = Double.toString(Math.round(p * 10000.0) / 100.0);
      return (n.endsWith(".0") ? n.substring(0, n.length() - 2) : n) + "%";
   }

   public static void paint(
      CloverTexelSurface s, GrimoireRevealPaint.Book b, StatSheetPaint.Pal P, GrimoireRevealPaint.Text text, GrimoireRevealPaint.Options o
   ) {
      GrimoireRevealPaint.Layout L = layout(s.w, s.h, b);
      GrimoireRevealPaint.Plan pl = plan(b, o.reduced);
      System.arraycopy(vignette(s.w, s.h, b, vignetteStep(pl, o)), 0, s.data, 0, s.data.length);
      stage(s, b, P, L, pl, o);
      ui(s, b, P, text, L, pl, o);
      HudVitalsPaint.ditherOut(s, cover(o));
   }

   public static void release() {
      vignette = null;
      COVERS.clear();
   }

   private static double cover(GrimoireRevealPaint.Options o) {
      if (o.out < 0.0) {
         return 1.0;
      } else {
         return o.reduced ? (o.out < 0.175 ? 0.5 : 0.0) : Math.max(0.0, 1.0 - Math.ceil(GrimoireRevealFx.clamp(o.out / 0.35) * 5.0) / 5.0);
      }
   }

   private static int vignetteStep(GrimoireRevealPaint.Plan pl, GrimoireRevealPaint.Options o) {
      return o.reduced ? (o.t < pl.dim ? 3 : 6) : Math.min(6, (int)Math.ceil(GrimoireRevealFx.clamp(o.t / pl.dim) * 6.0));
   }

   private static int[] vignette(int w, int h, GrimoireRevealPaint.Book book, int step) {
      GrimoireRevealPaint.Vignette kept = vignette;
      if (kept != null && kept.w == w && kept.h == h && kept.step == step && kept.book.equals(book.id)) {
         return kept.px;
      } else {
         int[] px = new int[w * h];
         if (step > 0) {
            CloverUiThemes.Tones G = book.glow;
            boolean five = book.leaves == 5;
            double hx = w / 2.0;
            double hy = h / 2.0;
            int body = five ? CloverTexelSurface.mix(393989, G.d(), 0.12) : CloverTexelSurface.mix(460298, G.d(), 0.18);
            int warm = CloverTexelSurface.mix(788998, 4865044, 0.5);
            int edge = CloverTexelSurface.mix(0, G.d(), 0.7);

            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  double nx = (x - hx) / hx;
                  double ny = (y - hy) / hy;
                  double d = Math.min(1.0, nx * nx * 0.8 + ny * ny);
                  double a = (five ? 0.7 : 0.6) + 0.3 * d;
                  int c = body;
                  if (book.leaves == 4 && Math.abs(nx) < 0.3 && ny < 0.2) {
                     c = CloverTexelSurface.mix(body, warm, (1.0 - Math.abs(nx) / 0.3) * (0.2 - ny) * 0.6);
                  }

                  if (five) {
                     double e = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
                     if (e < 54.0 && CloverTexelSurface.hash01(x, y, 79) < (1.0 - e / 54.0) * (1.0 - e / 54.0) * 0.85) {
                        c = edge;
                        a = 0.95;
                     }
                  }

                  a = Math.min(0.97, a) * step / 6.0;
                  px[y * w + x] = GrimoireRevealFx.round(a * 255.0) << 24 | c;
               }
            }
         }

         vignette = new GrimoireRevealPaint.Vignette(w, h, book.id, step, px);
         return px;
      }
   }

   private static void stage(
      CloverTexelSurface s,
      GrimoireRevealPaint.Book book,
      StatSheetPaint.Pal P,
      GrimoireRevealPaint.Layout L,
      GrimoireRevealPaint.Plan pl,
      GrimoireRevealPaint.Options o
   ) {
      double t = o.t;
      if (!(t < pl.drop)) {
         boolean motion = !o.reduced;
         CloverUiThemes.Tones G = book.glow;
         boolean five = book.leaves == 5;
         boolean rare = book.leaves > 3;
         int rx = L.book[0];
         int ry = L.book[1];
         int bw = L.book[2];
         int bh = L.book[3];
         double tb = t >= pl.burst ? (motion ? t - pl.burst : 99.0) : -1.0;
         double g = at(t, motion, pl.drop, pl.burst - 0.25 - pl.drop);
         int fall = motion ? GrimoireRevealFx.round((1.0 - GrimoireRevealFx.easeOut(g)) * (ry + bh + 24)) : 0;
         int bob = motion && tb > 0.6 ? GrimoireRevealFx.round(GrimoireRevealFx.sin(t * 1.7) * 2.0 * GrimoireRevealFx.clamp((tb - 0.6) / 0.6)) : 0;
         int by = ry - fall + bob;
         int bcy = by + (bh >> 1);
         double snuff = pl.snuff != null && tb < 0.0 ? GrimoireRevealFx.clamp((t - pl.snuff) / 0.2) : 0.0;
         double kick = tb >= 0.0 && motion ? StrictMath.exp(-tb / 0.3) : 0.0;
         double breath = motion && tb > 0.0 ? GrimoireRevealFx.sin(t * 1.3) : 0.0;
         double lit = (tb >= 0.0 ? 1.0 : 0.35 + 0.45 * g) * (1.0 - snuff);
         if (five) {
            GrimoireRevealFx.bloom(s, L.cx, bcy, 130.0, 160.0, 656648, 0.6 * lit);
         }

         int order = book.order();
         GrimoireRevealFx.rimGlow(
            s, rx, by, bw, bh, GrimoireRevealFx.round(70.0 + 5.6 * order + 46.0 * kick + 3.0 * breath), G.b(), (0.54 + 0.032 * order + 0.3 * kick) * lit
         );
         if (motion && !rare && tb >= 0.0 && tb < 1.16) {
            CloverUiThemes.Tones tones = GrimoireBagData.tones(book.rarity());

            for (int i = 0; i < order; i++) {
               double u = (tb - i * 0.18) / 0.8;
               if (u >= 0.0 && u < 1.0) {
                  ring(s, L.cx, bcy, 74.0 + (96 + order * 28) * GrimoireRevealFx.easeOut(u), 8, tones.l(), 0.6 * (1.0 - u));
               }
            }
         }

         if (motion && tb < 0.0 && snuff == 0.0) {
            for (int ix = 0; ix < 10; ix++) {
               double u = GrimoireRevealFx.clamp((t - pl.drop - GrimoireRevealFx.rnd(ix, 21) * (pl.burst - pl.drop - 0.8)) / 0.7);
               double a = GrimoireRevealFx.rnd(ix, 22) * (Math.PI * 2);
               double d = 250.0 - 215.0 * u * u;
               if (u > 0.0 && u < 1.0) {
                  GrimoireRevealFx.dot(
                     s, L.cx + GrimoireRevealFx.cos(a) * d, L.cy + GrimoireRevealFx.sin(a) * d * 0.8, G.l(), GrimoireRevealFx.sin(Math.PI * u)
                  );
               }
            }
         }

         if (book.leaves == 4) {
            fourLeafLight(s, L, t, motion, tb, g, bcy);
         }

         if (rare && motion && tb >= 0.0) {
            tierBurst(s, book, L, by, bh, tb, t);
         }

         GrimoireRevealFx.Ctx c = new GrimoireRevealFx.Ctx(s, L.cx, bcy, rx, by, bw, bh, tb, t, G, book.tones, motion, false);
         if (tb >= 0.0) {
            GrimoireRevealFx.paint(book.element, c);
         }

         GrimoireRevealFx.rimGlow(s, rx, by, bw, bh, 7, five ? G.b() : G.hOrL(), (0.55 + 0.35 * kick) * lit);
         bookCover(s, book.id, rx, by, bw, bh, P, G, tb < 0.0, kick > 0.05 ? StrictMath.exp(-tb / 0.12) * (five ? 0.45 : 0.7) : 0.0);
         if (rare && motion && tb < 0.0) {
            tierIgnite(s, book, L.cx, bcy, pl, t);
         }

         if (motion && tb >= 0.0) {
            double gl = (rare ? tb % 6.0 : tb) - 0.3;
            if (gl >= 0.0 && gl < 0.7) {
               for (int j = 2; j < bh - 2; j++) {
                  for (int e = -5; e <= 5; e++) {
                     int ixx = GrimoireRevealFx.round(gl / 0.7 * (bw + bh + 20) - 10.0 - j + e);
                     if (ixx > 4 && ixx < bw - 4) {
                        GrimoireRevealFx.over(s, rx + ixx, by + j, G.hOrL(), Math.abs(e) < 2 ? 0.34 : 0.16);
                     }
                  }
               }
            }
         }

         if (tb >= 0.0) {
            GrimoireRevealFx.paint(book.element, c.over());
         }
      }
   }

   private static void fourLeafLight(CloverTexelSurface s, GrimoireRevealPaint.Layout L, double t, boolean motion, double tb, double g, int bcy) {
      double k = tb >= 0.0 ? 1.0 : g * g;
      int gold = 16773300;
      int ry = L.book[1];
      int bh = L.book[3];
      int foot = ry + bh;

      for (int y = 0; y < foot; y++) {
         double hw = 52.0 + 66.0 * y / foot;
         double f = y > foot - 40 ? (foot - y) / 40.0 : 1.0;

         for (int i = -((int)Math.ceil(hw)); i <= hw; i++) {
            double e = 1.0 - i * i / (hw * hw);
            GrimoireRevealFx.over(s, L.cx + i, y, gold, 0.26 * k * e * f);
         }
      }

      if (motion && tb >= 0.0 && tb < 0.8) {
         GrimoireRevealFx.bloom(s, L.cx, bcy, 300.0, 250.0, gold, 0.6 * (1.0 - tb / 0.8));
      }

      if (tb >= 0.0) {
         for (int i = 0; i < 28; i++) {
            double a = i / 28.0 * (Math.PI * 2) + (motion ? t * 0.05 : 0.0);
            double r1 = (i % 2 != 0 ? 176 : 214) * (motion ? GrimoireRevealFx.easeOut(GrimoireRevealFx.clamp(tb / 0.5)) : 1.0);
            GrimoireRevealFx.seg(
               s,
               L.cx + GrimoireRevealFx.cos(a) * 90.0,
               bcy + GrimoireRevealFx.sin(a) * 90.0,
               L.cx + GrimoireRevealFx.cos(a) * r1,
               bcy + GrimoireRevealFx.sin(a) * r1,
               gold,
               i % 2 != 0 ? 0.3 : 0.5,
               0.0
            );
         }
      }

      for (int i = 0; i < 5; i++) {
         int off = (i - 2) * 30;
         double a = 0.34 * k * (motion ? 0.65 + 0.35 * GrimoireRevealFx.sin(t * 0.7 + i * 1.9) : 0.8);
         GrimoireRevealFx.seg(s, L.cx + off * 0.45, 0.0, L.cx + off, foot - 30, gold, a, 0.0);
         GrimoireRevealFx.seg(s, L.cx + off * 0.45 + 1.0, 0.0, L.cx + off + 1, foot - 30, gold, a * 0.6, 0.0);
      }

      if (tb >= 0.0) {
         for (int i = 0; i < 7; i++) {
            double x = L.cx + (i % 2 != 0 ? 1 : -1) * (92.0 + GrimoireRevealFx.rnd(i, 31) * 30.0);
            double y = ry - 18 + GrimoireRevealFx.rnd(i, 32) * (bh + 20);
            GrimoireRevealFx.star(
               s,
               GrimoireRevealFx.round(x),
               GrimoireRevealFx.round(y),
               3,
               gold,
               motion ? StrictMath.pow(Math.max(0.0, GrimoireRevealFx.sin(t * 1.5 + i * 2.2)), 4.0) * 0.95 : 0.5
            );
         }
      }
   }

   private static GrimoireRevealPaint.Cover cover(String id) {
      return COVERS.computeIfAbsent(
         id,
         k -> {
            String path = "/assets/blockclover/ui/grimoire_covers/" + k + ".png";

            try {
               GrimoireRevealPaint.Cover x2;
               try (InputStream in = Objects.requireNonNull(
                     GrimoireRevealPaint.class.getResourceAsStream(path), () -> "Missing " + path + ": run node tools/gui-lab/export_grimoire_reveal.mjs"
                  )) {
                  CloverPng.Image image = CloverPng.decode(in.readAllBytes());
                  x2 = new GrimoireRevealPaint.Cover(image.width(), image.height(), image.argb());
               }

               return x2;
            } catch (IOException var7) {
               throw new UncheckedIOException(var7);
            }
         }
      );
   }

   public static void bookCover(CloverTexelSurface s, String id, int x, int y, int w, int h, StatSheetPaint.Pal P, CloverUiThemes.Tones glow) {
      bookCover(s, id, x, y, w, h, P, glow, false, 0.0);
   }

   private static void bookCover(
      CloverTexelSurface s, String id, int x, int y, int w, int h, StatSheetPaint.Pal P, CloverUiThemes.Tones glow, boolean silhouette, double flash
   ) {
      GrimoireRevealPaint.Cover cov = cover(id);
      int spineW = w >= 52 ? 3 : 2;
      int pagesW = w >= 52 ? 3 : 2;
      int boardW = Math.max(4, w - spineW - pagesW);
      s.hline(x, y - 1, w, glow.l());
      s.hline(x, y + h, w, glow.b());
      s.vline(x - 1, y, h, glow.l());
      s.vline(x + w, y, h, glow.b());
      s.rect(x, y, w, h, P.ink);
      int spDark = silhouette ? 789005 : CloverTexelSurface.shade(P.cover.d(), -0.35);
      int spLit = silhouette ? glow.d() : P.cover.l();

      for (int j = 1; j < h - 1; j++) {
         for (int i = 1; i <= spineW; i++) {
            int c = i == 1 ? spLit : spDark;
            if (j % 12 == 4 || j % 12 == 5) {
               c = silhouette ? glow.b() : P.gold.d();
            }

            s.px(x + i, y + j, c);
         }
      }

      int pgX = x + w - 1 - pagesW;

      for (int j = 2; j < h - 2; j++) {
         for (int i = 0; i < pagesW; i++) {
            s.px(pgX + i, y + j, silhouette ? (i == 0 ? 1709340 : 2761517) : (i == 0 ? P.parch.d() : (j % 2 == 0 ? P.parch.l() : P.parch.b())));
         }
      }

      int bx = x + 1 + spineW;
      int by = y + 1;
      int bw = boardW - 1;
      int bh = h - 2;

      for (int j = 0; j < bh; j++) {
         int sy = Math.min(cov.h - 1, (int)Math.floor((j + 0.5) * cov.h / bh));

         for (int i = 0; i < bw; i++) {
            int v = cov.px[sy * cov.w + Math.min(cov.w - 1, (int)Math.floor((i + 0.5) * cov.w / bw))];
            int c = v >>> 24 < 128 ? 2761758 : v & 16777215;
            if (silhouette) {
               double lum = ((c >> 16 & 0xFF) * 3 + (c >> 8 & 0xFF) * 5 + (c & 0xFF) * 2) / 2550.0;
               c = CloverTexelSurface.mix(789006, glow.d(), 0.35 + lum * 0.45);
            }

            if (flash > 0.01) {
               c = CloverTexelSurface.mix(c, glow.hOrL(), Math.min(1.0, flash));
            }

            s.px(bx + i, by + j, c);
         }
      }

      if (!silhouette) {
         for (int i = 0; i < bw; i++) {
            s.blend(bx + i, by, 16777215, 0.14);
         }

         for (int j = 0; j < bh; j++) {
            s.blend(bx, by + j, 16777215, 0.1);
         }
      }
   }

   private static boolean heart(double u, double v, double k, int R, double wide) {
      double x = u / (R * wide * k);
      double y = v / (R * k) * 2.2 - 1.0;
      double q = x * x + y * y - 1.0;
      return q * q * q - x * x * y * y * y <= 0.0;
   }

   private static double leafFirst(int n) {
      return n == 4 ? -Math.PI * 3.0 / 4.0 : -Math.PI / 2;
   }

   private static double leafWide(int n) {
      return n == 5 ? 0.4 : (n == 4 ? 0.46 : 0.52);
   }

   private static void clover(CloverTexelSurface s, int cx, int cy, int n, int R, GrimoireRevealPaint.CloverTones T, int lit) {
      double first = leafFirst(n);
      double wide = leafWide(n);
      int dark = CloverTexelSurface.shade(T.d, -0.45);
      if (n < 5) {
         for (int j = 0; j < R + 3; j++) {
            int x = cx + GrimoireRevealFx.round(j * j * 0.012 * 3.0);
            int y = cy + j;
            s.px(x - 1, y, T.o);
            s.px(x + 2, y, T.o);
            s.px(x, y, T.b);
            s.px(x + 1, y, T.d);
         }
      }

      for (int j = -R - 2; j <= R + 2; j++) {
         for (int i = -R - 2; i <= R + 2; i++) {
            for (int k = 0; k < n; k++) {
               double a = first + k * (Math.PI * 2) / n;
               double v = i * GrimoireRevealFx.cos(a) + j * GrimoireRevealFx.sin(a) - 1.5;
               double u = -i * GrimoireRevealFx.sin(a) + j * GrimoireRevealFx.cos(a);
               if (heart(u, v, 1.0, R, wide)) {
                  s.px(
                     cx + i,
                     cy + j,
                     !heart(u, v, 0.84, R, wide)
                        ? T.d
                        : (k >= lit ? dark : (Math.abs(u) < 0.6 && v > R * 0.12 && v < R * 0.7 ? T.d : (i + j < -R * 0.75 ? T.h : (i + j < 0 ? T.l : T.b))))
                  );
                  break;
               }

               if (heart(u, v, 1.13, R, wide)) {
                  s.px(cx + i, cy + j, T.o);
                  break;
               }
            }
         }
      }
   }

   private static GrimoireRevealPaint.Tier tier(int leaves) {
      return leaves == 5 ? FIVE : FOUR;
   }

   private static CloverUiThemes.Tones tint(CloverUiThemes.Tones a, CloverUiThemes.Tones b, double k) {
      return new CloverUiThemes.Tones(
         CloverTexelSurface.mix(a.d(), b.d(), k),
         CloverTexelSurface.mix(a.b(), b.b(), k),
         CloverTexelSurface.mix(a.l(), b.l(), k),
         CloverTexelSurface.mix(a.hOrL(), b.hOrL(), k)
      );
   }

   private static void line(CloverTexelSurface s, double x0, double y0, double x1, double y1, int c) {
      double n = Math.max(1.0, Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));

      for (int i = 0; i <= n; i++) {
         s.px(GrimoireRevealFx.round(x0 + (x1 - x0) * i / n), GrimoireRevealFx.round(y0 + (y1 - y0) * i / n), c);
      }
   }

   public static void gem(CloverTexelSurface s, int cx, int cy, int r, CloverUiThemes.Tones J, int ink) {
      for (int j = -r; j <= r; j++) {
         for (int i = -r; i <= r; i++) {
            int d = Math.abs(i) + Math.abs(j);
            if (d <= r) {
               s.px(cx + i, cy + j, d == r ? ink : (d * 3 < r ? J.hOrL() : (j < 0 ? (i < 0 ? J.l() : J.b()) : (i < 0 ? J.b() : J.d()))));
            }
         }
      }
   }

   private static void wingPx(CloverTexelSurface s, int cx, int cy, int half, int dir, int z, int dx, int j, int c) {
      s.rect(dir > 0 ? cx + half + (dx - 15) * z : cx - half - (dx - 14) * z + 1, cy + j * z, z, z, c);
   }

   private static void wings(CloverTexelSurface s, int cx, int cy, int half, boolean five, int ink, int z) {
      double[][] blades = new double[][]{{47.0, 1.0, -10.0, 4.0, -2.2}, {40.0, 4.0, -3.0, 3.5, -1.4}, {31.0, 7.0, 4.0, 3.0, -0.8}};

      for (int dir = -1; dir <= 1; dir += 2) {
         if (!five) {
            for (double[] f : blades) {
               for (int dx = 15; dx <= f[0]; dx++) {
                  double u = (dx - 15) / (f[0] - 15.0);
                  double mid = f[1] + (f[2] - f[1]) * u + GrimoireRevealFx.sin(u * Math.PI) * f[4];
                  double hf = Math.max(0.5, f[3] * 0.5 * (1.0 - u * 0.82));
                  int top = GrimoireRevealFx.round(mid - hf);
                  int bot = GrimoireRevealFx.round(mid + hf);
                  wingPx(s, cx, cy, half, dir, z, dx, top - 1, ink);
                  wingPx(s, cx, cy, half, dir, z, dx, bot + 1, ink);

                  for (int j = top; j <= bot; j++) {
                     wingPx(s, cx, cy, half, dir, z, dx, j, j == top ? 16775372 : (j == bot ? 10187296 : 15912284));
                  }
               }
            }
         } else {
            for (int dx = 15; dx <= 47; dx++) {
               double u = (dx - 15) / 32.0;
               double top = u < 0.44 ? 2.0 - u / 0.44 * 11.0 : -9.0 - (u - 0.44) / 0.56 * 3.0;
               double su = u < 0.4 ? u / 0.4 : (u < 0.72 ? (u - 0.4) / 0.32 : (u - 0.72) / 0.28);
               double bot = u < 0.4
                  ? 9.0 - su * 3.0 - GrimoireRevealFx.sin(su * Math.PI) * 3.2
                  : (u < 0.72 ? 6.0 - su * 5.0 - GrimoireRevealFx.sin(su * Math.PI) * 3.0 : 1.0 - su * 12.0 - GrimoireRevealFx.sin(su * Math.PI) * 2.0);
               int yt = GrimoireRevealFx.round(top);
               int yb = GrimoireRevealFx.round(Math.max(top + 1.0, bot));
               wingPx(s, cx, cy, half, dir, z, dx, yt - 1, ink);
               wingPx(s, cx, cy, half, dir, z, dx, yb + 1, ink);

               for (int j = yt; j <= yb; j++) {
                  wingPx(s, cx, cy, half, dir, z, dx, j, j == yt ? 16734824 : (j == yt + 1 ? 12852268 : (j == yb ? 9967142 : 1705227)));
               }
            }

            for (int k = 0; k <= 5; k++) {
               wingPx(s, cx, cy, half, dir, z, 29 - (k >> 1), -9 - k, k == 3 ? 12852268 : 16736880);
            }

            for (int k = 1; k <= 12; k++) {
               wingPx(s, cx, cy, half, dir, z, 29 - (k > 6 ? 1 : 0), -8 + k, 8524834);
            }

            for (int k = 1; k <= 8; k++) {
               wingPx(s, cx, cy, half, dir, z, 30 + k, -8 + k, 8524834);
            }
         }
      }
   }

   private static void box(CloverTexelSurface s, int x, int y, int w, int h, int k, int lit, int dim) {
      s.hline(x + k, y + k, w - 2 * k, lit);
      s.vline(x + k, y + k, h - 2 * k, lit);
      s.hline(x + k, y + h - 1 - k, w - 2 * k, dim);
      s.vline(x + w - 1 - k, y + k, h - 2 * k, dim);
   }

   private static void frameMark(CloverTexelSurface s, GrimoireRevealPaint.Tier tier, boolean five, int ink, int px, int py, int nx, int ny, boolean mid) {
      CloverUiThemes.Tones M = tier.M;
      CloverUiThemes.Tones W = tier.W;
      if (mid) {
         gem(s, px, py, 7, M, ink);
         gem(s, px, py, 3, W, ink);
      } else if (!five) {
         s.rect(px - 2, py - 2, 5, 5, ink);
         s.rect(px - 1, py - 1, 3, 3, M.l());
         s.px(px - 1, py - 1, M.hOrL());
      } else {
         for (int k = 0; k < 9; k++) {
            for (int q = -4; q <= 4; q++) {
               double hw = (8 - k) * 0.45;
               if (Math.abs(q) <= hw + 1.0) {
                  s.px(px + nx * (k + 3) + ny * q, py + ny * (k + 3) + nx * q, Math.abs(q) > hw ? ink : (k > 5 ? W.l() : (q < 0 ? M.l() : M.b())));
               }
            }
         }
      }
   }

   private static void tierFrame(CloverTexelSurface s, int[] r, int leaves, int ink) {
      GrimoireRevealPaint.Tier tier = tier(leaves);
      CloverUiThemes.Tones M = tier.M;
      CloverUiThemes.Tones W = tier.W;
      boolean five = leaves == 5;
      int x = r[0];
      int y = r[1];
      int w = r[2];
      int h = r[3];
      int cx = x + (w >> 1);
      int cy = y + (h >> 1);
      box(s, x, y, w, h, 0, ink, ink);
      box(s, x, y, w, h, 1, M.hOrL(), five ? M.l() : M.b());
      box(s, x, y, w, h, 2, five ? M.b() : M.l(), M.b());
      box(s, x, y, w, h, 3, M.b(), M.b());
      box(s, x, y, w, h, 4, M.b(), M.d());
      box(s, x, y, w, h, 5, ink, ink);
      box(s, x, y, w, h, 7, W.b(), W.d());
      int step = five ? 44 : 58;

      for (int k = 0; k * step < (w >> 1) - 24; k++) {
         for (int sd = k != 0 ? -1 : 1; sd <= 1; sd += 2) {
            frameMark(s, tier, five, ink, cx + sd * k * step, y + 2, 0, 1, k == 0);
            frameMark(s, tier, five, ink, cx + sd * k * step, y + h - 3, 0, -1, k == 0);
         }
      }

      for (int k = 0; k * step < (h >> 1) - 24; k++) {
         for (int sd = k != 0 ? -1 : 1; sd <= 1; sd += 2) {
            frameMark(s, tier, five, ink, x + 2, cy + sd * k * step, 1, 0, k == 0);
            frameMark(s, tier, five, ink, x + w - 3, cy + sd * k * step, -1, 0, k == 0);
         }
      }

      for (int c = 0; c < 4; c++) {
         int sx = c % 2 != 0 ? -1 : 1;
         int sy = c > 1 ? -1 : 1;
         int px = sx > 0 ? x + 2 : x + w - 3;
         int py = sy > 0 ? y + 2 : y + h - 3;
         if (five) {
            for (int i = 0; i < 3; i++) {
               double ax = px;
               double ay = py;
               double a = (Math.PI / 4) + (i - 1) * 0.5;

               for (int k = 1; k <= 4; k++) {
                  int d = k * (11 - i * 2);
                  double bx = px + sx * (GrimoireRevealFx.cos(a) * d + (GrimoireRevealFx.rnd(c * 12 + i * 4 + k, 41) - 0.5) * 9.0);
                  double by = py + sy * (GrimoireRevealFx.sin(a) * d + (GrimoireRevealFx.rnd(c * 12 + i * 4 + k, 42) - 0.5) * 9.0);
                  line(s, ax + 1.0, ay + 1.0, bx + 1.0, by + 1.0, ink);
                  line(s, ax, ay, bx, by, k < 3 ? W.l() : W.b());
                  ax = bx;
                  ay = by;
               }
            }
         }

         s.rect(px - 7, py - 7, 15, 15, ink);
         s.rect(px - 6, py - 6, 13, 13, M.b());
         s.hline(px - 6, py - 6, 13, M.hOrL());
         s.vline(px - 6, py - 6, 13, five ? M.l() : M.hOrL());
         s.hline(px - 6, py + 6, 13, M.d());
         s.vline(px + 6, py - 6, 13, M.d());
         gem(s, px, py, 4, W, ink);
      }
   }

   private static void tierRibbon(CloverTexelSurface s, int cx, int y, GrimoireRevealPaint.Book book, String name, String rank, int ink) {
      CloverUiThemes.Tones T = GrimoireBagData.tones(book.rarity());
      int face = CloverTexelSurface.mix(ink, T.d(), 0.24);
      CloverTexelSurface.Text o = CloverTexelSurface.Text.of("display").tracking(2).shadow(ink);
      int wa = name.isEmpty() ? 0 : CloverTexelSurface.measure(name, o);
      int w = wa + CloverTexelSurface.measure(rank, o) + (name.isEmpty() ? 58 : 51);
      int x = (int)Math.round(cx - w / 2.0);
      int h = 21;

      for (int j = 0; j < h; j++) {
         int cut = Math.max(0, 7 - Math.abs(j - 10));
         s.hline(
            x - 12 + cut, y + j, w + 24 - 2 * cut, j == 0 || j == h - 1 ? ink : (j == 1 ? T.l() : (j == h - 2 ? T.b() : (j != 3 && j != h - 4 ? face : T.d())))
         );
         s.px(x - 12 + cut, y + j, ink);
         s.px(x + w + 11 - cut, y + j, ink);
      }

      if (!name.isEmpty()) {
         s.type(name, x + 14, y + 6, o.colour(T.hOrL()));
         gem(s, x + 25 + wa, y + 10, 4, T, ink);
      } else {
         gem(s, x + 16, y + 10, 4, T, ink);
         gem(s, x + w - 16, y + 10, 4, T, ink);
      }

      s.type(rank, x + (name.isEmpty() ? 29 : wa + 37), y + 6, o.colour(T.l()));
   }

   private static void ring(CloverTexelSurface s, int cx, int cy, double r, int th, int c, double a) {
      int R = (int)Math.ceil(r + th);

      for (int j = Math.max(-R, -cy); j <= Math.min(R, s.h - 1 - cy); j++) {
         for (int i = Math.max(-R, -cx); i <= Math.min(R, s.w - 1 - cx); i++) {
            double k = 1.0 - Math.abs(Math.sqrt(i * i + j * j / 0.81) - r) / th;
            if (k > 0.0) {
               GrimoireRevealFx.over(s, cx + i, cy + j, c, a * k * k);
            }
         }
      }
   }

   private static void tierIgnite(CloverTexelSurface s, GrimoireRevealPaint.Book book, int cx, int cy, GrimoireRevealPaint.Plan pl, double t) {
      int n = book.leaves;
      boolean five = n == 5;
      int R = 46;
      double first = leafFirst(n);
      double wide = leafWide(n);
      double extra = pl.burst - (five ? 0.4 : 0.5);
      double turn = five ? GrimoireRevealFx.clamp((t - extra) / 0.25) : 0.0;
      double dead = five && pl.snuff != null ? GrimoireRevealFx.clamp((t - pl.snuff) / 0.2) * (1.0 - turn) : 0.0;
      double[] lit = new double[n];
      CloverUiThemes.Tones[] tones = new CloverUiThemes.Tones[n];

      for (int k = 0; k < n; k++) {
         boolean big = k == n - 1;
         double since = t - (big ? extra : 0.8 + k * (five ? 0.3 : 0.35));
         lit[k] = GrimoireRevealFx.clamp(since / 0.16) * (1.0 - 0.8 * dead);
         CloverUiThemes.Tones T = !five ? GOLD : (big ? CRIMSON : tint(GOLD, CRIMSON, turn));
         tones[k] = T;
         if (!(since < 0.0) && !(since >= (big ? 0.5 : 0.35))) {
            double u = since / (big ? 0.5 : 0.35);
            double a = first + k * (Math.PI * 2) / n;
            double size = (big ? 70 : 30) * (0.5 + u);
            GrimoireRevealFx.bloom(
               s, cx + GrimoireRevealFx.cos(a) * R * 0.55, cy + GrimoireRevealFx.sin(a) * R * 0.55, size, size, T.l(), (big ? 0.75 : 0.5) * (1.0 - u)
            );
            GrimoireRevealFx.star(
               s,
               GrimoireRevealFx.round(cx + GrimoireRevealFx.cos(a) * R),
               GrimoireRevealFx.round(cy + GrimoireRevealFx.sin(a) * R),
               big ? 7 : 4,
               T.hOrL(),
               1.0 - u
            );
            if (big) {
               ring(s, cx, cy, 30.0 + 90.0 * GrimoireRevealFx.easeOut(u), 5, T.l(), 0.7 * (1.0 - u));
            }
         }
      }

      for (int j = -R - 2; j <= R + 2; j++) {
         for (int i = -R - 2; i <= R + 2; i++) {
            for (int kx = 0; kx < n; kx++) {
               double a = first + kx * (Math.PI * 2) / n;
               double v = i * GrimoireRevealFx.cos(a) + j * GrimoireRevealFx.sin(a) - 1.5;
               double u = -i * GrimoireRevealFx.sin(a) + j * GrimoireRevealFx.cos(a);
               if (heart(u, v, 1.0, R, wide)) {
                  boolean edge = !heart(u, v, 0.86, R, wide);
                  CloverUiThemes.Tones T = tones[kx];
                  GrimoireRevealFx.over(s, cx + i, cy + j, edge ? T.b() : (v > R * 0.55 ? T.hOrL() : T.l()), edge ? 0.3 + 0.65 * lit[kx] : 0.92 * lit[kx]);
                  break;
               }
            }
         }
      }
   }

   private static void tierBurst(CloverTexelSurface s, GrimoireRevealPaint.Book book, GrimoireRevealPaint.Layout L, int by, int bh, double tb, double t) {
      boolean five = book.leaves == 5;
      GrimoireRevealPaint.Tier tier = tier(book.leaves);
      CloverUiThemes.Tones T = tier.T;
      CloverUiThemes.Tones W = tier.W;
      int bcy = by + (bh >> 1);

      for (int i = 0; i < 2; i++) {
         double u = (tb - i * 0.2) / 0.85;
         if (u > 0.0 && u < 1.0) {
            ring(s, L.cx, bcy, 60.0 + 250.0 * GrimoireRevealFx.easeOut(u), 16, i != 0 ? T.b() : T.l(), 0.55 * (1.0 - u));
         }
      }

      if (!five) {
         for (int ix = 0; ix < 10; ix++) {
            double ph = GrimoireRevealFx.frac(t / (4.5 + GrimoireRevealFx.rnd(ix, 51) * 3.0) + GrimoireRevealFx.rnd(ix, 52));
            double a = 0.95 * GrimoireRevealFx.sin(Math.PI * ph) * GrimoireRevealFx.clamp(tb / 0.6);
            int x = GrimoireRevealFx.round(
               L.cx + (ix % 2 != 0 ? 1 : -1) * (100.0 + GrimoireRevealFx.rnd(ix, 53) * 94.0) + GrimoireRevealFx.sin(ph * 5.0 + ix) * 6.0
            );
            int y = GrimoireRevealFx.round(by + bh - ph * (bh + 50));

            for (int c = 0; c < 4; c++) {
               int p = c % 2 != 0 ? 1 : -1;
               int q = c > 1 ? 1 : -1;
               GrimoireRevealFx.over(s, x + p, y + q, W.l(), a);
               GrimoireRevealFx.over(s, x + p * 2, y + q, W.l(), a);
               GrimoireRevealFx.over(s, x + p, y + q * 2, p + q < 0 ? W.hOrL() : W.l(), a);
               GrimoireRevealFx.over(s, x + p * 2, y + q * 2, p + q > 0 ? W.d() : W.b(), a);
            }

            GrimoireRevealFx.over(s, x, y, W.hOrL(), a);
            GrimoireRevealFx.over(s, x + 1, y + 3, W.b(), a * 0.8);
            GrimoireRevealFx.over(s, x + 2, y + 4, W.b(), a * 0.6);
         }
      } else {
         if (tb < 0.18) {
            for (int y = 0; y < s.h; y++) {
               for (int x = 0; x < s.w; x++) {
                  GrimoireRevealFx.over(s, x, y, tier.flash, 0.38 * (1.0 - tb / 0.18));
               }
            }
         }

         if (tb < 1.5) {
            for (int ix = 0; ix < 12; ix++) {
               int side = ix % 4;
               double f = GrimoireRevealFx.rnd(ix, 54);
               double fade = 1.0 - tb / 1.5;
               double grow = Math.min(1.0, tb * 5.0);
               double x0 = side == 0 ? 0.0 : (side == 1 ? s.w - 1 : f * s.w);
               double y0 = side < 2 ? f * s.h : (side == 2 ? 0.0 : s.h - 1);
               double len = Math.sqrt((L.cx - x0) * (L.cx - x0) + (bcy - y0) * (bcy - y0));
               double x = x0;
               double y = y0;

               for (int k = 1; k <= 6; k++) {
                  double d = k * (16.0 + GrimoireRevealFx.rnd(ix, 55) * 14.0) * grow;
                  double nx = x0 + (L.cx - x0) / len * d + (GrimoireRevealFx.rnd(ix * 7 + k, 56) - 0.5) * 20.0;
                  double ny = y0 + (bcy - y0) / len * d + (GrimoireRevealFx.rnd(ix * 7 + k, 57) - 0.5) * 20.0;
                  GrimoireRevealFx.seg(s, x + 1.0, y + 1.0, nx + 1.0, ny + 1.0, 656648, fade * 0.9, fade * 0.9);
                  GrimoireRevealFx.seg(s, x, y, nx, ny, k < 4 ? T.l() : T.b(), fade * (1.0 - k / 8.0), fade * (1.0 - k / 8.0));
                  x = nx;
                  y = ny;
               }
            }
         }
      }
   }

   private static CloverTexelSurface.Text type(int colour) {
      return CloverTexelSurface.Text.of("text").colour(colour);
   }

   private static int[] sidePanel(CloverTexelSurface s, int[] r, StatSheetPaint.Pal P, GrimoireRevealPaint.Book book) {
      int[] inner = GrimoirePanelPieces.sidePanel(s, r[0], r[1], r[2], r[3], P, book.glow, book.leaves > 3 ? 16 : 11);
      if (book.leaves > 3) {
         GrimoireRevealPaint.Tier tier = tier(book.leaves);
         CloverUiThemes.Tones M = tier.M;
         s.hline(r[0] - 2, r[1] - 2, r[2] + 4, M.hOrL());
         s.vline(r[0] - 2, r[1] - 2, r[3] + 4, M.hOrL());
         s.hline(r[0] - 2, r[1] + r[3] + 1, r[2] + 4, M.l());
         s.vline(r[0] + r[2] + 1, r[1] - 2, r[3] + 4, M.l());
         gem(s, r[0] + (r[2] >> 1), r[1] - 1, 3, tier.W, P.ink);
         gem(s, r[0] + (r[2] >> 1), r[1] + r[3], 3, tier.W, P.ink);
      }

      return inner;
   }

   private static int needMark(CloverTexelSurface s, int x, int y, GrimoireRevealPaint.Need need, StatSheetPaint.Pal P, int room) {
      UnlockBarPaint.checkbox(s, x, y, need.done(), P);
      return 11 + s.type(need.text(), x + 11, y + 1, type(need.done() ? P.textDim : P.bright).shadow(P.ink).maxWidth(room - 11));
   }

   private static int needsWidth(GrimoireRevealPaint.Move move) {
      if (move.locked && move.needs != null) {
         int w = 7 * (move.needs.size() - 1);

         for (GrimoireRevealPaint.Need n : move.needs) {
            w += 11 + CloverTexelSurface.measure(n.text(), "text", null, 1);
         }

         return w;
      } else {
         return 0;
      }
   }

   private static void spellRow(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      GrimoireRevealPaint.Move move,
      GrimoireRevealPaint.Book book,
      StatSheetPaint.Pal P,
      GrimoireRevealPaint.Text text,
      boolean fresh
   ) {
      int[] A = book.tones;
      CloverUiThemes.Tones D = P.goldDim;
      boolean locked = move.locked;
      GrimoirePanelPieces.pageSlot(
         s,
         x,
         y,
         P,
         fresh ? StatSheetPaint.tones(A[2], A[3], A[5]) : (locked ? StatSheetPaint.tones(D.d(), D.d(), D.b()) : P.gold),
         A,
         move.icon,
         book.element,
         locked
      );
      int tx = x + 30;
      int tw = w - 30;
      String name = move.name.toUpperCase(Locale.ROOT);
      CloverTexelSurface.Text ink = type(locked ? P.textMute : CloverTexelSurface.mix(book.glow.l(), P.bright, 0.5)).shadow(P.ink).maxWidth(tw);
      if (!locked) {
         List<String> lines = StatSheetPaint.wrapWords(name, "text", tw, null);
         int n = Math.min(2, lines.size());

         for (int k = 0; k < n; k++) {
            s.type(lines.get(k), tx, y + (n == 1 ? 8 : 2 + k * 11), ink);
         }
      } else {
         s.type(name, tx, y + 2, ink);
         if (move.needs == null) {
            s.type(text.locked, tx, y + 13, ink.colour(P.seal.l()));
         } else {
            int nx = tx;

            for (GrimoireRevealPaint.Need need : move.needs) {
               nx += needMark(s, nx, y + 12, need, P, tx + tw - nx) + 7;
            }
         }
      }
   }

   private static boolean wipe(CloverTexelSurface s, double k, int x, int y, int w, int h, GrimoireRevealPaint.From from) {
      int ww = GrimoireRevealFx.round(w * k);
      switch (from) {
         case MID:
            s.setClip(x + (w - ww >> 1), y, ww, h);
            break;
         case LEFT:
            s.setClip(x, y, ww, h);
            break;
         case RIGHT:
            s.setClip(x + w - ww, y, ww, h);
            break;
         case TOP:
            s.setClip(x, y, w, GrimoireRevealFx.round(h * k));
      }

      return k > 0.0;
   }

   private static boolean wipe(CloverTexelSurface s, double k, int[] r, GrimoireRevealPaint.From from) {
      return wipe(s, GrimoireRevealFx.easeOut(k), r[0] - 2, r[1] - 2, r[2] + 8, r[3] + 8, from);
   }

   private static double at(double t, boolean motion, double when, double len) {
      return motion ? GrimoireRevealFx.clamp((t - when) / len) : (t >= when ? 1.0 : 0.0);
   }

   private static void ui(
      CloverTexelSurface s,
      GrimoireRevealPaint.Book book,
      StatSheetPaint.Pal P,
      GrimoireRevealPaint.Text text,
      GrimoireRevealPaint.Layout L,
      GrimoireRevealPaint.Plan pl,
      GrimoireRevealPaint.Options o
   ) {
      double t = o.t;
      boolean motion = !o.reduced;
      CloverUiThemes.Tones G = book.glow;
      boolean rare = book.leaves > 3;
      int[] f = L.frame;
      if (rare && wipe(s, GrimoireRevealFx.easeOut(at(t, motion, pl.burst, 0.5)), f[0] - 8, f[1] - 8, f[2] + 16, f[3] + 16, GrimoireRevealPaint.From.MID)) {
         tierFrame(s, f, book.leaves, P.ink);
      }

      int[] plate = null;
      if (wipe(s, at(t, motion, 0.3, 0.4), L.ox, L.title - 2, 760, 36, GrimoireRevealPaint.From.MID)) {
         plate = StatSheetPaint.plate(s, L.cx, L.title, text.title, P, 0, 2, 16);
      }

      if (rare && plate != null && wipe(s, GrimoireRevealFx.easeOut(at(t, motion, pl.burst, 0.4)), L.ox, L.title - 16, 760, 64, GrimoireRevealPaint.From.MID)) {
         wings(s, L.cx, L.title + 15, (plate[2] >> 1) + 5, book.leaves == 5, P.ink, 2);
      }

      if (wipe(s, GrimoireRevealFx.easeOut(at(t, motion, pl.name, 0.35)), L.ox, L.banner - 2, 760, 48, GrimoireRevealPaint.From.MID)) {
         RaceRollPaint.banner(s, L.cx, L.banner, book.magic.toUpperCase(Locale.ROOT), P, 3, 20);
      }

      String cover = book.leaves == 5 ? text.five : text.four;
      if (wipe(s, GrimoireRevealFx.easeOut(at(t, motion, pl.name + (motion ? 0.3 : 0.0), 0.3)), L.ox, L.ribbon, 760, 21, GrimoireRevealPaint.From.MID)) {
         tierRibbon(s, L.cx, L.ribbon, book, rare ? cover : "", text.rank.apply(book.rarity()), P.ink);
      }

      int value = CloverTexelSurface.mix(G.l(), P.bright, 0.35);
      CloverTexelSurface.Text big = CloverTexelSurface.Text.of("display").colour(value).shadow(P.ink).align(CloverTexelSurface.Align.CENTRE);
      if (wipe(s, at(t, motion, pl.left, 0.3), L.left, GrimoireRevealPaint.From.RIGHT)) {
         int[] inner = sidePanel(s, L.left, P, book);
         int ix = inner[0];
         int iw = inner[2];
         int mx = ix + (iw >> 1);
         int y = inner[1] + 12;
         if (book.clover) {
            StatSheetPaint.rule(s, ix + 8, y, iw - 16, text.clover, P, null, null);
            int my = y + 44;
            double pop = at(t, motion, pl.left + 0.25, rare ? 0.8 : 0.6);
            if (rare) {
               GrimoireRevealFx.bloom(s, mx, my, 58.0, 46.0, G.b(), 0.5 * pop);
            }

            StatSheetPaint.medallion(s, mx, my, 30, P, book.enamel != null ? book.enamel : P.medal);
            clover(
               s,
               mx,
               my - (book.leaves < 5 ? 3 : 0),
               book.leaves,
               20,
               book.cloverTones != null ? book.cloverTones : new GrimoireRevealPaint.CloverTones(P.ink, P.gold.d(), P.gold.b(), P.gold.l(), P.gold.hOrL()),
               rare && !(pop >= 0.8) ? Math.min(book.leaves - 1, (int)Math.floor(pop / 0.6 * (book.leaves - 1))) : book.leaves
            );
            if (rare && motion && pop > 0.0 && pop < 1.0) {
               StatSheetPaint.glowRing(s, mx, my, 30, P, pop, G);
            }

            s.type(text.leaf(book.leaves), mx, y + 84, big.scale(2).colour(rare ? tier(book.leaves).T.l() : P.bright));
            y += 124;
         }

         StatSheetPaint.rule(s, ix + 8, y, iw - 16, text.chance, P, null, null);
         s.type(chanceText(o.chance), mx, y + 16, big.scale(3));
      }

      if (wipe(s, at(t, motion, pl.right, 0.3), L.right, GrimoireRevealPaint.From.LEFT)) {
         int[] inner = sidePanel(s, L.right, P, book);
         int ix = inner[0];
         int iw = inner[2];
         int y = inner[1] + 12;
         StatSheetPaint.rule(s, ix + 8, y, iw - 16, text.spells, P, null, null);
         y += 12;

         for (int i = 0; i < book.rows(); i++) {
            boolean mode = i == book.spells.size();
            double since = motion ? t - (pl.row0 + i * pl.rowGap) : 1.0;
            if (mode && since >= 0.0) {
               StatSheetPaint.rule(s, ix + 8, y + 6, iw - 16, text.mode, P, null, null);
               y += 18;
            }

            if (since >= 0.0) {
               spellRow(s, ix + 8, y, iw - 16, mode ? book.mode : book.spells.get(i), book, P, text, since < 0.16);
            }

            y += 26;
         }
      }

      if (wipe(s, at(t, motion, pl.foot, 0.3), L.foot, GrimoireRevealPaint.From.TOP)) {
         int[] q = L.button;
         int mx = L.foot[0] + (L.foot[2] >> 1);
         sidePanel(s, L.foot, P, book);
         GrimoirePanelPieces.hintRow(
            s,
            mx,
            L.foot[1] + 11,
            List.of(
               new GrimoirePanelPieces.Part(text.hintBefore, false),
               new GrimoirePanelPieces.Part(o.key, true),
               new GrimoirePanelPieces.Part(text.hintAfter, false)
            ),
            P,
            P.text,
            true
         );
         StatSheetPaint.button(s, q[0], q[1], q[2], q[3], P, o.hover ? "primaryHover" : "primary", text.close, "text");
         GrimoirePanelPieces.hintRow(
            s, mx, L.foot[1] + 60, text.closeKeys.stream().map(key -> new GrimoirePanelPieces.Part(key, true)).toList(), P, P.textDim, true
         );
      }

      if (wipe(s, at(t, motion, pl.foot, 0.3), L.role, GrimoireRevealPaint.From.TOP)) {
         int[] in = sidePanel(s, L.role, P, book);
         int cw = in[2] - 16;
         GrimoireRoleEmblems.paint(
            s,
            book.id,
            in[0] + 8,
            in[1] + (in[3] - GrimoireRoleEmblems.size(book.id, GrimoireRoleEmblems.Form.FULL, cw)[1] >> 1),
            P,
            book.glow,
            GrimoireRoleEmblems.Form.FULL,
            cw
         );
      }

      s.clearClip();
      if (motion && t > pl.dim && t < pl.foot) {
         s.type(text.skip, L.cx, rare ? f[1] + f[3] - 18 : s.h - 16, type(P.textDim).shadow(P.ink).align(CloverTexelSurface.Align.CENTRE));
      }
   }

   public record Book(
      String id,
      String magic,
      int leaves,
      boolean clover,
      String element,
      CloverUiThemes.Tones glow,
      int[] tones,
      @Nullable Integer enamel,
      @Nullable GrimoireRevealPaint.CloverTones cloverTones,
      double chance,
      List<GrimoireRevealPaint.Move> spells,
      @Nullable GrimoireRevealPaint.Move mode
   ) {
      public String rarity() {
         return GrimoireBagData.rarity(this.id);
      }

      int order() {
         return GrimoirePoolRules.RARITIES.indexOf(this.rarity());
      }

      int rows() {
         return this.spells.size() + (this.mode != null ? 1 : 0);
      }
   }

   public record CloverTones(int o, int d, int b, int l, int h) {
   }

   private record Cover(int w, int h, int[] px) {
   }

   private static enum From {
      MID,
      LEFT,
      RIGHT,
      TOP;
   }

   public static final class Layers {
      public static final int VIGNETTE = 1;
      public static final int STAGE = 2;
      public static final int UI = 4;
      public final CloverTexelSurface vignette;
      public final CloverTexelSurface ui;
      public CloverTexelSurface stage;
      public int x;
      public int y;
      private final CloverTexelSurface window;
      @Nullable
      private GrimoireRevealPaint.Layers.VignetteKey vignetteKey;
      @Nullable
      private GrimoireRevealPaint.Layers.StageKey stageKey;
      @Nullable
      private GrimoireRevealPaint.Layers.UiKey uiKey;

      public Layers(int cols, int rows) {
         this.vignette = new CloverTexelSurface(cols, rows);
         this.ui = new CloverTexelSurface(cols, rows);
         this.window = new CloverTexelSurface(cols, rows);
         this.stage = this.window;
      }

      public boolean full() {
         return this.stage == this.window;
      }

      public int update(GrimoireRevealPaint.Book b, StatSheetPaint.Pal P, GrimoireRevealPaint.Text text, GrimoireRevealPaint.Options o) {
         GrimoireRevealPaint.Layout L = GrimoireRevealPaint.layout(this.window.w, this.window.h, b);
         GrimoireRevealPaint.Plan pl = GrimoireRevealPaint.plan(b, o.reduced);
         int step = GrimoireRevealPaint.vignetteStep(pl, o);
         double cover = GrimoireRevealPaint.cover(o);
         int[] dim = GrimoireRevealPaint.vignette(this.window.w, this.window.h, b, step);
         int changed = 0;
         GrimoireRevealPaint.Layers.VignetteKey v = new GrimoireRevealPaint.Layers.VignetteKey(b, step, cover);
         if (!v.equals(this.vignetteKey)) {
            this.vignetteKey = v;
            System.arraycopy(dim, 0, this.vignette.data, 0, dim.length);
            HudVitalsPaint.ditherOut(this.vignette, cover);
            changed |= 1;
         }

         GrimoireRevealPaint.Layers.StageKey st = new GrimoireRevealPaint.Layers.StageKey(b, o.reduced ? Math.min(o.t, pl.dim) : o.t, o.reduced, cover);
         if (!st.equals(this.stageKey)) {
            this.stageKey = st;
            this.paintStage(b, P, L, pl, o, dim, cover);
            changed |= 2;
         }

         GrimoireRevealPaint.Layers.UiKey u = new GrimoireRevealPaint.Layers.UiKey(b, text, Math.min(o.t, pl.done), o.key, o.chance, o.hover, o.reduced, cover);
         if (!u.equals(this.uiKey)) {
            this.uiKey = u;
            Arrays.fill(this.ui.data, 0);
            GrimoireRevealPaint.ui(this.ui, b, P, text, L, pl, o);
            HudVitalsPaint.ditherOut(this.ui, cover);
            changed |= 4;
         }

         return changed;
      }

      private void paintStage(
         GrimoireRevealPaint.Book b,
         StatSheetPaint.Pal P,
         GrimoireRevealPaint.Layout L,
         GrimoireRevealPaint.Plan pl,
         GrimoireRevealPaint.Options o,
         int[] dim,
         double cover
      ) {
         int[] r = stageRect(this.window.w, this.window.h, b, L, pl, o);

         for (int j = r[1]; j < r[1] + r[3]; j++) {
            System.arraycopy(dim, j * this.window.w + r[0], this.window.data, j * this.window.w + r[0], r[2]);
         }

         this.window.setClip(r[0], r[1], r[2], r[3]);
         GrimoireRevealPaint.stage(this.window, b, P, L, pl, o);
         this.window.clearClip();
         HudVitalsPaint.ditherOut(this.window, cover);
         this.x = r[0];
         this.y = r[1];
         if (r[2] == this.window.w && r[3] == this.window.h) {
            this.stage = this.window;
         } else {
            if (this.full() || this.stage.w != r[2] || this.stage.h != r[3]) {
               this.stage = new CloverTexelSurface(r[2], r[3]);
            }

            for (int j = 0; j < r[3]; j++) {
               System.arraycopy(this.window.data, (r[1] + j) * this.window.w + r[0], this.stage.data, j * r[2], r[2]);
            }
         }
      }

      private static int[] stageRect(
         int cols, int rows, GrimoireRevealPaint.Book b, GrimoireRevealPaint.Layout L, GrimoireRevealPaint.Plan pl, GrimoireRevealPaint.Options o
      ) {
         if (!b.element.equals("chain") && (o.reduced ? o.t >= pl.burst : o.t >= pl.burst + 2.3)) {
            int x0 = Math.max(0, L.cx - 216);
            int y0 = b.leaves == 4 ? 0 : Math.max(0, L.cy - 290);
            return new int[]{x0, y0, Math.min(cols, L.cx + 217) - x0, Math.min(rows, L.cy + 219) - y0};
         } else {
            return new int[]{0, 0, cols, rows};
         }
      }

      private record StageKey(GrimoireRevealPaint.Book book, double t, boolean reduced, double cover) {
      }

      private record UiKey(
         GrimoireRevealPaint.Book book, GrimoireRevealPaint.Text text, double t, String key, double chance, boolean hover, boolean reduced, double cover
      ) {
      }

      private record VignetteKey(GrimoireRevealPaint.Book book, int step, double cover) {
      }
   }

   public record Layout(
      int ox, int oy, int cx, int cy, int[] book, int[] left, int[] right, int title, int banner, int[] foot, int[] button, int ribbon, int[] frame, int[] role
   ) {
   }

   public record Move(String icon, String name, boolean locked, @Nullable List<GrimoireRevealPaint.Need> needs) {
      public Move(String icon, String name, boolean locked) {
         this(icon, name, locked, null);
      }
   }

   public record Need(boolean done, String text) {
   }

   public record Options(double t, double out, String key, double chance, boolean hover, boolean reduced) {
   }

   public record Plan(
      double dim,
      double drop,
      double burst,
      @Nullable Double snuff,
      double name,
      double left,
      double right,
      double row0,
      double rowGap,
      double foot,
      double done
   ) {
   }

   public record Text(
      String title,
      String clover,
      String leaf3,
      String leaf4,
      String leaf5,
      String chance,
      String spells,
      String mode,
      String locked,
      String hintBefore,
      String hintAfter,
      String close,
      List<String> closeKeys,
      String skip,
      String four,
      String five,
      Function<String, String> rank
   ) {
      String leaf(int leaves) {
         return leaves == 5 ? this.leaf5 : (leaves == 4 ? this.leaf4 : this.leaf3);
      }
   }

   private record Tier(CloverUiThemes.Tones T, CloverUiThemes.Tones M, CloverUiThemes.Tones W, int flash) {
   }

   private record Vignette(int w, int h, String book, int step, int[] px) {
   }
}

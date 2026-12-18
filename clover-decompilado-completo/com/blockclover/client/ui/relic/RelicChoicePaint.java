package com.blockclover.client.ui.relic;

import com.blockclover.appearance.CloverPng;
import com.blockclover.client.relic.RelicChoiceRules;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.RelicPaint;
import com.blockclover.client.ui.paint.ScrollIconArt;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.skilltree.SkillTreePaint;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class RelicChoicePaint {
   public static final int W = 840;
   public static final int H = 472;
   public static final int CARD_W = 250;
   public static final int CARD_H = 338;
   public static final int CARD_Y = 44;
   public static final int CARD_GAP = 12;
   public static final int FOOT_Y = 386;
   public static final int SCARD_W = 150;
   public static final int SCARD_H = 184;
   private static final int[] SBOX = new int[]{157, 70, 526, 332};
   private static final int[] GBOX = new int[]{100, 76, 640, 320};
   public static final CloverUiThemes.Tones TOME_LIGHT = new CloverUiThemes.Tones(6958092, 14254635, 16758344, 16767370);
   private static final Map<String, CloverUiThemes.Tones> TINTS = Map.of(
      "tome_reversal",
      new CloverUiThemes.Tones(2899287, 6258600, 10469344, 14478587),
      "tome_confinement",
      new CloverUiThemes.Tones(4862995, 10120230, 13802564, 15913612),
      "tome_binding",
      new CloverUiThemes.Tones(4528663, 9187881, 12868168, 15771792)
   );
   private static final CloverUiThemes.Tones STONE = new CloverUiThemes.Tones(2565151, 4275253, 5919561, 7695454);
   private static final int SIGN_PAPER = 15127454;
   private static final int D_D = 7824444;
   private static final int D_B = 10783836;
   private static final int D_L = 12429432;
   private static final int D_STAIN = 8546362;
   private static final int D_INK = 2760727;
   private static final int D_INKDIM = 4864546;
   private static final int[] ROD = new int[]{3023384, 4995624, 7099448};
   @Nullable
   private static StatSheetPaint.Pal plain;
   private static final String[] LOCK = new String[]{".ddddd.", ".d...d.", ".d...d.", "ggggggg", "glllllg", "gllollg", "glllllg", "ddddddd"};
   private static final String[] PIP = new String[]{
      "....o....", "...ogo...", "..oglgo..", ".oglttgo.", "ogltttbgo", ".ogttbgo.", "..ogbgo..", "...ogo...", "....o...."
   };
   private static final int PIP_STEP = 16;
   private static final Map<String, int[]> ICON_SRC = new HashMap<>();
   private static final Map<String, int[]> ICON_FIT = new HashMap<>();
   private static final int WORDS_H = 185;
   private static final int PAD = 10;
   private static final Map<String, CloverTexelSurface> FRAMES = new HashMap<>();

   private RelicChoicePaint() {
   }

   public static CloverUiThemes.Tones tonesOf(String tomeId) {
      return TINTS.getOrDefault(tomeId, TINTS.get("tome_confinement"));
   }

   private static StatSheetPaint.Pal plain() {
      if (plain == null) {
         JsonObject j = CloverUiThemes.grimoire().json().deepCopy();
         j.addProperty("touches", false);
         plain = new StatSheetPaint.Pal(new CloverUiThemes.Palette(j));
      }

      return plain;
   }

   private static int seedOf(String id) {
      int h = 7;

      for (int i = 0; i < id.length(); i++) {
         h = h * 31 + id.charAt(i);
      }

      return (int)((h & 4294967295L) % 9973L);
   }

   private static int type(CloverTexelSurface s, String text, double x, int y, CloverTexelSurface.Text o) {
      return StatSheetPaint.type(s, text, x, y, o);
   }

   private static CloverTexelSurface.Text txt(int colour, StatSheetPaint.Pal P) {
      return CloverTexelSurface.Text.of("text").colour(colour).shadow(P.textShadow);
   }

   private static List<String> lines(String words, String face, int width) {
      return StatSheetPaint.wrapWords(words, face, width, face.equals("micro") ? 1 : null);
   }

   public static String numeral(StatSheetLayout.Lang L, int n) {
      return L.tr("blockclover.relic.tier." + n);
   }

   public static void lockMark(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P) {
      s.sprite(x, y, LOCK, Map.of('o', P.ink, 'g', P.gold.b(), 'l', P.gold.l(), 'd', P.gold.d()));
   }

   public static List<int[]> tierPips(
      CloverTexelSurface s, int x, int y, int tier, int maxTier, StatSheetPaint.Pal P, CloverUiThemes.Tones tint, int hover, StatSheetLayout.Lang L
   ) {
      List<int[]> boxes = new ArrayList<>();

      for (int i = 0; i < maxTier; i++) {
         int px = x + i * 16;
         boolean on = i < tier;
         s.sprite(
            px,
            y,
            PIP,
            on
               ? Map.of('o', P.ink, 'g', P.gold.l(), 'l', P.gold.hOrL(), 't', tint.l(), 'b', tint.b())
               : Map.of('o', i == hover ? P.gold.b() : P.goldDim.b(), 'g', P.well, 'l', P.well, 't', P.well, 'b', P.well)
         );
         if (!on) {
            s.px(px + 4, y + 3, P.goldDim.l());
            s.px(px + 4, y + 4, P.goldDim.l());
            s.px(px + 3, y + 5, P.goldDim.l());
            s.px(px + 4, y + 5, P.goldDim.l());
            s.px(px + 5, y + 5, P.goldDim.l());
         }

         type(
            s,
            numeral(L, i + 1),
            px + 5,
            y + 11,
            CloverTexelSurface.Text.of("micro").colour(on ? P.gold.hOrL() : P.textMute).align(CloverTexelSurface.Align.CENTRE)
         );
         boxes.add(new int[]{px - 3, y - 2, 16, 20});
      }

      return boxes;
   }

   public static int tierPipsWidth(int maxTier) {
      return (maxTier - 1) * 16 + 9;
   }

   public static void relicGlow(CloverTexelSurface s, int cx, int cy, int rx, int ry, CloverUiThemes.Tones tint, double k) {
      if (!(k <= 0.0)) {
         for (int j = -ry; j <= ry; j++) {
            for (int i = -rx; i <= rx; i++) {
               double d = StatSheetPaint.hypot((double)i / rx, (double)j / ry);
               if (!(d >= 1.0)) {
                  double a = (1.0 - d) * (1.0 - d) * Math.min(1.6, k) * 0.6;
                  s.blend(cx + i, cy + j, CloverTexelSurface.mix(tint.b(), tint.l(), Math.max(0.0, 1.0 - d * 2.2)), Math.min(0.85, a));
               }
            }
         }
      }
   }

   public static void motes(CloverTexelSurface s, int x, int y, int w, int h, CloverUiThemes.Tones tint, double t, int count, int seed, double k) {
      for (int i = 0; i < count; i++) {
         double ph = CloverTexelSurface.hash01(i, seed, 3);
         double speed = 4.0 + CloverTexelSurface.hash01(i, seed, 5) * 4.0;
         double up = (t * speed + ph * h) % h;
         double a = Math.sin(Math.PI * up / h) * k;
         if (!(a < 0.3)) {
            int mx = x + (int)Math.floor(CloverTexelSurface.hash01(i, seed, 9) * w) + (int)Math.round(Math.sin(t * 0.6 + ph * 6.3) * 2.0);
            s.blend(mx, y + h - 1 - (int)Math.floor(up), a > 0.75 ? tint.hOrL() : tint.l(), Math.min(1.0, a));
         }
      }
   }

   public static void lectern(CloverTexelSurface s, int cx, int y, int h, StatSheetPaint.Pal P, @Nullable CloverUiThemes.Tones tint, double lit) {
      int HALF = 42;
      int BACK = 22;
      int LIP = 11;
      int NECK = 17;
      int SHAFT = 23;

      for (int j = -23; j < h; j++) {
         int half = j < 17 ? 42 : (j < 23 ? 38 - (j - 17) * 5 : 11);

         for (int i = -half; i <= half; i++) {
            boolean edge = i == -half || i == half || j == -23 || j == 16 && Math.abs(i) > 38;
            int c;
            if (j < 11) {
               c = j > -11 ? STONE.l() : CloverTexelSurface.mix(STONE.b(), STONE.l(), 0.5);
               if (tint != null && lit > 0.0) {
                  c = CloverTexelSurface.mix(c, tint.l(), Math.min(0.45, lit * 0.4) * (1.0 - Math.abs(i) / 42.0 * 0.7));
               }
            } else {
               c = j == 11 ? STONE.hOrL() : (i < -half + 3 ? STONE.l() : (i > half - 4 ? STONE.d() : STONE.b()));
            }

            if (CloverTexelSurface.hash01(cx + i, y + j, 77) < 0.12) {
               c = CloverTexelSurface.shade(c, -0.18);
            }

            if (j >= 23 && Math.abs(i) == 4) {
               c = STONE.d();
            }

            s.px(cx + i, y + j, edge ? P.ink : c);
         }
      }
   }

   @Nullable
   private static int[] iconSource(String tomeId) {
      return ICON_SRC.computeIfAbsent(tomeId, id -> {
         String path = "/assets/blockclover/relic/covers/icon_" + id.replaceFirst("^tome_", "") + ".png";

         try {
            int[] var12;
            try (InputStream in = RelicChoicePaint.class.getResourceAsStream(path)) {
               if (in == null) {
                  return null;
               }

               CloverPng.Image img = CloverPng.decode(in.readAllBytes());
               int n = img.width() * img.height();
               int[] px = new int[n + 2];

               for (int i = 0; i < n; i++) {
                  int c = img.argb()[i];
                  px[i] = c >>> 24 < 128 ? 0 : 0xFF000000 | c & 16777215;
               }

               px[n] = img.width();
               px[n + 1] = img.height();
               var12 = px;
            }

            return var12;
         } catch (IOException var10) {
            return null;
         }
      });
   }

   @Nullable
   private static int[] fitIcon(String id, int w, int h) {
      String key = id + " " + w + " " + h;
      if (ICON_FIT.containsKey(key)) {
         return ICON_FIT.get(key);
      } else {
         int[] src = iconSource(id);
         if (src == null) {
            return null;
         } else {
            int sw = src[src.length - 2];
            int sh = src[src.length - 1];
            int x0 = sw;
            int y0 = sh;
            int x1 = -1;
            int y1 = -1;

            for (int j = 0; j < sh; j++) {
               for (int i = 0; i < sw; i++) {
                  if (src[j * sw + i] != 0) {
                     x0 = Math.min(x0, i);
                     x1 = Math.max(x1, i);
                     y0 = Math.min(y0, j);
                     y1 = Math.max(y1, j);
                  }
               }
            }

            double k = Math.max((double)(x1 - x0 + 1) / w, (double)(y1 - y0 + 1) / h);
            int ow = (int)Math.round((x1 - x0 + 1) / k);
            int oh = (int)Math.round((y1 - y0 + 1) / k);
            int[] out = new int[2 + ow * oh];
            out[0] = ow;
            out[1] = oh;
            Arrays.fill(out, 2, out.length, -1);

            for (int j = 0; j < oh; j++) {
               for (int ix = 0; ix < ow; ix++) {
                  int v0 = (int)Math.floor(y0 + j * k);
                  int v1 = Math.max(v0 + 1, (int)Math.floor(y0 + (j + 1) * k));
                  int u0 = (int)Math.floor(x0 + ix * k);
                  int u1 = Math.max(u0 + 1, (int)Math.floor(x0 + (ix + 1) * k));
                  double r = 0.0;
                  double g = 0.0;
                  double b = 0.0;
                  double sum = 0.0;
                  int n = 0;
                  int all = 0;

                  for (int v = v0; v < v1; v++) {
                     for (int u = u0; u < u1; u++) {
                        int c = u < sw && v < sh ? src[v * sw + u] : 0;
                        all++;
                        if (c != 0) {
                           int cr = c >> 16 & 0xFF;
                           int cg = c >> 8 & 0xFF;
                           int cb = c & 0xFF;
                           double wt = 0.03 + Math.pow((cr * 0.299 + cg * 0.587 + cb * 0.114) / 255.0, 2.0);
                           r += cr * wt;
                           g += cg * wt;
                           b += cb * wt;
                           sum += wt;
                           n++;
                        }
                     }
                  }

                  if (n * 2 >= all) {
                     double mr = r / sum;
                     double mg = g / sum;
                     double mb = b / sum;
                     double bd = Double.POSITIVE_INFINITY;
                     int best = 0;

                     for (int v = v0; v < v1; v++) {
                        for (int ux = u0; ux < u1; ux++) {
                           int c = ux < sw && v < sh ? src[v * sw + ux] : 0;
                           if (c != 0) {
                              double dr = (c >> 16 & 0xFF) - mr;
                              double dg = (c >> 8 & 0xFF) - mg;
                              double db = (c & 0xFF) - mb;
                              double d = dr * dr + dg * dg + db * db;
                              if (d < bd) {
                                 bd = d;
                                 best = c & 16777215;
                              }
                           }
                        }
                     }

                     out[2 + j * ow + ix] = best;
                  }
               }
            }

            ICON_FIT.put(key, out);
            return out;
         }
      }
   }

   public static void tomeIcon(CloverTexelSurface s, int x, int y, String tomeId, StatSheetPaint.Pal P, double lit, int div) {
      int w = 60 / div;
      int h = 84 / div;
      int[] icon = fitIcon(tomeId, w, h);
      if (icon != null) {
         int iw = icon[0];
         int ih = icon[1];
         int ox = x + (w - iw >> 1);
         int oy = y + (h - ih >> 1);

         for (int j = -1; j <= ih; j++) {
            for (int i = -1; i <= iw; i++) {
               int c = iconAt(icon, i, j);
               if (c >= 0) {
                  s.px(ox + i, oy + j, lit < 1.0 ? CloverTexelSurface.mix(P.ink, c, 0.25 + lit * 0.75) : c);
               } else if (iconAt(icon, i - 1, j) >= 0 || iconAt(icon, i + 1, j) >= 0 || iconAt(icon, i, j - 1) >= 0 || iconAt(icon, i, j + 1) >= 0) {
                  s.px(ox + i, oy + j, P.ink);
               }
            }
         }
      }
   }

   private static int iconAt(int[] icon, int i, int j) {
      return i >= 0 && j >= 0 && i < icon[0] && j < icon[1] ? icon[2 + j * icon[0] + i] : -1;
   }

   public static RelicChoicePaint.Card tomeCard(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      int h,
      RelicChoicePaint.TomeInfo tome,
      StatSheetPaint.Pal P,
      StatSheetLayout.Lang L,
      String state,
      double t,
      double reveal,
      @Nullable RelicChoicePaint.Own own,
      int pipHover,
      @Nullable List<RelicChoicePaint.TomeSlot> slots,
      int spinIndex
   ) {
      StatSheetPaint.Pal P0 = plain();
      CloverUiThemes.Tones T = tome.tint();
      CloverUiThemes.Tones light = TOME_LIGHT;
      String name = L.tr(tome.name());
      String vow = L.tr(tome.name() + ".vow");
      boolean on = state.equals("selected");
      CloverUiThemes.Tones lit = new CloverUiThemes.Tones(P.gold.b(), P.gold.l(), P.gold.hOrL(), P.gold.hOrL());
      StatSheetPaint.panel(s, x, y, w, h, P, "page", null, true, seedOf(tome.id()), 3, false, on ? lit : (state.equals("hover") ? P.gold : P.goldDim));
      CloverUiThemes.Tones fil = on ? new CloverUiThemes.Tones(P.gold.d(), lit.b(), lit.l(), lit.h()) : P.filigree;
      int[][] corners = new int[][]{{x, y}, {x + w - 1, y}, {x, y + h - 1}, {x + w - 1, y + h - 1}};
      String[] names = new String[]{"tl", "tr", "bl", "br"};

      for (int i = 0; i < 4; i++) {
         StatSheetPaint.cornerCap(s, corners[i][0], corners[i][1], names[i], P0, on ? 18 : 10, fil);
      }

      int ax = x + 8;
      int ay = y + 8;
      int aw = w - 16;
      int ah = h - 185;
      int mx = x + (w >> 1);
      double k = reveal * (on ? 1.3 : (state.equals("hover") ? 1.05 : 0.8)) * (1.0 + 0.06 * Math.sin(t * 0.9 + seedOf(tome.id())));
      int my = ay + (int)Math.round(ah * 0.44);
      int ly = my + 52;
      StatSheetPaint.well(s, ax, ay, aw, ah, P, CloverTexelSurface.shade(P.well, -0.25));
      if (on) {
         s.hline(ax + 1, ay + ah - 1, aw - 1, light.b());
         s.vline(ax + aw - 1, ay + 1, ah - 1, light.b());
         s.hline(ax, ay, aw, light.d());
         s.vline(ax, ay, ah, light.d());
      }

      s.setClip(ax + 1, ay + 1, aw - 2, ah - 2);
      relicGlow(s, mx, my, (int)Math.round(aw * 0.46), (int)Math.round(ah * 0.52), light, k * 0.8);
      lectern(s, mx, ly, ay + ah - ly, P, light, k);
      if (slots != null && reveal > 0.0) {
         slots.add(
            new RelicChoicePaint.TomeSlot(
               tome.id(),
               new int[]{ax + 1, ay + 1, aw - 2, ah - 2},
               mx,
               ly,
               true,
               (1.0 - reveal) * 8.0,
               k,
               0.2 + reveal,
               state.equals("dim"),
               tome.id(),
               spinIndex
            )
         );
      }

      motes(s, ax + 20, ay + 6, aw - 40, ah - 30, light, t, 9, seedOf(tome.id()), reveal * (on ? 1.0 : 0.7));
      s.clearClip();
      double words = Math.max(0.0, Math.min(1.0, reveal * 2.5 - 1.5));
      int tx = x + 10;
      int tw = w - 20;
      int yy = ay + ah + 9;
      type(
         s,
         name,
         mx,
         yy,
         CloverTexelSurface.Text.of("display")
            .colour(on ? P.bright : P.hi)
            .tracking(1)
            .align(CloverTexelSurface.Align.CENTRE)
            .shadow(P.textShadow)
            .maxWidth(tw)
      );
      yy += 15;

      for (String ln : lines("\"" + vow + "\"", "text", tw)) {
         type(s, ln, mx, yy, txt(T.l(), P).align(CloverTexelSurface.Align.CENTRE));
         yy += 10;
      }

      yy += 2;

      for (int i = 0; i < tw; i++) {
         if (CloverTexelSurface.hash01(tx + i, yy, 17) < 1.0 - Math.abs((double)i / tw - 0.5) * 1.7) {
            s.px(tx + i, yy, P.gold.d());
         }
      }

      s.sprite(mx - 2, yy - 2, new String[]{"..g..", ".ghg.", "ghhhg", ".ghg.", "..g.."}, Map.of('g', P.gold.b(), 'h', T.l()));
      yy += 7;

      for (String ln : lines(L.tr(tome.name() + ".does"), "text", tw)) {
         type(s, ln, tx, yy, txt(P.text, P));
         yy += 10;
      }

      yy += 5;
      StatSheetPaint.rule(s, tx, yy, tw, L.tr("blockclover.relic.card.fits"), P0, null, null, "micro");
      yy += 9;

      for (String ln : lines(L.tr(tome.name() + ".fits"), "text", tw)) {
         type(s, ln, tx, yy, txt(P.textDim, P));
         yy += 10;
      }

      yy += 3;
      List<String> fits = tome.fits();
      int[] cw = new int[fits.size()];
      String[] labels = new String[fits.size()];
      int total = 0;

      for (int ix = 0; ix < fits.size(); ix++) {
         labels[ix] = L.tr("relic.blockclover.grimoire." + fits.get(ix)).toUpperCase(Locale.ROOT);
         cw[ix] = Math.max(18, CloverTexelSurface.measure(labels[ix], "micro", 1, 1));
         total += cw[ix];
      }

      int gap = Math.max(4, Math.min(12, (int)Math.floor((double)(tw - total) / Math.max(1, fits.size() - 1))));
      int cx = mx - (int)Math.floor((total + gap * (fits.size() - 1)) / 2.0);

      for (int ix = 0; ix < fits.size(); ix++) {
         boolean mine = own != null && own.id().equals(fits.get(ix));
         int ixx = cx + (int)Math.floor((cw[ix] - 16) / 2.0);
         s.rect(ixx - 2, yy - 2, 20, 20, P.ink);
         s.rect(ixx - 1, yy - 1, 18, 18, mine ? P.gold.l() : P.goldDim.b());
         s.rect(ixx, yy, 16, 16, P.well);
         SkillTreePaint.paintEditionIcon(s, fits.get(ix), ixx, yy);
         if (mine) {
            int[][] br = new int[][]{{cx - 3, yy - 2, 1, 1}, {cx + cw[ix] + 2, yy - 2, -1, 1}, {cx - 3, yy + 25, 1, -1}, {cx + cw[ix] + 2, yy + 25, -1, -1}};

            for (int[] b : br) {
               for (int q = 0; q < 5; q++) {
                  s.px(b[0] + b[2] * q, b[1], P.gold.hOrL());
                  s.px(b[0], b[1] + b[3] * q, P.gold.hOrL());
               }
            }
         }

         type(
            s,
            labels[ix],
            cx + cw[ix] / 2.0,
            yy + 19,
            CloverTexelSurface.Text.of("micro").colour(mine ? P.bright : P.textMute).tracking(1).align(CloverTexelSurface.Align.CENTRE).shadow(P.textShadow)
         );
         cx += cw[ix] + gap;
      }

      yy += 31;
      if (own != null) {
         boolean fit = fits.contains(own.id());
         String weak = tome.weak().get(own.id());
         String line = fit
            ? L.tr("blockclover.relic.card.fits_yours", own.name())
            : (weak != null ? L.tr(weak) : L.tr("blockclover.relic.card.not_yours", own.name()));
         List<String> ll = lines(line, "text", tw - (fit ? 12 : 0));

         for (int ix = 0; ix < ll.size(); ix++) {
            int lw = CloverTexelSurface.measure(ll.get(ix), "text", null, 1);
            int lx = mx - (int)Math.floor(lw / 2.0) + (fit ? 6 : 0);
            if (fit && ix == 0) {
               StatSheetPaint.cloverBullet(s, lx - 11, yy + 1, P);
            }

            type(s, ll.get(ix), lx, yy + ix * 10, txt(fit ? P.up : P.textMute, P));
         }
      }

      int fy = y + h - 30;
      int pw = tierPipsWidth(tome.maxTier());

      for (int ix = 0; ix < tw; ix++) {
         if (CloverTexelSurface.hash01(tx + ix, fy - 5, 19) < 0.55) {
            s.px(tx + ix, fy - 5, P.goldDim.b());
         }
      }

      type(
         s,
         L.tr("blockclover.relic.card.tier", numeral(L, tome.tier()), numeral(L, tome.maxTier())),
         tx,
         fy + 3,
         CloverTexelSurface.Text.of("micro").colour(P.head).tracking(1).shadow(P.textShadow)
      );
      List<int[]> pips = tierPips(s, x + w - 10 - pw - 2, fy, tome.tier(), tome.maxTier(), P, T, pipHover, L);
      if (words < 1.0) {
         StatSheetPaint.shadeOver(s, x + 5, ay + ah + 3, w - 10, h - ah - 16, P.page.b(), (u, v) -> 1.0 - words, 23);
      }

      if (state.equals("dim")) {
         s.tint(x, y, w, h, P.ink, 0.55);
      }

      return new RelicChoicePaint.Card(new int[]{x, y, w, h}, new int[]{ax, ay, aw, ah}, pips);
   }

   public static void scrollCard(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      int h0,
      RelicChoicePaint.ScrollInfo scroll,
      StatSheetPaint.Pal P,
      StatSheetLayout.Lang L,
      boolean small,
      String state,
      int count
   ) {
      Map<Character, Integer> T = ScrollIconArt.tones(scroll.element());
      CloverUiThemes.Tones E = RelicPaint.element(scroll.element());
      int seed = seedOf(scroll.id());
      String name = L.tr(scroll.name());
      boolean on = state.equals("selected");
      int h = small ? 22 : h0;
      int rod = small ? 0 : 7;
      RelicChoicePaint.Shape sh = new RelicChoicePaint.Shape(w, h, rod, seed, small);
      if (on || state.equals("hover")) {
         relicGlow(s, x + (w >> 1), y + (h >> 1), (int)Math.floor(w * 0.72), (int)Math.floor(h * 0.62), E, on ? 0.9 : 0.4);
      }

      double[][] creases = small ? new double[0][] : new double[][]{{0.22, 0.13, seed}, {0.55, -0.09, seed + 1}, {0.8, 0.06, seed + 2}};
      double[][] stains = new double[4][];

      for (int n = 0; n < 4; n++) {
         stains[n] = new double[]{
            CloverTexelSurface.hash01(n, 1, seed + 20) * w,
            CloverTexelSurface.hash01(n, 2, seed + 20) * h,
            (small ? 5 : 9) + CloverTexelSurface.hash01(n, 3, seed + 20) * (small ? 5 : 12)
         };
      }

      for (int j = -1; j <= h; j++) {
         for (int i = -1; i <= w; i++) {
            int X = x + i;
            int Y = y + j;
            if (!sh.solid(i, j)) {
               if (sh.solid(i - 1, j) || sh.solid(i + 1, j) || sh.solid(i, j - 1) || sh.solid(i, j + 1)) {
                  s.px(X, Y, on ? P.gold.hOrL() : (state.equals("hover") ? P.gold.b() : P.ink));
               }
            } else {
               int c;
               if (sh.inRod(i, j)) {
                  int v = small ? i : (j < rod ? j : j - (h - rod));
                  c = v == 0 ? ROD[1] : (v <= 2 ? ROD[2] : (v <= 4 ? ROD[1] : ROD[0]));
                  if (!small && (i < 4 || i >= w - 4)) {
                     c = CloverTexelSurface.shade(c, -0.3);
                  }
               } else {
                  c = 10783836;
                  double f = CloverTexelSurface.hash01(X >> 1, Y, seed + 3);
                  double n = CloverTexelSurface.hash01(X, Y, seed + 4);
                  if (f < 0.1) {
                     c = 7824444;
                  } else if (f > 0.93) {
                     c = 12429432;
                  }

                  for (double[] st : stains) {
                     double d = StatSheetPaint.hypot(i - st[0], j - st[1]) / st[2];
                     if (d < 1.0 && n < (1.0 - d) * 0.75) {
                        c = 8546362;
                     }
                  }

                  for (double[] cr : creases) {
                     int cy = (int)Math.round(h * cr[0] + (i - w / 2.0) * cr[1] + (CloverTexelSurface.hash01(i >> 3, (int)cr[2], 1) < 0.3 ? 1 : 0));
                     if (j == cy) {
                        c = CloverTexelSurface.mix(c, 7824444, 0.75);
                     } else if (j == cy + 1) {
                        c = CloverTexelSurface.mix(c, 12429432, 0.6);
                     }
                  }

                  int edge = Math.min(i - (small ? 5 : sh.eat(j, 1)), w - sh.eat(j, 2) - 1 - i);
                  if (edge < 5 && n < (5 - edge) / 7.0) {
                     c = CloverTexelSurface.mix(c, 7824444, 0.7);
                  }

                  if (!small && (j < rod + 2 || j >= h - rod - 2) && n < 0.6) {
                     c = CloverTexelSurface.mix(c, 7824444, 0.6);
                  }
               }

               s.px(X, Y, c);
            }
         }
      }

      String countWords = L.tr("blockclover.relic.card.carried", count);
      if (small) {
         seal(s, x + 15, y + 11, 6, 1, 1, scroll, T, seed);
         String cnt = L.tr("blockclover.relic.card.count", count);
         int cw = CloverTexelSurface.measure(cnt, "text", null, 1);
         type(s, name, x + 28, y + 7, CloverTexelSurface.Text.of("text").colour(2760727).maxWidth(w - 28 - cw - 12));
         type(s, cnt, x + w - 7, y + 7, CloverTexelSurface.Text.of("text").colour(count > 0 ? 2760727 : 4864546).align(CloverTexelSurface.Align.RIGHT));
      } else {
         int mx = x + (w >> 1);
         int tw = w - 24;
         seal(s, mx, y + rod + 16, 12, 2, 2, scroll, T, seed);
         int yy = y + rod + 32;

         for (String ln : lines(name, "text", tw)) {
            type(s, ln, mx, yy, CloverTexelSurface.Text.of("text").colour(2760727).align(CloverTexelSurface.Align.CENTRE));
            yy += 10;
         }

         yy++;
         String el = L.tr("relic.blockclover.element." + scroll.element());
         String role = scroll.role().isEmpty() ? el : L.tr("blockclover.relic.card.element_role", el, L.tr("relic.blockclover.role." + scroll.role()));
         type(
            s,
            role,
            mx,
            yy,
            CloverTexelSurface.Text.of("micro").colour(CloverTexelSurface.mix(2760727, E.d(), 0.28)).tracking(1).align(CloverTexelSurface.Align.CENTRE)
         );
         yy += 11;

         for (String ln : lines(L.tr(scroll.name() + ".does"), "text", tw)) {
            type(s, ln, x + 12, yy, CloverTexelSurface.Text.of("text").colour(2760727));
            yy += 10;
         }

         int by = y + h - rod - 14;
         int script = CloverTexelSurface.mix(4864546, E.d(), 0.45);

         for (int ry = yy + 5; ry + 5 < by - 4; ry += 8) {
            for (int g = 0; g < (tw - 4) / 5; g++) {
               if (!(CloverTexelSurface.hash01(g, ry, seed + 32) < 0.14)) {
                  for (int j = 0; j < 5; j++) {
                     if (CloverTexelSurface.hash01(g, j + ry, seed + 30) < 0.5) {
                        s.blend(x + 14 + g * 5 + (CloverTexelSurface.hash01(g, j + ry, seed + 31) < 0.5 ? 0 : 1), ry + j, script, 0.62);
                     }
                  }
               }
            }
         }

         for (int ix = 0; ix < tw; ix++) {
            if (CloverTexelSurface.hash01(x + 12 + ix, by - 3, seed + 33) < 0.6) {
               s.blend(x + 12 + ix, by - 3, 4864546, 0.6);
            }
         }

         type(s, countWords, mx, by + 1, CloverTexelSurface.Text.of("micro").colour(2760727).tracking(1).align(CloverTexelSurface.Align.CENTRE));
      }

      if (state.equals("dim")) {
         for (int jx = 0; jx < h; jx++) {
            for (int ixx = 0; ixx < w; ixx++) {
               if (sh.solid(ixx, jx)) {
                  s.blend(x + ixx, y + jx, P.ink, 0.55);
               }
            }
         }
      }
   }

   private static void seal(
      CloverTexelSurface s, int cx, int cy, int r, int rim, int scale, RelicChoicePaint.ScrollInfo scroll, Map<Character, Integer> T, int seed
   ) {
      int face = r - rim - (rim > 1 ? 1 : 0);

      for (int j = -r - 1; j <= r + 1; j++) {
         for (int i = -r - 1; i <= r + 1; i++) {
            double d = StatSheetPaint.hypot(i + 0.5, j + 0.5);
            double wob = r + (CloverTexelSurface.hash01((int)Math.round(Math.atan2(j, i) * 3.0), 1, seed) < 0.4 ? 0.6 : 0.0);
            if (!(d > wob + 1.0)) {
               s.px(
                  cx + i,
                  cy + j,
                  d > wob ? 2760727 : (d > r - rim ? i + j < 0 ? T.get('l') : (d > r - 1 ? T.get('d') : T.get('b')) : (d > face ? T.get('d') : 15127454))
               );
            }
         }
      }

      String[] sign = ScrollIconArt.signBox(scroll.id());
      if (sign != null) {
         int ox = cx - (sign[0].length() * scale >> 1);
         int oy = cy - (sign.length * scale >> 1);

         for (int j = 0; j < sign.length; j++) {
            for (int ix = 0; ix < sign[j].length(); ix++) {
               Integer c = T.get(sign[j].charAt(ix));
               if (c != null) {
                  s.rect(ox + ix * scale, oy + j * scale, scale, scale, c);
               }
            }
         }
      }
   }

   public static void cooldownRing(
      CloverTexelSurface s, int cx, int cy, int r, double left, StatSheetPaint.Pal P, CloverUiThemes.Tones tones, @Nullable String label
   ) {
      cooldownRing(s, cx, cy, r, left, P, tones, label, false);
   }

   private static void cooldownRing(
      CloverTexelSurface s, int cx, int cy, int r, double left, StatSheetPaint.Pal P, CloverUiThemes.Tones tones, @Nullable String label, boolean held
   ) {
      boolean ready = !held && left <= 0.0;
      double gone = 1.0 - Math.max(0.0, Math.min(1.0, left));
      CloverUiThemes.Tones A = ready ? P.leaf : tones;
      int thick = 3;

      for (int j = -r - 1; j <= r; j++) {
         for (int i = -r - 1; i <= r; i++) {
            double dx = i + 0.5;
            double dy = j + 0.5;
            double d = StatSheetPaint.hypot(dx, dy);
            if (!(d > r + 1)) {
               int c;
               if (!(d > r) && (!(d <= r - thick) || !(d > r - thick - 1))) {
                  if (d > r - thick) {
                     double a = Math.atan2(dx, -dy) / (Math.PI * 2);
                     if (a < 0.0) {
                        a++;
                     }

                     c = held
                        ? (d > r - 1 ? (dx + dy < 0.0 ? P.goldDim.l() : P.goldDim.d()) : P.goldDim.b())
                        : (!ready && !(a >= gone) ? P.track : (d > r - 1 ? (dx + dy < 0.0 ? A.l() : A.d()) : A.b()));
                  } else {
                     c = P.well;
                  }
               } else {
                  c = P.ink;
               }

               s.px(cx + i, cy + j, c);
            }
         }
      }

      if (label != null) {
         type(
            s,
            label,
            cx,
            cy - (CloverTexelSurface.capOf("micro", 1) >> 1) - 1,
            CloverTexelSurface.Text.of("micro").colour(ready ? P.up : P.text).align(CloverTexelSurface.Align.CENTRE)
         );
      }
   }

   public static int lockLine(CloverTexelSurface s, int x, int y, @Nullable RelicChoiceRules.Lock lock, long now, StatSheetPaint.Pal P, StatSheetLayout.Lang L) {
      return lockLine(s, x, y, lock, now, P, L, false);
   }

   private static int lockLine(
      CloverTexelSurface s, int x, int y, @Nullable RelicChoiceRules.Lock lock, long now, StatSheetPaint.Pal P, StatSheetLayout.Lang L, boolean held
   ) {
      RelicChoiceRules.LockWords W0 = RelicChoiceRules.lockWords(lock, now, L);
      String line = !W0.locked() && held ? L.tr("blockclover.relic.lock.held") : W0.line();
      int tw = CloverTexelSurface.measure(line, "text", null, 1);
      int w = tw + 11;
      int cap = CloverTexelSurface.capOf("text", 1);
      if (!W0.locked() && !held) {
         StatSheetPaint.cloverBullet(s, x, y + (cap - 5 >> 1), P);
      } else {
         lockMark(s, x, y + (cap - 8 >> 1), P);
      }

      type(s, line, x + 11, y, txt(W0.locked() ? (lock.death() ? P.down : P.head) : (held ? P.down : P.up), P));
      return w;
   }

   private static CloverTexelSurface coverFrame(int x, int y, int w, int h, StatSheetPaint.Pal P) {
      return FRAMES.computeIfAbsent(
         x + "," + y + "," + w + "," + h,
         key -> {
            CloverTexelSurface s = new CloverTexelSurface(840, 472);
            boolean big = w > 700;
            if (!big) {
               StatSheetPaint.dropShadow(s, x, y, w, h, P, 5);
            }

            StatSheetPaint.field(s, x, y, w, h, P.cover, "cover", 5);
            StatSheetPaint.rim(s, x, y, w, h, P, 4, P.gold, false);
            StatSheetPaint.tooling(s, x + 6, y + 6, w - 12, h - 12, P.cover, 3);
            int x1 = x + w - 1;
            int y1 = y + h - 1;
            Object[][] vines = new Object[][]{
               {x + 16, y1 - 6, 1, 0, f(0.3, w), 52, 0.6, 3, new int[]{f(0.11, w), f(0.22, w)}},
               {x + 6, y1 - 17, 0, -1, f(0.34, h), 46, 2.1, 6, new int[]{f(0.17, h)}},
               {x1 - 16, y + 6, -1, 0, f(0.2, w), 50, 3.4, 9, new int[]{f(0.1, w)}},
               {x1 - 6, y + 18, 0, 1, f(0.3, h), 44, 1.2, 12, new int[0]},
               {x + 16, y + 6, 1, 0, f(0.13, w), 48, 4.0, 18, new int[0]},
               {x + 6, y + 18, 0, 1, f(0.18, h), 42, 0.3, 21, new int[0]},
               {x1 - 16, y1 - 6, -1, 0, f(0.16, w), 50, 1.9, 24, new int[]{f(0.08, w)}},
               {x1 - 6, y1 - 17, 0, -1, f(0.2, h), 46, 5.1, 27, new int[0]}
            };

            for (Object[] v : vines) {
               StatSheetPaint.vine(
                  s,
                  StatSheetPaint.vinePath(
                     (Integer)v[0], (Integer)v[1], (Integer)v[2], (Integer)v[3], (Integer)v[4], 2.0, ((Integer)v[5]).doubleValue(), (Double)v[6]
                  ),
                  P,
                  (Integer)v[7],
                  11,
                  30,
                  (int[])v[8],
                  null
               );
            }

            StatSheetPaint.Grooves groove = (gx, gy) -> {
               for (int g : new int[]{6, 7}) {
                  if (gx == x + g || gy == y + g || gx == x1 - g || gy == y1 - g) {
                     return true;
                  }
               }

               return false;
            };
            int[][] moss = new int[][]{{x + 34, y1 - 4, 20, 5, 21}, {x + 5, y1 - 35, 5, 16, 22}, {x1 - 35, y + 5, 20, 5, 23}, {x1 - 4, y + 36, 5, 15, 24}};

            for (int[] m : moss) {
               StatSheetPaint.moss(s, m[0], m[1], m[2], m[3], P, m[4], 0.6, (mx, my) -> mx >= x && my >= y && mx <= x1 && my <= y1, groove);
            }

            StatSheetPaint.cornerCap(s, x, y, "tl", P, big ? 18 : 14);
            StatSheetPaint.cornerCap(s, x1, y, "tr", P, big ? 18 : 14);
            StatSheetPaint.cornerCap(s, x, y1, "bl", P, big ? 18 : 14);
            StatSheetPaint.cornerCap(s, x1, y1, "br", P, big ? 18 : 14);
            return s;
         }
      );
   }

   private static int f(double k, int of) {
      return (int)Math.round(of * k);
   }

   private static int centred(CloverTexelSurface s, String words, double cx, int y, int width, CloverTexelSurface.Text o, StatSheetPaint.Pal P) {
      boolean micro = o.face().equals("micro");

      for (String ln : StatSheetPaint.wrapWords(words, o.face(), width, micro ? 1 : null)) {
         type(s, ln, cx, y, o.shadow(P.textShadow).align(CloverTexelSurface.Align.CENTRE));
         y += micro ? 8 : 10;
      }

      return y;
   }

   private static void button(
      CloverTexelSurface s,
      RelicChoicePaint.Out out,
      @Nullable String hover,
      String id,
      int x,
      int y,
      int w,
      int h,
      String look,
      String label,
      @Nullable String key,
      StatSheetPaint.Pal P
   ) {
      String st = look.equals("off")
         ? "off"
         : (look.equals("primary") ? (id.equals(hover) ? "primaryHover" : "primary") : (id.equals(hover) ? "hover" : "idle"));
      StatSheetPaint.button(s, x, y, w, h, P, st, label, "micro");
      if (look.equals("primary")) {
         s.hline(x + 1, y - 1, w - 2, P.gold.hOrL());
         s.hline(x + 1, y + h, w - 2, P.gold.hOrL());
         s.vline(x - 1, y + 1, h - 2, P.gold.hOrL());
         s.vline(x + w, y + 1, h - 2, P.gold.hOrL());
      }

      if (key != null) {
         StatSheetPaint.keycap(s, x + 5, y + (h - 9 >> 1), key, P);
      }

      if (!look.equals("off")) {
         out.region(id, x, y, w, h);
      }
   }

   private static void paintAsk(
      CloverTexelSurface s,
      RelicChoicePaint.Out out,
      RelicChoiceRules.Choice c,
      @Nullable String hover,
      double cx,
      int y,
      String name,
      String kind,
      StatSheetPaint.Pal P,
      StatSheetLayout.Lang L
   ) {
      int w = 244;
      int h = 76;
      int x = (int)Math.max(16L, Math.min((long)(824 - w), Math.round(cx - w / 2.0)));
      boolean ready = c.askReady();
      String k = "blockclover.relic." + kind + ".ask.";
      s.rect(x + 3, y + 4, w, h, P.ink);
      StatSheetPaint.panel(s, x, y, w, h, P, "page", null, true, 31, 3, false);

      for (int i = 0; i < 6; i++) {
         s.hline((int)Math.round(cx) - i, y - 6 + i, i * 2 + 1, i == 0 ? P.gold.hOrL() : P.gold.b());
      }

      type(s, L.tr(k + "title"), x + 9, y + 8, CloverTexelSurface.Text.of("micro").colour(P.gold.hOrL()).tracking(1).shadow(P.ink));
      type(s, name, x + 9, y + 18, CloverTexelSurface.Text.of("text").colour(P.hi).shadow(P.ink));
      int yy = y + 31;

      for (String key : new String[]{"line1", "line2"}) {
         String line = L.tr(k + key);
         if (!line.equals(k + key)) {
            type(s, line, x + 9, yy, CloverTexelSurface.Text.of("micro").colour(P.bright).tracking(1).shadow(P.ink));
            yy += 9;
         }
      }

      button(s, out, hover, "ask.yes", x + 9, y + h - 25, 108, 18, ready ? "primary" : "off", L.tr(k + "yes"), null, P);
      if (!ready) {
         out.region("ask.wait", x + 9, y + h - 25, 108, 18);
      }

      button(s, out, hover, "ask.no", x + w - 9 - 108, y + h - 25, 108, 18, "idle", L.tr(k + "no"), null, P);
   }

   private static void partyNote(
      CloverTexelSurface s, int x, int y, int w, @Nullable List<RelicChoicePaint.PartyMark> party, StatSheetPaint.Pal P, StatSheetLayout.Lang L
   ) {
      if (party != null) {
         if (party.isEmpty()) {
            type(s, L.tr("blockclover.relic.choice.party.alone"), x, y, txt(P.textMute, P));
         } else {
            for (int i = 0; i < party.size(); i++) {
               RelicChoicePaint.PartyMark m = party.get(i);
               StatSheetPaint.diamond(s, x, y + i * 12 + 1, P, m.chosen());
               type(
                  s,
                  L.tr("blockclover.relic.choice.party." + (m.chosen() ? "chosen" : "choosing"), m.name()),
                  x + 10,
                  y + i * 12,
                  txt(m.chosen() ? P.textDim : P.textMute, P).maxWidth(w - 10)
               );
            }
         }
      }
   }

   private static void dissolve(CloverTexelSurface s, double k) {
      if (!(k >= 1.0)) {
         double step = Math.floor(k * 6.0) / 6.0;

         for (int y = 0; y < 472; y++) {
            for (int x = 0; x < 840; x++) {
               if (CloverTexelSurface.hash01(x >> 1, y >> 1, 3) >= step) {
                  s.data[y * 840 + x] = 0;
               }
            }
         }
      }
   }

   public static void paintTome(
      CloverTexelSurface s,
      RelicChoicePaint.Out out,
      RelicChoicePaint.TomeScene scene,
      RelicChoiceRules.Choice c,
      @Nullable String hover,
      StatSheetLayout.Lang L
   ) {
      StatSheetPaint.Pal P = StatSheetLayout.pal();
      List<RelicChoicePaint.TomeInfo> list = scene.offer();
      int n = list.size();
      double o = c.stage == RelicChoiceRules.Stage.OPEN ? c.clock - c.openAt : 2.8;
      boolean open = c.stage == RelicChoiceRules.Stage.OPEN;
      boolean live = c.live();
      System.arraycopy(coverFrame(0, 0, 840, 472, P).data, 0, s.data, 0, s.data.length);
      StatSheetPaint.plate(s, 420, 10, L.tr("blockclover.relic.choice.title"), P, 0);
      if (n == 0) {
         int x = 190;
         int y = 96;
         int w = 460;
         int h = 268;
         StatSheetPaint.panel(s, x, y, w, h, P, "page", null, true, 41, 3, false);
         StatSheetPaint.cornerCap(s, x, y, "tl", plain(), 10);
         StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", plain(), 10);
         StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", plain(), 10);
         StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", plain(), 10);

         for (int i = 0; i < scene.all().size(); i++) {
            RelicChoicePaint.TomeInfo tome = scene.all().get(i);
            int cx = 420 + (i - 1) * 130;
            relicGlow(s, cx, y + 76, 60, 66, TOME_LIGHT, 0.45);
            if (o >= 0.5) {
               out.slots
                  .add(new RelicChoicePaint.TomeSlot(tome.id(), new int[]{x + 4, y + 4, w - 8, h - 8}, cx, y + 122, false, 0.0, 0.8, 1.0, false, tome.id(), i));
            }

            tierPips(s, cx - (tierPipsWidth(3) >> 1), y + 138, 1, 3, P, tome.tint(), -1, L);
         }

         type(
            s,
            L.tr("blockclover.relic.choice.all.title"),
            420.0,
            y + 174,
            CloverTexelSurface.Text.of("display").colour(P.hi).tracking(1).align(CloverTexelSurface.Align.CENTRE).shadow(P.textShadow)
         );
         centred(s, L.tr("blockclover.relic.choice.all.line1"), 420.0, y + 194, w - 40, CloverTexelSurface.Text.of("text").colour(P.text), P);
         centred(s, L.tr("blockclover.relic.choice.all.line2"), 420.0, y + 206, w - 40, CloverTexelSurface.Text.of("text").colour(P.textDim), P);
         button(s, out, hover, "close", 360, y + 230, 120, 20, "idle", L.tr("blockclover.relic.choice.close"), L.tr("blockclover.relic.key.close"), P);
         dissolve(s, o / 0.5);
      } else {
         boolean taken = c.stage == RelicChoiceRules.Stage.TAKEN;
         double since = taken ? c.clock - c.takenAt : 0.0;
         if (!taken && (o > 2.2 || !open)) {
            type(
               s,
               L.tr(n == 1 ? "blockclover.relic.choice.lead_one" : "blockclover.relic.choice.lead"),
               420.0,
               32,
               txt(P.head, P).align(CloverTexelSurface.Align.CENTRE)
            );
         }

         for (int i = 0; i < n; i++) {
            RelicChoicePaint.TomeInfo tome = list.get(i);
            String id = "card." + tome.id();
            boolean mine = tome.id().equals(c.sel);
            if (RelicChoiceRules.showTomeCard(taken, mine, since)) {
               int x = RelicChoiceRules.tomeCardX(840, 250, 12, n, i, taken, since);
               String st = mine ? "selected" : (!c.asking() && !taken ? (!id.equals(hover) && !("turn." + tome.id()).equals(hover) ? "idle" : "hover") : "dim");
               double reveal = Math.max(0.0, Math.min(1.0, (o - 0.5 - i * 0.5) / 1.2));
               int pipHover = hover != null && hover.startsWith("pip." + tome.id() + ".") ? Integer.parseInt(hover.substring(hover.lastIndexOf(46) + 1)) : -1;
               RelicChoicePaint.Card card = tomeCard(s, x, 44, 250, 338, tome, P, L, st, c.clock, reveal, scene.own(), pipHover, out.slots, i);
               if (live) {
                  out.region(id, card.box()[0], card.box()[1], card.box()[2], card.box()[3]);
                  out.region("turn." + tome.id(), card.alcove()[0], card.alcove()[1], card.alcove()[2], card.alcove()[3]);

                  for (int k = 0; k < card.pips().size(); k++) {
                     int[] b = card.pips().get(k);
                     if (k >= tome.tier()) {
                        out.region("pip." + tome.id() + "." + k, b[0], b[1], b[2], b[3]);
                     }
                  }
               }

               out.hot.add(new int[]{x + 125});
               out.hotIds.add(tome.id());
               out.hotPips.add(card.pips());
            }
         }

         if (taken) {
            RelicChoicePaint.TomeInfo tome = byId(list, c.sel);
            StatSheetPaint.plate(s, 420, 394, L.tr("blockclover.relic.choice.taken", tome != null ? L.tr(tome.name()) : ""), P, 0);
            centred(s, L.tr("blockclover.relic.choice.taken.sub"), 420.0, 417, 500, CloverTexelSurface.Text.of("text").colour(P.textDim), P);
            button(s, out, hover, "close", 360, 433, 120, 20, "idle", L.tr("blockclover.relic.choice.close"), L.tr("blockclover.relic.key.close"), P);
         } else {
            if (c.asking()) {
               int at = out.hotIds.indexOf(c.sel);
               RelicChoicePaint.TomeInfo tome = byId(list, c.sel);
               if (at >= 0 && tome != null) {
                  paintAsk(s, out, c, hover, out.hot.get(at)[0], 390, L.tr(tome.name()), "choice", P, L);
               }
            } else if (o > 2.4 || !open) {
               if (scene.party() != null) {
                  StatSheetPaint.rule(s, 22, 391, 196, L.tr("blockclover.relic.choice.party"), P, null, null, "micro");
                  partyNote(s, 32, 403, 186, scene.party(), P, L);
               }

               double cx = 420.0;
               int cw = 400;
               int y = centred(s, L.tr("blockclover.relic.choice.tiers"), cx, 390, cw, CloverTexelSurface.Text.of("text").colour(P.textDim), P) + 4;
               y = centred(s, L.tr("blockclover.relic.choice.keeps"), cx, y, cw, CloverTexelSurface.Text.of("text").colour(P.head), P) + 4;
               if (!scene.ownedNames().isEmpty()) {
                  y = centred(
                        s,
                        L.tr("blockclover.relic.choice.owned", String.join(", ", scene.ownedNames())),
                        cx,
                        y,
                        cw,
                        CloverTexelSurface.Text.of("text").colour(P.textMute),
                        P
                     )
                     + 4;
               }

               centred(s, L.tr("blockclover.relic.choice.turn"), cx, y + 2, cw, CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1), P);
               int bx = 662;
               button(
                  s,
                  out,
                  hover,
                  "take",
                  bx,
                  390,
                  156,
                  22,
                  c.sel != null && live ? "primary" : "off",
                  L.tr(c.sel != null ? "blockclover.relic.choice.take" : "blockclover.relic.choice.pick_first"),
                  null,
                  P
               );
               button(s, out, hover, "close", bx, 420, 156, 18, "idle", L.tr("blockclover.relic.choice.close"), L.tr("blockclover.relic.key.close"), P);
            }

            if (hover != null && hover.startsWith("pip.") && live) {
               String[] hp = hover.split("\\.");
               int at = hp.length >= 3 ? out.hotIds.indexOf(hp[1]) : -1;
               int kx = hp.length >= 3 ? Integer.parseInt(hp[2]) : -1;
               RelicChoicePaint.TomeInfo tome = at >= 0 ? byId(list, hp[1]) : null;
               if (tome != null && kx >= 0 && kx < out.hotPips.get(at).size()) {
                  int[] pip = out.hotPips.get(at).get(kx);
                  int tw = 190;
                  String words = L.tr(tome.name() + ".tier" + (kx + 1));
                  int note = StatSheetPaint.wrapWords(words, "micro", tw - 12, 1).size();
                  int th = StatSheetPaint.tooltipHeight(0, note);
                  StatSheetPaint.tooltip(
                     s,
                     Math.max(12, Math.min(840 - tw - 12, pip[0] - tw + 20)),
                     pip[1] - th - 4,
                     L.tr("blockclover.relic.card.tier_sealed", numeral(L, kx + 1)),
                     List.of(),
                     P,
                     tw,
                     words
                  );
               }
            }

            dissolve(s, o / 0.5);
         }
      }
   }

   @Nullable
   private static RelicChoicePaint.TomeInfo byId(List<RelicChoicePaint.TomeInfo> list, @Nullable String id) {
      for (RelicChoicePaint.TomeInfo t : list) {
         if (t.id().equals(id)) {
            return t;
         }
      }

      return null;
   }

   public static void paintScroll(
      CloverTexelSurface s,
      RelicChoicePaint.Out out,
      RelicChoicePaint.ScrollScene scene,
      RelicChoiceRules.Choice c,
      @Nullable String hover,
      StatSheetLayout.Lang L
   ) {
      StatSheetPaint.Pal P = StatSheetLayout.pal();
      int x = SBOX[0];
      int y = SBOX[1];
      int w = SBOX[2];
      int h = SBOX[3];
      List<RelicChoicePaint.ScrollInfo> list = scene.offer();
      int n = list.size();
      double o = c.stage == RelicChoiceRules.Stage.OPEN ? c.clock - c.openAt : 9.0;
      boolean taken = c.stage == RelicChoiceRules.Stage.TAKEN;
      boolean live = c.live();
      int cx = x + w / 2;
      int fy = y + 244;
      System.arraycopy(coverFrame(x, y, w, h, P).data, 0, s.data, 0, s.data.length);
      StatSheetPaint.plate(s, cx, y + 11, L.tr("relic.blockclover.dungeon." + scene.place() + ".cache"), P, 0);
      type(s, L.tr("blockclover.relic.scrolls.lead"), cx, y + 33, txt(P.head, P).align(CloverTexelSurface.Align.CENTRE));

      for (int i = 0; i < n; i++) {
         RelicChoicePaint.ScrollInfo sc = list.get(i);
         int sx = (int)Math.round(cx - (n * 150 + (n - 1) * 16) / 2.0) + i * 166;
         String id = "card." + sc.id();
         boolean mine = sc.id().equals(c.sel);
         int count = scene.carried().getOrDefault(sc.id(), 0);
         String st = mine ? "selected" : (!c.asking() && !taken ? (id.equals(hover) ? "hover" : "idle") : "dim");
         scrollCard(s, sx, y + 50, 150, 184, sc, P, L, false, st, count);
         if (live) {
            out.region(id, sx, y + 50, 150, 184);
         }

         out.hot.add(new int[]{sx + 75});
         out.hotIds.add(sc.id());
      }

      if (taken) {
         String nm = c.sel != null ? L.tr("relic.blockclover." + c.sel) : "";
         centred(s, L.tr("blockclover.relic.scrolls.taken", nm), cx, fy + 6, w - 60, CloverTexelSurface.Text.of("text").colour(P.hi), P);
         centred(s, L.tr("blockclover.relic.scrolls.taken.sub"), cx, fy + 20, w - 60, CloverTexelSurface.Text.of("text").colour(P.textDim), P);
         button(s, out, hover, "close", cx - 60, fy + 40, 120, 20, "idle", L.tr("blockclover.relic.choice.close"), L.tr("blockclover.relic.key.close"), P);
      } else if (c.asking()) {
         int at = out.hotIds.indexOf(c.sel);
         if (at >= 0) {
            paintAsk(s, out, c, hover, out.hot.get(at)[0], fy + 2, L.tr("relic.blockclover." + c.sel), "scrolls", P, L);
         }
      } else {
         type(s, L.tr("blockclover.relic.scrolls.keeps"), x + 24, fy + 8, txt(P.head, P));
         partyNote(s, x + 24, fy + 26, 300, scene.party(), P, L);
         int bx = x + w - 24 - 150;
         button(
            s,
            out,
            hover,
            "take",
            bx,
            fy + 6,
            150,
            22,
            c.sel != null && live ? "primary" : "off",
            L.tr(c.sel != null ? "blockclover.relic.scrolls.take" : "blockclover.relic.scrolls.pick_first"),
            null,
            P
         );
         button(s, out, hover, "close", bx, fy + 36, 150, 18, "idle", L.tr("blockclover.relic.choice.close"), L.tr("blockclover.relic.key.close"), P);
      }

      dissolve(s, o / 0.5);
   }

   public static void paintGate(CloverTexelSurface s, RelicChoicePaint.Out out, RelicChoicePaint.GateScene g, @Nullable String hover, StatSheetLayout.Lang L) {
      StatSheetPaint.Pal P = StatSheetLayout.pal();
      int x = GBOX[0];
      int y = GBOX[1];
      int w = GBOX[2];
      int h = GBOX[3];
      RelicChoiceRules.Place d = g.place();
      long t0 = g.now();
      int cx = x + w / 2;
      String k = "blockclover.relic.gate.";
      System.arraycopy(coverFrame(x, y, w, h, P).data, 0, s.data, 0, s.data.length);
      StatSheetPaint.plate(s, cx, y + 11, L.tr(d.name()), P, 0);
      type(
         s,
         L.tr(d.name() + ".where"),
         cx,
         y + 33,
         CloverTexelSurface.Text.of("micro").colour(P.head).tracking(2).align(CloverTexelSurface.Align.CENTRE).shadow(P.textShadow)
      );
      int lx = x + 22;
      int lw = 268;
      StatSheetPaint.rule(s, lx, y + 50, lw, L.tr(k + "waits"), P, null, null, "micro");
      int yy = y + 62;

      for (String ln : StatSheetPaint.wrapWords(L.tr(d.name() + ".hint"), "text", lw, null)) {
         type(s, ln, lx, yy, txt(P.text, P));
         yy += 10;
      }

      yy += 5;
      row(s, L.tr(k + "level"), L.tr(k + "level.value", d.levelMin(), d.levelMax()), lx, lw, yy, P.text, P);
      yy += 12;
      row(s, L.tr(k + "party"), L.tr(k + "party.value", d.partyMax()), lx, lw, yy, P.text, P);
      yy += 12;
      row(s, L.tr(k + "reward"), L.tr(d.name() + ".reward"), lx, lw, yy, P.gold.hOrL(), P);
      yy += 15;
      if (d.tome()) {
         for (int i = 0; i < d.offers().size(); i++) {
            relicGlow(s, lx + 134 + (i - 1) * 62, yy + 21, 30, 30, TOME_LIGHT, 0.4);
            tomeIcon(s, lx + 119 + (i - 1) * 62, yy, d.offers().get(i), P, 1.0, 2);
         }
      } else {
         int n = d.offers().size();

         for (int i = 0; i < n; i++) {
            RelicChoicePaint.ScrollInfo sc = g.scrolls().get(d.offers().get(i));
            if (sc != null) {
               scrollCard(s, lx + 34, yy + i * 25 - (n > 2 ? 4 : 0), 200, 22, sc, P, L, true, "idle", g.carried().getOrDefault(sc.id(), 0));
            }
         }
      }

      int ry = y + 226;
      StatSheetPaint.rule(s, lx, ry, lw, L.tr(k + "rules"), P, null, null, "micro");
      row(s, L.tr(k + "rule.win"), shut(g.winMinutes(), L), lx, lw, ry + 12, P.head, P);
      row(s, L.tr(k + "rule.death"), shut(g.deathMinutes(), L), lx, lw, ry + 24, g.deathMinutes() > 0 ? P.down : P.up, P);
      int rx = x + 22 + lw + 28;
      int rw = w - 44 - lw - 28;
      List<RelicChoiceRules.Member> members = g.members();
      boolean hasRefusal = g.refusal() != null && !g.refusal().isEmpty();
      int free = 0;
      boolean meLocked = false;
      boolean anyHeld = false;

      for (RelicChoiceRules.Member m : members) {
         boolean locked = RelicChoiceRules.lockWords(m.lock(), t0, L).locked();
         if (locked || m.you() && hasRefusal) {
            anyHeld = true;
            if (m.you()) {
               meLocked = true;
            }
         } else {
            free++;
         }
      }

      StatSheetPaint.rule(s, rx, y + 50, rw, L.tr(k + "members"), P, free + " / " + members.size(), null, "micro");
      int by = y + h - 46;
      int shown = Math.min(members.size(), 7);
      int rowStep = shown > 4 ? Math.max(28, Math.min(40, (by - 48 - (y + 62)) / shown)) : 40;
      int rowH = Math.min(36, rowStep - 4);

      for (int ix = 0; ix < shown; ix++) {
         RelicChoiceRules.Member mx = members.get(ix);
         int my = y + 62 + ix * rowStep;
         RelicChoiceRules.LockWords lw0 = RelicChoiceRules.lockWords(mx.lock(), t0, L);
         boolean rowHeld = !lw0.locked() && mx.you() && hasRefusal;
         long total = mx.lock() == null ? 1L : (mx.lock().death() ? g.deathMinutes() : g.winMinutes()) * 60000L;
         StatSheetPaint.band(s, rx, my, rw, rowH, P, mx.you());
         int midY = my + (rowH >> 1);
         cooldownRing(
            s,
            rx + 19,
            midY,
            Math.min(13, (rowH >> 1) - 3),
            lw0.locked() ? (double)lw0.left() / Math.max(1L, total) : 0.0,
            P,
            mx.lock() != null && mx.lock().death() ? P.bad : P.gold,
            lw0.locked() ? RelicChoiceRules.timeLeft(lw0.left(), L, true) : null,
            rowHeld
         );
         if (!lw0.locked() && !rowHeld) {
            s.sprite(
               rx + 15, midY - 3, new String[]{"......o", ".....oh", "o...oh.", "ho.oh..", ".hoh...", "..h...."}, Map.of('o', P.leaf.hOrL(), 'h', P.leaf.l())
            );
         }

         int nw = type(s, mx.name(), rx + 40, my + 7, txt(!lw0.locked() && !rowHeld ? P.hi : P.textDim, P).maxWidth(rw - 110));
         if (mx.you()) {
            type(s, "(" + L.tr(k + "you") + ")", rx + 46 + nw, my + 7, txt(P.textMute, P));
         }

         lockLine(s, rx + 40, my + Math.min(20, rowH - 13), mx.lock(), t0, P, L, rowHeld);
         if (RelicChoiceRules.GRIMOIRES.contains(mx.book())) {
            SkillTreePaint.paintEditionIcon(s, mx.book(), rx + rw - 24, midY - 8);
         }
      }

      int sy = y + 62 + Math.max(3, shown) * rowStep + 6;
      lockMark(s, rx + 1, sy, P);
      List<String> rule = StatSheetPaint.wrapWords(L.tr(k + "locked_rule"), "text", rw - 14, null);

      for (int ix = 0; ix < rule.size(); ix++) {
         type(s, rule.get(ix), rx + 13, sy + ix * 10, txt(P.textDim, P));
      }

      for (int ix = 0; ix < w - 44; ix++) {
         if (CloverTexelSurface.hash01(lx + ix, by - 10, 13) < 0.6) {
            s.px(lx + ix, by - 10, P.gold.d());
         }
      }

      boolean blocked = meLocked || hasRefusal;
      String foot = hasRefusal ? g.refusal() : RelicChoiceRules.gateLine(members, t0, L);
      int footCol = blocked ? P.down : (anyHeld ? P.head : P.up);
      int footW = w - 324;
      List<String> footLines = StatSheetPaint.wrapWords(foot, "text", footW, null);
      int fy = footLines.size() > 1 ? by + 2 : by + 7;

      for (int ixx = 0; ixx < Math.min(2, footLines.size()); ixx++) {
         type(s, footLines.get(ixx), lx, fy + ixx * 10, txt(footCol, P).maxWidth(footW));
      }

      button(
         s,
         out,
         hover,
         "enter",
         x + w - 22 - 150,
         by,
         150,
         22,
         blocked ? "off" : "primary",
         L.tr(k + (anyHeld && !blocked ? "enter_without" : "enter")),
         null,
         P
      );
      button(s, out, hover, "leave", x + w - 22 - 150 - 10 - 110, by + 2, 110, 18, "idle", L.tr(k + "leave"), L.tr("blockclover.relic.key.close"), P);
   }

   private static String shut(int minutes, StatSheetLayout.Lang L) {
      return minutes > 0
         ? L.tr("blockclover.relic.gate.rule.shut", RelicChoiceRules.timeLeft(minutes * 60000L, L, false))
         : L.tr("blockclover.relic.gate.rule.none");
   }

   private static void row(CloverTexelSurface s, String label, String value, int lx, int lw, int yy, int colour, StatSheetPaint.Pal P) {
      type(s, label.toUpperCase(Locale.ROOT), lx, yy + 1, CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1).shadow(P.textShadow));
      type(s, value, lx + lw, yy, txt(colour, P).align(CloverTexelSurface.Align.RIGHT));
   }

   public record Card(int[] box, int[] alcove, List<int[]> pips) {
   }

   public record GateScene(
      RelicChoiceRules.Place place,
      int winMinutes,
      int deathMinutes,
      List<RelicChoiceRules.Member> members,
      Map<String, Integer> carried,
      Map<String, RelicChoicePaint.ScrollInfo> scrolls,
      long now,
      @Nullable String refusal
   ) {
      public GateScene(
         RelicChoiceRules.Place place,
         int winMinutes,
         int deathMinutes,
         List<RelicChoiceRules.Member> members,
         Map<String, Integer> carried,
         Map<String, RelicChoicePaint.ScrollInfo> scrolls,
         long now
      ) {
         this(place, winMinutes, deathMinutes, members, carried, scrolls, now, null);
      }
   }

   public static final class Out {
      public final List<RelicChoicePaint.Region> regions = new ArrayList<>();
      public final List<RelicChoicePaint.TomeSlot> slots = new ArrayList<>();
      final List<int[]> hot = new ArrayList<>();
      final List<String> hotIds = new ArrayList<>();
      final List<List<int[]>> hotPips = new ArrayList<>();

      void region(String id, int x, int y, int w, int h) {
         this.regions.add(new RelicChoicePaint.Region(id, x, y, w, h));
      }

      @Nullable
      public String at(int x, int y) {
         for (int i = this.regions.size() - 1; i >= 0; i--) {
            if (this.regions.get(i).contains(x, y)) {
               return this.regions.get(i).id();
            }
         }

         return null;
      }
   }

   public record Own(String id, String name) {
   }

   public record PartyMark(String name, boolean chosen) {
   }

   public record Region(String id, int x, int y, int w, int h) {
      public boolean contains(int px, int py) {
         return px >= this.x && py >= this.y && px < this.x + this.w && py < this.y + this.h;
      }
   }

   public record ScrollInfo(String id, String element, String role) {
      public String name() {
         return "relic.blockclover." + this.id;
      }
   }

   public record ScrollScene(
      String place, List<RelicChoicePaint.ScrollInfo> offer, Map<String, Integer> carried, @Nullable List<RelicChoicePaint.PartyMark> party
   ) {
   }

   private record Shape(int w, int h, int rod, int seed, boolean small) {
      int eat(int j, int sd) {
         return 2
            + (int)Math.floor(CloverTexelSurface.hash01(j >> 1, sd, this.seed) * 2.4)
            + (CloverTexelSurface.hash01(j >> 2, sd + 7, this.seed) < 0.1 ? 2 + (j & 1) : 0);
      }

      boolean inBody(int i, int j) {
         return this.small
            ? j >= 1 + (CloverTexelSurface.hash01(i >> 1, 5, this.seed) < 0.18 ? 1 : 0)
               && j < this.h - 1 - (CloverTexelSurface.hash01(i >> 1, 6, this.seed) < 0.18 ? 1 : 0)
               && i >= 5
               && i < this.w - this.eat(j, 2)
            : j >= this.rod - 1 && j < this.h - this.rod + 1 && i >= this.eat(j, 1) && i < this.w - this.eat(j, 2);
      }

      boolean inRod(int i, int j) {
         if (this.small) {
            return i < 6 && j >= 0 && j < this.h;
         } else {
            boolean cap = j == 0 || j == this.rod - 1 || j == this.h - 1 || j == this.h - this.rod;
            return (j < this.rod || j >= this.h - this.rod) && i >= (cap ? 1 : 0) && i < this.w - (cap ? 1 : 0);
         }
      }

      boolean solid(int i, int j) {
         return i >= 0 && j >= 0 && i < this.w && j < this.h && (this.inRod(i, j) || this.inBody(i, j));
      }
   }

   public record TomeInfo(String id, CloverUiThemes.Tones tint, List<String> fits, Map<String, String> weak, int tier, int maxTier) {
      public String name() {
         return "relic.blockclover." + this.id;
      }
   }

   public record TomeScene(
      List<RelicChoicePaint.TomeInfo> offer,
      List<RelicChoicePaint.TomeInfo> all,
      List<String> ownedNames,
      @Nullable RelicChoicePaint.Own own,
      @Nullable List<RelicChoicePaint.PartyMark> party
   ) {
   }

   public record TomeSlot(
      String model, int[] clip, int cx, int base, boolean seat, double rise, double light, double show, boolean dim, String spinId, int spinIndex
   ) {
   }
}

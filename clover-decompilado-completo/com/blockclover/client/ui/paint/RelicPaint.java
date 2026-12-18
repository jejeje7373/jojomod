package com.blockclover.client.ui.paint;

import com.blockclover.appearance.CloverPng;
import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.ui.battle.BattleModeRules;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class RelicPaint {
   public static final int COVER_W = 40;
   public static final int COVER_H = 56;
   public static final int SCROLL_W = 40;
   public static final int SCROLL_H = 52;
   public static final int NICHE_W = 52;
   public static final int NICHE_H = 72;
   public static final int CARD_W = 248;
   public static final int CARD_H = 88;
   public static final CloverUiThemes.Tones STONE = new CloverUiThemes.Tones(2302237, 3288873, 4472889, 6051403);
   public static final CloverUiThemes.Tones OLD_GOLD = new CloverUiThemes.Tones(4602398, 7757872, 10782790, 13810294);
   private static final Map<String, CloverUiThemes.Tones> GLOW = Map.of(
      "reversal",
      new CloverUiThemes.Tones(3754090, 6981296, 11059424, 14871802),
      "confinement",
      new CloverUiThemes.Tones(6965788, 11567662, 14727258, 16311464),
      "binding",
      new CloverUiThemes.Tones(5906456, 10107434, 13658698, 16037008)
   );
   private static final String[] CAP_V = new String[]{"#...#", "#...#", ".#.#.", ".#.#.", "..#.."};
   private static final Map<String, CloverTexelSurface> ART = new HashMap<>();

   private RelicPaint() {
   }

   public static CloverUiThemes.Tones tomeGlow(@Nullable String tint) {
      return GLOW.getOrDefault(tint, GLOW.get("confinement"));
   }

   public static CloverUiThemes.Tones element(@Nullable String element) {
      Map<Character, Integer> t = ScrollIconArt.tones(element == null ? "" : element);
      return new CloverUiThemes.Tones(t.get('d'), t.get('b'), t.get('l'), t.get('h'));
   }

   public static String elementWord(StatSheetLayout.Lang L, String element) {
      return L.tr("relic.blockclover.element." + element).toUpperCase(Locale.ROOT);
   }

   public static String roleWord(StatSheetLayout.Lang L, RelicCatalog.Scroll scroll) {
      return L.tr("relic.blockclover.role." + scroll.role()).toUpperCase(Locale.ROOT);
   }

   public static String numeral(StatSheetLayout.Lang L, int n) {
      return L.tr("blockclover.relic.tier." + n);
   }

   public static String name(StatSheetLayout.Lang L, String id) {
      return L.tr("relic.blockclover." + id);
   }

   private static double lum(int c) {
      return ((c >> 16 & 0xFF) * 3 + (c >> 8 & 0xFF) * 5 + (c & 0xFF) * 2) / 2550.0;
   }

   private static int look(String look, int c, StatSheetPaint.Pal P) {
      return switch (look) {
         case "dim" -> CloverTexelSurface.mix(c, P.well, 0.55);
         case "unknown" -> CloverTexelSurface.mix(P.well, 6182732, 0.4 + lum(c) * 0.5);
         case "grey" -> CloverTexelSurface.mix(P.well, P.textMute, 0.15 + lum(c) * 0.6);
         default -> c;
      };
   }

   private static void blit(CloverTexelSurface s, CloverTexelSurface art, int x, int y, String look, StatSheetPaint.Pal P) {
      for (int j = 0; j < art.h; j++) {
         for (int i = 0; i < art.w; i++) {
            if (art.data[j * art.w + i] != 0) {
               s.px(x + i, y + j, look(look, art.get(i, j), P));
            }
         }
      }
   }

   private static int type(CloverTexelSurface s, String text, double x, int y, CloverTexelSurface.Text o) {
      return StatSheetPaint.type(s, text, x, y, o);
   }

   private static CloverTexelSurface.Text micro(int colour) {
      return CloverTexelSurface.Text.of("micro").colour(colour).tracking(1);
   }

   public static int inkText(CloverTexelSurface s, String text, double x, int y, StatSheetPaint.Pal P, CloverTexelSurface.Text o) {
      int[][] d = new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

      for (int[] k : d) {
         type(s, text, x + k[0], y + k[1], o.colour(P.ink).shadow(null));
      }

      return type(s, text, x, y, o.shadow(null));
   }

   public static int keycap(CloverTexelSurface s, int x, int y, String raw, StatSheetPaint.Pal P) {
      return keycap(s, x, y, raw, P, P.keycap, P.keyInk);
   }

   public static int keycap(CloverTexelSurface s, int x, int y, String raw, StatSheetPaint.Pal P, int cap, int keyInk) {
      String key = BattleModeRules.compactKeyName(raw);
      if (!key.equals("V")) {
         return StatSheetPaint.keycap(s, x, y, key, P, cap, keyInk);
      } else {
         int w = StatSheetPaint.keycap(s, x, y, "  ", P, cap, keyInk);

         for (int j = 0; j < CAP_V.length; j++) {
            for (int i = 0; i < 5; i++) {
               if (CAP_V[j].charAt(i) == '#') {
                  s.px(x + (w - 5 >> 1) + i, y + 2 + j, keyInk);
               }
            }
         }

         return w;
      }
   }

   public static int capWidth(String raw) {
      String key = BattleModeRules.compactKeyName(raw);
      return Math.max(9, CloverTexelSurface.measure(key.equals("V") ? "  " : key, "micro", null, 1) + 6);
   }

   public static int chip(CloverTexelSurface s, String text, int x, int y, CloverUiThemes.Tones T) {
      int w = CloverTexelSurface.measure(text, "micro", 1, 1) + 8;
      s.rect(x + 1, y - 2, w - 2, 9, T.d());
      s.hline(x + 1, y - 2, w - 2, T.b());
      s.hline(x + 1, y + 6, w - 2, CloverTexelSurface.shade(T.d(), -0.35));
      s.vline(x, y - 1, 7, T.b());
      s.vline(x + w - 1, y - 1, 7, CloverTexelSurface.shade(T.d(), -0.2));
      type(s, text, x + 4, y, micro(T.hOrL()));
      return w;
   }

   public static String clockText(double seconds) {
      int n = (int)Math.max(0.0, Math.ceil(seconds));
      if (n < 100) {
         return String.valueOf(n);
      } else {
         return n < 3600
            ? n / 60 + ":" + String.format(Locale.ROOT, "%02d", n % 60)
            : n / 3600 + "H " + String.format(Locale.ROOT, "%02d", n % 3600 / 60) + "M";
      }
   }

   public static boolean sweptSquare(int i, int j, int w, int h, @Nullable Double done) {
      return done == null || (Math.atan2(i + 0.5 - w / 2.0, h / 2.0 - j - 0.5) / (Math.PI * 2) + 1.0) % 1.0 < done;
   }

   public static void paintNiche(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, int seed, @Nullable Integer lit) {
      s.rect(x, y, w, h, P.ink);

      for (int j = 1; j < h - 1; j++) {
         for (int i = 1; i < w - 1; i++) {
            int X = x + i;
            int Y = y + j;
            int course = j / 9;
            boolean joint = j % 9 == 0 || (i + (course & 1) * 9 + seed * 5) % 18 == 0;
            double n = CloverTexelSurface.hash01(X, Y, 131 + seed);
            int c = joint ? STONE.d() : (n < 0.1 ? STONE.d() : (n > 0.93 ? STONE.l() : STONE.b()));
            if (!joint && j % 9 == 1 && n < 0.7) {
               c = STONE.l();
            }

            if (j < 7 && CloverTexelSurface.hash01(X, Y, 133) < (7 - j) / 8.0) {
               c = CloverTexelSurface.mix(c, P.ink, 0.6);
            }

            s.px(X, Y, c);
         }
      }

      s.hline(x + 1, y + h - 4, w - 2, STONE.hOrL());
      s.rect(x + 1, y + h - 3, w - 2, 2, STONE.l());

      for (int i = 1; i < w - 1; i++) {
         if (CloverTexelSurface.hash01(x + i, y + h, 137 + seed) < 0.25) {
            s.px(x + i, y + h - 3, STONE.b());
         }
      }

      if (lit != null) {
         for (int j = 8; j < h - 6; j++) {
            for (int ix = 3; ix < w - 3; ix++) {
               double d = StatSheetPaint.hypot((ix - w / 2.0) / (w / 2.0), (j - h / 2.0) / (h / 2.0));
               if (d < 0.95 && CloverTexelSurface.hash01(x + ix, y + j, 139) < (0.95 - d) * 0.3) {
                  s.px(x + ix, y + j, CloverTexelSurface.mix(STONE.b(), lit, 0.45));
               }
            }
         }
      }

      if (P.touches) {
         StatSheetPaint.moss(s, x + 5 + (seed & 1) * (w - 11), y + h - 5, 6, 3, P, 7 + seed, 0.7, null, null);
      }
   }

   private static CloverTexelSurface art(String id, int width) {
      String key = id + "_" + width;
      return ART.computeIfAbsent(key, name -> {
         String path = "/assets/blockclover/textures/gui/relic/" + name + ".png";

         try {
            CloverTexelSurface var5;
            try (InputStream in = Objects.requireNonNull(RelicPaint.class.getResourceAsStream(path), path)) {
               CloverPng.Image image = CloverPng.decode(in.readAllBytes());
               CloverTexelSurface result = new CloverTexelSurface(image.width(), image.height());
               System.arraycopy(image.argb(), 0, result.data, 0, result.data.length);
               var5 = result;
            }

            return var5;
         } catch (IOException var8) {
            throw new UncheckedIOException(var8);
         }
      });
   }

   public static void paintReceipt(CloverTexelSurface s, int x, int y, String id, StatSheetPaint.Pal P) {
      RelicCatalog catalog = RelicCatalog.get();
      if (catalog.tome(id) != null) {
         blit(s, art(id, 16), x, y - 2, "lit", P);
      } else {
         blit(s, art(catalog.scroll(id) == null ? "scroll_blank" : id, 16), x, y, "lit", P);
      }
   }

   public static void paintTomeCover(CloverTexelSurface s, int x, int y, RelicCatalog.Tome tome, StatSheetPaint.Pal P, String look, boolean shadow) {
      if (shadow) {
         for (int j = 2; j < 58; j++) {
            s.blend(x + 40, y + j, P.shadow, 0.7);
            s.blend(x + 40 + 1, y + j, P.shadow, 0.4);
         }

         for (int i = 2; i < 41; i++) {
            s.blend(x + i, y + 56, P.shadow, 0.7);
            s.blend(x + i, y + 56 + 1, P.shadow, 0.4);
         }
      }

      blit(s, art(tome.id(), 40), x, y, look, P);
   }

   public static void paintTomeIcon(CloverTexelSurface s, int x, int y, RelicCatalog.Tome tome, StatSheetPaint.Pal P, String look, int scale) {
      blit(s, art(tome.id(), 16 * scale), x, y, look, P);
   }

   public static void paintScrollOpen(CloverTexelSurface s, int x, int y, RelicCatalog.Scroll scroll, StatSheetPaint.Pal P, String look, boolean shadow) {
      if (shadow) {
         for (int j = 3; j < 53; j++) {
            s.blend(x + 40, y + j, P.shadow, 0.6);
            if (j > 46 || j < 9) {
               s.blend(x + 40 + 1, y + j, P.shadow, 0.35);
            }
         }
      }

      blit(s, art(look.equals("unknown") ? "scroll_blank" : scroll.id(), 40), x, y, look, P);
   }

   public static void paintScrollIcon(CloverTexelSurface s, int x, int y, @Nullable RelicCatalog.Scroll scroll, StatSheetPaint.Pal P, String look, int scale) {
      String id = scroll != null && !look.equals("unknown") ? scroll.id() : "scroll_blank";
      blit(s, art(id, 16 * scale), x, y, look, P);
   }

   public static int paintWords(
      CloverTexelSurface s, int x, int y, RelicCatalog.Tome tome, StatSheetPaint.Pal P, StatSheetLayout.Lang L, int tier, boolean unknown
   ) {
      CloverUiThemes.Tones T = tomeGlow(tome.tint());

      for (int k = 0; k < 3; k++) {
         boolean on = !unknown && k < tier;
         int X = x + k * 21;
         s.rect(X + 1, y, 16, 11, P.ink);
         s.rect(X, y + 1, 18, 9, P.ink);

         for (int j = 1; j < 10; j++) {
            for (int i = 1; i < 17; i++) {
               double n = CloverTexelSurface.hash01(X + i, y + j, 151);
               s.px(X + i, y + j, on ? (n < 0.1 ? STONE.b() : (n > 0.92 ? STONE.hOrL() : STONE.l())) : (n < 0.12 ? P.ink : (n > 0.94 ? STONE.b() : STONE.d())));
            }
         }

         s.hline(X + 1, y + 1, 16, on ? STONE.hOrL() : STONE.b());
         if (!on) {
            for (int j = 2; j < 9; j++) {
               s.px(X + 12 - (j >> 1) + (j == 5 ? 1 : 0), y + j, P.ink);
            }
         }

         type(s, numeral(L, k + 1), X + 9, y + 3, micro(on ? T.hOrL() : STONE.hOrL()).align(CloverTexelSurface.Align.CENTRE).shadow(on ? P.ink : null));
      }

      return 60;
   }

   public static void paintCooldownRing(
      CloverTexelSurface s,
      int cx,
      int cy,
      int r,
      StatSheetPaint.Pal P,
      @Nullable Double done,
      @Nullable String text,
      @Nullable CloverUiThemes.Tones tones,
      String look
   ) {
      CloverUiThemes.Tones T = tones != null ? tones : P.gold;
      CloverUiThemes.Tones D = P.goldDim;
      boolean held = look.equals("held");
      boolean ready = !held && done == null;
      CloverUiThemes.Tones rim = ready ? P.gold : new CloverUiThemes.Tones(D.d(), D.b(), D.l(), D.l());
      StatSheetPaint.medallion(s, cx, cy, r, P, ready ? CloverTexelSurface.mix(T.d(), P.ink, 0.35) : CloverTexelSurface.mix(P.well, P.ink, 0.4), rim);

      for (int j = -r; j <= r; j++) {
         for (int i = -r; i <= r; i++) {
            double d = StatSheetPaint.hypot(i + 0.5, j + 0.5);
            if (!(d > r - 3) && !held && !ready) {
               boolean sw = (Math.atan2(i + 0.5, -(j + 0.5)) / (Math.PI * 2) + 1.0) % 1.0 < done;
               if (sw) {
                  s.px(cx + i, cy + j, d > r - 5 ? T.b() : CloverTexelSurface.mix(T.d(), P.ink, 0.3));
               }
            }
         }
      }

      if (ready) {
         Map<Character, Integer> pal = new HashMap<>(Map.of('l', T.l(), 'b', T.b(), 'd', T.d()));
         if (T.h() != null) {
            pal.put('h', T.h());
         }

         s.sprite(cx - 2, cy - 2, new String[]{"..h..", ".hlb.", "hlbbd", ".bbd.", "..d.."}, pal);
      } else if (text != null && !text.isEmpty()) {
         boolean big = CloverTexelSurface.measure(text, "text", null, 1) <= 2 * r - 10;
         inkText(
            s,
            text,
            cx,
            cy - (big ? 3 : 2),
            P,
            CloverTexelSurface.Text.of(big ? "text" : "micro").colour(held ? P.textDim : P.hi).align(CloverTexelSurface.Align.CENTRE).tracking(big ? null : 1)
         );
      }
   }

   private static List<String> wrapN(String text, String face, int w, int max) {
      List<String> lines = new ArrayList<>(StatSheetPaint.wrapWords(text, face, w, null));
      if (lines.size() > max) {
         lines = new ArrayList<>(lines.subList(0, max));
         lines.set(max - 1, lines.get(max - 1).replaceAll("[ .,]*$", "") + "...");
      }

      return lines;
   }

   private static void cardBody(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, String state) {
      StatSheetPaint.band(s, x, y, w, h, P, true);
      CloverUiThemes.Tones rim = state.equals("selected") ? P.gold : (state.equals("hover") ? P.leaf : P.goldDim);
      StatSheetPaint.rim(s, x + 1, y + 1, w - 2, h - 2, P, 2, rim, !state.equals("selected"));
   }

   private static void equippedMark(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P) {
      s.rect(x, y, 9, 9, P.ink);
      StatSheetPaint.diamond(s, x + 2, y + 2, P, true);
   }

   private static void cooldownLine(
      CloverTexelSurface s, int x, int y, int w, StatSheetPaint.Pal P, StatSheetLayout.Lang L, String label, int total, double left, CloverUiThemes.Tones tones
   ) {
      type(s, label, x, y, micro(P.textMute));
      if (left > 0.0) {
         double k = 1.0 - left / total;
         s.rect(x, y + 8, w, 3, P.ink);
         s.rect(x + 1, y + 9, Math.max(0, (int)Math.round((w - 2) * k)), 1, tones.l());
         type(s, L.tr("blockclover.screen.relics.ready_in", (int)Math.ceil(left)), x + w, y, micro(P.hi).align(CloverTexelSurface.Align.RIGHT));
      } else {
         type(s, L.tr("blockclover.screen.relics.seconds", total), x + w, y, micro(P.head).align(CloverTexelSurface.Align.RIGHT));
      }
   }

   public static void paintTomeCard(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P, StatSheetLayout.Lang L, RelicPaint.TomeCard m) {
      int w = 248;
      RelicCatalog.Tome tome = m.tome();
      CloverUiThemes.Tones T = tome != null ? tomeGlow(tome.tint()) : P.goldDim;
      cardBody(s, x, y, w, 88, P, m.state());
      int nx = x + 7;
      int ny = y + 8;
      paintNiche(s, nx, ny, 52, 72, P, 1, tome != null && !m.unknown() ? T.b() : null);
      if (tome != null) {
         paintTomeCover(s, nx + 6, ny + 8, tome, P, m.unknown() ? "unknown" : "lit", true);
      } else {
         for (int j = 0; j < 56; j++) {
            for (int i = 0; i < 40; i++) {
               if ((i == 0 || i == 39 || j == 0 || j == 55 || i == 5) && (i + j) % 3 != 0) {
                  s.px(nx + 6 + i, ny + 8 + j, STONE.hOrL());
               }
            }
         }
      }

      if (m.equipped()) {
         equippedMark(s, nx + 1, ny + 1, P);
      }

      String name = tome == null
         ? L.tr("blockclover.screen.relics.slot.tome.empty")
         : (m.unknown() ? L.tr("blockclover.screen.relics.unknown.tome") : name(L, tome.id()).toUpperCase(Locale.ROOT));
      int rx = nx + 52 + 8;
      int rw = x + w - 8 - rx;
      type(s, L.tr("blockclover.screen.relics.slot.tome"), rx, y + 9, micro(P.textMute));
      if (m.key() != null) {
         keycap(s, x + w - 8 - capWidth(m.key()), y + 7, m.key(), P);
      }

      type(s, name, rx, y + 22, CloverTexelSurface.Text.of("text").colour(tome != null && !m.unknown() ? P.hi : P.textDim).shadow(P.textShadow).maxWidth(rw));
      if (tome == null) {
         type(
            s,
            m.owned() > 0 ? L.tr("blockclover.screen.relics.slot.owned", m.owned()) : L.tr("blockclover.screen.relics.slot.none"),
            rx,
            y + 36,
            micro(m.owned() > 0 ? P.head : P.textMute)
         );
      } else {
         paintWords(s, rx, y + 35, tome, P, L, m.tier(), m.unknown());
         if (m.fits() && !m.unknown()) {
            chip(s, L.tr("blockclover.screen.relics.fits"), rx + 66, y + 37, P.leaf);
         }

         if (m.unknown()) {
            type(s, L.tr("blockclover.screen.relics.unknown.tome.hint"), rx, y + 54, micro(P.textMute).maxWidth(rw));
         } else {
            cooldownLine(s, rx, y + 54, rw, P, L, L.tr("blockclover.screen.relics.cooldown"), tome.cooldown(), m.left(), T);
         }
      }
   }

   public static void paintScrollCard(
      CloverTexelSurface s, int x, int y, StatSheetPaint.Pal P, StatSheetLayout.Lang L, RelicPaint.ScrollCard m, int slotCooldown
   ) {
      int w = 248;
      RelicCatalog.Scroll scroll = m.scroll();
      CloverUiThemes.Tones E = scroll != null ? element(scroll.element()) : P.goldDim;
      String look = m.unknown() ? "unknown" : (scroll != null && m.count() <= 0 ? "dim" : "lit");
      boolean known = scroll != null && !m.unknown();
      cardBody(s, x, y, w, 88, P, m.state());
      int nx = x + 7;
      int ny = y + 8;
      paintNiche(s, nx, ny, 52, 72, P, 2, known && m.count() > 0 ? E.b() : null);
      if (scroll != null) {
         paintScrollOpen(s, nx + 6, ny + 10, scroll, P, look, true);
      } else {
         for (int j = 0; j < 52; j++) {
            for (int i = 0; i < 40; i++) {
               if ((j == 0 || j == 5 || j == 46 || j == 51 || (i == 4 || i == 35) && j > 5 && j < 46) && (i + j) % 3 != 0) {
                  s.px(nx + 6 + i, ny + 10 + j, STONE.hOrL());
               }
            }
         }
      }

      if (m.unknown()) {
         inkText(s, "?", nx + 26.0, ny + 30, P, CloverTexelSurface.Text.of("display").colour(P.textMute).align(CloverTexelSurface.Align.CENTRE));
      }

      if (m.equipped()) {
         equippedMark(s, nx + 1, ny + 1, P);
      }

      String name = scroll == null
         ? L.tr("blockclover.screen.relics.slot.scroll.empty")
         : (m.unknown() ? L.tr("blockclover.screen.relics.unknown.scroll") : name(L, scroll.id()).toUpperCase(Locale.ROOT));
      String countText = L.tr("blockclover.screen.relics.count", m.count());
      int countColour = m.count() > 0 ? P.hi : P.down;
      int rx = nx + 52 + 8;
      int rw = x + w - 8 - rx;
      type(s, L.tr("blockclover.screen.relics.slot.scroll"), rx, y + 9, micro(P.textMute));
      if (m.key() != null) {
         keycap(s, x + w - 8 - capWidth(m.key()), y + 7, m.key(), P);
      }

      List<String> lines = wrapN(name, "text", rw, 2);

      for (int ix = 0; ix < lines.size(); ix++) {
         type(s, lines.get(ix), rx, y + 22 + ix * 10, CloverTexelSurface.Text.of("text").colour(known ? P.hi : P.textDim).shadow(P.textShadow));
      }

      int ly = y + 27 + lines.size() * 10;
      if (scroll == null) {
         type(
            s,
            m.owned() > 0L ? L.tr("blockclover.screen.relics.slot.owned", m.owned()) : L.tr("blockclover.screen.relics.slot.none"),
            rx,
            ly,
            micro(m.owned() > 0L ? P.head : P.textMute)
         );
      } else if (m.unknown()) {
         type(s, L.tr("blockclover.screen.relics.unknown.scroll.hint"), rx, ly, micro(P.textMute).maxWidth(rw));
      } else {
         int cw = chip(s, elementWord(L, scroll.element()), rx, ly, E);
         String held = L.tr("blockclover.screen.relics.held");
         type(s, held, rx + cw + 8, ly, micro(P.textMute));
         type(
            s,
            countText,
            rx + cw + 8 + CloverTexelSurface.measure(held, "micro", 1, 1) + 5,
            ly - 1,
            CloverTexelSurface.Text.of("text").colour(countColour).shadow(P.textShadow)
         );
         cooldownLine(s, rx, y + 62, rw, P, L, L.tr("blockclover.screen.relics.slot_cooldown"), slotCooldown, m.left(), E);
      }
   }

   public record ScrollCard(
      @Nullable RelicCatalog.Scroll scroll, String state, boolean unknown, boolean equipped, int count, double left, @Nullable String key, long owned
   ) {
   }

   public record TomeCard(
      @Nullable RelicCatalog.Tome tome, String state, boolean unknown, boolean equipped, int tier, double left, @Nullable String key, boolean fits, int owned
   ) {
   }
}

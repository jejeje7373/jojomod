package com.blockclover.client.ui.paint;

import com.blockclover.ceremony.GrimoireRoles;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.locale.Language;
import org.jspecify.annotations.Nullable;

public final class GrimoireRoleEmblems {
   public static final int SIZE = 12;
   public static final Map<String, String[]> EMBLEMS = Map.of(
      "melee",
      new String[]{
         "........oooo",
         ".......ohhlo",
         "......ohllbo",
         ".....ohllbo.",
         ".oo.ohllbo..",
         "oldoollbo...",
         "obbdolbo....",
         ".obbdoo.....",
         "..obbdo.....",
         ".olooddo....",
         "olbo.odo....",
         "ooo...oo...."
      },
      "ranged",
      new String[]{
         ".....ooooooo",
         ".....ohhllbo",
         "......ohllbo",
         "......oolbbo",
         "......olobdo",
         ".....olo.odo",
         "ooooolo...o.",
         "ollbbo......",
         ".oobbo......",
         ".odolo......",
         ".ooolo......",
         "...ooo......"
      },
      "healer",
      new String[]{
         "....oooo....",
         "....ohlo....",
         "....ohlo....",
         "....ollo....",
         "ooooollooooo",
         "ohhllllllbbo",
         "ollllbbbbbdo",
         "ooooobboooo.",
         "....obdo....",
         "....obdo....",
         "....oddo....",
         "....oooo...."
      },
      "control",
      new String[]{
         "..oooo......",
         ".ohhllo.....",
         "ohl..lbo....",
         "ol...obooo..",
         "ol..olbllbo.",
         "ol.ol.bo.bdo",
         "obbblbo...do",
         ".oo.loo...do",
         "..obl....bdo",
         "...obbbbddo.",
         "....oooooo..",
         "............"
      },
      "support",
      new String[]{
         "ooo.........",
         "ohoooooooooo",
         "olhhhllllbbo",
         "olhllllbbbo.",
         "ollllbbbbo..",
         "olllbbbbddo.",
         "olbbbbbddddo",
         "oboooooooooo",
         "obo.........",
         "obo.........",
         "odo.........",
         "ooo........."
      },
      "defender",
      new String[]{
         "oooooooooooo",
         "ohhlllbbbbdo",
         "ohllllbbbbdo",
         "olllllbbbbdo",
         "olllllbbbddo",
         "olllllbbbddo",
         "oollllbbbdoo",
         ".olllbbbddo.",
         ".oollbbddoo.",
         "..oolbddoo..",
         "...oobdoo...",
         "....oooo...."
      }
   );
   private static final CloverTexelSurface.Text NAME = CloverTexelSurface.Text.of("text").tracking(1);
   private static final CloverTexelSurface.Text WORD = CloverTexelSurface.Text.of("micro").tracking(1);

   private GrimoireRoleEmblems() {
   }

   @Nullable
   public static GrimoireRoleEmblems.Words words(@Nullable String book) {
      GrimoireRoles.Role r = GrimoireRoles.of(book);
      return r == null
         ? null
         : new GrimoireRoleEmblems.Words(r.emblem(), lang(r.nameKey(), r.name()), lang(r.kindKey(), r.word()), lang(r.lineKey(), r.line()));
   }

   private static String lang(String key, String english) {
      Language l = Language.getInstance();
      return l.has(key) ? l.getOrDefault(key) : english;
   }

   private static String up(String text) {
      return text.toUpperCase(Locale.ROOT);
   }

   public static void paintEmblem(CloverTexelSurface s, String emblem, int x, int y, CloverUiThemes.Tones glow, int ink, int k) {
      String[] rows = EMBLEMS.get(emblem);

      for (int j = 0; j < rows.length; j++) {
         for (int i = 0; i < rows[j].length(); i++) {
            int c = switch (rows[j].charAt(i)) {
               case 'b' -> glow.b();
               default -> -1;
               case 'd' -> glow.d();
               case 'h' -> glow.hOrL();
               case 'l' -> glow.l();
               case 'o' -> ink;
            };
            if (c != -1) {
               s.rect(x + i * k, y + j * k, k, k, c);
            }
         }
      }
   }

   public static int[] size(@Nullable String book, GrimoireRoleEmblems.Form form, int width) {
      GrimoireRoleEmblems.Words r = words(book);
      if (r == null) {
         return new int[]{0, 0};
      } else if (form == GrimoireRoleEmblems.Form.SHORT) {
         return new int[]{15 + CloverTexelSurface.measure(up(r.name()), WORD) + 9 + CloverTexelSurface.measure(up(r.word()), WORD), 12};
      } else {
         int row = 17 + CloverTexelSurface.measure(up(r.name()), NAME) + 13 + CloverTexelSurface.measure(up(r.word()), WORD);
         if (form == GrimoireRoleEmblems.Form.TAG) {
            return new int[]{row + 11, 16};
         } else {
            return form == GrimoireRoleEmblems.Form.LINE
               ? new int[]{row, 12}
               : new int[]{width, 28 + StatSheetPaint.wrapWords(r.line(), "text", width, null).size() * 10};
         }
      }
   }

   public static int[] paint(
      CloverTexelSurface s, @Nullable String book, int x, int y, StatSheetPaint.Pal P, CloverUiThemes.Tones glow, GrimoireRoleEmblems.Form form, int width
   ) {
      GrimoireRoleEmblems.Words r = words(book);
      if (r == null) {
         return new int[]{0, 0};
      } else {
         int[] wh = size(book, form, width);
         int w = wh[0];
         int h = wh[1];
         if (form == GrimoireRoleEmblems.Form.SHORT) {
            paintEmblem(s, r.emblem(), x, y, glow, P.ink, 1);
            int mx = x + 15 + s.type(up(r.name()), x + 15, y + 4, WORD.colour(glow.l()).shadow(P.ink)) + 4;
            s.px(mx, y + 6, glow.b());
            s.type(up(r.word()), mx + 5, y + 4, WORD.colour(P.bright).shadow(P.ink));
         } else if (form != GrimoireRoleEmblems.Form.TAG && form != GrimoireRoleEmblems.Form.LINE) {
            paintEmblem(s, r.emblem(), x, y, glow, P.ink, 2);
            s.type(up(r.name()), x + 30, y + 2, NAME.colour(glow.l()).shadow(P.ink));
            s.type(up(r.word()), x + 30, y + 15, WORD.colour(P.bright).shadow(P.ink));
            List<String> rows = StatSheetPaint.wrapWords(r.line(), "text", width, null);

            for (int i = 0; i < rows.size(); i++) {
               s.type(rows.get(i), x, y + 29 + i * 10, CloverTexelSurface.Text.of("text").colour(P.text).shadow(P.ink));
            }
         } else {
            boolean tag = form == GrimoireRoleEmblems.Form.TAG;
            int ex = x + (tag ? 5 : 0);
            int ey = y + (tag ? 2 : 0);
            Integer shadow = tag ? null : P.ink;
            if (tag) {
               s.rect(x + 1, y, w - 2, h, glow.d());
               s.rect(x, y + 1, w, h - 2, glow.d());
               s.hline(x + 1, y, w - 2, glow.b());
               s.vline(x, y + 1, h - 2, glow.b());
               s.rect(x + 1, y + 1, w - 2, h - 2, P.ink);
            }

            paintEmblem(s, r.emblem(), ex, ey, glow, P.ink, 1);
            int nx = ex + 17;
            int nw = s.type(up(r.name()), nx, ey + 3, NAME.colour(glow.l()).shadow(shadow));
            int mx = nx + nw + 6;
            s.px(mx, ey + 5, glow.b());
            s.px(mx - 1, ey + 6, glow.b());
            s.px(mx + 1, ey + 6, glow.b());
            s.px(mx, ey + 7, glow.b());
            s.px(mx, ey + 6, glow.hOrL());
            s.type(up(r.word()), nx + nw + 13, ey + 4, WORD.colour(P.bright).shadow(shadow));
         }

         return new int[]{w, h};
      }
   }

   public static enum Form {
      SHORT,
      TAG,
      LINE,
      FULL;
   }

   public record Words(String emblem, String name, String word, String line) {
   }
}

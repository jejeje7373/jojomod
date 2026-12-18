package com.blockclover.client.ui.skilltree;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public final class SkillTreeTheme {
   static final String PATH = "/assets/blockclover/ui/skill_tree_themes.json";
   @Nullable
   private static JsonObject file;
   private static boolean read;
   private static final Map<String, StatSheetPaint.Pal> PALS = new ConcurrentHashMap<>();
   public static final int HUE = 48;

   private SkillTreeTheme() {
   }

   @Nullable
   public static synchronized JsonObject file() {
      if (!read) {
         read = true;

         try (InputStream in = SkillTreeTheme.class.getResourceAsStream("/assets/blockclover/ui/skill_tree_themes.json")) {
            if (in != null) {
               file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
         } catch (IOException var5) {
            throw new UncheckedIOException("Failed reading /assets/blockclover/ui/skill_tree_themes.json", var5);
         }
      }

      return file;
   }

   @Nullable
   public static SkillTreeTheme.Book book(@Nullable JsonObject file, String book) {
      if (file != null && file.has("books") && file.has("motifs")) {
         JsonObject entry = file.getAsJsonObject("books").getAsJsonObject(book);
         if (entry != null && entry.has("motif")) {
            String id = entry.get("motif").getAsString();
            JsonObject m = file.getAsJsonObject("motifs").getAsJsonObject(id);
            if (m == null) {
               return null;
            } else {
               List<String> rows = m.getAsJsonArray("rows").asList().stream().<String>map(JsonElement::getAsString).toList();
               SkillTreeTheme.Motif motif = new SkillTreeTheme.Motif(id, m.get("flip").getAsString(), rows);
               return new SkillTreeTheme.Book(
                  hex(entry, "cover"),
                  hex(entry, "page"),
                  hex(entry, "ground"),
                  hex(entry, "panel"),
                  hex(entry, "button"),
                  hex(entry, "primary"),
                  hexes(entry, "accent"),
                  motif,
                  hexes(entry, "motifTones")
               );
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static StatSheetPaint.Pal forBook(String book) {
      return PALS.computeIfAbsent(book, b -> themed(book(file(), b)));
   }

   public static StatSheetPaint.Pal themed(@Nullable SkillTreeTheme.Book th) {
      if (th == null) {
         return StatSheetLayout.pal();
      } else {
         CloverUiThemes.Palette base = CloverUiThemes.grimoire();
         int ink = base.c("ink");
         int ground = th.ground();
         int button = th.button();
         int primary = th.primary();
         JsonObject j = base.json().deepCopy();
         j.add("cover", tri(th.cover()));
         j.add("page", tri(th.page()));
         j.addProperty("well", CloverTexelSurface.shade(ground, -0.2));
         JsonObject b = new JsonObject();
         b.addProperty("b", button);
         b.addProperty("hover", CloverTexelSurface.shade(button, 0.08));
         b.addProperty("down", CloverTexelSurface.shade(button, -0.27));
         b.addProperty("off", CloverTexelSurface.shade(button, -0.33));
         j.add("button", b);
         JsonObject p = j.getAsJsonObject("primary");
         p.addProperty("b", primary);
         p.addProperty("hover", CloverTexelSurface.shade(primary, 0.06));
         p.addProperty("down", CloverTexelSurface.shade(primary, -0.2));
         int[] a = th.accent();
         int[] mt = th.motifTones();
         SkillTreeTheme.World world = new SkillTreeTheme.World(
            ground,
            th.panel(),
            StatSheetPaint.tones(a[0], a[1], a[2]),
            StatSheetPaint.tones(a[0], a[1], CloverTexelSurface.mix(a[1], a[2], 0.35)),
            StatSheetPaint.tones(mt[0], mt[1], mt[2], mt[3]),
            ink,
            th.motif(),
            Map.of('k', ink, 'd', mt[0], 'b', mt[1], 'l', mt[2], 's', mt[3])
         );
         JsonObject caps = j.deepCopy();
         caps.addProperty("touches", false);
         return new SkillTreeTheme.Themed(new CloverUiThemes.Palette(j), world, new StatSheetPaint.Pal(new CloverUiThemes.Palette(caps)));
      }
   }

   public static SkillTreeTheme.World world(StatSheetPaint.Pal P) {
      return P instanceof SkillTreeTheme.Themed t
         ? t.tree
         : new SkillTreeTheme.World(
            CloverTexelSurface.mix(P.page.b(), P.well, 0.6), null, StatSheetPaint.tones(P.gold.d(), P.gold.b(), P.hi), P.gold, P.leaf, P.leafO, null, Map.of()
         );
   }

   public static int chroma(int c) {
      int r = c >> 16 & 0xFF;
      int g = c >> 8 & 0xFF;
      int b = c & 0xFF;
      return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
   }

   public static SkillTreeTheme.Owned ownedTones(int[] A, StatSheetPaint.Pal P) {
      for (int c : A) {
         if (chroma(c) >= 48) {
            return new SkillTreeTheme.Owned(A[4], A[2], A[1]);
         }
      }

      CloverUiThemes.Tones X = world(P).accent();
      return new SkillTreeTheme.Owned(X.l(), X.b(), X.b());
   }

   public static StatSheetPaint.Pal caps(StatSheetPaint.Pal P) {
      return P instanceof SkillTreeTheme.Themed t ? t.caps : P;
   }

   private static JsonObject tri(int c) {
      JsonObject o = new JsonObject();
      o.addProperty("d", CloverTexelSurface.shade(c, -0.25));
      o.addProperty("b", c);
      o.addProperty("l", CloverTexelSurface.shade(c, 0.06));
      return o;
   }

   private static int hex(JsonObject o, String key) {
      return Integer.parseInt(o.get(key).getAsString().substring(1), 16);
   }

   private static int[] hexes(JsonObject o, String key) {
      JsonArray a = o.getAsJsonArray(key);
      int[] out = new int[a.size()];

      for (int i = 0; i < out.length; i++) {
         out[i] = Integer.parseInt(a.get(i).getAsString().substring(1), 16);
      }

      return out;
   }

   public record Book(int cover, int page, int ground, int panel, int button, int primary, int[] accent, SkillTreeTheme.Motif motif, int[] motifTones) {
   }

   public record Motif(String id, String flip, List<String> rows) {
   }

   public record Owned(int ink, int haloInner, int haloOuter) {
   }

   public static final class Themed extends StatSheetPaint.Pal {
      public final SkillTreeTheme.World tree;
      public final StatSheetPaint.Pal caps;

      Themed(CloverUiThemes.Palette p, SkillTreeTheme.World tree, StatSheetPaint.Pal caps) {
         super(p);
         this.tree = tree;
         this.caps = caps;
      }
   }

   public record World(
      int ground,
      @Nullable Integer panel,
      CloverUiThemes.Tones accent,
      CloverUiThemes.Tones edge,
      CloverUiThemes.Tones leaf,
      int leafO,
      @Nullable SkillTreeTheme.Motif motif,
      Map<Character, Integer> motifPal
   ) {
   }
}

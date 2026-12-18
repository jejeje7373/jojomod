package com.blockclover.appearance;

import com.blockclover.BlockClover;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class RaceLookRules {
   public static final String RESOURCE = "/blockclover/race_looks.json";
   public static final String MARK_FIELD = "raceMark";
   public static final String NO_MARK = "none";
   public static final String DEFAULT_COLOR = "default";
   public static final Set<String> HAT_COLORS = Set.of(
      "plum", "midnight", "forest", "wine", "charcoal", "umber", "slate", "crimson", "amethyst", "teal", "ivory"
   );
   public static final Set<String> HORN_COLORS = Set.of("black", "olive", "crimson", "bone", "ashen", "violet", "bronze", "jade");
   public static final double MIN_SCALE = 0.5;
   public static final double MAX_SCALE = 1.5;
   private static final Map<String, RaceLookRules.Look> FALLBACK = Map.of("dwarf", new RaceLookRules.Look(0.9, List.of()));
   private static Map<String, RaceLookRules.Look> loaded;

   private RaceLookRules() {
   }

   public static synchronized Map<String, RaceLookRules.Look> get() {
      if (loaded == null) {
         try (InputStream in = RaceLookRules.class.getResourceAsStream("/blockclover/race_looks.json")) {
            loaded = in == null ? FALLBACK : parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (RuntimeException | IOException var5) {
            BlockClover.LOGGER.error("Cannot read {}; races use the plain look", "/blockclover/race_looks.json", var5);
            loaded = FALLBACK;
         }
      }

      return loaded;
   }

   public static Map<String, RaceLookRules.Look> parse(JsonObject root) {
      Map<String, RaceLookRules.Look> out = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : root.entrySet()) {
         if (e.getValue().isJsonObject()) {
            JsonObject o = e.getValue().getAsJsonObject();
            double scale = o.has("scale") ? o.get("scale").getAsDouble() : 1.0;
            List<String> marks = new ArrayList<>();
            if (o.has("raceMark") && o.get("raceMark").isJsonArray()) {
               o.getAsJsonArray("raceMark").forEach(m -> marks.add(m.getAsString()));
            }

            out.put(e.getKey(), new RaceLookRules.Look(scale, List.copyOf(marks)));
         }
      }

      return Map.copyOf(out);
   }

   public static RaceLookRules.Look look(Map<String, RaceLookRules.Look> table, String race) {
      return race == null ? RaceLookRules.Look.PLAIN : table.getOrDefault(race, RaceLookRules.Look.PLAIN);
   }

   public static double scale(Map<String, RaceLookRules.Look> table, String race) {
      double s = look(table, race).scale();
      return Double.isFinite(s) ? Math.clamp(s, 0.5, 1.5) : 1.0;
   }

   public static String mark(Map<String, RaceLookRules.Look> table, String race, UUID player) {
      List<String> marks = look(table, race).marks();
      return !marks.isEmpty() && player != null ? marks.get(pick(player, marks.size())) : "none";
   }

   public static String mark(Map<String, RaceLookRules.Look> table, String race, UUID player, @Nullable String hatColor, @Nullable String hornColor) {
      return recolorMark(mark(table, race, player), hatColor, hornColor);
   }

   @Nullable
   public static RaceLookRules.MarkShape parseShape(@Nullable String mark) {
      if (mark == null || mark.isEmpty() || "none".equals(mark)) {
         return null;
      } else if (mark.startsWith("witch_hat_felt_")) {
         return new RaceLookRules.MarkShape("hat", "felt", mark.substring("witch_hat_felt_".length()));
      } else if (mark.startsWith("witch_hat_")) {
         return new RaceLookRules.MarkShape("hat", "sash", mark.substring("witch_hat_".length()));
      } else {
         if (mark.startsWith("devil_horns_")) {
            String rest = mark.substring("devil_horns_".length());
            int sep = rest.indexOf(95);
            if (sep > 0 && sep + 1 < rest.length()) {
               String shape = rest.substring(0, sep);
               if ("nub".equals(shape) || "ram".equals(shape) || "tall".equals(shape)) {
                  return new RaceLookRules.MarkShape("horns", shape, rest.substring(sep + 1));
               }
            }
         }

         return mark.startsWith("elf_ears_") ? new RaceLookRules.MarkShape("ears", mark, "") : null;
      }
   }

   public static String recolorMark(@Nullable String baseMark, @Nullable String hatColor, @Nullable String hornColor) {
      if (baseMark != null && !baseMark.isEmpty() && !"none".equals(baseMark)) {
         RaceLookRules.MarkShape parsed = parseShape(baseMark);
         if (parsed == null) {
            return baseMark;
         } else if ("hat".equals(parsed.kind())) {
            return hatColor != null && !"default".equals(hatColor) && HAT_COLORS.contains(hatColor)
               ? ("felt".equals(parsed.shape()) ? "witch_hat_felt_" : "witch_hat_") + hatColor
               : baseMark;
         } else if (!"horns".equals(parsed.kind())) {
            return baseMark;
         } else {
            return hornColor != null && !"default".equals(hornColor) && HORN_COLORS.contains(hornColor)
               ? "devil_horns_" + parsed.shape() + "_" + hornColor
               : baseMark;
         }
      } else {
         return "none";
      }
   }

   static int pick(UUID player, int n) {
      long h = player.getMostSignificantBits() * -7046029254386353131L ^ player.getLeastSignificantBits();
      h ^= h >>> 33;
      h *= -49064778989728563L;
      h ^= h >>> 33;
      return (int)Math.floorMod(h, (long)n);
   }

   public static CloverAppearance withMark(CloverAppearance look, String mark) {
      return look.get("raceMark") == null ? look : look.with("raceMark", mark);
   }

   public record Look(double scale, List<String> marks) {
      public static final RaceLookRules.Look PLAIN = new RaceLookRules.Look(1.0, List.of());
   }

   public record MarkShape(String kind, String shape, String color) {
   }
}

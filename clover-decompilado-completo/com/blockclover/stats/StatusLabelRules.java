package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.blockclover.squad.PlayerSquad;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

public final class StatusLabelRules {
   public static final List<String> IDS = List.of(
      "royal",
      "noble",
      "commoner",
      "peasant",
      "devil_lowest",
      "devil_low",
      "devil_mid",
      "devil_high",
      "devil_highest",
      "golden_dawn",
      "silver_eagles",
      "black_bulls",
      "crimson_lion",
      "blue_rose",
      "green_mantis",
      "coral_peacock",
      "purple_orca",
      "aqua_deer"
   );
   public static final String NONE = "";
   public static final int FIRST_CODE_POINT = 57344;
   public static final String MAP_RESOURCE = "/blockclover/status_labels.map.json";
   public static final int DEFAULT_LINE_STEP = 10;
   public static final int LABEL_HEIGHT = 9;
   private static final Map<String, Integer> FALLBACK_WIDTHS = Map.ofEntries(
      Map.entry("royal", 50),
      Map.entry("noble", 43),
      Map.entry("commoner", 54),
      Map.entry("peasant", 43),
      Map.entry("devil_lowest", 18),
      Map.entry("devil_low", 37),
      Map.entry("devil_mid", 61),
      Map.entry("devil_high", 67),
      Map.entry("devil_highest", 61),
      Map.entry("golden_dawn", 74),
      Map.entry("silver_eagles", 80),
      Map.entry("black_bulls", 68),
      Map.entry("crimson_lion", 74),
      Map.entry("blue_rose", 56),
      Map.entry("green_mantis", 79),
      Map.entry("coral_peacock", 80),
      Map.entry("purple_orca", 70),
      Map.entry("aqua_deer", 59)
   );
   private static final Map<String, Integer> FALLBACK_TONES = Map.ofEntries(
      Map.entry("royal", 15251772),
      Map.entry("noble", 8037616),
      Map.entry("commoner", 4495948),
      Map.entry("peasant", 9857594),
      Map.entry("devil_lowest", 6972000),
      Map.entry("devil_low", 9058844),
      Map.entry("devil_mid", 12593702),
      Map.entry("devil_high", 11014214),
      Map.entry("devil_highest", 15757328),
      Map.entry("golden_dawn", 16103466),
      Map.entry("silver_eagles", 11845586),
      Map.entry("black_bulls", 2368554),
      Map.entry("crimson_lion", 14822434),
      Map.entry("blue_rose", 2779872),
      Map.entry("green_mantis", 7389740),
      Map.entry("coral_peacock", 15889004),
      Map.entry("purple_orca", 9194722),
      Map.entry("aqua_deer", 3984066)
   );
   private static final Map<String, Integer> FALLBACK_EMBLEM_WIDTHS = Map.ofEntries(
      Map.entry("royal", 9),
      Map.entry("noble", 7),
      Map.entry("devil_low", 9),
      Map.entry("devil_mid", 9),
      Map.entry("devil_high", 9),
      Map.entry("devil_highest", 11),
      Map.entry("golden_dawn", 9),
      Map.entry("silver_eagles", 11),
      Map.entry("black_bulls", 9),
      Map.entry("crimson_lion", 9),
      Map.entry("blue_rose", 7),
      Map.entry("green_mantis", 9),
      Map.entry("coral_peacock", 7),
      Map.entry("purple_orca", 9),
      Map.entry("aqua_deer", 9)
   );
   private static final Map<String, Integer> FALLBACK_EMBLEM_ROWS = Map.ofEntries(
      Map.entry("royal", 0),
      Map.entry("noble", 1),
      Map.entry("devil_low", 2),
      Map.entry("devil_mid", 3),
      Map.entry("devil_high", 4),
      Map.entry("devil_highest", 5),
      Map.entry("golden_dawn", 6),
      Map.entry("silver_eagles", 7),
      Map.entry("black_bulls", 8),
      Map.entry("crimson_lion", 9),
      Map.entry("blue_rose", 10),
      Map.entry("green_mantis", 11),
      Map.entry("coral_peacock", 12),
      Map.entry("purple_orca", 13),
      Map.entry("aqua_deer", 14)
   );
   private static volatile StatusLabelRules.Loaded loaded;

   private StatusLabelRules() {
   }

   public static String status(StatsTable table, PlayerStats stats) {
      return label(table, stats, "");
   }

   public static String label(StatsTable table, PlayerStats stats, String squad) {
      if (!stats.rolled()) {
         return "";
      } else if (PlayerSquad.valid(squad)) {
         return squad;
      } else {
         StatsTable.Race race = StatRules.findRace(table, stats.race());
         String cls = StatRules.findClass(race, stats.cls()).id();
         String id = race.ranked() ? "devil_" + cls : cls;
         return IDS.contains(id) ? id : "";
      }
   }

   public static int codePoint(String id) {
      Integer cp = loaded().codePoints().get(id);
      return cp == null ? -1 : cp;
   }

   public static String word(String id) {
      String text = loaded().words().getOrDefault(id, id.replace('_', ' '));
      StringBuilder out = new StringBuilder();

      for (String part : text.toLowerCase(Locale.ROOT).split(" ")) {
         if (!part.isEmpty()) {
            out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
         }
      }

      return out.toString();
   }

   public static Map<String, String> parseWords(JsonObject root) {
      Map<String, String> out = new HashMap<>();
      if (root.has("labels") && root.get("labels").isJsonObject()) {
         for (Entry<String, JsonElement> entry : root.getAsJsonObject("labels").entrySet()) {
            if (entry.getValue().isJsonObject() && entry.getValue().getAsJsonObject().has("text")) {
               out.put(entry.getKey(), entry.getValue().getAsJsonObject().get("text").getAsString());
            }
         }
      }

      return Map.copyOf(out);
   }

   public static int lineStep() {
      return loaded().lineStep();
   }

   public static int width(String id) {
      return loaded().widths().getOrDefault(id, 0);
   }

   public static int tone(String id) {
      return loaded().tones().getOrDefault(id, -1);
   }

   public static int emblemWidth(String id) {
      return loaded().emblemWidths().getOrDefault(id, 0);
   }

   public static int emblemRow(String id) {
      return loaded().emblemRows().getOrDefault(id, -1);
   }

   public static int atlasRow(String id) {
      return IDS.indexOf(id);
   }

   private static Map<String, Integer> parseIntField(JsonObject root, String field, Map<String, Integer> fallback) {
      Map<String, Integer> out = new HashMap<>(fallback);
      if (root.has("labels") && root.get("labels").isJsonObject()) {
         for (Entry<String, JsonElement> entry : root.getAsJsonObject("labels").entrySet()) {
            if (entry.getValue().isJsonObject() && entry.getValue().getAsJsonObject().has(field)) {
               out.put(entry.getKey(), entry.getValue().getAsJsonObject().get(field).getAsInt());
            }
         }
      }

      return Map.copyOf(out);
   }

   public static Map<String, Integer> fallbackMap() {
      Map<String, Integer> map = new HashMap<>();

      for (int i = 0; i < IDS.size(); i++) {
         map.put(IDS.get(i), 57344 + i);
      }

      return Map.copyOf(map);
   }

   public static Map<String, Integer> parseMap(JsonObject root) {
      JsonObject labels = root.has("labels") && root.get("labels").isJsonObject() ? root.getAsJsonObject("labels") : root;
      Map<String, Integer> map = new HashMap<>(fallbackMap());

      for (String id : IDS) {
         JsonElement value = labels.get(id);
         if (value != null && value.isJsonObject()) {
            value = value.getAsJsonObject().get("codePoint");
         }

         if (value != null && value.isJsonPrimitive()) {
            if (value.getAsJsonPrimitive().isNumber()) {
               map.put(id, value.getAsInt());
            } else {
               String text = value.getAsString();
               map.put(id, text.startsWith("U+") ? Integer.parseInt(text.substring(2), 16) : text.codePointAt(0));
            }
         }
      }

      return Map.copyOf(map);
   }

   private static StatusLabelRules.Loaded loaded() {
      StatusLabelRules.Loaded snapshot = loaded;
      if (snapshot != null) {
         return snapshot;
      } else {
         synchronized (StatusLabelRules.class) {
            snapshot = loaded;
            if (snapshot != null) {
               return snapshot;
            } else {
               Map<String, Integer> map = fallbackMap();
               Map<String, String> parsedWords = Map.of();
               Map<String, Integer> parsedWidths = FALLBACK_WIDTHS;
               Map<String, Integer> parsedTones = FALLBACK_TONES;
               Map<String, Integer> parsedEmblemWidths = FALLBACK_EMBLEM_WIDTHS;
               Map<String, Integer> parsedEmblemRows = FALLBACK_EMBLEM_ROWS;
               int step = 10;

               try (InputStream in = StatusLabelRules.class.getResourceAsStream("/blockclover/status_labels.map.json")) {
                  if (in != null) {
                     JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                     map = parseMap(root);
                     parsedWords = parseWords(root);
                     parsedWidths = parseIntField(root, "width", FALLBACK_WIDTHS);
                     parsedTones = parseIntField(root, "tone", FALLBACK_TONES);
                     parsedEmblemWidths = parseIntField(root, "emblemWidth", FALLBACK_EMBLEM_WIDTHS);
                     parsedEmblemRows = parseIntField(root, "emblemRow", FALLBACK_EMBLEM_ROWS);
                     if (root.has("lineStep")) {
                        step = root.get("lineStep").getAsInt();
                     }
                  }
               } catch (Exception var15) {
                  BlockClover.LOGGER.warn("Status labels: cannot read {}, using the fallback map", "/blockclover/status_labels.map.json", var15);
               }

               snapshot = new StatusLabelRules.Loaded(map, parsedWords, parsedWidths, parsedTones, parsedEmblemWidths, parsedEmblemRows, step);
               loaded = snapshot;
               return snapshot;
            }
         }
      }
   }

   private record Loaded(
      Map<String, Integer> codePoints,
      Map<String, String> words,
      Map<String, Integer> widths,
      Map<String, Integer> tones,
      Map<String, Integer> emblemWidths,
      Map<String, Integer> emblemRows,
      int lineStep
   ) {
   }
}

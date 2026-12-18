package com.blockclover.client.ui.raceroll;

import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.UiJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;

public record RaceRollArt(
   Map<String, String[]> raceLogos,
   Map<String, Map<Character, Integer>> logoAccents,
   String[] clover,
   String[] cloverSmall,
   Map<String, String[]> classMarks,
   Map<String, Map<Character, Integer>> classAccents,
   Map<String, CloverUiThemes.Tones> raceTones,
   Map<String, CloverUiThemes.Tones> classTones
) {
   private static RaceRollArt loaded;

   public static synchronized RaceRollArt get() {
      if (loaded == null) {
         JsonObject j = UiJson.load("raceroll.json");
         loaded = new RaceRollArt(
            grids(j.getAsJsonObject("raceLogos")),
            accents(j.getAsJsonObject("logoAccents")),
            UiJson.rows(j.getAsJsonArray("clover")),
            UiJson.rows(j.getAsJsonArray("cloverSmall")),
            grids(j.getAsJsonObject("classMarks")),
            accents(j.getAsJsonObject("classAccents")),
            tones(j.getAsJsonObject("raceTones")),
            tones(j.getAsJsonObject("classTones"))
         );
      }

      return loaded;
   }

   private static Map<String, String[]> grids(JsonObject o) {
      Map<String, String[]> out = new HashMap<>();

      for (Entry<String, JsonElement> e : o.entrySet()) {
         out.put(e.getKey(), UiJson.rows(e.getValue().getAsJsonArray()));
      }

      return Map.copyOf(out);
   }

   private static Map<String, Map<Character, Integer>> accents(JsonObject o) {
      Map<String, Map<Character, Integer>> out = new HashMap<>();

      for (Entry<String, JsonElement> e : o.entrySet()) {
         Map<Character, Integer> pal = new HashMap<>();

         for (Entry<String, JsonElement> c : e.getValue().getAsJsonObject().entrySet()) {
            pal.put(c.getKey().charAt(0), c.getValue().getAsInt());
         }

         out.put(e.getKey(), Map.copyOf(pal));
      }

      return Map.copyOf(out);
   }

   private static Map<String, CloverUiThemes.Tones> tones(JsonObject o) {
      Map<String, CloverUiThemes.Tones> out = new HashMap<>();

      for (Entry<String, JsonElement> e : o.entrySet()) {
         JsonObject t = e.getValue().getAsJsonObject();
         out.put(e.getKey(), new CloverUiThemes.Tones(t.get("d").getAsInt(), t.get("b").getAsInt(), t.get("l").getAsInt(), t.get("h").getAsInt()));
      }

      return Map.copyOf(out);
   }
}

package com.blockclover.squad;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;

public final class SquadRobeRules {
   public static final String RESOURCE = "/blockclover/squad_robes.json";
   public static final String ROBE_FIELD = "squadRobe";
   public static final String NO_ROBE = "none";
   private static SquadRobeRules.Table loaded;

   private SquadRobeRules() {
   }

   public static synchronized SquadRobeRules.Table get() {
      if (loaded == null) {
         try (InputStream in = SquadRobeRules.class.getResourceAsStream("/blockclover/squad_robes.json")) {
            loaded = in == null
               ? SquadRobeRules.Table.EMPTY
               : parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (RuntimeException | IOException var5) {
            BlockClover.LOGGER.error("Cannot read {}; no squad robes are drawn", "/blockclover/squad_robes.json", var5);
            loaded = SquadRobeRules.Table.EMPTY;
         }
      }

      return loaded;
   }

   public static SquadRobeRules.Table parse(JsonObject root) {
      Map<String, String> robes = new HashMap<>();
      if (root.has("robes") && root.get("robes").isJsonObject()) {
         for (Entry<String, JsonElement> e : root.getAsJsonObject("robes").entrySet()) {
            robes.put(e.getKey(), e.getValue().getAsString());
         }
      }

      Set<String> free = new HashSet<>();
      if (root.has("freeOutfits") && root.get("freeOutfits").isJsonArray()) {
         root.getAsJsonArray("freeOutfits").forEach(o -> free.add(o.getAsString()));
      }

      return new SquadRobeRules.Table(Map.copyOf(robes), Set.copyOf(free));
   }

   public static String robe(SquadRobeRules.Table table, String squad, boolean showRobe, String outfit) {
      return showRobe && squad != null && !squad.isEmpty() && table.freeOutfits().contains(outfit) ? table.robes().getOrDefault(squad, "none") : "none";
   }

   public static CloverAppearance withRobe(CloverAppearance look, SquadRobeRules.Table table, String squad, boolean showRobe) {
      return look.with("squadRobe", robe(table, squad, showRobe, look.outfit()));
   }

   public record Table(Map<String, String> robes, Set<String> freeOutfits) {
      public static final SquadRobeRules.Table EMPTY = new SquadRobeRules.Table(Map.of(), Set.of());
   }
}

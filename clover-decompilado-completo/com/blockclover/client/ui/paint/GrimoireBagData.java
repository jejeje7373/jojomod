package com.blockclover.client.ui.paint;

import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.config.CloverServerConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

public final class GrimoireBagData {
   @Nullable
   private static Map<String, CloverUiThemes.Tones> rarities;
   @Nullable
   private static Map<String, GrimoirePoolRules.Entry> catalog;
   private static int maxSlots;

   private GrimoireBagData() {
   }

   private static synchronized void load() {
      if (catalog == null) {
         JsonObject json = UiJson.load("grimoire_bag.json");
         Map<String, CloverUiThemes.Tones> r = new LinkedHashMap<>();

         for (Entry<String, JsonElement> e : json.getAsJsonObject("rarities").entrySet()) {
            String id = tierId(e.getKey());
            if (GrimoirePoolRules.RARITIES.contains(id)) {
               JsonObject t = e.getValue().getAsJsonObject().getAsJsonObject("tones");
               r.put(id, new CloverUiThemes.Tones(t.get("d").getAsInt(), t.get("b").getAsInt(), t.get("l").getAsInt(), t.get("h").getAsInt()));
            }
         }

         Map<String, GrimoirePoolRules.Entry> c = new LinkedHashMap<>();

         for (JsonElement ex : json.getAsJsonArray("catalog")) {
            JsonObject b = ex.getAsJsonObject();
            GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(b.get("id").getAsString());
            if (entry != null) {
               c.put(entry.id(), entry);
            }
         }

         maxSlots = json.get("maxSlots").getAsInt();
         rarities = r;
         catalog = c;
      }
   }

   static String tierId(String id) {
      return id.equals("mythic") ? "mythical" : id;
   }

   public static int maxSlots() {
      load();
      return maxSlots;
   }

   public static String rarity(String id) {
      load();
      GrimoirePoolRules.Entry b = catalog.get(id);
      return b != null && rarities.containsKey(b.rarity()) ? b.rarity() : "common";
   }

   public static CloverUiThemes.Tones tones(String rarity) {
      load();
      return rarities.getOrDefault(rarity, rarities.get("common"));
   }

   public static int leaves(String id) {
      load();
      GrimoirePoolRules.Entry b = catalog.get(id);
      return b != null ? b.leaf() : 3;
   }

   public static double chance(String id) {
      return GrimoirePoolRules.tierChanceForBook(id, CloverServerConfig.rarityWeights());
   }

   public static List<GrimoireBagData.Tier> tiers() {
      load();
      int[] weights = CloverServerConfig.rarityWeights();
      List<GrimoireBagData.Tier> out = new ArrayList<>();

      for (Entry<String, CloverUiThemes.Tones> r : rarities.entrySet()) {
         List<String> books = new ArrayList<>();
         double odds = GrimoirePoolRules.tierChance(r.getKey(), weights);

         for (GrimoirePoolRules.Entry b : catalog.values()) {
            if (b.rarity().equals(r.getKey())) {
               books.add(b.id());
            }
         }

         out.add(new GrimoireBagData.Tier(r.getKey(), r.getValue(), List.copyOf(books), odds));
      }

      return out;
   }

   public static String tierLeaves(GrimoireBagData.Tier tier) {
      return tier.books().stream().map(id -> String.valueOf(leaves(id))).distinct().sorted().collect(Collectors.joining("/"));
   }

   public record Tier(String id, CloverUiThemes.Tones tones, List<String> books, double odds) {
   }
}
